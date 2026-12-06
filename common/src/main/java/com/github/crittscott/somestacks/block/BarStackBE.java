package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.server.WorldEdits;
import com.github.crittscott.somestacks.util.BarCubeIdx;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.ItemOps;
import com.github.crittscott.somestacks.util.StackItemStorage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Containers;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

/**
 * One Bar Stack: 64 bars laid in eight alternating layers of eight.
 *
 * <p>A slot index is a position, not a place in a bag, and every bar must rest on the layer beneath
 * it or on the seam with the Bar Stack below. A vertical run of these is a {@link BarColumn}, which
 * is what automation addresses; this class owns one block's support rule and the player-facing
 * cascade that drops whatever an extracted bar was holding up.
 *
 * <p>Local slots are available through {@link #getItems()}; loader automation adapters expose the
 * whole run through {@link #itemRun()}.
 */
public class BarStackBE extends StackBlockEntity {
    /** Positions in one block. The column's flat range is this times its height. */
    public static final int SLOTS = BarCubeIdx.CELLS;

    /**
     * Set when a cascade is removing this block, so {@link BarStackBlock#onRemove} knows the column
     * above is already being walked and does not start a second collapse of it.
     */
    private boolean removedByCascade = false;

    /**
     * Creates the block entity for a Bar Stack placed or loaded at {@code pos}, with {@link #SLOTS}
     * empty positions.
     *
     * @param pos the block's position
     * @param state the Bar Stack block state at that position
     */
    public BarStackBE(BlockPos pos, BlockState state) {
        super(CommonRegistry.BAR_STACK_BE.get(), pos, state, SLOTS);
    }

    /** The item tag defining what a Bar Stack holds; data packs add to it. */
    public static final TagKey<Item> INGOTS =
            TagKey.create(Registries.ITEM, new ResourceLocation(SomeStacksCommon.MODID, "ingots"));

    /**
     * The drops produced by one Bar collapse, packed by exact identity at each block they fell
     * from.
     */
    static final class DropBatch {
        private final Map<BlockPos, List<ItemStack>> dropsByPosition = new LinkedHashMap<>();

        /** Records a copy of {@code stack}, so the caller may go on to change or discard it. */
        void add(BlockPos pos, ItemStack stack) {
            if (!stack.isEmpty()) {
                dropsByPosition
                        .computeIfAbsent(pos.immutable(), ignored -> new ArrayList<>())
                        .add(stack.copy());
            }
        }

