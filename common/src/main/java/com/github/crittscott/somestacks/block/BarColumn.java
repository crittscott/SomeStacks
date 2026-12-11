package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.server.WorldEdits;
import com.github.crittscott.somestacks.util.BarCubeIdx;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.SlotAccess;
import com.github.crittscott.somestacks.util.ViewRay;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;

import javax.annotation.Nullable;

/**
 * A maximal contiguous vertical run of Bar Stacks, addressed as one inventory by automation.
 *
 * <p>Bars are a structure, not a bag: a slot index is a position, every bar must rest on something,
 * and nothing can be reordered without moving what the player sees. So both automated operations
 * address the position they are given, and both keep the structure standing without dropping
 * anything:
 *
 * <ul>
 *   <li>Insertion places one bar at the position named, and only where that position is empty and
 *       supported; where the position lies in the block above the column, it grows the column
 *       first. A caller walking the positions in order therefore fills the column layer by layer
 *       from the bottom, because each placement stands before the next position is offered.
 *   <li>Extraction takes the requested bar and moves the column's topmost bar into the hole. The
 *       topmost bar holds nothing up, and a slot vacated by extraction keeps the support it had, so
 *       the result always stands. When the hole is in a top layer the backfill restores that
 *       layer's occupancy exactly, leaving the seam under the block above untouched.
 * </ul>
 *
 * <p>Both preserve density: a column whose bars occupy a contiguous run of positions still does
 * afterwards. The player's own extraction is deliberately not this — it drops whatever the removed
 * bar was holding up, through the same {@link #cascadeFrom} that block removal starts with {@link
 * #collapseAbove}.
 *
 * <p>An instance describes the run bounds at resolution time. Block entities cache it for the
 * current tick, and placement or removal invalidates every affected cache immediately.
 */
public final class BarColumn extends StackRun<BarStackBE> {
    private BarColumn(ServerLevel level, List<BarStackBE> blocks) {
        super(level, blocks, BarStackBE.SLOTS, BlockType.BAR_STACK);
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

        /** Spawns the packed drops, scattered from each block as a broken container's are. */
        void spawn(ServerLevel level) {
            dropsByPosition.forEach((pos, drops) -> {
                for (StackKey.Piece piece :
                        StackKey.consolidate(drops, null, ItemStack::getMaxStackSize)) {
                    Containers.dropItemStack(
                            level, pos.getX(), pos.getY(), pos.getZ(), piece.toStack());
                }
            });
        }
    }

    /**
     * Whether a player may deposit into position {@code slot} of the Bar Stack at {@code pos}, or
     * of a new one about to be placed there: the position must be empty and overlap an occupied bar
     * in the layer beneath it, which for a bottom-layer position means across the seam with the Bar
     * Stack below.
     *
     * @param level the level holding the block
     * @param pos the block's position
     * @param slot the local position, in {@code [0, BarStackBE.SLOTS)}
     * @param occupied which local positions of the block hold a bar
     * @return whether a bar may be deposited at {@code slot}
     */
    static boolean canDepositAt(Level level, BlockPos pos, int slot, IntPredicate occupied) {
        return !occupied.test(slot)
                && BarCubeIdx.isSupported(slot, occupied, supportSeamBeneath(level, pos));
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
     *
     * @param columnLevel the server level holding the column
     * @param start the first block to settle
     * @param seamBelow the occupancy supporting {@code start}'s bottom layer, or {@code null} for
     *     the world
     * @param topBefore {@code start}'s top-layer occupancy before the edit
     * @param drops the batch the fallen bars join
     * @param actor the player responsible for removals, or null for automation
     */
    static void cascadeFrom(
            ServerLevel columnLevel,
            BarStackBE start,
            @Nullable IntPredicate seamBelow,
            boolean[] topBefore,
            DropBatch drops,
            @Nullable ServerPlayer actor) {
        BarStackBE be = start;
        IntPredicate seam = seamBelow;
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
            // The removal hook must know this walk owns the cascade. A veto leaves the block
            // attached, so clear the flag when removal is refused.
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
            seam = position -> after[position];
            before = BarCubeIdx.topLayerOccupancy(above.items);
        }
    }

    /**
     * Propagates an empty support seam above a removed Bar block on the server. Unsupported bars
     * enter the supplied drop batch, and emptied blocks are removed on behalf of {@code actor}, the
     * player who broke the block, or through automation authority when null.
     *
     * @param columnLevel the server level holding the column
     * @param removed the position of the block being removed
     * @param drops the batch the fallen bars join
     * @param actor the player who broke the block, or null for automation
     */
    static void collapseAbove(
            ServerLevel columnLevel,
            BlockPos removed,
            DropBatch drops,
            @Nullable ServerPlayer actor) {
        if (columnLevel.getBlockEntity(removed.above()) instanceof BarStackBE above) {
            cascadeFrom(
                    columnLevel,
                    above,
                    position -> false,
                    BarCubeIdx.topLayerOccupancy(above.items),
                    drops,
                    actor);
        }
    }

