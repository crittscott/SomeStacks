package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.server.WorldEdits;
import com.github.crittscott.somestacks.util.BarCubeIdx;
import com.github.crittscott.somestacks.util.ItemOps;
import com.github.crittscott.somestacks.util.SlotAccess;
import com.github.crittscott.somestacks.util.ViewRay;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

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
 * is what automation addresses; this class owns one block's slots, its shape, and the player-facing
 * cascade that drops whatever an extracted bar was holding up.
 *
 * <p>Automation exposure is loader-specific and lives outside this class; those views adapt this
 * block's whole column through {@link #itemRun()}, and {@link #getItems()} is only this block's
 * local storage.
 */
public class BarStackBE extends StackBlockEntity {
    /** Positions in one block. The column's flat range is this times its height. */
    public static final int SLOTS = BarCubeIdx.CELLS;

    @Nullable private VoxelShape cachedShape = null;

    /**
     * Set when a cascade is removing this block, so {@link BarStackBlock#onRemove} knows the column
     * above is already being walked and does not start a second collapse of it.
     */
    private boolean removedByCascade = false;

    /**
     * Creates an empty Bar Stack block entity.
     *
     * @param pos the block's position
     * @param state the block's state
     */
    public BarStackBE(BlockPos pos, BlockState state) {
        super(CommonRegistry.barStackBe(), pos, state, SLOTS);
    }

    /**
     * The drops produced by one Bar collapse, kept per block they fell from and packed by exact
     * identity when they spawn.
     */
    static final class DropBatch {
        private final Map<BlockPos, List<ItemStack>> dropsByPosition = new LinkedHashMap<>();

        /** Adds a copy of {@code stack}, so later edits to its source cannot change the drop. */
        void add(BlockPos pos, ItemStack stack) {
            if (!stack.isEmpty()) {
                dropsByPosition
                        .computeIfAbsent(pos.immutable(), ignored -> new ArrayList<>())
                        .add(stack.copy());
            }
        }

