package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.NeoForgeRegistry;
import com.github.crittscott.somestacks.server.NeoForgeGrowthPlacement;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import javax.annotation.Nullable;

/**
 * Whole-run NeoForge transfer view. Only the ledger changes during a transaction; nested aborts
 * restore it and the root commit applies net slot changes through the common movement rules.
 * Positional runs permit one structural extraction position, without other pending positions,
 * because gravity and backfill remap the slots at commit.
 */
public final class NeoForgeRunResourceHandler
        extends SnapshotJournal<NeoForgeRunResourceHandler.State>
        implements ResourceHandler<ItemResource> {
    private final StackBlockEntity blockEntity;
    private final RunTransferLedger changes = new RunTransferLedger();
    @Nullable private NeoForgeGrowthPlacement growth;

    /**
     * Creates the view for one stack block entity; the run-resources attachment creates one per
     * block entity on first lookup.
     *
     * @param blockEntity the stack block entity this view answers for; a non-base block of a run
     *     delegates to its run base's journal
     */
    public NeoForgeRunResourceHandler(StackBlockEntity blockEntity) {
        this.blockEntity = blockEntity;
    }

    @Nullable
    private StackRun<?> run() {
        return !blockEntity.isRemoved() && blockEntity.itemRun() instanceof StackRun<?> run
                ? run
                : null;
    }

    /** Sided lookups and different blocks in a run all address one native journal. */
    private NeoForgeRunResourceHandler ledger() {
        StackRun<?> run = run();
        if (run == null) return this;
        StackBlockEntity base = run.baseBlockEntity();
        // The journal belongs to the live bottom block entity itself, not to an equal one.
        @SuppressWarnings("ReferenceEquality")
        boolean isBase = base == blockEntity;
        if (isBase) return this;
        return base.getData(NeoForgeRegistry.RUN_RESOURCES);
    }

    @Override
    public int size() {
        StackRun<?> run = run();
        return run == null ? 0 : run.advertisedSlots();
    }

    private ItemStack current(int slot) {
        NeoForgeRunResourceHandler ledger = ledger();
        if (ledger != this) return ledger.current(slot);
        StackRun<?> run = run();
        if (run == null || slot < 0 || slot >= run.advertisedSlots()) return ItemStack.EMPTY;
        return changes.current(slot, run);
    }

    @Override
    public ItemResource getResource(int index) {
        return ItemResource.of(current(index));
    }

    @Override
    public long getAmountAsLong(int index) {
        return current(index).getCount();
    }

    @Override
    public boolean isValid(int index, ItemResource resource) {
        return index >= 0
                && index < size()
                && !resource.isEmpty()
                && blockEntity.admits(resource.toStack());
    }

    @Override
    public long getCapacityAsLong(int index, ItemResource resource) {
        if (index < 0 || index >= size()) return 0;
        if (resource.isEmpty()) return blockEntity.slotLimit();
        return isValid(index, resource)
                ? Math.min(blockEntity.slotLimit(), resource.getMaxStackSize())
                : 0;
    }

    private boolean structural() {
        return blockEntity.slotLimit() == 1;
    }

    // isValid admits only an index below size(), which is zero without a server run, so the run
    // and its server level are present past that check.
    @SuppressWarnings("NullAway")
    @Override
    public int insert(
            int index, ItemResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        NeoForgeRunResourceHandler ledger = ledger();
        if (ledger != this) return ledger.insert(index, resource, amount, transaction);
        if (amount == 0
                || StackRun.isAutomationEditInProgress()
                || !isValid(index, resource)
                || !changes.allowsInsertion()) return 0;
        ItemStack current = current(index);
        if (!current.isEmpty() && !resource.matches(current)) return 0;
        int inserted = Math.min(amount, getCapacityAsInt(index, resource) - current.getCount());
        if (inserted <= 0) return 0;
        StackRun<?> run = run();
        inserted =
                Math.min(inserted, run.acceptsAt(index, resource.toStack(inserted), this::current));
        if (inserted <= 0) return 0;

        if (index >= run.totalSlots()) {
            ServerLevel level = (ServerLevel) blockEntity.getLevel();
            BlockPos pos = run.basePos().above(run.height());
            if (growth == null) {
                if (!StackRun.beginAutomationEdit()) return 0;
                NeoForgeGrowthPlacement prepared;
                try {
                    prepared =
                            NeoForgeGrowthPlacement.prepare(
                                    level,
                                    pos,
                                    StackBlock.placementState(
                                            blockEntity.getBlockState().getBlock(), level, pos));
                } finally {
                    StackRun.endAutomationEdit();
                }
                if (prepared == null) {
                    // Remembered beyond this transaction, so the rest of the tick's offers,
                    // simulated or not, do not fire the placement event again; acceptsAt refuses
                    // them.
                    run.refuseAutomationGrowth();
                    return 0;
                }
                updateSnapshots(transaction);
                growth = prepared;
            }
        }
        ItemStack result = resource.toStack(current.getCount() + inserted);
        stage(index, result, transaction);
        return inserted;
    }

    /** Compatible partial slots precede empty slots, including the advertised headroom. */
    // The growth query is held only to share one permission answer across both passes; closing it
    // clears that answer.
    @SuppressWarnings("try")
    @Override
    public int insert(ItemResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        NeoForgeRunResourceHandler ledger = ledger();
        if (ledger != this) return ledger.insert(resource, amount, transaction);
        StackRun<?> run = run();
        if (run == null) return 0;
        try (var query = run.growthQuery()) {
            int inserted = 0;
            int size = size();
            for (int pass = 0; pass < 2 && inserted < amount; pass++) {
                for (int slot = 0; slot < size && inserted < amount; slot++) {
                    if (current(slot).isEmpty() == (pass == 1)) {
                        inserted += insert(slot, resource, amount - inserted, transaction);
                    }
                }
            }
            return inserted;
        }
    }

    @Override
    public int extract(
            int index, ItemResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        NeoForgeRunResourceHandler ledger = ledger();
        if (ledger != this) return ledger.extract(index, resource, amount, transaction);
        if (amount == 0 || StackRun.isAutomationEditInProgress() || index < 0 || index >= size())
            return 0;
        if (structural() && !changes.mayExtract(index)) return 0;
        ItemStack current = current(index);
        if (current.isEmpty() || !resource.matches(current)) return 0;
        int extracted = Math.min(amount, current.getCount());
        ItemStack result = current.copy();
        result.shrink(extracted);
        stage(index, result, transaction);
        if (structural()) changes.noteStructuralExtraction(index);
        return extracted;
    }

    // Insertion and extraction stage only an index below size(), which is zero without a run.
    @SuppressWarnings("NullAway")
    private void stage(int slot, ItemStack result, TransactionContext transaction) {
        updateSnapshots(transaction);
        changes.stage(slot, result, run());
    }

    @Override
    protected State createSnapshot() {
        return new State(changes.snapshot(), growth);
    }

    @Override
    protected void revertToSnapshot(State snapshot) {
        changes.restore(snapshot.ledger());
        growth = snapshot.growth();
    }

    // Staged changes required a run, which stays for this same-tick commit. Contents beyond the
    // run's slots are staged only after insert prepared the growth placement in this transaction,
    // and snapshots is set exactly when the run grows.
    @SuppressWarnings("NullAway")
    @Override
    protected void onRootCommit(State originalState) {
        NeoForgeGrowthPlacement placement = growth;
        growth = null;
        if (!StackRun.beginAutomationEdit())
            throw new IllegalStateException("Reentrant transfer root commit");
        try {
            boolean grows = changes.growsBeyond(run().totalSlots());
            var snapshots = grows ? placement.install() : null;
            if (grows) blockEntity.invalidateRunCache();
            changes.replay(this::run, blockEntity.getBlockPos());
            if (grows) placement.publish(snapshots);
        } finally {
            StackRun.endAutomationEdit();
        }
    }

    /** Native checkpoint also retains NeoForge-only placement preparation. */
    record State(RunTransferLedger.State ledger, @Nullable NeoForgeGrowthPlacement growth) {}
}
