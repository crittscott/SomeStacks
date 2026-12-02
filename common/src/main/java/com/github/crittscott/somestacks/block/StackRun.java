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
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Predicate;

import javax.annotation.Nullable;

/**
 * Mechanics shared by every maximal vertical run of one stack type, including the one gate on
 * growing a run one block taller. Concrete runs retain their distinct insertion, extraction,
 * settlement, and collapse rules, and what a grown block must hold clear.
 *
 * @param <BE> the block entity type of every member of this run
 */
public abstract class StackRun<BE extends StackBlockEntity> implements StackRunItemAccess {
    /** The server level holding this run. */
    protected final ServerLevel level;

    /**
     * The run's member block entities from bottom to top; growth appends and trimming removes from
     * the top.
     */
    protected final List<BE> blocks;

    private final Block block;
    private final int slotsPerBlock;
    private final BlockType type;
    private int growthQueryDepth;
    @Nullable private Boolean queriedGrowthPermission;

    /** One bulk capacity query; permission results never survive its outer call. */
    public final class GrowthQuery implements AutoCloseable {
        private GrowthQuery() {
            growthQueryDepth++;
        }

        @Override
        public void close() {
            if (--growthQueryDepth == 0) queriedGrowthPermission = null;
        }
    }

    /**
     * Coalesces automation permission queries without caching collision or staged support.
     *
     * @return a query scope to close when the bulk query ends; scopes may nest
     */
    public final GrowthQuery growthQuery() {
        return new GrowthQuery();
    }

    /**
     * Whether the run may grow one block taller as far as anything without side effects and
     * independent of the new block's shape can tell: the height limit, the type's enablement, build
     * height, replaceability, and {@link WorldEdits#mayPlace} for the space above, checked against
     * {@code actor} or, when null, the automation identity. Player authority is always queried
     * afresh; automation's is shared within one {@link GrowthQuery}.
     *
     * @param actor the player growing the run, or null for automation
     * @return whether every growth check passes for the space above the top block
     */
    protected final boolean canGrowBlock(@Nullable ServerPlayer actor) {
        if (!isBelowMaximumHeight() || !type.isEnabled()) return false;
        BlockPos above = topPos().above();
        // Build height and replaceability are part of mayPlace too; they are tested here, before
        // the shared automation answer, because that answer outlives a change of top block.
        if (level.isOutsideBuildHeight(above) || !level.getBlockState(above).canBeReplaced())
            return false;
        if (actor == null && growthQueryDepth > 0 && queriedGrowthPermission != null) {
            return queriedGrowthPermission;
        }
        boolean allowed = WorldEdits.mayPlace(actor, level, above, Direction.DOWN);
        if (actor == null && growthQueryDepth > 0) queriedGrowthPermission = allowed;
        return allowed;
    }

    /**
     * Creates a server-only run over a nonempty bottom-to-top list of same-type block entities.
     *
     * @param level the server level holding the run
     * @param blocks the run's members from bottom to top; the run keeps and mutates this list
     * @param slotsPerBlock the number of item slots each member block holds
     * @param type the stack type of every member
     */
    // cacheRun only stores this run in each member for reads after construction returns; it calls
    // nothing on the run.
    @SuppressWarnings("this-escape")
    protected StackRun(ServerLevel level, List<BE> blocks, int slotsPerBlock, BlockType type) {
        this.level = level;
        this.blocks = blocks;
        this.slotsPerBlock = slotsPerBlock;
        this.type = type;
        this.block = type.getBlock();
        for (BE member : blocks) {
            member.cacheRun(this, level.getGameTime());
        }
    }

