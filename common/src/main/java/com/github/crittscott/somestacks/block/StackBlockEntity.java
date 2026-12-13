package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.ServerLifecycle;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.server.WorldEdits;
import com.github.crittscott.somestacks.util.CubeGrid;
import com.github.crittscott.somestacks.util.ItemOps;
import com.github.crittscott.somestacks.util.StackItemStorage;
import com.github.crittscott.somestacks.util.ViewRay;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Local inventory, persistence, synchronization, lighting, batching, and run caching for stacks.
 */
public abstract class StackBlockEntity extends BlockEntity {
    private static final String TAG_DATA_VERSION = "DataVersion";

    /**
     * Whether this client connection has already logged a rejected update; one line per connection
     * says that the server sent malformed stack data without logging every repeat.
     */
    private static boolean reportedClientUpdateRejection;

    /**
     * This block's own slots, one per cell. Changes mark the entity for saving, refresh the
     * comparator contribution and cached shape, and schedule publication unless a batch is open.
     */
    protected final StackItemStorage items;

    @Nullable private StackItemStorage.LoadResult pendingLoadResult;
    private int batchDepth;
    private boolean batchTouched;
    @Nullable private ServerPlayer breakingPlayer;
    private boolean publishPending;
    private int publishedSignal = -1;
    private double comparatorContribution;
    private final double[] slotContributions;
    private double contributionCorrection;
    private int occupiedSlots;
    private int fullSlots;
    @Nullable private StackRun<?> cachedRun;
    private long cachedRunTick = Long.MIN_VALUE;

    /**
     * The game time before which automation growth above the run this block is the base of is
     * refused. {@link StackRun#automationMayGrow()} sets it for the rest of a tick after a
     * side-effect-free refusal, and {@code StackRun.growOnTop} sets it for {@link
     * StackRun#AUTOMATION_GROWTH_RETRY_TICKS} after a refused placement. It lives on the base block
     * entity because a refused placement's rollback invalidates cached runs.
     */
    long automationGrowthRetryTick = Long.MIN_VALUE;

    /**
     * The tick in which an automation placement trial for the current headroom position above the
     * run this block is the base of was allowed; reset when the run grows. See {@code
     * StackRun.automationGrowthTrial}.
     */
    long automationGrowthTrialTick = Long.MIN_VALUE;

    /**
     * Set while a walk removes this block: a Bar collapse or the Singles removal of empty blocks.
     * The walk publishes and reschedules around every block it removed once it finishes, so the
     * removal hook skips its own publication, and Bar's skips starting a second collapse.
     */
    private boolean removedByCascade;

    /**
     * This block's unit cube in world coordinates, which bounds everything its renderer draws; see
     * {@link #getRenderBoundingBox()}.
     */
    private final AABB renderBounds;

    @Nullable private VoxelShape cachedShape;
    private int cachedShapeRotation = -1;

    /** The client renderer's prepared presentation of the current contents, or null. */
    @Nullable private Object renderCache;

