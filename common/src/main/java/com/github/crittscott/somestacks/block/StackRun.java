package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.server.WorldEdits;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.StackItemStorage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Predicate;

import javax.annotation.Nullable;

/**
 * Mechanics shared by every maximal vertical run of one stack type, including the gate on growing
 * one block taller, the automation edit guard, and the one-item-per-position insertion Singles and
 * Bar columns use. Concrete runs retain their distinct extraction, settlement, and collapse rules;
 * a Storage pile also has its own insertion.
 *
 * <p>A run lives at most one tick: block entities cache it for the current tick, and every
 * structural edit replaces it. Automation's growth refusals outlive it on the run's base block
 * entity: a refused growth check for the rest of the tick, a refused growth placement for {@link
 * #AUTOMATION_GROWTH_RETRY_TICKS}.
 *
 * @param <BE> the block entity type of this run's stack type
 */
public abstract class StackRun<BE extends StackBlockEntity> {
    /**
     * How long automation is refused growth after a growth placement was refused to it, in ticks.
     * Claims announce no change, so the refusal is asked again after this wait rather than on every
     * tick a hopper retries.
     */
    public static final int AUTOMATION_GROWTH_RETRY_TICKS = 20;

    /** Whether an automation edit is running; see {@link #beginAutomationEdit()}. */
    private static boolean automationEditInProgress;

    /** The server level the run was resolved in. */
    protected final ServerLevel level;

    /**
     * The run's block entities from bottom to top. Growth appends to it and Storage settlement may
     * trim it, so a run can end up empty.
     */
    protected final List<BE> blocks;

    private final int slotsPerBlock;
    private final BlockType type;
    private int growthQueryDepth;
    @Nullable private Boolean queriedGrowthPermission;

    /** Whether the space above the top block is inside build height and replaceable, once read. */
    @Nullable private Boolean spaceAboveOpen;

    /**
     * One bulk automation capacity query, opened by {@link #growthQuery()}. While any is open, the
     * automation identity's placement permission for the space above the run is asked once and
     * shared; closing the outermost one forgets the answer.
     */
    public final class GrowthQuery implements AutoCloseable {
        private GrowthQuery() {
            growthQueryDepth++;
        }

        @Override
        public void close() {
            if (--growthQueryDepth == 0) {
                queriedGrowthPermission = null;
            }
        }
    }

    /**
     * Opens a bulk capacity query: a loader adapter that offers one resource to every advertised
     * position, headroom included, wraps the sweep in this so the side-effect-free automation
     * placement permission is asked once rather than for every headroom position. Height,
     * enablement, and obstruction are still read at each position, build height and replaceability
     * once per run, and a commit's placement is still checked afresh.
     *
     * @return the query scope, to close when the bulk operation ends, typically through
     *     try-with-resources
     */
    public final GrowthQuery growthQuery() {
        return new GrowthQuery();
    }

    /**
     * Creates a server-only run over a nonempty bottom-to-top list of same-type block entities.
     * Storage settlement can trim this list to empty; publication and scheduling then do nothing.
     *
     * @param level the server level the run is in
     * @param blocks the run's block entities from bottom to top; the run keeps and edits this list
     * @param slotsPerBlock the number of local slots in each block
     * @param type the stack type of every block in the run
     */
    protected StackRun(ServerLevel level, List<BE> blocks, int slotsPerBlock, BlockType type) {
        this.level = level;
        this.blocks = blocks;
        this.slotsPerBlock = slotsPerBlock;
        this.type = type;
    }

    /**
     * Claims the server-wide automation edit guard on the server thread.
     *
     * <p>A run's item handler is not only a bag: an insertion can place a block on top of the run
     * and an extraction can take blocks off it. Those world edits notify neighbors, and a neighbor
     * woken in the middle of the call can reach straight back into the same run's handler — while a
     * batch is open, while the run's block list is being appended to, and while a block whose
     * capability the outer caller is holding is being invalidated. No ordinary inventory does this,
     * so no caller is written to survive it.
     *
     * <p>The inner call is refused instead: an insertion keeps its stack and an extraction yields
     * nothing, both standard failure results for automation. The run remains in the state the outer
     * call is building. Forge's explicit simulations remain available because they do not touch the
     * world; Fabric offers are refused because their transaction does not reveal whether it will
     * commit. One flag serves the whole server: every path through it is a world mutation and
     * therefore runs on the server thread.
     *
     * @return false if another edit owns the guard; on true, the caller must call {@link
     *     #endAutomationEdit()} in a finally block after its edit
     */
    public static boolean beginAutomationEdit() {
        if (automationEditInProgress) {
            return false;
        }
        automationEditInProgress = true;
        return true;
    }