    /**
     * Walks the maximal run containing {@code pos}, from its bottom block upward.
     *
     * @param <BE> the block entity type that makes up the run
     * @param level the level to walk
     * @param pos any position in the run
     * @param blockEntityClass the block entity class that counts as a member
     * @return the members from bottom to top; empty when {@code pos} holds no member
     */
    protected static <BE extends StackBlockEntity> List<BE> resolveBlocks(
            ServerLevel level, BlockPos pos, Class<BE> blockEntityClass) {
        BlockPos base = pos;
        while (blockEntityClass.isInstance(level.getBlockEntity(base.below()))) {
            base = base.below();
        }

        List<BE> blocks = new ArrayList<>();
        BlockPos current = base;
        while (blockEntityClass.isInstance(level.getBlockEntity(current))) {
            blocks.add(blockEntityClass.cast(level.getBlockEntity(current)));
            current = current.above();
        }
        return blocks;
    }

    /**
     * Invalidates every cached same-type run a structural change at the position could alter.
     *
     * @param level the level where the change happened
     * @param pos the position of the structural change
     * @param block the stack block whose runs are invalidated
     */
    protected static void invalidateAround(Level level, BlockPos pos, Block block) {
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
     * Installs checked headroom; subclasses retain collision rules and batching policy. Returns the
     * new top block entity, or null when placement is refused.
     *
     * @param actor the player growing the run, or null for automation
     * @param finalCollision the collision shape the new block will have once filled, which must be
     *     clear of obstructions
     * @param entityClass the block entity class of the run's members
     * @return the new top block entity, now appended to the run, or null when placement is refused
     */
    @Nullable
    protected final BE growBlock(
            @Nullable ServerPlayer actor, VoxelShape finalCollision, Class<BE> entityClass) {
        BlockPos above = topPos().above();
        if (!WorldEdits.placeChecked(
                actor,
                level,
                above,
                StackBlock.placementState(block, level, above),
                Direction.DOWN,
                finalCollision)) return null;
        BE grown = entityClass.cast(level.getBlockEntity(above));
        blocks.add(grown);
        return grown;
    }

    /**
     * Removes only empty top blocks, stopping at a kept block or a permission refusal.
     *
     * @param actor the player whose authority removes the blocks, or null for automation
     * @param keep tests an empty top block that must stay; trimming stops at the first such block
     */
    protected final void trimEmptyTop(@Nullable ServerPlayer actor, Predicate<BE> keep) {
        int remaining = blocks.size();
        while (remaining > 0) {
            BE top = blocks.get(remaining - 1);
            if (!top.isEmpty()
                    || keep.test(top)
                    || !WorldEdits.removeChecked(actor, level, top.getBlockPos())) break;
            remaining--;
        }
        blocks.subList(remaining, blocks.size()).clear();
    }

    /**
     * Resolves and schedules a run's deferred pass; a null resolution, including client use, does
     * nothing.
     *
     * @param <R> the run type the resolver returns
     * @param level the level holding the run
     * @param pos a position in the run
     * @param resolver resolves the run at a position, or returns null when there is none
     */
    protected static <R extends StackRunItemAccess> void markDirtyAt(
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
     * @param <R> the run type the resolver returns
     * @param level the level where the edit happened
     * @param pos the edited position; the runs at it and directly above and below are published
     * @param resolver resolves the run at a position, or returns null when there is none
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
     * @param level the level to test
     * @param pos the position where the block would be created
     * @param type the stack type of the block
     * @return whether the resulting column would be no taller than the configured maximum
     */
    public static boolean columnHasRoomFor(Level level, BlockPos pos, BlockType type) {
        Block block = type.getBlock();
        return 1
                        + runLength(level, pos, Direction.DOWN, block)
                        + runLength(level, pos, Direction.UP, block)
                <= ServerConfig.settings().maxPileHeight();
    }

    private static int runLength(Level level, BlockPos from, Direction direction, Block block) {
        int length = 0;
        BlockPos current = from.relative(direction);
        while (level.getBlockState(current).is(block)) {
            length++;
            current = current.relative(direction);
        }
        return length;
    }

    /**
     * The member that owns the loader's shared transaction journal.
     *
     * @return the bottom member of the run
     */
    public final BE baseBlockEntity() {
        return blocks.get(0);
    }

    /**
     * Bottom block position of this resolved run.
     *
     * @return the position of the bottom member
     */
    public final BlockPos basePos() {
        return blocks.get(0).getBlockPos();
    }

    /**
     * Top existing block position, excluding advertised headroom.
     *
     * @return the position of the top member
     */
    protected final BlockPos topPos() {
        return blocks.get(blocks.size() - 1).getBlockPos();
    }

    /**
     * Number of existing blocks in this resolved run.
     *
     * @return the member count
     */
    public final int height() {
        return blocks.size();
    }

    /**
     * Existing slot count; valid stored flat slots satisfy {@code 0 <= slot < totalSlots()}.
     *
     * @return the member count times the slots per block, excluding headroom
     */
    public final int totalSlots() {
        return blocks.size() * slotsPerBlock;
    }

    @Override
    public final int advertisedSlots() {
        int levels = isBelowMaximumHeight() ? blocks.size() + 1 : blocks.size();
        return slotsPerBlock * levels;
    }

    /** Whether the run is shorter than the configured maximum, so growth or headroom may exist. */
    private boolean isBelowMaximumHeight() {
        return blocks.size() < ServerConfig.settings().maxPileHeight();
    }

    @Override
    public final ItemStack getSlot(int flatSlot) {
        if (flatSlot < 0 || flatSlot >= totalSlots()) {
            return ItemStack.EMPTY;
        }
        return handlerOf(flatSlot).getStackInSlot(localSlot(flatSlot));
    }

    /**
     * Owning block for a validated stored flat slot; headroom and invalid indices are not accepted.
     *
     * @param flatSlot a run-wide slot index in {@code [0, totalSlots())}
     * @return the member holding that slot
     */
    protected final BE blockOf(int flatSlot) {
        return blocks.get(flatSlot / slotsPerBlock);
    }

    /**
     * Mutable local storage for a validated stored flat slot.
     *
     * @param flatSlot a run-wide slot index in {@code [0, totalSlots())}
     * @return the item storage of the member holding that slot
     */
    protected final StackItemStorage handlerOf(int flatSlot) {
        return blockOf(flatSlot).getItems();
    }

    /**
     * Local index for a validated stored flat slot, with blocks ordered from the base upward.
     *
     * @param flatSlot a run-wide slot index in {@code [0, totalSlots())}
     * @return the slot's index within its member's storage
     */
    protected final int localSlot(int flatSlot) {
        return flatSlot % slotsPerBlock;
    }

    /**
     * Whole-run fill computed from each block's maintained local contribution.
     *
     * @return the fill fraction from 0.0 (empty) to 1.0 (full)
     */
    public final double fillLevel() {
        double sum = 0.0;
        for (BE blockEntity : blocks) {
            sum += blockEntity.comparatorContribution();
        }
        return blocks.isEmpty() ? 0.0 : sum / totalSlots();
    }

    private static final int MAX_COMPARATOR_SIGNAL = 15;

    /**
     * Vanilla-style run-wide comparator strength: zero when empty, otherwise floor(fill * 14) + 1.
     *
     * @return the comparator signal strength, from 0 to 15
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
            level.updateNeighbourForOutputSignal(blockEntity.getBlockPos(), block);
        }
    }

    /**
     * Coalesces server changes into one next-tick pass on the base; no immediate publication
     * occurs.
     */
    @Override
    public final void markDirty() {
        if (blocks.isEmpty()) {
            return;
        }
        BlockPos bottom = basePos();
        if (!level.getBlockTicks().hasScheduledTick(bottom, block)) {
            level.scheduleTick(bottom, block, 1);
        }
    }

    /**
     * Publishes changed local contents and derived light, returning whether anything changed.
     *
     * @return whether any member had pending changes to publish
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
