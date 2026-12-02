package com.github.crittscott.somestacks.block;

import net.minecraft.world.item.ItemStack;

/** Positional whole-run operations exposed to loader-native automation adapters. */
public interface StackRunItemAccess {
    /**
     * Positions visible to automation, numbered from the bottom block upward. Below the height
     * limit this includes one block of headroom; insertion still decides whether growth is
     * currently possible.
     *
     * @return the number of advertised positions
     */
    int advertisedSlots();

    /**
     * The current stack in a run position, or empty for headroom or an invalid position.
     *
     * @param slot the bottom-up run position
     * @return the live stack at that position, or {@link ItemStack#EMPTY}
     */
    ItemStack getSlot(int slot);

    /**
     * Returns how many items the named advertised position accepts. When {@code simulate} is true,
     * reports the same answer without changing the run or growing it.
     *
     * @param slot the bottom-up run position to insert at
     * @param stack the offered stack; it is not modified
     * @param simulate {@code true} to report the result without changing the world
     * @return the number of items accepted, zero when none
     */
    int insertAt(int slot, ItemStack stack, boolean simulate);

    /**
     * Extracts up to {@code amount} from the named current position, or only reports the result
     * when {@code simulate} is true. Structural runs perform their normal gravity or backfill on a
     * committed extraction.
     *
     * @param slot the bottom-up run position to extract from
     * @param amount the maximum number of items to extract
     * @param simulate {@code true} to report the result without changing the world
     * @return the extracted items, or {@link ItemStack#EMPTY} when none
     */
    ItemStack extract(int slot, int amount, boolean simulate);

    /** Schedules the run's deferred publication or settlement pass. */
    void markDirty();
}
