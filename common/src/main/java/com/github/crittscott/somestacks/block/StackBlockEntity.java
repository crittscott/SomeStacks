package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.ItemOps;
import com.github.crittscott.somestacks.util.QuarterTurns;
import com.github.crittscott.somestacks.util.StackItemStorage;
import com.github.crittscott.somestacks.util.ViewRay;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/** Local storage, persistence, synchronization, lighting, and batching shared by every stack. */
public abstract class StackBlockEntity extends BlockEntity {
    /** The saved-data key holding the local inventory, shared with {@link StackItemStorage}. */
    public static final String TAG_ITEMS = StackItemStorage.TAG_ITEMS;

    /**
     * The saved-data key holding the Minecraft data version the block entity was written with,
     * which migration reads and client updates must match.
     */
    public static final String TAG_DATA_VERSION = "DataVersion";

    private static boolean reportedClientUpdateRejection;

    /**
     * This block's own slots; mutations mark the data changed, refresh fill, drop the cached shape,
     * and schedule or batch publication.
     */
    protected final StackItemStorage items;

    @Nullable private ServerPlayer breakingPlayer;
    @Nullable private StackDataMigration.LoadResult pendingLoadResult;
    private boolean pendingMigrationSave;

    /**
     * The inventory {@link #isValidClientUpdate} decoded from a native client update, applied by
     * the {@link #loadClientUpdate} that immediately follows it so the update is decoded once.
     */
    @Nullable private ItemStack[] validatedClientItems;

    private int batchDepth;
    private boolean batchTouched;
    private boolean publishPending;
    private int publishedSignal = -1;
    private double comparatorContribution;
    private final double[] slotContributions;
    private boolean comparatorDirty;
    @Nullable private StackRun<?> cachedRun;
    private long cachedRunTick = Long.MIN_VALUE;
    @Nullable private VoxelShape cachedShape;
    private int cachedShapeRotation = -1;

    /**
     * The game time at which a native place event refused automation growth above this run's base,
     * or {@link Long#MIN_VALUE}. Read and written only through {@link StackRun}, which keeps the
     * refusal for the rest of that tick; see {@link StackRun#canGrowBlock}.
     */
    long automationGrowthRefusedTick = Long.MIN_VALUE;

    private final BlockType stackType;

    /**
     * The client renderer's prepared presentation of this block's contents. Opaque here so common
     * code never loads client classes; a client update discards it.
     */
    @Nullable private Object renderCache;

    /**
     * Creates fixed local storage whose mutations refresh fill, notify the subtype, and batch
     * publication.
     *
     * @param type the subtype's registered block entity type
     * @param pos the block's position
     * @param state the block state at that position
     * @param slots the number of local slots, fixed for the entity's lifetime
     * @param stackType the stack type whose admission rule this block applies
     */
    protected StackBlockEntity(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState state,
            int slots,
            BlockType stackType) {
        super(type, pos, state);
        this.stackType = stackType;
        slotContributions = new double[slots];
        items =
                new StackItemStorage(slots) {
                    @Override
                    protected void onContentsChanged(int slot) {
                        markDataChanged();
                        refreshSlotContribution(slot);
                        cachedShape = null;
                        if (isBatching()) {
                            batchTouched = true;
                        } else {
                            schedulePublish();
                        }
                    }

                    @Override
                    protected int getSlotLimit() {
                        return slotLimit();
                    }

                    @Override
                    protected boolean isItemValid(@Nonnull ItemStack stack) {
                        return admits(stack);
                    }
                };
    }

    /**
     * Admission for new player and automation inserts, including current namespace and type policy;
     * see {@link BlockType#admits}. Existing saved or internally relocated items bypass this check;
     * it selects no slot and checks neither support nor growth authority.
     *
     * @param stack the stack offered; it is not changed
     * @return true when the item may be inserted into this stack type
     */
    public final boolean admits(ItemStack stack) {
        return stackType.admits(stack);
    }

    /**
     * Resolves the current server-side run without consulting the per-tick cache.
     *
     * @param serverLevel the server level this entity is attached to
     * @return the run containing this block, freshly walked from the world
     */
    protected abstract StackRun<?> resolveRun(ServerLevel serverLevel);