        void addAll(BlockPos pos, StackItemStorage handler) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                add(pos, handler.getStackInSlot(slot));
            }
        }

        void spawn(Level level) {
            for (Map.Entry<BlockPos, List<ItemStack>> position : dropsByPosition.entrySet()) {
                BlockPos pos = position.getKey();
                for (ItemOps.Piece piece :
                        ItemOps.consolidate(position.getValue(), ItemStack::getMaxStackSize)) {
                    Containers.dropItemStack(
                            level, pos.getX(), pos.getY(), pos.getZ(), piece.toStack());
                }
            }
        }
    }

    /**
     * Returns the server column containing this block, or null on the client or when removed.
     * Delegates to {@link StackBlockEntity#itemRun()}, whose per-tick cache is invalidated by
     * structural edits.
     *
     * @return the column through this block, or null on the client or when this block is removed
     */
    @Nullable
    public BarColumn column() {
        return (BarColumn) itemRun();
    }

    /**
     * Whether position {@code index} is empty and overlapping a bar or the seam beneath it. Only a
     * bottom-layer position reads the block below; support above it lies within this block.
     */
    @Override
    public boolean canDepositAt(int index) {
        return super.canDepositAt(index)
                && BarCubeIdx.isGrounded(
                        index,
                        this::isOccupied,
                        index < BarCubeIdx.LAYER_SIZE ? seamBeneath() : null);
    }

    /** Takes the one bar only when the hand can hold it; see {@link #extractAt}. */
    @Override
    public ItemStack extractIntoHand(int index, ItemStack hand, ServerPlayer player) {
        return ItemOps.canTakeIntoHand(hand, items.getStackInSlot(index))
                ? extractAt(index, player)
                : ItemStack.EMPTY;
    }

    /**
     * Takes the bar at the occupied position {@code index} and cascades unsupported bars,
     * preserving the actor through cleanup. Automation uses {@link BarColumn#extract}, which
     * backfills instead.
     *
     * @param index the local position of the bar to take, which must be occupied
     * @param actor the player responsible for any block the cascade empties away, or null for
     *     automation
     * @return the bar taken from {@code index}
     */
    // Extraction runs on the server against a placed stack, whose level is its live ServerLevel.
    @SuppressWarnings("NullAway")
    public ItemStack extractAt(int index, @Nullable ServerPlayer actor) {
        boolean[] topBefore = BarCubeIdx.topLayerOccupancy(items);
        DropBatch drops = new DropBatch();

        ItemStack extracted;
        beginBatch();
        try {
            extracted = items.extractItem(index, 1, false);
            cascadeFrom((ServerLevel) level, this, seamBeneath(), topBefore, drops, actor);
        } finally {
            endBatch();
        }

        drops.spawn(level);
        return extracted;
    }

    /** This block's own seam; see {@link #seamBeneath(Level, BlockPos)}. */
    // Deposit checks and extraction query a placed stack, whose level is set.
    @SuppressWarnings("NullAway")
    @Nullable
    private boolean[] seamBeneath() {
        return seamBeneath(level, getBlockPos());
    }

    /**
     * The support the bottom layer of a Bar Stack at {@code pos} rests on: the top-layer occupancy
     * of the Bar Stack directly below, or null when it stands on the world instead.
     */
    @Nullable
    static boolean[] seamBeneath(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos.below()) instanceof BarStackBE below) {
            return BarCubeIdx.topLayerOccupancy(below.items);
        }
        return null;
    }

    /**
     * Drops unsupported bars from {@code start} and dependent blocks above, collecting drops in
     * {@code drops}. Footprint support crosses seams; supported bars remain. Empty blocks are
     * removed only when edit authority permits, and a refused removal still leaves an empty seam.
     *
     * @param seamBelow occupancy immediately below start, or null when start is grounded
     * @param topBefore start's top-layer occupancy before the triggering edit
     * @param actor the player removals are attributed to, or null for automation
     */
    private static void cascadeFrom(
            ServerLevel columnLevel,
            BarStackBE start,
            @Nullable boolean[] seamBelow,
            boolean[] topBefore,
            DropBatch drops,
            @Nullable ServerPlayer actor) {
        BarStackBE be = start;
        boolean[] seam = seamBelow;
        boolean[] before = topBefore;

        while (true) {
            be.beginBatch();
            try {
                be.dropUnsupported(seam, drops);
            } finally {
                be.endBatch();
            }

            boolean[] after = BarCubeIdx.topLayerOccupancy(be.items);
            BlockPos abovePos = be.getBlockPos().above();

            // A refused removal leaves an empty block standing, and the walk carries on regardless:
            // an empty seam holds nothing up either way, so the bars above still come down. Only
            // the block's going is protection's to decide.
            //
            // The flag is raised first because the removal runs onRemove, which reads it to know
            // the cascade is already walking its own way up, and lowered again if nothing went.
            if (be.isEmpty()) {
                be.removedByCascade = true;
                boolean removed = WorldEdits.removeChecked(actor, columnLevel, be.getBlockPos());
                if (!removed) {
                    be.removedByCascade = false;
                }
            }

            // An unchanged top layer cannot alter support for the next block.
            if (Arrays.equals(before, after)) {
                return;
            }

            if (!(columnLevel.getBlockEntity(abovePos) instanceof BarStackBE above)) {
                return;
            }

            be = above;
            seam = after;
            before = BarCubeIdx.topLayerOccupancy(above.items);
        }
    }

    /**
     * A Bar Stack has gone from beneath {@code removed}, so the column above it has lost the seam
     * it stood on. Carries an empty seam upward, which is the same thing a cascade hands on when it
     * empties a block: nothing overlaps it, so the column comes down.
     *
     * <p>Reached only from {@link BarStackBlock#onRemove}, which runs only on the server.
     *
     * @param actor the player whose break removed the block, or null for any other removal
     */
    static void collapseAbove(
            ServerLevel level, BlockPos removed, DropBatch drops, @Nullable ServerPlayer actor) {
        if (level.getBlockEntity(removed.above()) instanceof BarStackBE above) {
            cascadeFrom(
                    level,
                    above,
                    BarCubeIdx.emptySeam(),
                    BarCubeIdx.topLayerOccupancy(above.items),
                    drops,
                    actor);
        }
    }

    boolean wasRemovedByCascade() {
        return removedByCascade;
    }

    /**
     * Drops every bar this block leaves without support. Slot index is layer-major and a bar is
     * supported only by the layer directly beneath it, so one ascending pass settles the block: by
     * the time a layer is reached, the layer it rests on is final, whether that is the layer below
     * it here or the seam. Callers batch; this does not publish.
     */
    private void dropUnsupported(@Nullable boolean[] seamBelow, DropBatch drops) {
        boolean[] occupancy = BarCubeIdx.occupancyOf(items);

        for (int i = 0; i < SLOTS; i++) {
            if (!occupancy[i] || BarCubeIdx.isGrounded(i, cell -> occupancy[cell], seamBelow)) {
                continue;
            }

            occupancy[i] = false;
            drops.add(getBlockPos(), items.extractItem(i, 1, false));
        }
    }

    @Override
    public boolean admits(ItemStack stack) {
        return BlockType.BAR_STACK.admits(stack, null);
    }

    /** Bars keep their layer's orientation however the block turns. */
    @Override
    protected AABB cellBox(int index) {
        return BarCubeIdx.localBox(index);
    }

    @Override
    protected StackRun<?> resolveRun(ServerLevel serverLevel) {
        return BarColumn.resolve(serverLevel, getBlockPos());
    }

    @Override
    public int slotLimit() {
        return 1;
    }
}