    /**
     * Releases the guard after this caller's successful {@link #beginAutomationEdit()}. Call on the
     * server thread in a finally block; a caller whose begin failed must not release another
     * caller's guard.
     */
    public static void endAutomationEdit() {
        automationEditInProgress = false;
    }

    /**
     * Reports whether an automation edit owns the server-wide guard. Use only on the server thread.
     *
     * @return true between a successful {@link #beginAutomationEdit()} and its release
     */
    public static boolean isAutomationEditInProgress() {
        return automationEditInProgress;
    }

    /**
     * Extracts from a position, applying structural gravity/backfill only when not simulated.
     *
     * @param slot the flat position across the run
     * @param amount the most items to take; a structural run takes at most one
     * @param simulate when true, reports what would be taken without changing anything
     * @return the items taken, or that would be taken when simulating; empty when none
     */
    public abstract ItemStack extract(int slot, int amount, boolean simulate);

    /**
     * Inserts one item into only the named position, leaving the caller's stack unchanged, or
     * reports without mutation whether it would when simulated. The position must be empty and
     * supported ({@link StackBlockEntity#canDepositAt}); a position in the advertised headroom must
     * also be supported in the block growth would put there ({@link StackBlock#freshCellShape}),
     * which automation must be allowed to grow ({@link #automationMayGrow()}) with that cell's
     * shape unobstructed, and a simulation there must pass {@link #automationGrowthTrial()}.
     * Refusing rather than choosing another position is what keeps a slot index meaning one place,
     * and no insertion can leave an item hanging in the air.
     *
     * <p>A commit that grows the run places the block through {@link WorldEdits#placeChecked},
     * which validates the placement afresh. A Storage pile overrides this with its own insertion.
     *
     * @param flatSlot the advertised flat position across the run, headroom included
     * @param stack the stack offered; not changed
     * @param simulate when true, checks without storing or growing
     * @return the accepted item count, or the count currently acceptable when simulating; zero on
     *     refusal
     */
    public int insertAt(int flatSlot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty() || flatSlot < 0 || flatSlot >= advertisedSlots()) {
            return 0;
        }
        int slot = localSlot(flatSlot);
        // Admission does not depend on the position: it follows the cheaper occupancy and support
        // test of a stored position, and precedes the costlier growth checks of a headroom one.
        if (flatSlot < totalSlots()) {
            if (!blockOf(flatSlot).canDepositAt(slot) || !type.admits(stack, null)) {
                return 0;
            }
        } else {
            if (!type.admits(stack, null) || !automationMayGrow()) {
                return 0;
            }
            BlockPos above = topPos().above();
            VoxelShape shape = block().freshCellShape(level, above, slot);
            if (shape == null || !WorldEdits.isUnobstructed(level, above, shape)) {
                return 0;
            }
            if (simulate) {
                return automationGrowthTrial() ? 1 : 0;
            }
            if (growOnTop(null, growthState(above), shape) == null) {
                return 0;
            }
        }
        if (simulate) {
            return 1;
        }
        return handlerOf(flatSlot).insertItem(slot, stack.copyWithCount(1)).isEmpty() ? 1 : 0;
    }

    /** Shares a fully resolved run among its members for the current tick. */
    protected final void cacheOnBlocks() {
        long tick = level.getGameTime();
        for (BE blockEntity : blocks) {
            blockEntity.cacheRun(this, tick);
        }
    }

    /**
     * Walks the maximal run containing {@code pos}, from its bottom block upward.
     *
     * @param <BE> the run's block entity type
     * @param level the level to walk
     * @param pos a position in the run
     * @param blockEntityClass the block entity class that identifies the run's blocks
     * @return a new mutable list of the run's block entities from bottom to top, empty when {@code
     *     pos} holds none
     */
    protected static <BE extends StackBlockEntity> List<BE> resolveBlocks(
            ServerLevel level, BlockPos pos, Class<BE> blockEntityClass) {
        BlockPos base = pos;
        while (blockEntityClass.isInstance(level.getBlockEntity(base.below()))) {
            base = base.below();
        }

        List<BE> blocks = new ArrayList<>();
        BlockPos current = base;
        BlockEntity candidate = level.getBlockEntity(current);
        while (blockEntityClass.isInstance(candidate)) {
            blocks.add(blockEntityClass.cast(candidate));
            current = current.above();
            candidate = level.getBlockEntity(current);
        }
        return blocks;
    }

    /**
     * Drops the cached run held by every block a change at {@code pos} could have altered: the run
     * {@code pos} belongs to when it still holds {@code block}, and the runs above and below it.
     *
     * <p>The cache expires on its own at the end of the tick, which covers anything that edits the
     * world without telling us. This is what covers the same tick, and the block's own place and
     * remove hooks are where every structural change passes, including the growth and trimming the
     * runs do themselves.
     *
     * @param level the level the change happened in
     * @param pos the position that gained or lost a block
     * @param block the stack block whose runs are affected
     */
    static void invalidateAround(Level level, BlockPos pos, Block block) {
        invalidateRun(level, pos, Direction.UP, block);
        invalidateRun(level, pos.above(), Direction.UP, block);
        invalidateRun(level, pos.below(), Direction.DOWN, block);
    }

    private static void invalidateRun(
            Level level, BlockPos from, Direction direction, Block block) {
        BlockPos current = from;
        while (level.getBlockState(current).is(block)
                && level.getBlockEntity(current) instanceof StackBlockEntity member) {
            member.invalidateRunCache();
            current = current.relative(direction);
        }
    }

    /**
     * Resolves and schedules a run's deferred pass; a null resolution, including client use, does
     * nothing.
     *
     * @param <R> the run type
     * @param level the level to look in
     * @param pos a position in the run
     * @param resolver finds the run at a position, or null
     */
    protected static <R extends StackRun<?>> void markDirtyAt(
            Level level, BlockPos pos, BiFunction<Level, BlockPos, R> resolver) {
        R run = resolver.apply(level, pos);
        if (run != null) {
            run.markDirty();
        }
    }

    /**
     * Publishes comparator changes for runs at and beside a structural edit after cache
     * invalidation. Null resolutions are ignored; this does not publish inventories or settle
     * Storage.
     *
     * @param <R> the run type
     * @param level the level the edit happened in
     * @param pos the position that gained or lost a block
     * @param resolver finds the run at a position, or null
     */
    protected static <R extends StackRun<?>> void publishAround(
            Level level, BlockPos pos, BiFunction<Level, BlockPos, R> resolver) {
        publishAt(level, pos, resolver);
        publishAt(level, pos.below(), resolver);
        publishAt(level, pos.above(), resolver);
    }

    private static <R extends StackRun<?>> void publishAt(
            Level level, BlockPos pos, BiFunction<Level, BlockPos, R> resolver) {
        R run = resolver.apply(level, pos);
        if (run != null) {
            run.publishComparatorSignal();
        }
    }

    /**
     * Whether a block of {@code type} may be created at {@code pos}: the contiguous column it would
     * form, counting the runs both below and above it, must fit the configured maximum. Testing the
     * whole resulting column rather than one neighboring run is what stops a block placed into the
     * gap between two runs from joining them into an over-tall one.
     *
     * @param level the level to check
     * @param pos the position the new block would occupy
     * @param type the stack type of the new block
     * @return whether the resulting column is no taller than the configured maximum pile height
     */
    public static boolean columnHasRoomFor(Level level, BlockPos pos, BlockType type) {
        return 1
                        + runLength(level, pos, Direction.DOWN, type)
                        + runLength(level, pos, Direction.UP, type)
                <= ServerConfig.settings().maxPileHeight();
    }

    private static int runLength(Level level, BlockPos from, Direction direction, BlockType type) {
        int length = 0;
        BlockPos current = from.relative(direction);
        while (level.getBlockState(current).is(type.getBlock())) {
            length++;
            current = current.relative(direction);
        }
        return length;
    }

    /**
     * The run's bottom block entity, which owns the loader's shared automation state, so an adapter
     * reaches it without another world lookup.
     *
     * @return the base block entity
     */
    public final BE baseBlockEntity() {
        return blocks.get(0);
    }

    /**
     * Bottom block position of this resolved run.
     *
     * @return the base block's position
     */
    public final BlockPos basePos() {
        return blocks.get(0).getBlockPos();
    }

    /**
     * Top existing block position, excluding advertised headroom.
     *
     * @return the top block's position
     */
    protected final BlockPos topPos() {
        return blocks.get(blocks.size() - 1).getBlockPos();
    }

    /**
     * Number of existing blocks in this resolved run.
     *
     * @return the run's height in blocks
     */
    public final int height() {
        return blocks.size();
    }

    /**
     * Existing slot count; valid stored flat slots satisfy {@code 0 <= slot < totalSlots()}.
     *
     * @return the height times the slots per block
     */
    public final int totalSlots() {
        return blocks.size() * slotsPerBlock;
    }

    /**
     * Positions visible to automation, including one block of headroom below the height limit.
     *
     * @return {@link #totalSlots()}, plus one block's slots while the run could grow into the space
     *     above it: below the height limit, its type enabled, and that space inside build height
     *     and replaceable
     */
    public final int advertisedSlots() {
        int levels = headroomUsable() ? blocks.size() + 1 : blocks.size();
        return slotsPerBlock * levels;
    }

    /**
     * The checks on growing one block taller that depend on neither the actor nor anything that
     * needs an entity or permission query: the height limit, the type's enablement, build height,
     * and replaceability of the space above. The space above is read once per run, for the slot
     * count automation is shown: a run lives at most one tick, and its own growth and trimming
     * forget the answer. A stale answer only misstates that count; {@link #canGrowSpace} reads the
     * space afresh before any growth is promised.
     */
    private boolean headroomUsable() {
        if (blocks.isEmpty() || !mayGrowTaller()) {
            return false;
        }
        Boolean open = spaceAboveOpen;
        if (open == null) {
            BlockPos above = topPos().above();
            open = !level.isOutsideBuildHeight(above) && level.getBlockState(above).canBeReplaced();
            spaceAboveOpen = open;
        }
        return open;
    }

    /**
     * Whether the run may grow one block taller as far as anything without side effects can tell:
     * the height limit, the type's enablement, and {@link WorldEdits#mayPlace} for the space above,
     * checked against {@code actor} or, when null, the automation identity. Spawn protection
     * exempts operators, so the answer depends on who grows the run.
     *
     * <p>This covers every growth check except a loader place-event veto. On Forge, where no
     * side-effect-free placement query exists, a claim refuses only when the placement itself fires
     * the event, which {@link #automationGrowthTrial()} asks.
     *
     * <p>A player's permission is always asked afresh; the automation identity's is shared within
     * one {@link #growthQuery()}.
     *
     * @param actor the player who would grow the run, or null for automation
     * @return whether nothing checkable forbids placing a block on top of the run
     */
    protected final boolean canGrowSpace(@Nullable ServerPlayer actor) {
        if (blocks.isEmpty() || !mayGrowTaller()) {
            return false;
        }
        BlockPos above = topPos().above();
        // Build height and replaceability are part of mayPlace too; they are tested here, before
        // the shared automation answer, because that answer outlives a change of top block. They
        // are read afresh rather than from headroomUsable's memo, because a block placed above
        // within the tick must refuse growth the memo still advertises.
        if (level.isOutsideBuildHeight(above) || !level.getBlockState(above).canBeReplaced()) {
            return false;
        }
        Boolean shared = queriedGrowthPermission;
        if (actor == null && growthQueryDepth > 0 && shared != null) {
            return shared;
        }
        boolean allowed = WorldEdits.mayPlace(actor, level, above, Direction.DOWN);
        if (actor == null && growthQueryDepth > 0) {
            queriedGrowthPermission = allowed;
        }
        return allowed;
    }

    /**
     * Whether automation may grow this run as far as the checks without side effects can tell,
     * shared by simulation and commit and by the loader adapters' sweeps: false while a refusal
     * recorded on the base block entity holds, otherwise {@link #automationGrowthVerdict()}. A
     * refused verdict is recorded for the rest of the tick, so the headroom positions offered after
     * it, which would all get the same answer, cost only this test; growth resumes at most one tick
     * after the obstacle goes. A refused growth placement records a longer refusal; see {@link
     * #growOnTop}.
     *
     * @return whether automation may try to grow the run now
     */
    public final boolean automationMayGrow() {
        BE base = blocks.get(0);
        long now = level.getGameTime();
        if (now < base.automationGrowthRetryTick) {
            return false;
        }
        if (!automationGrowthVerdict()) {
            base.automationGrowthRetryTick = now + 1;
            return false;
        }
        return true;
    }

    /**
     * Whether the loader's placement event allows automation's growth, asked as the last check of a
     * simulation that would otherwise promise growth, after {@link #automationMayGrow()} and every
     * per-position check. A refusal is recorded on the base block entity for {@link
     * #AUTOMATION_GROWTH_RETRY_TICKS}; an allowance, for the rest of the tick at the current
     * headroom, so the commit that follows a simulation is not tried twice.
     *
     * <p>On Forge, claim mods answer only through the placement event, so this places the block,
     * posts the event, and undoes the placement ({@link WorldEdits#automationPlacementTrial}): a
     * simulation must learn the answer, because Forge's hopper discards what a commit into a slot
     * that reads empty hands back, and a claim refusing only at commit would delete the item.
     *
     * @return whether the placement event allows the growth
     */
    protected final boolean automationGrowthTrial() {
        BE base = blocks.get(0);
        long now = level.getGameTime();
        if (base.automationGrowthTrialTick == now) {
            return true;
        }
        BlockPos above = topPos().above();
        if (!WorldEdits.automationPlacementTrial(level, above, growthState(above))) {
            base.automationGrowthRetryTick = now + AUTOMATION_GROWTH_RETRY_TICKS;
            return false;
        }
        base.automationGrowthTrialTick = now;
        return true;
    }

    /**
     * The block state growth places above the run, for its trial and its commit alike.
     *
     * @param above the position above the run's top block
     * @return the state to place there
     */
    protected BlockState growthState(BlockPos above) {
        return block().placementState(level, above);
    }

    /**
     * The side-effect-free automation growth check: {@link #canGrowSpace} for the automation
     * identity. A type whose grown block's collision does not depend on the position it is grown
     * for adds its obstruction test.
     *
     * @return whether every side-effect-free growth check passes for automation
     */
    protected boolean automationGrowthVerdict() {
        return canGrowSpace(null);
    }

    /**
     * Places {@code state} on top of the run through {@link WorldEdits#placeChecked}, which applies
     * the placement gate and obstruction by {@code finalCollision}, and adds the new block entity
     * to the run.
     *
     * @param actor the player responsible for the new block, or null for automation, whose refused
     *     placement {@link #automationMayGrow()} then refuses for {@link
     *     #AUTOMATION_GROWTH_RETRY_TICKS}
     * @param state the block state to place
     * @param finalCollision the collision shape the new block will have once filled, in block-local
     *     coordinates, used for the obstruction check
     * @return the new top block entity, or null when the placement was refused
     */
    @Nullable
    protected final BE growOnTop(
            @Nullable ServerPlayer actor, BlockState state, VoxelShape finalCollision) {
        BlockPos above = topPos().above();
        if (!mayGrowTaller()) {
            return null;
        }
        if (!WorldEdits.placeChecked(actor, level, above, state, Direction.DOWN, finalCollision)) {
            if (actor == null) {
                blocks.get(0).automationGrowthRetryTick =
                        level.getGameTime() + AUTOMATION_GROWTH_RETRY_TICKS;
            }
            return null;
        }
        @SuppressWarnings("unchecked") // placeChecked put this run's block type there.
        BE grown = (BE) level.getBlockEntity(above);
        blocks.add(grown);
        spaceAboveOpen = null;
        BE base = blocks.get(0);
        base.automationGrowthRetryTick = Long.MIN_VALUE;
        // A trial allowed the position just filled; the new headroom has not been asked about.
        base.automationGrowthTrialTick = Long.MIN_VALUE;
        return grown;
    }

    /**
     * Removes empty blocks from the top of the run, stopping at the first block that still holds
     * something or that {@code keep} retains. Protection can refuse a removal, and the walk stops
     * there rather than skipping past it: the run keeps every block from the refused one down, so
     * what it holds is what stands.
     *
     * @param actor the player responsible for the removals, or null for automation
     * @param keep which empty blocks must stay; the walk stops at the first one
     */
    protected final void trimEmptyTop(@Nullable ServerPlayer actor, Predicate<BE> keep) {
        int remaining = blocks.size();
        while (remaining > 0) {
            BE top = blocks.get(remaining - 1);
            if (!top.isEmpty()
                    || keep.test(top)
                    || !WorldEdits.removeChecked(actor, level, top.getBlockPos())) {
                break;
            }
            remaining--;
        }
        if (remaining < blocks.size()) {
            blocks.subList(remaining, blocks.size()).clear();
            spaceAboveOpen = null;
        }
    }

    /**
     * The block this run's type places.
     *
     * @return the registered stack block of this run's type
     */
    protected final StackBlock block() {
        return (StackBlock) type.getBlock();
    }

    private boolean isBelowMaximumHeight() {
        return blocks.size() < ServerConfig.settings().maxPileHeight();
    }

    private boolean mayGrowTaller() {
        return isBelowMaximumHeight() && type.isEnabled();
    }

    /**
     * Current contents, or empty for headroom and invalid positions.
     *
     * @param flatSlot the flat position across the run
     * @return the stored stack, which callers must not modify, or an empty stack
     */
    public final ItemStack getSlot(int flatSlot) {
        if (flatSlot < 0 || flatSlot >= totalSlots()) {
            return ItemStack.EMPTY;
        }
        return handlerOf(flatSlot).getStackInSlot(localSlot(flatSlot));
    }

    /**
     * Owning block for a validated stored flat slot; headroom and invalid indices are not accepted.
     *
     * @param flatSlot a stored flat position, from 0 below {@link #totalSlots()}
     * @return the block entity holding that position
     */
    protected final BE blockOf(int flatSlot) {
        return blocks.get(flatSlot / slotsPerBlock);
    }

    /**
     * Mutable local storage for a validated stored flat slot.
     *
     * @param flatSlot a stored flat position, from 0 below {@link #totalSlots()}
     * @return the owning block's own slots
     */
    protected final StackItemStorage handlerOf(int flatSlot) {
        return blockOf(flatSlot).getItems();
    }

    /**
     * Local index for an advertised run position, including headroom.
     *
     * @param flatSlot an advertised flat position
     * @return the slot index within the block that holds, or would hold, that position
     */
    protected final int localSlot(int flatSlot) {
        return flatSlot % slotsPerBlock;
    }

    /**
     * Whole-run fill computed from each block's maintained local contribution.
     *
     * @return the fill fraction from 0 to 1; 0 for a run with no blocks
     */
    public final double fillLevel() {
        double sum = 0.0;
        for (BE blockEntity : blocks) {
            sum += blockEntity.comparatorContribution();
        }
        return blocks.isEmpty() ? 0.0 : sum / totalSlots();
    }

    /** The strongest signal a comparator reads, from a completely full run. */
    private static final int MAX_COMPARATOR_SIGNAL = 15;

    /**
     * Vanilla-style run-wide comparator strength: zero when empty, otherwise one more than the fill
     * scaled onto the remaining {@code MAX_COMPARATOR_SIGNAL - 1} steps, rounded down.
     *
     * @return the signal strength, 0 to {@link #MAX_COMPARATOR_SIGNAL}
     */
    public final int comparatorSignal() {
        double fill = fillLevel();
        return fill > 0.0 ? Mth.floor(fill * (MAX_COMPARATOR_SIGNAL - 1)) + 1 : 0;
    }

    /**
     * Notifies every block's comparator neighbors only when the base's last published signal
     * changes.
     */
    final void publishComparatorSignal() {
        if (blocks.isEmpty()) {
            return;
        }
        int signal = comparatorSignal();
        if (!blocks.get(0).exchangePublishedSignal(signal)) {
            return;
        }
        for (BE blockEntity : blocks) {
            level.updateNeighbourForOutputSignal(blockEntity.getBlockPos(), type.getBlock());
        }
    }

    /**
     * Coalesces server changes into one next-tick pass on the base; no immediate publication
     * occurs.
     */
    public final void markDirty() {
        if (blocks.isEmpty()) {
            return;
        }
        BlockPos bottom = basePos();
        if (!level.getBlockTicks().hasScheduledTick(bottom, type.getBlock())) {
            level.scheduleTick(bottom, type.getBlock(), 1);
        }
    }

    /**
     * Publishes changed local contents and derived light, returning whether anything changed.
     *
     * @return whether any block had a publication pending
     */
    protected final boolean publishPendingBlocks() {
        boolean published = false;
        for (BE blockEntity : blocks) {
            published |= blockEntity.publishIfPending(level);
        }
        return published;
    }

    /** Publishes deferred local changes and then the run-wide comparator signal. */
    public final void publishPending() {
        if (publishPendingBlocks()) {
            publishComparatorSignal();
        }
    }
}
