package com.github.crittscott.somestacks.block;

import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import javax.annotation.Nonnull;

/** Forge item-handler view over whichever complete run owns the attached stack block. */
public final class RunItemHandler implements IItemHandler {
    private final StackBlockEntity blockEntity;

    /**
     * Creates the view for one attached stack block entity.
     *
     * @param blockEntity the stack block entity the capability is attached to, whose run this view
     *     reads and edits
     */
    public RunItemHandler(StackBlockEntity blockEntity) {
        this.blockEntity = blockEntity;
    }

    /**
     * Bottom-up run positions, including one prospective block while growth is advertised. Without
     * a server run, returns only this block's local slot count.
     */
    @Override
    public int getSlots() {
        return blockEntity.advertisedSlots();
    }

    /**
     * Returns read-only live contents, or local contents without a run; headroom and invalid
     * positions are empty.
     */
    @Override
    @Nonnull
    public ItemStack getStackInSlot(int slot) {
        return blockEntity.advertisedStack(slot);
    }

    /**
     * Inserts at one bottom-up run position, leaving the offered stack unchanged and returning its
     * remainder. Simulation changes nothing and cannot promise acceptance by later event hooks.
     * Unavailable runs and reentrant committed edits return the complete offer.
     */
    @Override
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
            if (!StackRun.beginAutomationEdit()) {
                return stack;
            }
            try {
                accepted = run.insertAt(slot, stack, false);
            } finally {
                StackRun.endAutomationEdit();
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
     */
    @Override
    @Nonnull
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        StackRunItemAccess run = blockEntity.itemRun();
        if (run == null) {
            return ItemStack.EMPTY;
        }
        if (simulate) {
            return run.extract(slot, amount, true);
        }
        if (!StackRun.beginAutomationEdit()) {
            return ItemStack.EMPTY;
        }
        try {
            return run.extract(slot, amount, false);
        } finally {
            StackRun.endAutomationEdit();
        }
    }

    /**
     * Per-position capacity before the offered item's own stack limit, independent of slot
     * occupancy.
     */
    @Override
    public int getSlotLimit(int slot) {
        return blockEntity.slotLimit();
    }

    /**
     * Admission only: ignores position, capacity, support, enablement for growth, and edit
     * authority.
     */
    @Override
    public boolean isItemValid(int slot, @Nonnull ItemStack stack) {
        return blockEntity.admits(stack);
    }
}
