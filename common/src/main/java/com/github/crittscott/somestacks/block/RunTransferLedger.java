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

    /** Creates an empty ledger; each loader's automation adapter owns one. */
    public RunTransferLedger() {}

    /**
     * The stack a slot holds as seen inside the open transfer: its staged result if one is staged,
     * otherwise the run's live contents.
     *
     * @param slot the run-wide slot index
     * @param run the run's live item access, or null when there is none
     * @return the staged stack, the live stack, or {@link ItemStack#EMPTY} when nothing is staged
     *     and {@code run} is null; a staged stack is returned uncopied
     */
    public ItemStack current(int slot, @Nullable StackRunItemAccess run) {
        ItemStack pending = staged.get(slot);
        return pending != null ? pending : run == null ? ItemStack.EMPTY : run.getSlot(slot);
    }

    /**
     * Whether the open transfer may still insert. Insertion is refused once a structural extraction
     * has been staged.
     *
     * @return true while no structural extraction has been noted
     */
    public boolean allowsInsertion() {
        return structuralExtractionSlot < 0;
    }

    /**
     * Whether a structural extraction may take from {@code slot}: only one slot per transfer may be
     * extracted structurally, and no other slot may already have a staged change.
     *
     * @param slot the run-wide slot index to extract from
     * @return true when no other slot is structurally extracted and every other staged slot still
     *     matches its original
     */
    // stage records an original for every staged slot, and restore and replay replace both maps
    // together, so each staged key has an original.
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
     * Stages a slot's new contents, recording the slot's live contents as its original the first
     * time it is staged.
     *
     * @param slot the run-wide slot index
     * @param result the stack the slot will hold on commit; kept without copying
     * @param run the run's live item access, read for the original
     */
    public void stage(int slot, ItemStack result, StackRunItemAccess run) {
        originals.computeIfAbsent(slot, ignored -> run.getSlot(slot).copy());
        staged.put(slot, result);
    }

    /**
     * Records that the open transfer extracted structurally from {@code slot}, which blocks further
     * insertion and structural extraction from other slots until replay or restore.
     *
     * @param slot the run-wide slot index that was extracted from
     */
    public void noteStructuralExtraction(int slot) {
        structuralExtractionSlot = slot;
    }

    /**
     * Whether committing would put items in a slot past the run's current size, so the run must
     * grow first.
     *
     * @param slots the run's current slot count
     * @return true when a staged non-empty stack has an index of {@code slots} or more
     */
    public boolean growsBeyond(int slots) {
        return staged.entrySet().stream()
                .anyMatch(entry -> entry.getKey() >= slots && !entry.getValue().isEmpty());
    }

    /**
     * Captures the ledger for transaction rollback.
     *
     * @return a copy of the originals, staged stacks and structural-extraction slot
     */
    public State snapshot() {
        return new State(copy(originals), copy(staged), structuralExtractionSlot);
    }

    /**
     * Rolls the ledger back to a snapshot.
     *
     * @param state a snapshot from {@link #snapshot()}; its stacks are copied, not adopted
     */
    public void restore(State state) {
        originals = copy(state.originals());
        staged = copy(state.staged());
        structuralExtractionSlot = state.structuralExtractionSlot();
    }

    /**
     * Clears staged state, then removes before inserting bottom-up, resolving after each edit.
     *
     * @param run supplies the run's live item access, fetched again for every edit
     * @param where the position of the block entity committing, for the failure message
     * @throws IllegalStateException if the run accepts or yields a different count than staged
     */
    // stage records an original for every staged slot, and restore and replay replace both maps
    // together, so before and after hold the same slots.
    @SuppressWarnings("NullAway")
    public void replay(Supplier<? extends StackRunItemAccess> run, BlockPos where) {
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

    // The copy fills LinkedHashMap fields and State components, whose insertion order replay's
    // removal pass follows.
    @SuppressWarnings("NonApiType")
    private static LinkedHashMap<Integer, ItemStack> copy(Map<Integer, ItemStack> source) {
        var result = new LinkedHashMap<Integer, ItemStack>();
        source.forEach((slot, stack) -> result.put(slot, stack.copy()));
        return result;
    }

    /**
     * A rollback snapshot of the ledger.
     *
     * @param originals each staged slot's contents before the transfer, in staging order
     * @param staged each staged slot's pending contents, in staging order
     * @param structuralExtractionSlot the slot extracted structurally, or -1 for none
     */
    public record State(
            LinkedHashMap<Integer, ItemStack> originals,
            LinkedHashMap<Integer, ItemStack> staged,
            int structuralExtractionSlot) {}
}
