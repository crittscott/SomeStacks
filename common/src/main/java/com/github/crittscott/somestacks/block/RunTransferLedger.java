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

    /** Creates an empty ledger with nothing staged. */
    public RunTransferLedger() {}

    /**
     * The contents a slot has inside the open transaction: its staged result if one exists,
     * otherwise what the run holds now.
     *
     * @param slot the flat run slot
     * @param run the run to read an unstaged slot from; a null run reads it as empty
     * @return the staged stack, the run's live stack, or an empty stack; not a copy
     */
    public ItemStack current(int slot, @Nullable StackRun<?> run) {
        ItemStack pending = staged.get(slot);
        return pending != null ? pending : run == null ? ItemStack.EMPTY : run.getSlot(slot);
    }

    /**
     * Whether an insertion may be staged. A structural run refuses insertions once a structural
     * extraction is staged in the same transaction.
     *
     * @return true when no structural extraction is staged
     */
    public boolean allowsInsertion() {
        return structuralExtractionSlot < 0;
    }

    /**
     * Whether a structural run may stage an extraction from {@code slot}: no structural extraction
     * from a different slot is staged, and no other slot has a staged change.
     *
     * @param slot the flat run slot to extract from
     * @return true when the extraction may be staged
     */
    // stage records an original for every staged slot, and the two maps are replaced together, so
    // every staged slot has an original.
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
     * Records {@code result} as the slot's contents at commit, remembering the slot's live contents
     * the first time it is staged.
     *
     * @param slot the flat run slot
     * @param result the slot's contents after this change; the ledger keeps this instance
     * @param run the run whose live slot is recorded as the original
     */
    public void stage(int slot, ItemStack result, StackRun<?> run) {
        originals.computeIfAbsent(slot, ignored -> run.getSlot(slot).copy());
        staged.put(slot, result);
    }

    /**
     * Marks {@code slot} as the one slot a structural run is extracting from in this transaction.
     *
     * @param slot the flat run slot being extracted
     */
    public void noteStructuralExtraction(int slot) {
        structuralExtractionSlot = slot;
    }

    /**
     * Whether committing would put items in a slot at or past {@code slots}, which the run can hold
     * only by growing.
     *
     * @param slots the run's current slot count
     * @return true when a staged nonempty result lies at or beyond {@code slots}
     */
    public boolean growsBeyond(int slots) {
        return staged.entrySet().stream()
                .anyMatch(entry -> entry.getKey() >= slots && !entry.getValue().isEmpty());
    }

    /**
     * Copies the ledger for a transaction snapshot.
     *
     * @return an independent copy of the staged and original contents and the structural slot
     */
    public State snapshot() {
        return new State(copy(originals), copy(staged), structuralExtractionSlot);
    }

    /**
     * Returns the ledger to a snapshot when a transaction is aborted.
     *
     * @param state a snapshot from {@link #snapshot()}; it is copied, not adopted
     */
    public void restore(State state) {
        originals = copy(state.originals());
        staged = copy(state.staged());
        structuralExtractionSlot = state.structuralExtractionSlot();
    }

    /**
     * Clears staged state, then removes before inserting bottom-up, resolving after each edit.
     *
     * @param run supplies the run to edit, consulted again before every edit because an edit can
     *     change which run object holds the slots
     * @param where the position named in the failure message
     * @throws IllegalStateException when the run takes or yields a different count than staged
     */
    // stage records an original and a staged result for the same slot, and the two maps are
    // replaced together, so every slot in before has a result in after.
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

    // The ledger's maps are LinkedHashMaps because replay applies removals in staging order.
    @SuppressWarnings("NonApiType")
    private static LinkedHashMap<Integer, ItemStack> copy(Map<Integer, ItemStack> source) {
        var result = new LinkedHashMap<Integer, ItemStack>();
        source.forEach((slot, stack) -> result.put(slot, stack.copy()));
        return result;
    }

    /**
     * A snapshot of the ledger.
     *
     * @param originals each staged slot's contents before the transaction, in staging order
     * @param staged each staged slot's contents at commit, in staging order
     * @param structuralExtractionSlot the slot a structural extraction is staged from, or -1
     */
    public record State(
            LinkedHashMap<Integer, ItemStack> originals,
            LinkedHashMap<Integer, ItemStack> staged,
            int structuralExtractionSlot) {}
}
