package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.util.BarCubeIdx;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.ItemOps;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.function.IntPredicate;

import javax.annotation.Nullable;

/**
 * One Bar Stack: 64 bars laid in eight alternating layers of eight.
 *
 * <p>A slot index is a position, not a place in a bag, and every bar must rest on the layer beneath
 * it or on the seam with the Bar Stack below. A vertical run of these is a {@link BarColumn}, which
 * is what automation addresses and what walks the player-facing cascade that drops whatever an
 * extracted or removed bar was holding up; this class owns one block's slots, its shape, and the
 * dropping of its own unsupported bars.
 *
 * <p>Automation exposure is loader-specific and lives outside this class; those views adapt this
 * block's whole column through {@link #itemRun()}, and {@link #getItems()} is only this block's
 * local storage.
 */
public class BarStackBE extends StackBlockEntity {
    /** Positions in one block. The column's flat range is this times its height. */
    public static final int SLOTS = BarCubeIdx.CELLS;

    /**
     * Set when {@link BarColumn#cascadeFrom} removes this block, so its content-removal hook does
     * not start a second walk of the column above.
     */
    boolean removedByCascade = false;

    /**
     * Creates the block entity for a Bar Stack block, with {@link #SLOTS} empty positions.
     *
     * @param pos the block's position
     * @param state the block's state
     */
    public BarStackBE(BlockPos pos, BlockState state) {
        super(CommonRegistry.barStackBe(), pos, state, SLOTS, BlockType.BAR_STACK);
    }

    /**
     * Collects this block and its unsupported column before the departing entity is detached. The
     * collapse is the breaking player's doing when a player broke the block, otherwise
     * automation's.
     */
    @Override
    protected void dropContentsOnRemoval(ServerLevel serverLevel, BlockPos pos) {
        ServerPlayer breaker = takeBreakingPlayer();
        BarColumn.DropBatch drops = new BarColumn.DropBatch();
        drops.addAll(pos, items);
        if (!removedByCascade) {
            BarColumn.collapseAbove(serverLevel, pos, drops, breaker);
        }
        drops.spawn(serverLevel);
    }

    /** Takes the one bar only when the hand can hold it; see {@link #extractAt}. */
    @Override
    public ItemStack extractIntoHand(int index, ItemStack hand, ServerPlayer player) {
        return ItemOps.canTakeIntoHand(hand, items.getStackInSlot(index))
                ? extractAt(index, player)
                : ItemStack.EMPTY;
    }

    @Override
    public int slotLimit() {
        return 1;
    }

    /** Reloadable data-pack classification of items that belong in Bar rather than Singles. */
    public static final TagKey<Item> INGOTS =
            TagKey.create(
                    Registries.ITEM,
                    ResourceLocation.fromNamespaceAndPath(SomeStacksCommon.MODID, "ingots"));

    @Override
    protected BarColumn resolveRun(ServerLevel serverLevel) {
        return BarColumn.resolve(serverLevel, getBlockPos());
    }

    @Override
    protected AABB cellBox(int slot) {
        return BarCubeIdx.localBox(slot);
    }

    /**
     * The player's extraction: takes one bar and lets go of whatever it was holding up. Automation
     * takes a different path: {@link BarColumn#extract} backfills instead.
     *
     * @param index the occupied position to empty, in {@code [0, SLOTS)}
     * @param actor the player responsible for cleanup, or null for automation
     * @return the bar taken
     */
    // Extraction runs on the server against a placed stack, whose level is its live ServerLevel.
    @SuppressWarnings("NullAway")
    public ItemStack extractAt(int index, @Nullable ServerPlayer actor) {
        ServerLevel serverLevel = (ServerLevel) level;
        boolean[] topBefore = BarCubeIdx.topLayerOccupancy(items);
        BarColumn.DropBatch drops = new BarColumn.DropBatch();

        ItemStack extracted;
        beginBatch();
        try {
            extracted = items.extractItem(index, 1);
            BarColumn.cascadeFrom(
                    serverLevel,
                    this,
                    BarColumn.supportSeamBeneath(level, getBlockPos()),
                    topBefore,
                    drops,
                    actor);
        } finally {
            endBatch();
        }

        drops.spawn(serverLevel);
        return extracted;
    }

    /**
     * Whether this local position is empty and supported; see {@link BarColumn#canDepositAt}.
     *
     * @param index the local position, in {@code [0, SLOTS)}
     * @return whether a bar may be deposited at {@code index}
     */
    // Deposit checks and extraction query a placed stack, whose level is set.
    @SuppressWarnings("NullAway")
    @Override
    public boolean canDepositAt(int index) {
        return BarColumn.canDepositAt(
                level, getBlockPos(), index, local -> !items.getStackInSlot(local).isEmpty());
    }

    /**
     * Drops every bar this block leaves without support. Slot index is layer-major and a bar is
     * supported only by the layer directly beneath it, so one ascending pass settles the block: by
     * the time a layer is reached, the layer it rests on is final, whether that is the layer below
     * it here or the seam. Callers batch; this does not publish.
     */
    void dropUnsupported(@Nullable IntPredicate seamBelow, BarColumn.DropBatch drops) {
        boolean[] occupancy = BarCubeIdx.occupancyOf(items);

        for (int i = 0; i < SLOTS; i++) {
            if (!occupancy[i] || BarCubeIdx.isSupported(i, slot -> occupancy[slot], seamBelow)) {
                continue;
            }

            occupancy[i] = false;
            drops.add(getBlockPos(), items.extractItem(i, 1));
        }
    }
}