    /**
     * The block-local box of the cell at {@code slot}, at this block's current layout.
     *
     * @param slot the local slot, from zero to the slot count exclusively
     * @return the cell's box in block-local coordinates
     */
    protected abstract AABB cellBox(int slot);

    /**
     * Whether a player's modified-item click on this block's top face along {@code ray} deposits
     * here, rather than placing a new stack above. By default, when the ray's deposit cell accepts
     * a deposit.
     *
     * @param ray the player's view ray
     * @return true when the click deposits into this block
     */
    public boolean acceptsDepositAlong(ViewRay ray) {
        int index = depositTarget(ray);
        return index >= 0 && canDepositAt(index);
    }

    /**
     * A player's deposit from {@code hand} into the cell or run {@code ray} targets, shrinking
     * {@code hand} by what moved. Admission, support, and growth are this method's to check. By
     * default, one item into the ray's deposit cell; see {@link #depositAt}.
     *
     * @param ray the player's view ray, which selects the target cell
     * @param hand the stack in the player's hand, shrunk by what moved
     * @param player the depositing player, responsible for any growth or cleanup
     * @return how many items moved
     */
    public int depositFromHand(ViewRay ray, ItemStack hand, ServerPlayer player) {
        int index = depositTarget(ray);
        return index >= 0 && depositAt(index, hand) ? 1 : 0;
    }

    /**
     * Puts one item from {@code fromHand} into the named cell, if {@link #canDepositAt} allows it
     * and the item is admitted. Refuses rather than redirecting the item elsewhere, so a caller
     * walking cells from the bottom fills the supported ones in order.
     *
     * @param index the local cell to fill
     * @param fromHand the stack to take one item from; shrunk by one when the item moves
     * @return whether the item moved; the hand shrinks by one only then
     */
    public final boolean depositAt(int index, ItemStack fromHand) {
        if (fromHand.isEmpty() || !canDepositAt(index)) {
            return false;
        }
        if (!items.insertItem(index, fromHand.copyWithCount(1)).isEmpty()) {
            return false;
        }
        fromHand.shrink(1);
        return true;
    }

    /**
     * Whether a player may deposit into the local cell {@code index}: by default, when it is empty.
     * Positional types add their support rule.
     *
     * @param index the local cell, in {@code [0, getItems().getSlots())}
     * @return whether an item may be deposited at {@code index}
     */
    public boolean canDepositAt(int index) {
        return items.getStackInSlot(index).isEmpty();
    }

    /**
     * A player's extraction from the occupied cell at {@code index} into a hand currently holding
     * {@code hand}, taking only what that hand can hold. Structural cleanup is attributed to {@code
     * player}.
     *
     * @param index the local slot to extract from
     * @param hand the stack the receiving hand holds now; it is not changed
     * @param player the extracting player
     * @return what was taken, or an empty stack
     */
    public abstract ItemStack extractIntoHand(int index, ItemStack hand, ServerPlayer player);

    /**
     * The cell a deposit along {@code ray} fills: the last empty cell before the first occupied
     * one, or the farthest cell the ray crosses when it meets nothing occupied; -1 when it crosses
     * none.
     *
     * @param ray the player's view ray
     * @return the local slot to fill, or -1 when the ray crosses no cell
     */
    public final int depositTarget(ViewRay ray) {
        return ray.lastEmptyBeforeOccupied(items.getSlots(), items, this::worldCellBox);
    }

    /**
     * The occupied cell {@code ray} meets first, which extraction and item rotation act on, or -1.
     *
     * @param ray the player's view ray
     * @return the local slot of the first occupied cell, or -1 when the ray meets none
     */
    public final int extractionTarget(ViewRay ray) {
        return ray.nearestOccupied(items, this::worldCellBox);
    }

    private AABB worldCellBox(int slot) {
        BlockPos pos = getBlockPos();
        return cellBox(slot).move(pos.getX(), pos.getY(), pos.getZ());
    }

