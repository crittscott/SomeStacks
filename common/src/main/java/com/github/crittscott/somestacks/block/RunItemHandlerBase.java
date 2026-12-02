package com.github.crittscott.somestacks.block;

import net.minecraft.world.item.ItemStack;

import javax.annotation.Nonnull;

/** Shared item-handler behavior over whichever complete run owns the attached stack block. */
public abstract class RunItemHandlerBase {
    private final StackBlockEntity blockEntity;

    /**
     * Creates a view whose run is resolved from this block entity on each access.
     *
     * @param blockEntity the stack block the handler is attached to
     */
    protected RunItemHandlerBase(StackBlockEntity blockEntity) {
        this.blockEntity = blockEntity;
    }

    /**
     * Bottom-up run positions, including one prospective block while growth is advertised. Without
     * a server run, returns only this block's local slot count.
     *
     * @return the number of positions the handler exposes
     */
    public int getSlots() {
        return blockEntity.advertisedSlots();
    }

    /**
     * Returns read-only live contents, or local contents without a run; headroom and invalid
     * positions are empty.
     *
     * @param slot the run position, numbered from the bottom block upward
     * @return the live stack at that position, not to be modified, or an empty stack
     */
    @Nonnull
    public ItemStack getStackInSlot(int slot) {
        return blockEntity.advertisedStack(slot);
    }

    /**
     * Inserts at one bottom-up run position, leaving the offered stack unchanged and returning its
     * remainder. Simulation changes nothing and cannot promise acceptance by later event hooks.
     * Unavailable runs and reentrant committed edits return the complete offer.
     *
     * @param slot the run position to insert at, numbered from the bottom block upward
     * @param stack the offered stack; it is not modified
     * @param simulate whether to report the result without changing anything
     * @return the part of {@code stack} not accepted, empty when all of it was
     */
    @Nonnull
    public ItemStack insertItem(int slot, @Nonnull ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        StackRunItemAccess run = blockEntity.itemRun();
        if (run == null) {
            return stack;
        }

        int accepted;
        if (simulate) {
            accepted = run.insertAt(slot, stack, true);
        } else {
            if (!RunEdit.begin()) {
                return stack;
            }
            try {
                accepted = run.insertAt(slot, stack, false);
            } finally {
                RunEdit.end();
            }
        }
        return accepted >= stack.getCount()
                ? ItemStack.EMPTY
                : stack.copyWithCount(stack.getCount() - accepted);
    }

    /**
     * Extracts from a bottom-up run position, returning the removed contents; simulation changes
     * nothing. Unavailable runs and reentrant committed edits return empty. Structural movement
     * follows the concrete run's extraction rules.
     *
     * @param slot the run position to extract from, numbered from the bottom block upward
     * @param amount the maximum number of items to take
     * @param simulate whether to report the result without changing anything
     * @return the items removed, or that would be removed; empty when nothing can be extracted
     */
    @Nonnull
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        StackRunItemAccess run = blockEntity.itemRun();
        if (run == null) {
            return ItemStack.EMPTY;
        }
        if (simulate) {
            return run.extract(slot, amount, true);
        }
        if (!RunEdit.begin()) {
            return ItemStack.EMPTY;
        }
        try {
            return run.extract(slot, amount, false);
        } finally {
            RunEdit.end();
        }
    }

    /**
     * Per-position capacity before the offered item's own stack limit, independent of slot
     * occupancy.
     *
     * @param slot the run position; every position has the same limit
     * @return the most items one position can hold before the item's own stack limit applies
     */
    public int getSlotLimit(int slot) {
        return blockEntity.slotLimit();
    }

    /**
     * Admission only: ignores position, capacity, support, enablement for growth, and edit
     * authority.
     *
     * @param slot the run position, which does not affect the answer
     * @param stack the stack to test
     * @return whether this stack type accepts the item at all
     */
    public boolean isItemValid(int slot, @Nonnull ItemStack stack) {
        return blockEntity.admits(stack);
    }
}