        void addAll(BlockPos pos, SlotAccess handler) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                add(pos, handler.getStackInSlot(slot));
            }
        }

        void spawn(ServerLevel level) {
            dropsByPosition.forEach((pos, drops) -> {
                for (StackKey.Piece piece : StackKey.consolidate(drops, null)) {
                    Block.popResource(level, pos, piece.toStack());
                }
            });
        }
    }

    @Override
    public boolean admits(ItemStack stack) {
        return isValidBarItem(stack);
    }

    @Override
    public int slotLimit() {
        return 1;
    }

    @Override
    protected void onLocalContentsChanged(int slot) {
        cachedShape = null;
    }

    /** Reloadable data-pack classification of items that belong in Bar rather than Singles. */
    public static final TagKey<Item> INGOTS =
            TagKey.create(
                    Registries.ITEM, ResourceLocation.fromNamespaceAndPath("somestacks", "ingots"));

    /**
     * Accepts nonempty tagged items whose namespaces are not disabled by server policy.
     *
     * @param stack the stack to test
     * @return whether the stack is nonempty, in the {@code somestacks:ingots} item tag, and not
     *     from a disabled namespace
     */
    public static boolean isValidBarItem(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (ItemOps.isItemFromDisabledMod(stack)) {
            return false;
        }
        return stack.is(INGOTS);
    }

    /**
     * The column this block belongs to, or null on the client.
     *
     * <p>Resolved once a tick and held, because a machine reading this block's item handler
     * resolves the column once per slot it walks. See {@link StorageStackBE#pile()} for the full
     * reasoning.
     *
     * @return the column containing this block, or null when this block is not in a server level
     */
    @Nullable
    public BarColumn column() {
        return (BarColumn) itemRun();
    }

    @Override
    protected StackRunItemAccess resolveRun(ServerLevel serverLevel) {
        return BarColumn.resolve(serverLevel, getBlockPos());
    }

    @Override
    protected AABB cellBox(int slot) {
        return BarCubeIdx.localBox(slot);
    }

    /**
     * Builds the union of the occupied bars' boxes.
     *
     * @return the block-local shape of every occupied position, empty when the block holds no bars
     */
    public VoxelShape computeShape() {
        VoxelShape shape = Shapes.empty();

        for (int i = 0; i < items.getSlots(); i++) {
            ItemStack stack = items.getStackInSlot(i);
            if (!stack.isEmpty()) {
                shape = Shapes.or(shape, BarCubeIdx.shapeFor(i));
            }
        }

        return shape;
    }

    /**
     * Returns the occupied-bar shape, rebuilding it only after contents invalidate the cache. Shape
     * queries occur frequently enough that they must not rebuild it unconditionally.
     *
     * @return the block-local shape of every occupied position
     */
    public VoxelShape getCachedShape() {
        if (cachedShape == null) {
            cachedShape = computeShape();
        }
        return cachedShape;
    }

    @Override
    public boolean acceptsDepositAlong(ViewRay ray) {
        int index = depositTarget(ray);
        return index >= 0 && canDepositAt(index);
    }

    /** Puts one bar into the position the ray targets; see {@link #depositAt}. */
    @Override
    public int depositFromHand(ViewRay ray, ItemStack hand, ServerPlayer player) {
        int index = depositTarget(ray);
        return index >= 0 && depositAt(index, hand) ? 1 : 0;
    }

    /** Takes the one bar only when the hand can hold it; see {@link #extractAt}. */
    @Override
    public ItemStack extractIntoHand(int index, ItemStack hand, ServerPlayer player) {
        return ItemOps.canTakeIntoHand(hand, items.getStackInSlot(index))
                ? extractAt(index, player)
                : ItemStack.EMPTY;
    }

    /**
     * Puts one bar from the given stack into the named position, if that position is empty and
     * overlapping a bar below and the item is admitted. Refuses rather than redirecting the item
     * elsewhere, so a caller walking positions from the bottom fills the supported ones in order.
     *
     * @param index the position to fill, in {@code [0, SLOTS)}
     * @param fromHand the stack the bar comes from, shrunk by one when the bar moves
     * @return whether the bar moved; the hand shrinks by one only then
     */
    public boolean depositAt(int index, ItemStack fromHand) {
        if (fromHand.isEmpty() || !canDepositAt(index)) {
            return false;
        }

        ItemStack remainder = items.insertItem(index, fromHand.copyWithCount(1), false);

        if (remainder.isEmpty()) {
            fromHand.shrink(1);
            return true;
        }

        return false;
    }

    /**
     * The player's extraction: takes one bar and lets go of whatever it was holding up. Automation
     * takes a different path: {@link BarColumn#extract} backfills instead.
     *
     * @param index the position to empty, in {@code [0, SLOTS)}
     * @param actor the player responsible for cleanup, or null for automation
     * @return the extracted bar, or an empty stack when the position held nothing
     */
    // A player's extraction reaches a placed stack on the server, whose level is its ServerLevel.
    @SuppressWarnings("NullAway")
    public ItemStack extractAt(int index, @Nullable ServerPlayer actor) {
        ServerLevel serverLevel = (ServerLevel) level;
        boolean[] topBefore = BarCubeIdx.topLayerOccupancy(items);
        DropBatch drops = new DropBatch();

        ItemStack extracted;
        beginBatch();
        try {
            extracted = items.extractItem(index, 1, false);

            if (!extracted.isEmpty()) {
                cascadeFrom(serverLevel, this, supportSeamBeneath(), topBefore, drops, actor);
            }
        } finally {
            endBatch();
        }

        drops.spawn(serverLevel);
        return extracted;
    }

    /**
     * Writes a bar the column already holds into an empty position, without the validity test an
     * insertion runs. The caller owns the bar and the position it goes to; see {@link
     * BarColumn#extract} for why validity has no say in a relocation.
     */
    void relocateInto(int index, ItemStack bar) {
        items.setStackInSlot(index, bar);
    }

    /**
     * Whether this local position is empty and supported by the layer or seam below.
     *
     * @param index the local position, in {@code [0, SLOTS)}
     * @return whether a bar may be deposited there
     */
    public boolean canDepositAt(int index) {
        return items.getStackInSlot(index).isEmpty()
                && BarCubeIdx.isGrounded(
                        index, items, index < BarCubeIdx.LAYER_SIZE ? supportSeamBeneath() : null);
    }

    /** This block's own seam; see {@link #supportSeamBeneath(Level, BlockPos)}. */
    // Deposit checks and extraction query a placed stack, whose level is set.
    @SuppressWarnings("NullAway")
    @Nullable
    private boolean[] supportSeamBeneath() {
        return supportSeamBeneath(level, getBlockPos());
    }

    /**
     * Top-layer occupancy of the Bar Stack below {@code pos}, or null when no Bar Stack is beneath
     * it. A null seam grounds a bottom-layer deposit directly on the world.
     *
     * @param level the level to look in
     * @param pos the position whose support is wanted; the block below it is read
     * @return the occupancy of each top-layer position of the Bar Stack below, or null when there
     *     is none
     */
    @Nullable
    public static boolean[] supportSeamBeneath(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos.below()) instanceof BarStackBE below) {
            return BarCubeIdx.topLayerOccupancy(below.items);
        }
        return null;
    }

    /**
     * Settles {@code start} against the seam beneath it, then carries the result up the column so a
     * vertical run of Bar Stacks behaves as one stack. Support crosses the seam per footprint, so a
     * block above loses only the bars whose support went away rather than collapsing wholesale.
     * Only the top layer can hold up the block above, so a block whose top layer survives intact
     * ends the walk. A block emptied along the way removes itself and passes on its now-empty top
     * layer, which is why an emptied or vanished block needs no case of its own: nothing overlaps
     * an empty seam. {@code topBefore} is {@code start}'s top layer as it stood before the edit
     * that prompted the settle, which the edit itself may already have changed.
     */
    static void cascadeFrom(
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
     * Propagates an empty support seam above a removed Bar block on the server. Unsupported bars
     * enter the supplied drop batch, and emptied blocks are removed on behalf of {@code actor}, the
     * player who broke the block, or through automation authority when null.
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
            if (!occupancy[i] || BarCubeIdx.isGroundedIn(occupancy, i, seamBelow)) {
                continue;
            }

            ItemStack removed = items.extractItem(i, 1, false);
            if (!removed.isEmpty()) {
                occupancy[i] = false;
                drops.add(getBlockPos(), removed);
            }
        }
    }

    @Override
    protected void loadStackData(CompoundTag tag, HolderLookup.Provider registries) {
        cachedShape = null;
    }
}
