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

    /** Creates an empty ledger with nothing staged and no structural extraction. */
    public RunTransferLedger() {}

    /**
     * The stack a run position holds as this ledger sees it: the staged result if one is staged,
     * otherwise the run's live contents.
     *
     * @param slot the run position, numbered from the bottom block upward
     * @param run the live run to read unstaged positions from, or {@code null} when there is none
     * @return the staged stack, the run's live stack, or empty when nothing is staged and there is
     *     no run
     */
    public ItemStack current(int slot, @Nullable StackRun<?> run) {
        ItemStack pending = staged.get(slot);
        return pending != null ? pending : run == null ? ItemStack.EMPTY : run.getSlot(slot);
    }

    /**
     * Whether this transaction may still insert. A structural extraction rearranges the run on
     * commit, so once one is staged no insertion may join it.
     *
     * @return true while no structural extraction has been noted
     */
    public boolean allowsInsertion() {
        return structuralExtractionSlot < 0;
    }

    /**
     * Whether a structural run may stage an extraction at {@code slot}: no structural extraction is
     * noted at another position, and no other position has a staged change.
     *
     * @param slot the run position to extract from
     * @return true when an extraction there would be the transaction's only change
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
     * Records {@code result} as the pending contents of {@code slot}, remembering the run's live
     * contents there the first time the position is staged.
     *
     * @param slot the run position, numbered from the bottom block upward
     * @param result the stack the position should hold on commit; kept, not copied
     * @param run the live run the position's original contents are copied from
     */
    public void stage(int slot, ItemStack result, StackRun<?> run) {
        originals.computeIfAbsent(slot, ignored -> run.getSlot(slot).copy());
        staged.put(slot, result);
    }

    /**
     * Marks {@code slot} as the position of this transaction's structural extraction, after which
     * {@link #allowsInsertion()} is false and {@link #mayExtract(int)} admits only that position.
     *
     * @param slot the run position being extracted
     */
    public void noteStructuralExtraction(int slot) {
        structuralExtractionSlot = slot;
    }

    /**
     * Whether a staged change puts an item at or beyond {@code slots}, that is, in a block the run
     * must grow to hold.
     *
     * @param slots the run's current slot count
     * @return true when some non-empty stack is staged at a position of at least {@code slots}
     */
    public boolean growsBeyond(int slots) {
        return staged.entrySet().stream()
                .anyMatch(entry -> entry.getKey() >= slots && !entry.getValue().isEmpty());
    }

    /**
     * Captures the ledger for a transaction rollback.
     *
     * @return an independent copy of the originals, staged stacks and structural extraction slot
     */
    public State snapshot() {
        return new State(copy(originals), copy(staged), structuralExtractionSlot);
    }

    /**
     * Returns the ledger to a state {@link #snapshot()} captured.
     *
     * @param state the snapshot to restore; copied, so it stays reusable
     */
    public void restore(State state) {
        originals = copy(state.originals());
        staged = copy(state.staged());
        structuralExtractionSlot = state.structuralExtractionSlot();
    }

    /**
     * Clears staged state, then removes before inserting bottom-up, resolving after each edit.
     *
     * @param run supplies the run fresh for each edit, since an edit can change its bounds
     * @param where the block position named in the exception message
     * @throws IllegalStateException when the run accepts or yields a different count on commit than
     *     was staged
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
     * A snapshot of a ledger, taken for transaction rollback.
     *
     * @param originals each staged position's contents before staging, in staging order
     * @param staged each staged position's pending contents, in staging order
     * @param structuralExtractionSlot the position of the noted structural extraction, or -1
     */
    public record State(
            LinkedHashMap<Integer, ItemStack> originals,
            LinkedHashMap<Integer, ItemStack> staged,
            int structuralExtractionSlot) {}
}
