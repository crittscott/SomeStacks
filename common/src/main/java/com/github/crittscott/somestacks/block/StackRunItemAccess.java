package com.github.crittscott.somestacks.block;

import net.minecraft.world.item.ItemStack;

/** Positional whole-run operations exposed to loader-native automation adapters. */
public interface StackRunItemAccess {
    /**
     * Positions visible to automation, numbered from the bottom block upward. Below the height
     * limit this includes one block of headroom; insertion still decides whether growth is
     * currently possible.
     *
     * @return the number of positions automation may address
     */
    int advertisedSlots();

    /**
     * The current stack in a run position, or empty for headroom or an invalid position.
     *
     * @param slot the run position, numbered from the bottom block upward
     * @return the live stack at that position, not to be modified; empty for headroom or an invalid
     *     position
     */
    ItemStack getSlot(int slot);

    /**
     * Returns how many items the named advertised position accepts. When {@code simulate} is true,
     * reports the same answer without changing the run or growing it.
     *
     * @param slot the advertised run position to insert at, numbered from the bottom block upward
     * @param stack the offered stack; it is not modified
     * @param simulate whether to report the result without changing the run
     * @return how many items of {@code stack} were, or would be, taken
     */
    int insertAt(int slot, ItemStack stack, boolean simulate);

    /**
     * Extracts up to {@code amount} from the named current position, or only reports the result
     * when {@code simulate} is true. Structural runs perform their normal gravity or backfill on a
     * committed extraction.
     *
     * @param slot the run position to extract from, numbered from the bottom block upward
     * @param amount the maximum number of items to take
     * @param simulate whether to report the result without changing the run
     * @return the items taken, or that would be taken; empty when nothing can be extracted
     */
    ItemStack extract(int slot, int amount, boolean simulate);

    /** Schedules the run's deferred publication or settlement pass. */
    void markDirty();
}
