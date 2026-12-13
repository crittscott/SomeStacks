package com.github.crittscott.somestacks.block;

import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;

import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.world.item.ItemStack;

import java.util.Iterator;

import javax.annotation.Nullable;

/**
 * Fabric Transfer API view over a complete Storage pile, Singles column, or Bar column. Slot
 * changes are staged in the Fabric transaction and applied through the shared run mutations only
 * after its outer commit, so an aborted transaction never edits the world. Singles and Bar accept
 * one extraction position per transaction because each extraction remaps later positions.
 */
public final class FabricRunItemStorage extends SnapshotParticipant<FabricRunItemStorage.State>
        implements SlottedStorage<ItemVariant> {
    private final StackBlockEntity blockEntity;

    // Both maps' stacks are replaced, never changed: originals holds copies of live stacks, staged
    // holds stacks made for it, and every reader copies before changing one. That is what lets a
    // snapshot share them.

    /** First live value observed for each touched slot, in the order its final diff must replay. */
    private Int2ObjectLinkedOpenHashMap<ItemStack> originals = new Int2ObjectLinkedOpenHashMap<>();

    /** Latest transaction-visible value for each touched slot. */
    private Int2ObjectOpenHashMap<ItemStack> staged = new Int2ObjectOpenHashMap<>();

    /** The one Singles or Bar position whose structural extraction this transaction may stage. */
    private int structuralExtractionSlot = -1;

    /**
     * Creates the Transfer API storage for one stack block entity. Operations resolve the entity's
     * current run on each call and stage on the run base's storage.
     *
     * @param blockEntity the stack block entity this storage is attached to
     */
    public FabricRunItemStorage(StackBlockEntity blockEntity) {
        this.blockEntity = blockEntity;
    }

    @Override
    public int getSlotCount() {
        return blockEntity.advertisedItemSlots();
    }

    @Override
    public SingleSlotStorage<ItemVariant> getSlot(int slot) {
        if (slot < 0 || slot >= getSlotCount()) {
            throw new IndexOutOfBoundsException("Slot " + slot + " is outside this run");
        }
        return new RunSlot(slot);
    }

    @Override
    public Iterator<StorageView<ItemVariant>> iterator() {
        int slotCount = getSlotCount();
        return new Iterator<>() {
            private int slot;

            @Override
            public boolean hasNext() {
                return slot < slotCount;
            }

            @Override
            public StorageView<ItemVariant> next() {
                return getSlot(slot++);
            }
        };
    }

    // The growth query only shares automation's growth permission across the sweep and ends it on
    // close; the body never reads it.
    @SuppressWarnings("try")
    @Override
    public long insert(ItemVariant resource, long maxAmount, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(resource, maxAmount);
        if (maxAmount == 0 || StackRun.isAutomationEditInProgress()) return 0;
        Access access = access();
        if (access.run == null) return 0;
        // Admission does not depend on the position, so a refused resource stops here rather
        // than being offered to every slot of the run.
        if (!blockEntity.admits(resource.toStack())) return 0;
        FabricRunItemStorage ledger = access.ledger;
        StackRun<?> run = access.run;
        long inserted = 0;
        int slotCount = run.advertisedSlots();
        // Match Transfer API stacking order: occupied slots first, then empty positions bottom-up.
        // A structural position holds one item, so an occupied one never takes more, and an
        // occupied position the first pass did not fill never will.
        try (var query = run.growthQuery()) {
            for (int pass = isStructural() ? 1 : 0; pass < 2; pass++) {
                for (int slot = 0; slot < slotCount && inserted < maxAmount; slot++) {
                    if (ledger.currentStack(slot).isEmpty() != (pass == 1)) continue;
                    // Growth refused once is refused at every headroom position.
                    if (slot >= run.totalSlots() && !run.automationMayGrow()) break;
                    inserted +=
                            ledger.insertSlot(
                                    slot, resource, maxAmount - inserted, transaction, run);
                }
            }
        }
        return inserted;
    }

    @Override
    public long extract(ItemVariant resource, long maxAmount, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(resource, maxAmount);
        if (maxAmount == 0 || StackRun.isAutomationEditInProgress()) return 0;
        Access access = access();
        if (access.run == null) return 0;
        long extracted = 0;
        int slotCount = access.run.advertisedSlots();
        for (int slot = 0; slot < slotCount && extracted < maxAmount; slot++) {
            extracted +=
                    access.ledger.extractSlot(
                            slot, resource, maxAmount - extracted, transaction, access.run);
        }
        return extracted;
    }

    /** Resolves one current run and its base ledger for this operation only. */
    private Access access() {
        StackRun<?> run = blockEntity.itemRun();
        if (run != null) {
            return new Access(
                    ((FabricStorageOwner) run.baseBlockEntity()).someStacksStorage(), run);
        }
        return new Access(this, null);
    }

    /** The ledger to stage on and its run, which is null while the entity belongs to no run. */
    private record Access(FabricRunItemStorage ledger, @Nullable StackRun<?> run) {}

    /**
     * Reads this ledger's transaction-visible value at a position. Called on a resolved ledger,
     * whose entity is its run's base, so the position reads the same run the caller resolved.
     */
    private ItemStack currentStack(int slot) {
        ItemStack pending = staged.get(slot);
        return pending != null ? pending : blockEntity.advertisedStack(slot);
    }

    /** A standalone slot view must resolve again each time; it may outlive a split or growth. */
    private ItemStack resolvedStack(int slot) {
        return access().ledger.currentStack(slot);
    }

    /** What one position holds at most of this resource: the slot limit within its stack size. */
    private int capacity(ItemVariant resource) {
        return Math.min(blockEntity.slotLimit(), resource.getItem().getMaxStackSize());
    }

    private boolean isStructural() {
        return blockEntity.slotLimit() == 1;
    }

    /** Records a slot's original live value once, then replaces its transaction-visible value. */
    private void stage(int slot, ItemStack stack, TransactionContext transaction, StackRun<?> run) {
        updateSnapshots(transaction);
        if (!originals.containsKey(slot)) {
            originals.put(slot, run.getSlot(slot).copy());
        }
        staged.put(slot, stack);
    }

    private void commitInsert(int slot, ItemStack stack) {
        StackRun<?> run = blockEntity.itemRun();
        if (run != null) {
            run.insertAt(slot, stack, false);
        }
    }

    private void commitExtract(int slot, int amount) {
        StackRun<?> run = blockEntity.itemRun();
        if (run != null) {
            run.extract(slot, amount, false);
        }
    }

    @Override
    protected State createSnapshot() {
        return new State(
                new Int2ObjectLinkedOpenHashMap<>(originals),
                new Int2ObjectOpenHashMap<>(staged),
                structuralExtractionSlot);
    }

    /** Takes the snapshot's maps over: Fabric discards a snapshot once it has been read. */
    @Override
    protected void readSnapshot(State snapshot) {
        originals = snapshot.originals();
        staged = snapshot.staged();
        structuralExtractionSlot = snapshot.structuralExtractionSlot();
    }

    /**
     * Replays each touched slot's net difference through shared run mutations after the outer
     * transaction commits. Insertion order matters for positional and structural mutations.
     */
    // stage() records every touched slot in both maps, so each original has a staged value.
    @SuppressWarnings("NullAway")
    @Override
    protected void onFinalCommit() {
        Int2ObjectLinkedOpenHashMap<ItemStack> committedOriginals = originals;
        Int2ObjectOpenHashMap<ItemStack> committedStacks = staged;
        originals = new Int2ObjectLinkedOpenHashMap<>();
        staged = new Int2ObjectOpenHashMap<>();
        structuralExtractionSlot = -1;

        if (!StackRun.beginAutomationEdit()) {
            return;
        }
        try {
            for (Int2ObjectMap.Entry<ItemStack> entry : committedOriginals.int2ObjectEntrySet()) {
                int slot = entry.getIntKey();
                ItemStack original = entry.getValue();
                ItemStack result = committedStacks.get(slot);
                if (ItemStack.isSameItemSameTags(original, result)) {
                    int difference = result.getCount() - original.getCount();
                    if (difference > 0) {
                        ItemStack inserted = result.copyWithCount(difference);
                        commitInsert(slot, inserted);
                    } else if (difference < 0) {
                        commitExtract(slot, -difference);
                    }
                } else {
                    if (!original.isEmpty()) {
                        commitExtract(slot, original.getCount());
                    }
                    if (!result.isEmpty()) {
                        commitInsert(slot, result);
                    }
                }
            }
        } finally {
            StackRun.endAutomationEdit();
        }
    }

    /**
     * Transaction rollback state, including the structural-position restriction. The originals'
     * concrete type keeps the insertion order {@link #onFinalCommit} replays.
     */
    record State(
            Int2ObjectLinkedOpenHashMap<ItemStack> originals,
            Int2ObjectOpenHashMap<ItemStack> staged,
            int structuralExtractionSlot) {}

    private long insertSlot(
            int slot,
            ItemVariant resource,
            long maxAmount,
            TransactionContext transaction,
            @Nullable StackRun<?> run) {
        if (run == null
                || slot < 0
                || slot >= run.advertisedSlots()
                || maxAmount == 0
                || StackRun.isAutomationEditInProgress()
                || (isStructural()
                        && structuralExtractionSlot >= 0
                        && structuralExtractionSlot != slot)) {
            return 0;
        }
        ItemStack current = currentStack(slot);
        int room = capacity(resource) - current.getCount();
        if (room <= 0 || (!current.isEmpty() && !resource.matches(current))) return 0;
        int amount = (int) Math.min(maxAmount, room);
        ItemStack offered = resource.toStack(amount);
        // The run decides how much this position takes; staging only that keeps the transaction
        // from reporting more than the commit will insert.
        int accepted = run.insertAt(slot, offered, true);
        if (accepted <= 0) return 0;

        ItemStack result =
                current.isEmpty()
                        ? offered.copyWithCount(accepted)
                        : current.copyWithCount(current.getCount() + accepted);
        stage(slot, result, transaction, run);
        return accepted;
    }

    private long extractSlot(
            int slot,
            ItemVariant resource,
            long maxAmount,
            TransactionContext transaction,
            @Nullable StackRun<?> run) {
        if (run == null
                || slot < 0
                || slot >= run.advertisedSlots()
                || maxAmount == 0
                || StackRun.isAutomationEditInProgress()
                || (isStructural()
                        && structuralExtractionSlot >= 0
                        && structuralExtractionSlot != slot)) {
            return 0;
        }
        ItemStack current = currentStack(slot);
        if (current.isEmpty() || !resource.matches(current)) return 0;
        int amount = (int) Math.min(maxAmount, current.getCount());
        ItemStack result = current.copy();
        result.shrink(amount);
        stage(slot, result, transaction, run);
        if (isStructural()) structuralExtractionSlot = slot;
        return amount;
    }

    private final class RunSlot implements SingleSlotStorage<ItemVariant> {
        private final int slot;

        private RunSlot(int slot) {
            this.slot = slot;
        }

        @Override
        public long insert(ItemVariant resource, long maxAmount, TransactionContext transaction) {
            StoragePreconditions.notBlankNotNegative(resource, maxAmount);
            // The run admits the item itself, and only at a position that could take it.
            Access access = access();
            return access.ledger.insertSlot(slot, resource, maxAmount, transaction, access.run);
        }

        @Override
        public long extract(ItemVariant resource, long maxAmount, TransactionContext transaction) {
            StoragePreconditions.notBlankNotNegative(resource, maxAmount);
            Access access = access();
            return access.ledger.extractSlot(slot, resource, maxAmount, transaction, access.run);
        }

        @Override
        public boolean isResourceBlank() {
            return resolvedStack(slot).isEmpty();
        }

        @Override
        public ItemVariant getResource() {
            return ItemVariant.of(resolvedStack(slot));
        }

        @Override
        public long getAmount() {
            return resolvedStack(slot).getCount();
        }

        @Override
        public long getCapacity() {
            ItemVariant resource = getResource();
            return resource.isBlank() ? blockEntity.slotLimit() : capacity(resource);
        }
    }
}
