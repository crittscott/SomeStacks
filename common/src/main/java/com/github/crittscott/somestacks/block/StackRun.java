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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

import javax.annotation.Nullable;

/**
 * Mechanics shared by every maximal vertical run of one stack type, including the gate on growing
 * one block taller, the automation edit guard, and the one-item-per-position insertion Singles and
 * Bar columns use. Concrete runs retain their distinct extraction, settlement, and collapse rules;
 * a Storage pile also has its own insertion.
 *
 * <p>A run lives at most one tick: block entities cache it for the current tick, and every
 * structural edit replaces it. A growth placement refused to automation is remembered for the tick
 * on the run's base block entity.
 *
 * @param <BE> the block entity type of this run's stack type
 */
public abstract class StackRun<BE extends StackBlockEntity> {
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
     * shape unobstructed. Refusing rather than choosing another position is what keeps a slot index
     * meaning one place, and no insertion can leave an item hanging in the air.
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
        if (stack.isEmpty()
                || !type.admits(stack, null)
                || flatSlot < 0
                || flatSlot >= advertisedSlots()) {
            return 0;
        }
        int slot = localSlot(flatSlot);
        if (flatSlot < totalSlots()) {
            if (!blockOf(flatSlot).canDepositAt(slot)) {
                return 0;
            }
        } else {
            BlockPos above = topPos().above();
            VoxelShape shape = block().freshCellShape(level, above, slot);
            if (shape == null
                    || !automationMayGrow()
                    || !WorldEdits.isUnobstructed(level, above, shape)) {
                return 0;
            }
            if (!simulate && growOnTop(null, block().placementState(level, above), shape) == null) {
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
     * Invalidates every cached run a structural change at {@code pos} could have altered.
     *
     * @param <BE> the run's block entity type
     * @param level the level the change happened in
     * @param pos the position that gained or lost a block
     * @param blockEntityClass the block entity class that identifies the run's blocks
     */
    protected static <BE extends StackBlockEntity> void invalidateAround(
            Level level, BlockPos pos, Class<BE> blockEntityClass) {
        invalidateRun(level, pos, Direction.UP, blockEntityClass);
        invalidateRun(level, pos.above(), Direction.UP, blockEntityClass);
        invalidateRun(level, pos.below(), Direction.DOWN, blockEntityClass);
    }

    // isInstance has accepted candidate, so cast returns it rather than null.
    @SuppressWarnings("NullAway")
    private static <BE extends StackBlockEntity> void invalidateRun(
            Level level, BlockPos from, Direction direction, Class<BE> blockEntityClass) {
        BlockPos current = from;
        BlockEntity candidate = level.getBlockEntity(current);
        while (blockEntityClass.isInstance(candidate)) {
            blockEntityClass.cast(candidate).invalidateRunCache();
            current = current.relative(direction);
            candidate = level.getBlockEntity(current);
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
     * @return {@link #totalSlots()}, plus one block's slots while the run is below the limit
     */
    public final int advertisedSlots() {
        int levels = isBelowMaximumHeight() ? blocks.size() + 1 : blocks.size();
        return slotsPerBlock * levels;
    }

    /**
     * Whether the run may grow one block taller as far as anything without side effects can tell:
     * the height limit, the type's enablement, and {@link WorldEdits#mayPlace} for the space above,
     * checked against {@code actor} or, when null, the automation identity. Spawn protection
     * exempts operators, so the answer depends on who grows the run.
     *
     * <p>This covers every growth check except a loader place-event veto. On Forge, where no
     * side-effect-free placement query exists, a claim refuses only when the placement itself fires
     * the event, so a simulation can promise growth the commit is then refused.
     *
     * @param actor the player who would grow the run, or null for automation
     * @return whether nothing checkable forbids placing a block on top of the run
     */
    protected final boolean canGrowSpace(@Nullable ServerPlayer actor) {
        return mayGrowTaller()
                && WorldEdits.mayPlace(actor, level, topPos().above(), Direction.DOWN);
    }

    /**
     * Whether automation may grow this run, shared by simulation and commit: {@link
     * #automationGrowthVerdict()} asked afresh, unless a growth placement was already refused to
     * automation above this run in the current tick, after every side-effect-free check passed,
     * which on Forge is how a claim's place-event veto shows itself. That refusal holds for the
     * rest of the tick, so the headroom positions offered after it do not each place and roll back
     * a block again; growth resumes on a later tick at most one tick late. Asking afresh otherwise
     * keeps a policy, border, or protection change within the tick from leaving a stale answer.
     *
     * @return whether automation may try to grow the run now
     */
    protected final boolean automationMayGrow() {
        return blocks.get(0).automationGrowthRefusedTick != level.getGameTime()
                && automationGrowthVerdict();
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
     *     placement {@link #automationMayGrow()} then remembers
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
                blocks.get(0).automationGrowthRefusedTick = level.getGameTime();
            }
            return null;
        }
        @SuppressWarnings("unchecked") // placeChecked put this run's block type there.
        BE grown = (BE) level.getBlockEntity(above);
        blocks.add(grown);
        blocks.get(0).automationGrowthRefusedTick = Long.MIN_VALUE;
        return grown;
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

    /**
     * Vanilla-style run-wide comparator strength: zero when empty, otherwise floor(fill * 14) + 1.
     *
     * @return the signal strength, 0 to 15
     */
    public final int comparatorSignal() {
        double fill = fillLevel();
        return fill > 0.0 ? Mth.floor(fill * 14.0) + 1 : 0;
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
