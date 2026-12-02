package com.github.crittscott.somestacks.block;

import net.minecraft.world.item.ItemStack;

import java.util.function.IntFunction;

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
     * The current stack in a run position, or empty for headroom or an invalid position. The result
     * is the live stored object: callers must not modify it, and must copy it before keeping or
     * editing it.
     *
     * @param slot the flat run position
     * @return the live stack at {@code slot}, or an empty stack
     */
    ItemStack getSlot(int slot);

    /**
     * Returns how many of {@code stack} the named advertised position would accept if every run
     * position held what {@code contents} reports for it. Transaction adapters pass their staged
     * view so that one transaction's earlier changes count; whether the run can grow into headroom
     * is always read from the live world.
     *
     * @param slot the advertised position to insert at
     * @param stack the items offered; not modified
     * @param contents the contents to assume at each run position
     * @return how many items of {@code stack} would be accepted, from 0 to its count
     */
    int acceptsAt(int slot, ItemStack stack, IntFunction<ItemStack> contents);

    /**
     * Returns how many items the named advertised position accepts. When {@code simulate} is true,
     * reports the same answer without changing the run or growing it. A committed insertion may
     * keep {@code stack} itself as the stored object, so the caller must give it up or pass a copy.
     *
     * @param slot the advertised position to insert at
     * @param stack the items offered
     * @param simulate true to report the answer without changing the run
     * @return how many items of {@code stack} were, or would be, accepted
     */
    int insertAt(int slot, ItemStack stack, boolean simulate);

    /**
     * Extracts up to {@code amount} from the named current position, or only reports the result
     * when {@code simulate} is true. Structural runs perform their normal gravity or backfill on a
     * committed extraction. The returned stack belongs to the caller.
     *
     * @param slot the run position to extract from
     * @param amount the most items to extract
     * @param simulate true to report the result without changing the run
     * @return the items extracted, or that would be; empty when none can be
     */
    ItemStack extract(int slot, int amount, boolean simulate);

    /** Schedules the run's deferred publication or settlement pass. */
    void markDirty();
}
