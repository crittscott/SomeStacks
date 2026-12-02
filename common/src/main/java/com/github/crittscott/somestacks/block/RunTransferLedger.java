package com.github.crittscott.somestacks.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Loader-neutral staged slot differences, rollback state, and ordered commit replay. */
public final class RunTransferLedger {
    private LinkedHashMap<Integer, ItemStack> originals = new LinkedHashMap<>();
    private LinkedHashMap<Integer, ItemStack> staged = new LinkedHashMap<>();
    private int structuralExtractionSlot = -1;

    /** Creates an empty ledger with nothing staged. */
    public RunTransferLedger() {}

    /**
     * The contents a slot holds once the staged changes commit.
     *
     * @param slot the flat slot index in the run
     * @param run the run the slot belongs to; when null, an unstaged slot reads as empty
     * @return the staged result for {@code slot}, or the run's current contents when nothing is
     *     staged there
     */
    public ItemStack current(int slot, StackRunItemAccess run) {
        ItemStack pending = staged.get(slot);
        return pending != null ? pending : run == null ? ItemStack.EMPTY : run.getSlot(slot);
    }

    /**
     * Whether the transaction may still insert. A structural extraction rearranges slots on commit,
     * so no insertion is staged alongside one.
     *
     * @return true if no structural extraction is staged
     */
    public boolean allowsInsertion() {
        return structuralExtractionSlot < 0;
    }

    /**
     * Whether a structural extraction may be staged from {@code slot}: no structural extraction is
     * staged from another slot, and no other slot has a staged change.
     *
     * @param slot the flat slot index to extract from
     * @return true if extracting from {@code slot} cannot conflict with what is already staged
     */
    // stage records every slot in originals and staged together, so a staged slot has an original.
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
     * Records the contents {@code slot} will hold on commit, remembering its contents before the
     * first change in this ledger.
     *
     * @param slot the flat slot index in the run
     * @param result the slot's contents after this change; the ledger keeps this instance
     * @param run the run the slot belongs to, read for the slot's original contents
     */
    public void stage(int slot, ItemStack result, StackRunItemAccess run) {
        originals.computeIfAbsent(slot, ignored -> run.getSlot(slot).copy());
        staged.put(slot, result);
    }

    /**
     * Marks {@code slot} as the source of a structural extraction, which blocks further insertion
     * and extraction from other slots until commit or rollback.
     *
     * @param slot the flat slot index extracted from
     */
    public void noteStructuralExtraction(int slot) {
        structuralExtractionSlot = slot;
    }

    /**
     * Whether committing would fill a slot past the run's current size.
     *
     * @param slots the run's current slot count
     * @return true if a slot at or beyond {@code slots} has nonempty staged contents
     */
    public boolean growsBeyond(int slots) {
        return staged.entrySet().stream()
                .anyMatch(entry -> entry.getKey() >= slots && !entry.getValue().isEmpty());
    }

    /**
     * Copies the staged state for a later rollback.
     *
     * @return an independent copy of the originals, staged results, and structural slot
     */
    public State snapshot() {
        return new State(copy(originals), copy(staged), structuralExtractionSlot);
    }

    /**
     * Rolls the ledger back to an earlier snapshot.
     *
     * @param state a snapshot from {@link #snapshot()}; it is copied, not kept
     */
    public void restore(State state) {
        originals = copy(state.originals());
        staged = copy(state.staged());
        structuralExtractionSlot = state.structuralExtractionSlot();
    }

    /**
     * Clears staged state, then removes before inserting bottom-up, resolving after each edit.
     *
     * @param run resolves the run afresh before each edit, since an edit can change it
     * @param where the position reported when the run refuses a committed edit
     * @throws IllegalStateException when the run extracts or inserts less than was staged
     */
    // stage records every slot in originals and staged together, so each original has a result.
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

    // The copy keeps insertion order, which the ledger's fields and replay's extraction order use.
    @SuppressWarnings("NonApiType")
    private static LinkedHashMap<Integer, ItemStack> copy(Map<Integer, ItemStack> source) {
        var result = new LinkedHashMap<Integer, ItemStack>();
        source.forEach((slot, stack) -> result.put(slot, stack.copy()));
        return result;
    }

    /**
     * A copy of a ledger's staged state.
     *
     * @param originals each staged slot's contents before its first change, in staging order
     * @param staged each staged slot's contents after commit, in staging order
     * @param structuralExtractionSlot the slot of the staged structural extraction, or -1 for none
     */
    public record State(
            LinkedHashMap<Integer, ItemStack> originals,
            LinkedHashMap<Integer, ItemStack> staged,
            int structuralExtractionSlot) {}
}
