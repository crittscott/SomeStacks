package com.github.crittscott.somestacks.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

import javax.annotation.Nullable;

/** Loader-neutral staged slot differences, rollback state, and ordered commit replay. */
public final class RunTransferLedger {
    private LinkedHashMap<Integer, ItemStack> originals = new LinkedHashMap<>();
    private LinkedHashMap<Integer, ItemStack> staged = new LinkedHashMap<>();
    private int structuralExtractionSlot = -1;

    /** Creates an empty ledger with nothing staged and insertion allowed. */
    public RunTransferLedger() {}

    /**
     * Reads a slot as this ledger sees it: the staged result if the slot has one, otherwise the
     * run's live contents.
     *
     * @param slot the run-wide slot index
     * @param run the run's live item access, or null when the block has no run
     * @return the staged stack itself (not a copy) when one is staged, the run's slot when not, or
     *     {@link ItemStack#EMPTY} when nothing is staged and {@code run} is null
     */
    public ItemStack current(int slot, @Nullable StackRun<?> run) {
        ItemStack pending = staged.get(slot);
        return pending != null ? pending : run == null ? ItemStack.EMPTY : run.getSlot(slot);
    }

    /**
     * {@return whether insertion is allowed; false once a structural extraction has been noted,
     * until the ledger is replayed or restored to a state without one}
     */
    public boolean allowsInsertion() {
        return structuralExtractionSlot < 0;
    }

    /**
     * Whether a positional run may extract from {@code slot} in this transaction. It may not when
     * another slot already holds the structural extraction, or when any other slot has a staged
     * result that differs from its original, because the commit remaps positions.
     *
     * @param slot the run-wide slot index to extract from
     * @return true when extraction from {@code slot} keeps the pending changes to one position
     */
    // stage writes originals and staged under the same slot keys, so every staged key has an
    // original.
    @SuppressWarnings("NullAway")
    public boolean mayExtract(int slot) {
        if (structuralExtractionSlot >= 0 && structuralExtractionSlot != slot) return false;
        return staged.entrySet().stream()
                .noneMatch(entry ->
                        entry.getKey() != slot
                                && !ItemStack.matches(
                                        entry.getValue(), originals.get(entry.getKey())));
    }

    /**
     * Records {@code result} as the slot's pending contents, first remembering the slot's live
     * contents as its original if this is the slot's first change since the last replay.
     *
     * @param slot the run-wide slot index
     * @param result the slot's new contents; the ledger keeps this instance
     * @param run the run's live item access, read for the original contents
     */
    public void stage(int slot, ItemStack result, StackRun<?> run) {
        originals.computeIfAbsent(slot, ignored -> run.getSlot(slot).copy());
        staged.put(slot, result);
    }

    /**
     * Marks {@code slot} as the one structural extraction position of this transaction, which also
     * stops further insertion until the ledger is replayed or restored.
     *
     * @param slot the run-wide slot index extracted from
     */
    public void noteStructuralExtraction(int slot) {
        structuralExtractionSlot = slot;
    }

    /**
     * Whether committing would put items at or past {@code slots}, so the run must grow first.
     *
     * @param slots the run's current total slot count
     * @return true when any staged non-empty result lies at a slot index of {@code slots} or more
     */
    public boolean growsBeyond(int slots) {
        return staged.entrySet().stream()
                .anyMatch(entry -> entry.getKey() >= slots && !entry.getValue().isEmpty());
    }

    /** {@return a deep copy of the ledger's staged changes, for a transaction rollback} */
    public State snapshot() {
        return new State(copy(originals), copy(staged), structuralExtractionSlot);
    }

    /**
     * Replaces the ledger's staged changes with a copy of a snapshot taken earlier.
     *
     * @param state a snapshot from {@link #snapshot()}; the ledger copies it, leaving it unchanged
     */
    public void restore(State state) {
        originals = copy(state.originals());
        staged = copy(state.staged());
        structuralExtractionSlot = state.structuralExtractionSlot();
    }

    /**
     * Clears staged state, then removes before inserting bottom-up, resolving after each edit.
     *
     * @param run supplies the run's live item access; it is resolved again for each edit, because
     *     each removal or insertion can reshape the run
     * @param where the block position named in the failure message
     * @throws IllegalStateException if the run accepts a different amount than was staged
     */
    // stage writes originals and staged under the same slot keys, so each key of before is in
    // after.
    @SuppressWarnings("NullAway")
    public void replay(Supplier<? extends StackRun<?>> run, BlockPos where) {
        var before = originals;
        var after = staged;
        originals = new LinkedHashMap<>();
        staged = new LinkedHashMap<>();
        structuralExtractionSlot = -1;
        for (var entry : before.entrySet()) {
            ItemStack old = entry.getValue();
            ItemStack result = after.get(entry.getKey());
            int removed =
                    ItemStack.isSameItemSameComponents(old, result)
                            ? old.getCount() - result.getCount()
                            : old.getCount();
            if (removed > 0
                    && run.get().extract(entry.getKey(), removed, false).getCount() != removed) {
                throw new IllegalStateException(
                        "Committed extraction changed capacity at "
                                + where
                                + " slot "
                                + entry.getKey());
            }
        }
        for (int slot : before.keySet().stream().sorted().toList()) {
            ItemStack old = before.get(slot);
            ItemStack result = after.get(slot);
            int added =
                    ItemStack.isSameItemSameComponents(old, result)
                            ? result.getCount() - old.getCount()
                            : result.getCount();
            if (added > 0
                    && run.get().insertAt(slot, result.copyWithCount(added), false) != added) {
                throw new IllegalStateException(
                        "Committed insertion changed capacity at " + where + " slot " + slot);
            }
        }
    }

    // The copy fills the ledger's LinkedHashMap fields, whose staging order replay's removal pass
    // follows.
    @SuppressWarnings("NonApiType")
    private static LinkedHashMap<Integer, ItemStack> copy(Map<Integer, ItemStack> source) {
        var result = new LinkedHashMap<Integer, ItemStack>();
        source.forEach((slot, stack) -> result.put(slot, stack.copy()));
        return result;
    }

    /**
     * A copy of a ledger's staged changes, made by {@link #snapshot()} and read by {@link
     * #restore(State)}.
     *
     * @param originals each changed slot's contents before its first staged change, in staging
     *     order
     * @param staged each changed slot's pending contents, keyed like {@code originals}
     * @param structuralExtractionSlot the slot of the noted structural extraction, or -1 if none
     */
    public record State(
            LinkedHashMap<Integer, ItemStack> originals,
            LinkedHashMap<Integer, ItemStack> staged,
            int structuralExtractionSlot) {}
}
