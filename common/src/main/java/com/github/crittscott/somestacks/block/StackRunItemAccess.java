package com.github.crittscott.somestacks.block;

import net.minecraft.world.item.ItemStack;

import java.util.function.IntFunction;

/**
 * Positional whole-run operations exposed to loader-native automation adapters.
 *
 * <p>Stacks returned by {@link #getSlot} are the live stored objects: callers must not modify them,
 * and must copy one before keeping or editing it. A committed insertion may keep the caller's stack
 * object, so the caller gives it up or passes a copy. Extraction results belong to the caller.
 */
public interface StackRunItemAccess {
    /**
     * Positions visible to automation, numbered from the bottom block upward. Below the height
     * limit this includes one block of headroom; insertion still decides whether growth is
     * currently possible.
     *
     * @return the number of advertised positions, headroom included
     */
    int advertisedSlots();

    /**
     * The current live stack in a run position, or empty for headroom or an invalid position. The
     * caller must not modify it.
     *
     * @param slot the run position, numbered from the bottom block upward
     * @return the live stored stack, or {@link ItemStack#EMPTY} for headroom or an invalid position
     */
    ItemStack getSlot(int slot);

    /**
     * How many of {@code stack} the named advertised position would accept if every run position
     * held what {@code contents} reports for it. Transactional adapters pass their staged view so
     * that support and capacity follow uncommitted changes; growth into headroom is still checked
     * against the live world.
     *
     * @param slot the advertised run position, numbered from the bottom block upward
     * @param stack the stack offered; not modified
     * @param contents the stack each run position holds in the view being checked, by position
     * @return how many items the position would accept, 0 when it accepts none
     */
    int acceptsAt(int slot, ItemStack stack, IntFunction<ItemStack> contents);

    /**
     * Returns how many items the named advertised position accepts. When {@code simulate} is true,
     * reports the same answer without changing the run or growing it. A committed insertion may
     * keep {@code stack} itself, so the caller must give it up or pass a copy.
     *
     * @param slot the advertised run position, numbered from the bottom block upward
     * @param stack the stack offered
     * @param simulate true to only report the answer, false to commit the insertion
     * @return how many items were (or would be) inserted, 0 when none
     */
    int insertAt(int slot, ItemStack stack, boolean simulate);

    /**
     * Extracts up to {@code amount} from the named current position, or only reports the result
     * when {@code simulate} is true. Structural runs perform their normal gravity or backfill on a
     * committed extraction. The returned stack belongs to the caller.
     *
     * @param slot the current run position, numbered from the bottom block upward
     * @param amount the most items to extract
     * @param simulate true to only report the result, false to commit the extraction
     * @return the items extracted (or that would be), empty when none
     */
    ItemStack extract(int slot, int amount, boolean simulate);

    /** Schedules the run's deferred publication or settlement pass. */
    void markDirty();
}
