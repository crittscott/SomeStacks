package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.util.BlockType;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;

import javax.annotation.Nullable;

/**
 * A maximal contiguous vertical run of Singles Stacks, addressed as one inventory by automation.
 *
 * <p>Cells are a structure, not a bag: a slot index is a position and every item must rest on the
 * cell beneath it or on the seam with the Singles Stack below. Insertion is {@link
 * StackRun#insertAt}'s one item per named position.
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
     * Singles Stack or no server run resolves; see {@link StackBlockEntity#itemRun()}.
     *
     * @param level the level to look in
     * @param pos any position in the column
     * @return the cached column through {@code pos}, or {@code null} when there is none
     */
    @Nullable
    public static SinglesColumn at(Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof SinglesStackBE be)) {
            return null;
        }
        return be.column();
    }

    /**
     * Resolves the contiguous same-type run containing {@code pos} from the world, without
     * consulting an entity cache. Callers obtain cached run access through {@link
     * StackBlockEntity#itemRun()}.
     */
    static SinglesColumn resolve(ServerLevel level, BlockPos pos) {
        SinglesColumn run =
                new SinglesColumn(level, resolveBlocks(level, pos, SinglesStackBE.class));
        run.cacheOnBlocks();
        return run;
    }

    /**
     * Drops the cached run held by every block a change at {@code pos} could have altered. See
     * {@link StoragePile#invalidateAround} for the reasoning.
     */
    static void invalidateAround(Level level, BlockPos pos) {
        invalidateAround(level, pos, SinglesStackBE.class);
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
        publishAround(level, pos, SinglesColumn::at);
    }

    /** Schedules the publication pass for the column at {@code pos}, if one is there. */
    static void markDirtyAt(Level level, BlockPos pos) {
        markDirtyAt(level, pos, SinglesColumn::at);
    }

    // Extraction

    /**
     * Takes the item at {@code flatSlot} through the block's own removal, so automation and the
     * player leave the column in the same state: the cells above the hole shift down one layer in
     * that column, drawing from the Singles Stacks above and removing any block the walk empties.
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