    /**
     * Creates local storage with subtype admission and a deferred publication callback.
     *
     * @param type the registered block entity type of the subclass
     * @param pos the block's position
     * @param state the block state at that position
     * @param slots the number of local cells
     */
    protected StackBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int slots) {
        super(type, pos, state);
        renderBounds = new AABB(pos);
        slotContributions = new double[slots];
        items =
                new StackItemStorage(slots) {
                    @Override
                    protected void onContentsChanged(int slot) {
                        markDataChanged();
                        updateComparatorContribution(slot);
                        cachedShape = null;
                        if (isBatching()) {
                            batchTouched = true;
                        } else {
                            schedulePublish();
                        }
                    }

                    @Override
                    public int getSlotLimit(int slot) {
                        return slotLimit();
                    }

                    @Override
                    public boolean isItemValid(int slot, @Nonnull ItemStack stack) {
                        return admits(stack);
                    }
                };
    }

    /**
     * New-item admission for players' and automation's insertions alike, excluding support and
     * growth feasibility; saved contents and internal moves bypass this check.
     *
     * @param stack the item offered; not changed
     * @return whether this stack type may take the item
     */
    public abstract boolean admits(ItemStack stack);

    /**
     * Block-local box of one cell at this block's current layout: the bounds of its {@link
     * #cellShape}. Only player targeting reads it, once per cell per click.
     *
     * @param index the local cell index
     * @return the cell's box in block-local coordinates
     */
    protected final AABB cellBox(int index) {
        return cellShape(index).bounds();
    }

    /**
     * Block-local collision shape of one cell at this block's current layout, from the type's
     * precomputed cell table.
     *
     * @param index the local cell index
     * @return the cell's shape in block-local coordinates
     */
    protected abstract VoxelShape cellShape(int index);

    /**
     * Whether a player's deposit along {@code ray} has somewhere to go in this block: the cell the
     * ray targets takes an item. A top-face click that has none places a new block above instead.
     *
     * @param ray the player's view ray
     * @return whether the targeted cell can take a deposit
     */
    public boolean acceptsDepositAlong(ViewRay ray) {
        int index = depositTarget(ray);
        return index >= 0 && canDepositAt(index);
    }

    /**
     * Whether cell {@code index} takes one deposited item now, admission aside: here, that it is
     * empty. A type whose cells rest on one another adds its support rule.
     *
     * @param index the local cell index
     * @return whether the cell can take one item now
     */
    public boolean canDepositAt(int index) {
        return !isOccupied(index);
    }

    /**
     * Puts one item from the given stack into the named cell, if {@link #canDepositAt} allows it
     * and the item is admitted. Refuses rather than redirecting the item elsewhere, so a caller
     * walking cells from the bottom fills the supported ones in order.
     *
     * @param index the local cell index to fill
     * @param fromHand the stack to take one item from
     * @return whether the item moved; the hand shrinks by one only then
     */
    public boolean depositAt(int index, ItemStack fromHand) {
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
     * A player's deposit from {@code fromHand}, aimed along {@code ray}: one item into the cell the
     * ray targets; see {@link #depositAt}. Admission, support, and any growth are checked here; the
     * caller has already applied the player's item policy.
     *
     * @param ray the player's view ray, which picks the cell
     * @param fromHand the stack in the player's hand
     * @param player the depositing player, responsible for any block the deposit creates
     * @return how many items moved; {@code fromHand} shrinks by that many
     */
    public int depositFromHand(ViewRay ray, ItemStack fromHand, ServerPlayer player) {
        int index = depositTarget(ray);
        return index >= 0 && depositAt(index, fromHand) ? 1 : 0;
    }

    /**
     * A player's extraction from cell {@code index} into a main hand holding {@code hand}, taking
     * only what that hand can accept and charging any cleanup to {@code player}.
     *
     * @param index the local cell index to take from
     * @param hand the stack now in the player's main hand; not changed
     * @param player the extracting player
     * @return what was taken, or empty when nothing moved
     */
    public abstract ItemStack extractIntoHand(int index, ItemStack hand, ServerPlayer player);

    /**
     * Resolves the server run without consulting this entity's per-tick cache.
     *
     * @param serverLevel the level this block is in
     * @return the freshly walked run containing this block
     */
    protected abstract StackRun<?> resolveRun(ServerLevel serverLevel);

    /**
     * The cell a deposit along {@code ray} targets; see {@link ViewRay#depositTarget}.
     *
     * @param ray the player's view ray
     * @return the local cell index, or -1 when there is no target
     */
    public final int depositTarget(ViewRay ray) {
        return ray.depositTarget(getBlockPos(), items.getSlots(), this::cellBox, this::isOccupied);
    }

    /**
     * The cell a player's extraction along {@code ray} takes from, or -1 on a miss.
     *
     * @param ray the player's view ray
     * @return the nearest occupied local cell index along the ray, or -1
     */
    public final int extractionTarget(ViewRay ray) {
        return ray.nearestOccupied(
                getBlockPos(), items.getSlots(), this::cellBox, this::isOccupied);
    }

    /**
     * Whether local cell {@code index} holds anything.
     *
     * @param index the local cell index
     * @return whether the cell is not empty
     */
    protected final boolean isOccupied(int index) {
        return !items.getStackInSlot(index).isEmpty();
    }

    /**
     * Current server run, or null on the client or when the entity is removed. Client levels never
     * resolve a run: it is server state, and its bounds come from the server config.
     *
     * @return the run cached for this tick, resolved now if needed, or null
     */
    @Nullable
    public final StackRun<?> itemRun() {
        if (isRemoved() || !(level instanceof ServerLevel serverLevel)) {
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

    /**
     * Run positions including headroom, or local slots when no server run is available.
     *
     * @return the number of positions automation may address through this block
     */
    public final int advertisedItemSlots() {
        StackRun<?> run = itemRun();
        return run != null ? run.advertisedSlots() : items.getSlots();
    }

    /**
     * Contents at an advertised position: the run's slot when a server run resolves, otherwise this
     * block's own local slot, and empty for headroom or a position outside either. Every loader
     * adapter reads positions through this.
     *
     * @param slot the advertised position, flat across the run when one resolves
     * @return the stack at that position, which callers must not modify, or an empty stack
     */
    public final ItemStack advertisedStack(int slot) {
        StackRun<?> run = itemRun();
        if (run != null) {
            return run.getSlot(slot);
        }
        return slot >= 0 && slot < items.getSlots() ? items.getStackInSlot(slot) : ItemStack.EMPTY;
    }

    /** Invalidates bounds after a structural edit within the same tick. */
    final void invalidateRunCache() {
        cachedRun = null;
    }

    /** Installs the same resolved run on each member without another world walk. */
    final void cacheRun(StackRun<?> run, long tick) {
        cachedRun = run;
        cachedRunTick = tick;
    }

    /**
     * Records the player whose break is about to remove this block, so the removal hook can charge
     * the cleanup it causes to that player. Only a player's break records one; explosions,
     * commands, and other removals leave it null.
     */
    final void noteBreakingPlayer(ServerPlayer player) {
        breakingPlayer = player;
    }

    /**
     * Removes this block as part of a walk that publishes around every block it removes once it
     * finishes; see {@link #wasRemovedByCascade()}. The removal passes the same protection and
     * events as any other, charged to {@code actor}.
     *
     * @param level the level this block is in
     * @param actor the player the removal is charged to, or null for automation
     * @return whether the block was removed; a refused block stays as it is
     */
    // The removal hook reads the raised flag through wasRemovedByCascade while removeChecked runs,
    // which PMD cannot see.
    @SuppressWarnings("PMD.UnusedAssignment")
    final boolean removeInCascade(ServerLevel level, @Nullable ServerPlayer actor) {
        removedByCascade = true;
        boolean removed = WorldEdits.removeChecked(actor, level, getBlockPos());
        if (!removed) {
            removedByCascade = false;
        }
        return removed;
    }

    /**
     * Whether a walk is removing this block; see {@link #removeInCascade}.
     *
     * @return true while a cascade or empty-block cleanup removes this block
     */
    final boolean wasRemovedByCascade() {
        return removedByCascade;
    }

    /** Takes and clears the player recorded for this block's removal, or null when none was. */
    @Nullable
    final ServerPlayer takeBreakingPlayer() {
        ServerPlayer player = breakingPlayer;
        breakingPlayer = null;
        return player;
    }

    /**
     * Per-position capacity before the item's own stack limit. A limit of one marks a structural
     * stack, whose every position holds a single item.
     *
     * @return the most items one position may hold
     */
    public int slotLimit() {
        return StackItemStorage.STORAGE_SLOT_LIMIT;
    }

    /** Local numerator of the run's fill fraction, refreshed on server mutation and disk load. */
    final double comparatorContribution() {
        return comparatorContribution;
    }

    private void refreshComparatorContribution() {
        comparatorContribution = 0.0;
        contributionCorrection = 0.0;
        occupiedSlots = 0;
        fullSlots = 0;
        for (int slot = 0; slot < items.getSlots(); slot++) {
            slotContributions[slot] = 0.0;
            updateComparatorContribution(slot);
        }
    }

    private void updateComparatorContribution(int slot) {
        ItemStack stack = items.getStackInSlot(slot);
        double previous = slotContributions[slot];
        double current =
                stack.isEmpty()
                        ? 0.0
                        : slotLimit() == 1
                                ? 1.0
                                : (double) stack.getCount()
                                        / Math.min(slotLimit(), stack.getMaxStackSize());
        slotContributions[slot] = current;
        occupiedSlots += (current != 0.0 ? 1 : 0) - (previous != 0.0 ? 1 : 0);
        fullSlots += (current == 1.0 ? 1 : 0) - (previous == 1.0 ? 1 : 0);

        // Compensated addition limits drift from repeated fractional slot changes.
        double delta = (current - previous) - contributionCorrection;
        double total = comparatorContribution + delta;
        contributionCorrection = (total - comparatorContribution) - delta;
        comparatorContribution = total;
        // Empty and completely full inventories must retain exact comparator endpoints.
        if (occupiedSlots == 0 || fullSlots == slotContributions.length) {
            comparatorContribution = occupiedSlots == 0 ? 0.0 : slotContributions.length;
            contributionCorrection = 0.0;
        }
    }

    /**
     * Loads subtype metadata and derived state after inventory replacement, without publication.
     * Client data has already passed {@link #isValidClientStackData(CompoundTag)}.
     *
     * @param tag the saved or update tag being loaded
     */
    protected void loadStackData(CompoundTag tag) {}

    /**
     * Checks type-specific update data before inventory or metadata is changed.
     *
     * @param tag the client update tag
     * @return whether the subtype metadata in {@code tag} is well formed; true by default
     */
    protected boolean isValidClientStackData(CompoundTag tag) {
        return true;
    }

    /**
     * Adds subtype metadata to both disk saves and client update tags; private fields are removed
     * in {@link #stripServerOnlyUpdateData(CompoundTag)} before transmission.
     *
     * @param tag the tag being written
     */
    protected void saveStackData(CompoundTag tag) {}

    /**
     * Removes server-only state before a saved tag is sent as a client update.
     *
     * @param tag the update tag, already holding the saved data
     */
    protected void stripServerOnlyUpdateData(CompoundTag tag) {}

    /**
     * Whether all local slots are empty.
     *
     * @return true when no local slot holds anything
     */
    public final boolean isEmpty() {
        return ItemOps.isHandlerEmpty(items);
    }

    /**
     * Returns the occupied-cell shape at the current layout rotation, rebuilding it only after
     * contents, a load, or rotation invalidates the cache. Shape queries occur frequently enough
     * that they must not rebuild it unconditionally.
     *
     * @return the union of the occupied cells' boxes, empty when no cell is occupied
     */
    public final VoxelShape getCachedShape() {
        int blockRotation = getRotation();
        if (cachedShape == null || cachedShapeRotation != blockRotation) {
            cachedShape = computeShape();
            cachedShapeRotation = blockRotation;
        }
        return cachedShape;
    }

    /** Builds the union of the occupied cells' shapes at the current layout rotation. */
    private VoxelShape computeShape() {
        VoxelShape shape = Shapes.empty();
        for (int i = 0; i < items.getSlots(); i++) {
            if (isOccupied(i)) {
                shape = Shapes.joinUnoptimized(shape, cellShape(i), BooleanOp.OR);
            }
        }
        return shape.optimize();
    }

    /**
     * Mutable block-local storage; indices exclude all other blocks in the run.
     *
     * @return this block's own slots
     */
    public final StackItemStorage getItems() {
        return items;
    }

    /**
     * The block's layout rotation in the grid's counterclockwise quarter turns, read from its
     * horizontal facing so structure rotation and mirroring turn the layout with the block.
     *
     * @return the rotation, 0 to 3; 0 for a block without a facing
     */
    public final int getRotation() {
        BlockState state = getBlockState();
        return state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                ? rotationOf(state.getValue(BlockStateProperties.HORIZONTAL_FACING))
                : 0;
    }

    /**
     * Changes a server block's facing; the block-state update performs client synchronization. Only
     * Storage and Singles blocks, which have a facing, are rotated.
     *
     * @param rotation the new layout rotation in counterclockwise quarter turns; any integer,
     *     reduced modulo a full turn
     */
    // Block states are canonical instances, so identity means setValue left the facing unchanged.
    // Rotation gestures act on a placed server block, whose level is set.
    @SuppressWarnings({"NullAway", "ReferenceEquality"})
    public final void setRotation(int rotation) {
        BlockState state = getBlockState();
        BlockState rotated =
                state.setValue(BlockStateProperties.HORIZONTAL_FACING, facingOf(rotation));
        if (state == rotated) {
            return;
        }
        if (level.setBlock(getBlockPos(), rotated, Block.UPDATE_ALL)) {
            markDataChanged();
        }
    }

    /** Maps the grid's counterclockwise quarter turns to a horizontal facing. */
    private static Direction facingOf(int rotation) {
        return switch (Math.floorMod(rotation, CubeGrid.ROTATIONS)) {
            case 1 -> Direction.WEST;
            case 2 -> Direction.SOUTH;
            case 3 -> Direction.EAST;
            default -> Direction.NORTH;
        };
    }

    /** Inverse of {@link #facingOf(int)}. */
    private static int rotationOf(Direction facing) {
        return switch (facing) {
            case WEST -> 1;
            case SOUTH -> 2;
            case EAST -> 3;
            default -> 0;
        };
    }

    /** Immediately synchronizes this entity's local contents and presentation. */
    // Edits synchronize a placed block, whose level is set.
    @SuppressWarnings("NullAway")
    public final void syncToClients() {
        BlockState state = getBlockState();
        level.sendBlockUpdated(getBlockPos(), state, state, Block.UPDATE_ALL);
    }

    /**
     * Marks this entity's data for saving. Unlike {@link #setChanged()}, this does not notify the
     * comparators beside the block: a comparator reads the whole run, and {@link
     * StackRun#publishComparatorSignal} notifies every block's comparators once the run's signal
     * changes.
     */
    protected final void markDataChanged() {
        if (level != null) {
            level.blockEntityChanged(getBlockPos());
        }
    }

    /** Records a comparator publication, returning whether neighbors need notification. */
    final boolean exchangePublishedSignal(int signal) {
        if (publishedSignal == signal) {
            return false;
        }
        publishedSignal = signal;
        return true;
    }

    /** Begins a nesting-safe batch; each call must pair with an end method. */
    final void beginBatch() {
        if (batchDepth++ == 0) {
            batchTouched = false;
        }
    }

    /** Ends a batch and schedules publication only when the outer touched batch ends. */
    final void endBatch() {
        if (--batchDepth == 0 && batchTouched) {
            batchTouched = false;
            schedulePublish();
        }
    }

    /** Ends a batch inside settlement, leaving publication to the active settlement pass. */
    final void endBatchWithinSettle() {
        if (--batchDepth == 0 && batchTouched) {
            batchTouched = false;
            publishPending = true;
        }
    }

    /**
     * Whether a local mutation batch is active.
     *
     * @return true while at least one batch is open
     */
    protected final boolean isBatching() {
        return batchDepth > 0;
    }

    /** Marks local publication pending and coalesces a server tick on the run's base. */
    protected final void schedulePublish() {
        if (!(level instanceof ServerLevel)) {
            return;
        }
        publishPending = true;
        StackRun<?> run = itemRun();
        if (run != null) {
            run.markDirty();
        }
    }

    /** Publishes pending contents and light; returns whether any work was owed. */
    final boolean publishIfPending(ServerLevel currentLevel) {
        if (!publishPending) {
            return false;
        }
        publishPending = false;
        syncToClients();
        int light = ItemOps.calculateLightLevelFromItems(items);
        BlockState state = getBlockState();
        if (state.getValue(StackBlock.LIGHT_LEVEL) != light) {
            // Clients only, as vanilla's redstone lamp does: neighbor and comparator updates would
            // tell nothing new, since a comparator reads the run and hears of a change in its
            // signal from StackRun.publishComparatorSignal. Shape updates and lighting still run.
            currentLevel.setBlock(
                    getBlockPos(),
                    state.setValue(StackBlock.LIGHT_LEVEL, light),
                    Block.UPDATE_CLIENTS);
        }
        return true;
    }

    /**
     * The box Forge's renderer culls this block entity by: the block's unit cube, which holds every
     * cell the renderers draw. This overrides Forge's {@code IForgeBlockEntity} default, which asks
     * the block's collision shape every frame (a dynamic shape for Singles and Bar) and gives an
     * empty block an infinite box. Fabric never calls it.
     *
     * @return the block's unit cube in world coordinates
     */
    public AABB getRenderBoundingBox() {
        return renderBounds;
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        reportSavedItems();
    }

    /** Reports set-aside items only after server attachment supplies a dimension. */
    private void reportSavedItems() {
        if (pendingLoadResult == null || level == null) {
            return;
        }
        if (level instanceof ServerLevel serverLevel) {
            ServerLifecycle.reportSavedItems(
                    serverLevel, getBlockPos(), pendingLoadResult, items.setAsideIds());
        }
        pendingLoadResult = null;
    }

    /**
     * Reads a disk save, or on the client an update tag. Every loader's chunk and block-entity
     * update path on the client reaches this method with the client level already attached.
     */
    @Override
    public final void load(CompoundTag tag) {
        if (level != null && level.isClientSide) {
            loadClientUpdate(tag);
            return;
        }
        super.load(tag);
        pendingLoadResult = null;
        if (tag.contains(StackItemStorage.TAG_ITEMS)) {
            pendingLoadResult =
                    items.deserializeNBT(
                            tag.getCompound(StackItemStorage.TAG_ITEMS),
                            this instanceof StorageStackBE);
            reportSavedItems();
        }
        loadStackData(tag);
        refreshComparatorContribution();
        cachedShape = null;
        invalidateRunCache();
    }

    /**
     * Applies a server update only with the current data version, a well-formed inventory without
     * recovery data, and valid subtype metadata. Unrelated keys are ignored; a rejected tag changes
     * nothing, and the first rejection on a connection is logged with its location and reason.
     *
     * @param tag the update tag from the server
     * @return whether the update was applied
     */
    public final boolean loadClientUpdate(CompoundTag tag) {
        if (!tag.contains(TAG_DATA_VERSION, Tag.TAG_INT)
                || tag.getInt(TAG_DATA_VERSION)
                        != SharedConstants.getCurrentVersion().getDataVersion().getVersion()) {
            return rejectClientUpdate("missing or mismatched data version");
        }
        if (!tag.contains(StackItemStorage.TAG_ITEMS, Tag.TAG_COMPOUND)) {
            return rejectClientUpdate("missing or malformed inventory");
        }
        if (!isValidClientStackData(tag)) {
            return rejectClientUpdate("invalid stack metadata");
        }
        if (!items.deserializeClientUpdate(tag.getCompound(StackItemStorage.TAG_ITEMS))) {
            return rejectClientUpdate("invalid inventory");
        }
        loadStackData(tag);
        cachedShape = null;
        renderCache = null;
        return true;
    }

    /** Logs the first rejected client update of this connection; always returns false. */
    private boolean rejectClientUpdate(String reason) {
        if (level != null && level.isClientSide && !reportedClientUpdateRejection) {
            reportedClientUpdateRejection = true;
            SomeStacksCommon.LOGGER.warn(
                    "Rejected Some Stacks client update in {} at {} ({}): {}",
                    level.dimension().location(),
                    getBlockPos().toShortString(),
                    getBlockState().getBlock(),
                    reason);
        }
        return false;
    }

    /**
     * Starts a new client connection's rejection report, so the next rejected update is logged
     * again. Called when the client leaves a server; no block positions are retained.
     */
    public static void resetClientUpdateDiagnostic() {
        reportedClientUpdateRejection = false;
    }

    /**
     * The client renderer's prepared presentation of the current contents, or null before one is
     * prepared. An accepted client update discards it.
     *
     * @return the prepared presentation, or null when none is held
     */
    @Nullable
    public final Object renderCache() {
        return renderCache;
    }

    /**
     * Stores the client renderer's prepared presentation of the current contents; the next accepted
     * client update discards it.
     *
     * @param cache the prepared presentation, or null to discard it
     */
    public final void setRenderCache(@Nullable Object cache) {
        renderCache = cache;
    }

    @Override
    protected final void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        NbtUtils.addCurrentDataVersion(tag);
        tag.put(StackItemStorage.TAG_ITEMS, items.serializeNBT());
        saveStackData(tag);
    }

    @Override
    public final ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /**
     * The client's copy of this block: the data version, the items as {@link
     * StackItemStorage#serializeClientUpdate()} writes them, and the subtype data without its
     * server-only fields. It is built from those parts rather than from a full save, so nothing a
     * client discards is copied first.
     */
    @Override
    public final CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        NbtUtils.addCurrentDataVersion(tag);
        tag.put(StackItemStorage.TAG_ITEMS, items.serializeClientUpdate());
        saveStackData(tag);
        stripServerOnlyUpdateData(tag);
        return tag;
    }
}