    /**
     * The live seam supporting the bottom layer at {@code pos}; see {@link BarCubeIdx#seamOf}. A
     * null seam grounds a bottom-layer bar directly on the world.
     *
     * @param level the level holding the column
     * @param pos the position whose block below is examined
     * @return the below block's top-layer occupancy, or {@code null} when no Bar Stack is below
     */
    @Nullable
    static IntPredicate supportSeamBeneath(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos.below()) instanceof BarStackBE below) {
            return BarCubeIdx.seamOf(local -> !below.items.getStackInSlot(local).isEmpty());
        }
        return null;
    }

    /**
     * Walks the world for the run containing {@code pos}. Every caller reaches this through the
     * per-tick cache {@link StackBlockEntity#itemRun()} keeps; {@link StorageStackBE#pile()} says
     * why.
     */
    static BarColumn resolve(ServerLevel level, BlockPos pos) {
        return new BarColumn(level, resolveBlocks(level, pos, BarStackBE.class));
    }

    /** The highest occupied position in the column, or -1 when it holds no bars. */
    private int topmostOccupied() {
        for (int flatSlot = totalSlots() - 1; flatSlot >= 0; flatSlot--) {
            if (!getSlot(flatSlot).isEmpty()) {
                return flatSlot;
            }
        }
        return -1;
    }

    // Insertion

    /**
     * The collision a new Bar Stack at {@code pos} would have once it holds a player's first
     * deposit along {@code ray}, or null when that deposit would find no supported position.
     * Changes nothing. The position is the one {@link StackBlockEntity#depositTarget} picks in an
     * empty block, accepted by the {@link #canDepositAt} rule a placed block applies.
     *
     * @param level the level the block would be placed in
     * @param pos the position of the new block
     * @param ray the player's view ray, which picks the position of the first deposit
     * @return the block-local shape after the first deposit, or null when no supported position is
     *     targeted
     */
    @Nullable
    public static VoxelShape firstDepositShape(Level level, BlockPos pos, ViewRay ray) {
        int slot =
                ray.lastEmptyBeforeOccupied(
                        BarStackBE.SLOTS,
                        null,
                        cell -> BarCubeIdx.localBox(cell).move(pos.getX(), pos.getY(), pos.getZ()));
        return slot >= 0 && canDepositAt(level, pos, slot, local -> false)
                ? BarCubeIdx.shapeFor(slot)
                : null;
    }

    /**
     * A position is supported when it overlaps an occupied bar in the layer beneath it, which for a
     * bottom layer means the top layer of the Bar Stack below, and for the bottom block of all
     * means the world.
     */
    @Override
    protected boolean isSupported(int blockIndex, int slot, IntFunction<ItemStack> contents) {
        int blockStart = blockIndex * BarStackBE.SLOTS;
        return BarCubeIdx.isSupported(
                slot,
                local -> !contents.apply(blockStart + local).isEmpty(),
                blockIndex == 0
                        ? null
                        : BarCubeIdx.seamOf(local ->
                                !contents.apply(blockStart - BarStackBE.SLOTS + local).isEmpty()));
    }

    @Override
    protected VoxelShape freshCellShape(int slot) {
        return BarCubeIdx.shapeFor(slot);
    }

    // Extraction

    /**
     * Takes the bar at {@code flatSlot} and fills the hole it leaves with the column's topmost bar.
     * Nothing is dropped and nothing is left unsupported.
     *
     * <p>The backfilled bar is written into the hole rather than inserted. Validity gates what a
     * deposit may add rather than what the column may carry, so a bar stored before a data pack
     * reload narrowed the ingot set still moves.
     *
     * @param flatSlot the position to extract, numbered from the bottom block upward
     * @param amount the requested maximum; any positive value can extract the position's one bar
     * @param simulate whether to report the result without changing the column
     * @return the one bar at {@code flatSlot}, or an empty stack when extraction is not possible
     */
    @Override
    public ItemStack extract(int flatSlot, int amount, boolean simulate) {
        if (flatSlot < 0 || flatSlot >= totalSlots() || amount < 1) {
            return ItemStack.EMPTY;
        }

        ItemStack inSlot = getSlot(flatSlot);
        if (inSlot.isEmpty()) {
            return ItemStack.EMPTY;
        }

        ItemStack taken = inSlot.copyWithCount(1);
        if (simulate) {
            return taken;
        }

        for (BarStackBE be : blocks) {
            be.beginBatch();
        }
        try {
            handlerOf(flatSlot).extractItem(localSlot(flatSlot), 1);

            int top = topmostOccupied();
            if (top > flatSlot) {
                ItemStack moved = handlerOf(top).extractItem(localSlot(top), 1);
                handlerOf(flatSlot).setStackInSlot(localSlot(flatSlot), moved);
            }
        } finally {
            for (BarStackBE be : blocks) {
                be.endBatch();
            }
        }

        // Only empty top blocks go: nothing sits above them, so no seam and no bar depends on
        // their going.
        trimEmptyTop(null, ignored -> false);
        return taken;
    }
}
