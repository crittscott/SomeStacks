package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;
import java.util.function.IntFunction;

import javax.annotation.Nullable;

/**
 * A maximal contiguous vertical run of Singles Stacks, addressed as one inventory by automation.
 *
 * <p>Cells are a structure, not a bag: a slot index is a position and every item must rest on the
 * cell beneath it or on the seam with the Singles Stack below. Insertion is the
 * one-item-per-position insertion of {@link StackRun#insertAt}, with that support rule.
 *
 * <p>Automation uses the same extraction behavior as the player: the target cell is emptied and its
 * visual column shifts down without drops or horizontal movement. Singles cannot use the Bar
 * column's topmost-item backfill because different items are not interchangeable.
 *
 * <p>An instance describes the run bounds at resolution time. Block entities cache it for the
 * current tick, and placement or removal invalidates every affected cache immediately.
 */
public final class SinglesColumn extends StackRun<SinglesStackBE> {
    private SinglesColumn(ServerLevel level, List<SinglesStackBE> blocks) {
        super(level, blocks, SinglesStackBE.SLOTS, BlockType.SINGLES_STACK);
    }

    /**
     * Resolves the column containing {@code pos}, or {@code null} when that position holds no
     * Singles Stack or the level is not a server level, where no run resolves.
     *
     * @param level the level to look in; only a server level can yield a column
     * @param pos any position in the column
     * @return the cached column containing {@code pos}, or {@code null} on a client level or when
     *     {@code pos} holds no Singles Stack
     */
    @Nullable
    public static SinglesColumn at(Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof SinglesStackBE be)) {
            return null;
        }
        return be.column();
    }

    /**
     * Walks the world for the run containing {@code pos}. Every caller reaches this through the
     * cache {@link SinglesStackBE#column()} keeps; see there for why.
     */
    static SinglesColumn resolve(ServerLevel level, BlockPos pos) {
        return new SinglesColumn(level, resolveBlocks(level, pos, SinglesStackBE.class));
    }

    /**
     * Drops the cached run held by every block a change at {@code pos} could have altered. See
     * {@link StoragePile#invalidateAround} for the reasoning.
     */
    static void invalidateAround(Level level, BlockPos pos) {
        StackRun.invalidateAround(level, pos, CommonRegistry.singlesStackBlock());
    }

    /**
     * Publishes the comparator output of every run a structural change at {@code pos} could have
     * altered. Adding a block lengthens a column, which changes the fill every one of its blocks
     * reports; removing one from the middle splits a column into two runs whose values differ from
     * the original run. The upper run has a new bottom block that has published nothing, so it
     * notifies on its first look.
     *
     * <p>Call after {@link #invalidateAround}, so the runs are walked fresh.
     */
    static void publishAround(Level level, BlockPos pos) {
        StackRun.publishAround(level, pos, SinglesColumn::at);
    }

    /** Schedules the publication pass for the column at {@code pos}, if one is there. */
    static void markDirtyAt(Level level, BlockPos pos) {
        StackRun.markDirtyAt(level, pos, SinglesColumn::at);
    }

    // Insertion

    /**
     * A cell is supported when the cell beneath it is occupied, which for a bottom layer means the
     * top-layer cell in the same visual column of the block below, and for the bottom block of all
     * means the world. A block growth would add is unrotated, as a player's own placement is.
     */
    @Override
    protected boolean isSupported(int blockIndex, int slot, IntFunction<ItemStack> contents) {
        int blockStart = blockIndex * SinglesStackBE.SLOTS;
        return SinglesCubeIdx.isSupported(
                slot,
                local -> !contents.apply(blockStart + local).isEmpty(),
                rotationOf(blockIndex),
                blockIndex == 0
                        ? null
                        : visual -> {
                            int lowerColumn =
                                    SinglesCubeIdx.storageColumnFromVisual(
                                            visual, rotationOf(blockIndex - 1));
                            return !contents.apply(
                                            blockStart
                                                    - SinglesStackBE.SLOTS
                                                    + SinglesCubeIdx.indexFromColumn(
                                                            lowerColumn,
                                                            SinglesCubeIdx.TOP_LAYER_Y))
                                    .isEmpty();
                        });
    }

    @Override
    protected VoxelShape freshCellShape(int slot) {
        return SinglesCubeIdx.shapeFor(slot, 0);
    }

    /** The layout rotation of the block at {@code blockIndex}; a headroom block grows unrotated. */
    private int rotationOf(int blockIndex) {
        return blockIndex < blocks.size() ? blocks.get(blockIndex).getRotation() : 0;
    }

    // Extraction

    /**
     * Takes the item at {@code flatSlot} through the block's own removal, so automation and the
     * player leave the column in the same state: the cells above the hole shift down one layer in
     * that column, drawing from the Singles Stacks above and removing any block the walk empties.
     *
     * @param flatSlot the position to extract, numbered from the bottom block upward
     * @param amount the requested maximum; any positive value can extract the position's one item
     * @param simulate whether to report the result without changing the column
     * @return the one item at {@code flatSlot}, or an empty stack when extraction is not possible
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

        if (simulate) {
            return inSlot.copyWithCount(1);
        }

        return blockOf(flatSlot).extractAt(localSlot(flatSlot), null);
    }
}
