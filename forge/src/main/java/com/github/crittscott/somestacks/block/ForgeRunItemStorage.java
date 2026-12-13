package com.github.crittscott.somestacks.block;

import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import javax.annotation.Nonnull;

/** Forge item-handler view over whichever complete run owns the attached stack block. */
public final class ForgeRunItemStorage implements IItemHandler {
    private final StackBlockEntity blockEntity;

    /**
     * Binds a native item-handler wrapper to one block whose current run is resolved on access.
     *
     * @param blockEntity the stack block entity this handler is attached to
     */
    public ForgeRunItemStorage(StackBlockEntity blockEntity) {
        this.blockEntity = blockEntity;
    }

    /** Current run positions, including headroom; unattached/client entities expose local slots. */
    @Override
    public int getSlots() {
        return blockEntity.advertisedItemSlots();
    }

    /** Current contents at a run position, or local contents when no server run is available. */
    @Nonnull
    @Override
    public ItemStack getStackInSlot(int slot) {
        return blockEntity.advertisedStack(slot);
    }

    /**
     * Inserts positionally without changing the caller's stack. Simulation leaves the world as it
     * was, though at a headroom position it may try the growth placement and undo it, which is how
     * a claim's answer is learned on Forge; see {@link StackRun#automationGrowthTrial}.
     */
    @Nonnull
    @Override
    public ItemStack insertItem(int slot, @Nonnull ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        StackRun<?> run = blockEntity.itemRun();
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
        if (accepted == 0) {
            return stack;
        }
        return accepted >= stack.getCount()
                ? ItemStack.EMPTY
                : stack.copyWithCount(stack.getCount() - accepted);
    }

    /** Extracts through the concrete run's movement rules, refusing reentrant mutations. */
    @Nonnull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        StackRun<?> run = blockEntity.itemRun();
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

    /** Advertised per-position capacity before the item's own stack limit. */
    @Override
    public int getSlotLimit(int slot) {
        return blockEntity.slotLimit();
    }

    /** New-item admission; insertion separately checks occupancy, support, and growth. */
    @Override
    public boolean isItemValid(int slot, @Nonnull ItemStack stack) {
        return blockEntity.admits(stack);
    }
}