    /**
     * The current server-side run, or {@code null} on the client or during removal.
     *
     * @return the run cached for the current server tick, resolving it when the cache is stale, or
     *     null when this entity is not attached to a server level
     */
    @Nullable
    public final StackRun<?> itemRun() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        long now = serverLevel.getGameTime();
        if (cachedRun != null && cachedRunTick == now) {
            return cachedRun;
        }
        cachedRun = resolveRun(serverLevel);
        cachedRunTick = now;
        return cachedRun;
    }

    /** Shares one resolved run with all current members for this server tick. */
    final void cacheRun(StackRun<?> run, long tick) {
        cachedRun = run;
        cachedRunTick = tick;
    }

    /**
     * Drops the cached run so a structural edit is visible again within the current tick, and
     * forgets the last published comparator signal: that value belonged to the old run, and a
     * merged run whose signal happens to equal it must still notify every member's comparators.
     */
    final void invalidateRunCache() {
        cachedRun = null;
        publishedSignal = -1;
    }

    /** Schedules the owning run's deferred publication pass. */
    protected final void markRunDirty() {
        StackRun<?> run = itemRun();
        if (run != null) {
            run.markDirty();
        }
    }

    /**
     * The union of the occupied cells' boxes at the current layout, rebuilt only after contents or
     * layout rotation change, because shape queries are too frequent to rebuild it each time.
     *
     * @return the current collision and outline shape of a Singles or Bar Stacks block; empty when
     *     it holds no items
     */
    public final VoxelShape getCachedShape() {
        int rotation = getRotation();
        if (cachedShape == null || cachedShapeRotation != rotation) {
            cachedShape = computeShape();
            cachedShapeRotation = rotation;
        }
        return cachedShape;
    }

    private VoxelShape computeShape() {
        VoxelShape shape = Shapes.empty();
        for (int i = 0; i < items.getSlots(); i++) {
            if (!items.getStackInSlot(i).isEmpty()) {
                shape = Shapes.joinUnoptimized(shape, Shapes.create(cellBox(i)), BooleanOp.OR);
            }
        }
        return shape.optimize();
    }

    /**
     * Marks this block entity's saved data changed without the comparator update {@link
     * #setChanged} also sends: run comparators are published by the run's own pass, which reads
     * every member's fill, so a per-block neighbor update here would only repeat that work.
     */
    protected final void markDataChanged() {
        if (level != null) {
            level.blockEntityChanged(getBlockPos());
        }
    }

    /**
     * Per-slot capacity before the item's own stack limit, or one for positional display types.
     * Automation views report the same capacity for every run position.
     *
     * @return the most items one slot holds, before the item's own stack limit applies
     */
    public int slotLimit() {
        return StackItemStorage.STORAGE_SLOT_LIMIT;
    }

    /**
     * How many of {@code stack}'s item one slot holds: the per-slot limit, capped by the item's own
     * maximum stack size.
     *
     * @param stack the stack whose item sets the maximum
     * @return the most items of that kind one slot holds
     */
    public final int slotCapacity(ItemStack stack) {
        return StackItemStorage.slotCapacity(slotLimit(), stack);
    }

    /**
     * Positions an automation view advertises: the run's positions, including headroom, when a
     * server run resolves, otherwise this block's local slots.
     *
     * @return the number of advertised positions
     */
    public final int advertisedSlots() {
        StackRun<?> run = itemRun();
        return run != null ? run.advertisedSlots() : items.getSlots();
    }

    /**
     * The read-only stack at an advertised position: the run's slot when a server run resolves,
     * otherwise this block's local slot. Headroom and invalid positions are empty.
     *
     * @param slot the advertised position
     * @return the live stack at that position, which callers must not modify, or {@link
     *     ItemStack#EMPTY} for headroom or an invalid position
     */
    public final ItemStack advertisedStack(int slot) {
        StackRun<?> run = itemRun();
        if (run != null) {
            return run.getSlot(slot);
        }
        return slot >= 0 && slot < items.getSlots() ? items.getStackInSlot(slot) : ItemStack.EMPTY;
    }

    /** Cached local numerator of the run's comparator fill fraction. */
    final double comparatorContribution() {
        if (comparatorDirty) {
            double sum = 0.0;
            for (double contribution : slotContributions) {
                sum += contribution;
            }
            comparatorContribution = sum;
            comparatorDirty = false;
        }
        return comparatorContribution;
    }

    /**
     * Updates only the changed slot; summing cached fractions on demand avoids cumulative rounding
     * drift.
     */
    private void refreshSlotContribution(int slot) {
        ItemStack stack = items.getStackInSlot(slot);
        slotContributions[slot] =
                stack.isEmpty()
                        ? 0.0
                        : Math.min(1.0, (double) stack.getCount() / slotCapacity(stack));
        comparatorDirty = true;
    }

    private void refreshComparatorContribution() {
        for (int slot = 0; slot < items.getSlots(); slot++) {
            refreshSlotContribution(slot);
        }
    }

    /**
     * Loads subtype metadata and refreshes derived state after inventory replacement. Disk data is
     * already migrated; client data is already validated. Runs on either side without publication.
     *
     * @param input the saved or client-update data to read the subtype's metadata from
     */
    protected void loadStackData(ValueInput input) {}

    /**
     * Checks type-specific update data before inventory or metadata is changed.
     *
     * @param tag the client update tag
     * @return true when the subtype's metadata in {@code tag} is acceptable
     */
    protected boolean isValidClientStackData(CompoundTag tag) {
        return true;
    }

    /**
     * Adds the subtype metadata clients draw. Written to both disk saves and update tags.
     *
     * @param output the output to write the subtype's metadata to
     */
    protected void saveClientStackData(ValueOutput output) {}

    /**
     * Adds server-only subtype metadata after {@link #saveClientStackData}. Written only to disk
     * saves; update tags never carry it.
     *
     * @param output the block-entity data being written
     */
    protected void saveStackData(ValueOutput output) {}

    /**
     * Whether every live local slot is empty; retained disk entries do not count as live contents.
     *
     * @return true when no local slot holds an item
     */
    public final boolean isEmpty() {
        return ItemOps.isHandlerEmpty(items);
    }

    /**
     * Mutable local storage, indexed from zero to its slot count exclusively, not the whole run.
     *
     * @return this block's live local storage
     */
    public final StackItemStorage getItems() {
        return items;
    }

    /**
     * The outer block's layout rotation, expressed in the grid's quarter-turn coordinates.
     *
     * @return the quarter turns of the block's horizontal facing, or 0 when the state has none
     */
    public final int getRotation() {
        BlockState state = getBlockState();
        return state.hasProperty(StackBlock.HORIZONTAL_FACING)
                ? QuarterTurns.fromDirection(state.getValue(StackBlock.HORIZONTAL_FACING))
                : 0;
    }

    /**
     * Immediately notifies block updates when attached; server callers send the local render state.
     */
    public final void syncToClients() {
        if (level != null) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(getBlockPos(), state, state, Block.UPDATE_ALL);
        }
    }

    /**
     * Records the player whose break is about to remove this block, so cleanup the removal causes
     * is attributed to that player. Only {@link StackBlock#playerWillDestroy} calls this.
     */
    final void noteBreakingPlayer(ServerPlayer player) {
        breakingPlayer = player;
    }

    /**
     * Takes the player recorded by {@link #noteBreakingPlayer}, or null when the removal was not a
     * player's break (explosions, commands, other mods), which leaves cleanup to automation.
     */
    @Nullable
    final ServerPlayer takeBreakingPlayer() {
        ServerPlayer player = breakingPlayer;
        breakingPlayer = null;
        return player;
    }

    /** Records the last published comparator signal; returns true only when it changed. */
    final boolean exchangePublishedSignal(int signal) {
        if (publishedSignal == signal) {
            return false;
        }
        publishedSignal = signal;
        return true;
    }

    /** Begins a nesting-safe mutation batch; every call must pair with exactly one end method. */
    final void beginBatch() {
        if (batchDepth++ == 0) {
            batchTouched = false;
        }
    }

    /**
     * Ends a batch, scheduling one server publication pass when the outermost touched batch ends.
     */
    final void endBatch() {
        if (--batchDepth == 0 && batchTouched) {
            batchTouched = false;
            schedulePublish();
        }
    }

    /** Ends a batch whose caller will publish the resulting structural edit itself. */
    final void endBatchWithoutPublish() {
        if (--batchDepth == 0) {
            batchTouched = false;
        }
    }

    /** Ends a batch inside an active settle, leaving publication to that settle. */
    final void endBatchWithinSettle() {
        if (--batchDepth == 0 && batchTouched) {
            batchTouched = false;
            publishPending = true;
        }
    }

    /**
     * Whether a mutation batch is active, including nested batches; derived-state hooks still run.
     *
     * @return true while at least one batch is open
     */
    protected final boolean isBatching() {
        return batchDepth > 0;
    }

    /**
     * Marks local publication pending and coalesces a run tick; unattached/client entities do
     * nothing.
     */
    protected final void schedulePublish() {
        if (level == null || level.isClientSide()) {
            return;
        }
        publishPending = true;
        markRunDirty();
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        if (pendingMigrationSave && level instanceof ServerLevel) {
            markDataChanged();
            pendingMigrationSave = false;
        }
        reportSavedItems();
    }

    /**
     * Drops contents while this entity is still available; the block repairs neighboring runs
     * afterward.
     */
    @Override
    public final void preRemoveSideEffects(BlockPos pos, BlockState oldState) {
        super.preRemoveSideEffects(pos, oldState);
        if (level instanceof ServerLevel serverLevel) {
            dropContentsOnRemoval(serverLevel, pos);
        }
    }

    /**
     * Drops this block's local contents at its position. Bar overrides this to collect its contents
     * and unsupported bars in one drop batch.
     *
     * @param serverLevel the server level the block is being removed from
     * @param pos the removed block's position
     */
    protected void dropContentsOnRemoval(ServerLevel serverLevel, BlockPos pos) {
        ItemOps.dropAllItems(items, serverLevel, pos);
    }

    /** Reports disk recovery only after server attachment supplies a dimension. */
    private void reportSavedItems() {
        if (pendingLoadResult == null || level == null) return;
        if (level instanceof ServerLevel serverLevel) {
            StackDataMigration.reportSavedItems(serverLevel, getBlockPos(), pendingLoadResult);
        }
        pendingLoadResult = null;
    }

    /**
     * Publishes pending contents and light on the owning server level; returns whether it did work.
     */
    final boolean publishIfPending(ServerLevel currentLevel) {
        if (!publishPending) {
            return false;
        }
        publishPending = false;
        syncToClients();

        int newLight = ItemOps.calculateLightLevelFromItems(items);
        BlockState state = getBlockState();
        if (state.getValue(StackBlock.LIGHT_LEVEL) != newLight) {
            currentLevel.setBlock(
                    getBlockPos(),
                    state.setValue(StackBlock.LIGHT_LEVEL, newLight),
                    Block.UPDATE_ALL);
        }
        return true;
    }

    @Override
    protected final void loadAdditional(ValueInput input) {
        CompoundTag tag = StackDataMigration.readTag(input);
        // Migration decodes item stacks from the raw tag, which needs the registry lookup that
        // Minecraft 26.2 deprecates on ValueInput.
        @SuppressWarnings("deprecation")
        HolderLookup.Provider registries = input.lookup();
        if (level != null && level.isClientSide()) {
            if (loadClientUpdate(tag, registries)) {
                super.loadAdditional(input);
            }
            return;
        }
        super.loadAdditional(input);
        pendingLoadResult = null;
        StackDataMigration.LoadOutcome loaded =
                StackDataMigration.load(tag, items, registries, this instanceof StorageStackBE);
        pendingMigrationSave = loaded.changed();
        if (pendingMigrationSave && level instanceof ServerLevel) {
            markDataChanged();
            pendingMigrationSave = false;
        }
        pendingLoadResult = loaded.result();
        reportSavedItems();
        loadStackData(input);
        refreshComparatorContribution();
        cachedShape = null;
    }

    /**
     * Validates native ingress before inherited loading can change components or inventory. A valid
     * update's decoded inventory is kept for the {@link #loadClientUpdate} that loading it reaches
     * next, so the update is decoded once.
     *
     * @param input the incoming client update data
     * @return true when the update is well formed; false when it is rejected, which is logged at
     *     most once per connection on the client
     */
    // Validation decodes item stacks from the raw tag, which needs the registry lookup that
    // Minecraft 26.2 deprecates on ValueInput.
    @SuppressWarnings("deprecation")
    public final boolean isValidClientUpdate(ValueInput input) {
        validatedClientItems =
                decodeClientUpdate(StackDataMigration.readTag(input), input.lookup());
        return validatedClientItems != null;
    }

    /** The update's decoded inventory, or null after reporting why the update is rejected. */
    @Nullable
    private ItemStack[] decodeClientUpdate(CompoundTag tag, HolderLookup.Provider registries) {
        String reason = invalidClientMetadata(tag);
        if (reason != null) {
            rejectClientUpdate(reason);
            return null;
        }
        ItemStack[] decoded =
                items.decodeClientUpdate(registries, tag.getCompound(TAG_ITEMS).orElseThrow());
        if (decoded == null) rejectClientUpdate("invalid inventory");
        return decoded;
    }

    @Nullable
    private String invalidClientMetadata(CompoundTag tag) {
        if (!(tag.get(TAG_DATA_VERSION) instanceof IntTag version)
                || version.intValue() != StackDataMigration.currentDataVersion()) {
            return "missing or mismatched data version";
        }
        if (!(tag.get(TAG_ITEMS) instanceof CompoundTag)) return "missing or malformed inventory";
        if (tag.contains(StackItemStorage.TAG_SET_ASIDE)
                || tag.contains(StorageStackBE.TAG_PERMANENT)) {
            return "server-only field";
        }
        return isValidClientStackData(tag) ? null : "invalid stack metadata";
    }

    private void rejectClientUpdate(String reason) {
        if (level != null && level.isClientSide() && !reportedClientUpdateRejection) {
            reportedClientUpdateRejection = true;
            SomeStacksCommon.LOGGER.warn(
                    "Rejected Some Stacks client update in {} at {} ({}): {}",
                    level.dimension().identifier(),
                    getBlockPos().toShortString(),
                    getBlockState().getBlock(),
                    reason);
        }
    }

    /** Starts a new connection's diagnostic budget without retaining block positions. */
    public static void resetClientUpdateDiagnostic() {
        reportedClientUpdateRejection = false;
    }

    /**
     * Rejects malformed wire data atomically, without migration or recovery retention. Applies the
     * inventory {@link #isValidClientUpdate} just decoded from this update when there is one, and
     * otherwise validates and decodes {@code tag} itself.
     *
     * @param tag the client update tag
     * @param registries the registry lookup used to decode item stacks
     * @return true when the update was loaded; false when it was rejected and nothing changed
     */
    public final boolean loadClientUpdate(CompoundTag tag, HolderLookup.Provider registries) {
        ItemStack[] decoded =
                validatedClientItems != null
                        ? validatedClientItems
                        : decodeClientUpdate(tag, registries);
        validatedClientItems = null;
        if (decoded == null) return false;
        items.applyClientUpdate(decoded);
        loadStackData(TagValueInput.create(ProblemReporter.DISCARDING, registries, tag));
        refreshComparatorContribution();
        cachedShape = null;
        renderCache = null;
        return true;
    }

    /**
     * The client renderer's prepared presentation, or null when there is none or it was discarded.
     *
     * @return the opaque cached presentation, or null
     */
    @Nullable
    public final Object renderCache() {
        return renderCache;
    }

    /**
     * Stores the client renderer's prepared presentation, which the next client update discards.
     *
     * @param cache the opaque presentation, or null to discard the current one
     */
    public final void setRenderCache(@Nullable Object cache) {
        renderCache = cache;
    }

    @Override
    protected final void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt(TAG_DATA_VERSION, StackDataMigration.currentDataVersion());
        try {
            output.store(TAG_ITEMS, StackItemStorage.codec(items.getSlots()), items);
        } catch (RuntimeException failure) {
            String dimension =
                    level == null ? "unattached" : level.dimension().identifier().toString();
            throw new IllegalStateException(
                    "Cannot save Some Stacks inventory in " + dimension + " at " + getBlockPos(),
                    failure);
        }
        saveClientStackData(output);
        saveStackData(output);
    }

    @Override
    public final ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /**
     * Writes only what clients draw: the data version, the client form of the inventory, which
     * omits set-aside entries and item data no renderer draws, and the subtype's client metadata.
     */
    @Override
    public final CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        TagValueOutput output =
                TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        saveClientStackData(output);
        CompoundTag tag = output.buildResult();
        NbtUtils.addCurrentDataVersion(tag);
        tag.put(TAG_ITEMS, items.saveClientUpdate(registries));
        return tag;
    }
}
