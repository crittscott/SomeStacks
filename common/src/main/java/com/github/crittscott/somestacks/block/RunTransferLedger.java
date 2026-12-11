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

    /** Creates an empty ledger with nothing staged and no structural extraction noted. */
    public RunTransferLedger() {}

    /**
     * Returns the stack a slot holds as the open transaction sees it.
     *
     * @param slot the run's flat slot index
     * @param run the run's live item access, or null when the run no longer resolves
     * @return the staged stack when the slot has one, otherwise the run's live stack, or {@link
     *     ItemStack#EMPTY} when {@code run} is null and nothing is staged
     */
    public ItemStack current(int slot, @Nullable StackRun<?> run) {
        ItemStack pending = staged.get(slot);
        return pending != null ? pending : run == null ? ItemStack.EMPTY : run.getSlot(slot);
    }

    /**
     * Reports whether the transaction may still insert, which it may not once a structural
     * extraction has been noted.
     *
     * @return true when no structural extraction is pending in this transaction
     */
    public boolean allowsInsertion() {
        return structuralExtractionSlot < 0;
    }

    /**
     * Reports whether a structural extraction may take from a slot: only one slot may be extracted
     * from structurally, and no other slot may hold a pending change.
     *
     * @param slot the run's flat slot index to extract from
     * @return true when no other slot is the noted structural extraction slot and no other slot's
     *     staged stack differs from its original
     */
    // stage writes originals and staged together, and snapshots copy both, so they share keys.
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
     * Stages a slot's new contents, recording the slot's live stack as its original the first time
     * the slot is staged in this transaction.
     *
     * @param slot the run's flat slot index
     * @param result the stack the slot should hold when the transaction commits
     * @param run the run's live item access, read for the slot's original stack
     */
    public void stage(int slot, ItemStack result, StackRun<?> run) {
        originals.computeIfAbsent(slot, ignored -> run.getSlot(slot).copy());
        staged.put(slot, result);
    }

    /**
     * Records that the transaction extracted structurally from a slot, which bars all insertion,
     * and extraction from any other slot, until the ledger is replayed or restored.
     *
     * @param slot the run's flat slot index extracted from
     */
    public void noteStructuralExtraction(int slot) {
        structuralExtractionSlot = slot;
    }

    /**
     * Reports whether any staged stack would fill a slot at or past a slot count.
     *
     * @param slots the number of slots the run holds now
     * @return true when a non-empty stack is staged at an index of {@code slots} or more
     */
    public boolean growsBeyond(int slots) {
        return staged.entrySet().stream()
                .anyMatch(entry -> entry.getKey() >= slots && !entry.getValue().isEmpty());
    }

    /**
     * Captures the ledger's state for a transaction rollback.
     *
     * @return a copy of the originals, the staged stacks, and the structural extraction slot
     */
    public State snapshot() {
        return new State(copy(originals), copy(staged), structuralExtractionSlot);
    }

    /**
     * Returns the ledger to a state captured by {@link #snapshot()}.
     *
     * @param state the captured state; its stacks are copied, so it stays unchanged
     */
    public void restore(State state) {
        originals = copy(state.originals());
        staged = copy(state.staged());
        structuralExtractionSlot = state.structuralExtractionSlot();
    }

    /**
     * Clears staged state, then removes before inserting bottom-up, resolving after each edit.
     *
     * @param run resolves the run's live item access afresh before each world edit
     * @param where the position named in the exception message if a committed edit changes count
     * @throws IllegalStateException if the run takes or accepts a different count than was staged
     */
    // stage writes originals and staged together, and snapshots copy both, so they share keys.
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

    // Insertion order is the replay order, so copies keep the LinkedHashMap the fields and State
    // hold.
    @SuppressWarnings("NonApiType")
    private static LinkedHashMap<Integer, ItemStack> copy(Map<Integer, ItemStack> source) {
        var result = new LinkedHashMap<Integer, ItemStack>();
        source.forEach((slot, stack) -> result.put(slot, stack.copy()));
        return result;
    }

    /**
     * A copy of a ledger's state, taken for a transaction rollback.
     *
     * @param originals each staged slot's stack before the transaction, in staging order
     * @param staged each staged slot's stack after the transaction, in staging order
     * @param structuralExtractionSlot the slot extracted from structurally, or -1 for none
     */
    public record State(
            LinkedHashMap<Integer, ItemStack> originals,
            LinkedHashMap<Integer, ItemStack> staged,
            int structuralExtractionSlot) {}
}
