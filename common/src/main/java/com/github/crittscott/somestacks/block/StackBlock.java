package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.server.StackInteractions;
import com.github.crittscott.somestacks.server.WorldEdits;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.ItemOps;
import com.github.crittscott.somestacks.util.ViewRay;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * The block half every stack type shares with its {@link StackBlockEntity}: emitted light,
 * waterlogging, entity rendering, mining, piston, and drop settings, placement state, the layout
 * facing for types that have one, the gesture click, the breaker record that removal cleanup is
 * charged to, and the run-wide comparator reading.
 *
 * <p>A type declared with a dynamic shape (Singles and Bar) has outline and collision that follow
 * its occupied cells, so an empty block shows no highlight box while remaining clickable through a
 * full-block interaction shape. Pathfinding always treats such a block as obstructed, while its
 * empty internal space causes no suffocation or camera fog.
 *
 * <p>Each subclass owns its block entity, first-deposit planning, placement and removal hooks, and
 * the publication tick its edits schedule.
 */
public abstract class StackBlock extends Block implements EntityBlock, SimpleWaterloggedBlock {
    /**
     * Light this block emits, derived from the {@code BlockItem}s stored in it and kept in the
     * block state so lighting updates travel by the ordinary block-state path.
     */
    public static final IntegerProperty LIGHT_LEVEL =
            IntegerProperty.create("light", 0, ItemOps.MAX_LIGHT_LEVEL);

    /**
     * The layout rotation of the types that have one, so structure rotation and mirroring turn the
     * layout with the block. A subclass that has it adds it to its state definition.
     */
    public static final DirectionProperty HORIZONTAL_FACING =
            BlockStateProperties.HORIZONTAL_FACING;

    /** Whether the block holds a water source, as for any {@link SimpleWaterloggedBlock}. */
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    /** Mining time of every stack block. */
    private static final float DESTROY_TIME = 0.5F;

    /** Explosion resistance of every stack block. */
    private static final float EXPLOSION_RESISTANCE = 6.0F;

    private final BlockType type;

    /**
     * Registers the shared default state; a subclass adds defaults for its own properties.
     *
     * @param props the block properties, normally built by the subclass's {@code properties()}
     * @param type the stack type this block places and interacts as
     */
    // Block's constructor has already built the state definition these calls read, as in every
    // vanilla block that registers its default state in its constructor.
    @SuppressWarnings("this-escape")
    protected StackBlock(Properties props, BlockType type) {
        super(props);
        this.type = type;
        BlockState state =
                defaultBlockState().setValue(LIGHT_LEVEL, 0).setValue(WATERLOGGED, false);
        registerDefaultState(
                state.hasProperty(HORIZONTAL_FACING)
                        ? state.setValue(HORIZONTAL_FACING, Direction.NORTH)
                        : state);
    }

    /**
     * Shared mining, lighting, collision, piston, and drop settings, with this type's map color. A
     * stack block itself drops nothing; its contents drop from its removal hook.
     *
     * @param color the map color for this stack type
     * @return new properties a subclass may extend further
     */
    protected static Properties properties(MapColor color) {
        return Properties.of()
                .mapColor(color)
                .noOcclusion()
                .noLootTable()
                .pushReaction(PushReaction.BLOCK)
                .strength(DESTROY_TIME, EXPLOSION_RESISTANCE)
                .lightLevel(state -> state.getValue(LIGHT_LEVEL));
    }

    /** Adds the shared properties; a subclass calls this and adds its own. */
    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIGHT_LEVEL, WATERLOGGED);
    }

    /**
     * Plans a player's first deposit into a block of this type not yet placed at {@code pos} in
     * {@code state}: the collision shape the block will have once it holds that deposit, or null
     * when a deposit along {@code ray} would find no supported cell in it. Changes nothing;
     * placement tests obstruction against this shape, since a new block starts empty and takes its
     * real shape only with its first deposit.
     *
     * @param level the level the block would be placed in
     * @param pos the position the block would occupy
     * @param state the state the block would be placed with
     * @param ray the player's view ray that aims the deposit
     * @return the planned collision shape in block-local coordinates, or null when no supported
     *     cell lies along {@code ray}
     */
    @Nullable
    public abstract VoxelShape firstDepositShape(
            Level level, BlockPos pos, BlockState state, ViewRay ray);

    /**
     * The collision shape a fresh, empty, unrotated block of this type at {@code pos} has once it
     * holds one item in cell {@code index}, or null when that cell would have no support there.
     * Changes nothing. A type whose cells need no support and whose collision is the full block
     * whatever it holds keeps this default.
     *
     * @param level the level the block would be placed in
     * @param pos the position the block would occupy
     * @param index the local cell index the first item would fill
     * @return the cell's collision shape in block-local coordinates, or null when the cell would be
     *     unsupported; the default is the full block
     */
    @Nullable
    public VoxelShape freshCellShape(Level level, BlockPos pos, int index) {
        return Shapes.block();
    }

    /**
     * The stack type this block places and interacts as.
     *
     * @return this block's stack type
     */
    public final BlockType type() {
        return type;
    }

    /**
     * The server run through {@code pos} when it holds this block, or null on the client or when it
     * holds none.
     *
     * @param level the level to look in
     * @param pos a position in the run
     * @return the run cached for this tick, or null
     */
    @Nullable
    protected final StackRun<?> runAt(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(this)
                        && level.getBlockEntity(pos) instanceof StackBlockEntity member
                ? member.itemRun()
                : null;
    }

    /**
     * Publishes the comparator output of the runs a removal at {@code pos} leaves, and schedules
     * the deferred publication on both sides: a publication an edit deferred is scheduled on the
     * bottom of the run as it stood, and losing a block from the middle leaves an upper run with
     * its own bottom, which that tick will never reach. Call after any collapse the removal starts,
     * so the runs are walked as they settle.
     *
     * @param level the level the block was removed from
     * @param pos the removed block's position
     */
    final void publishRemoval(Level level, BlockPos pos) {
        StackRun.publishAround(level, pos, this::runAt);
        StackRun.markDirtyAt(level, pos.below(), this::runAt);
        StackRun.markDirtyAt(level, pos.above(), this::runAt);
    }

    /**
     * The removal hook's {@link #publishRemoval}, unless it is not owed here: a walk removing the
     * block ({@code cascading}) publishes around everything it removed once it ends, and an undone
     * placement (a Forge placement trial or vetoed placement rolled back) takes away a block that
     * never joined a run.
     *
     * @param level the level the block was removed from
     * @param pos the removed block's position
     * @param cascading whether a cascade or empty-block cleanup removed the block
     */
    final void publishRemovalIfOwed(Level level, BlockPos pos, boolean cascading) {
        if (!cascading && !WorldEdits.isUndoingPlacement()) {
            publishRemoval(level, pos);
        }
    }

    /** A fresh block entity of this stack type, made through its registered type. */
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return type.blockEntityType().create(pos, state);
    }

    /** Reports the whole run's fill, so a comparator reads the same value anywhere along it. */
    // getAnalogOutputSignal is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only
    // for direct calls.
    @SuppressWarnings("deprecation")
    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        StackRun<?> run = runAt(level, pos);
        return run == null ? 0 : run.comparatorSignal();
    }

    /**
     * Runs the deferred pass an edit scheduled on the run's bottom block, coalescing a burst of
     * changes anywhere in the run into one pass; see {@link #tickRun}.
     */
    // tick is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for direct calls.
    @SuppressWarnings("deprecation")
    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        StackRun<?> run = runAt(level, pos);
        if (run != null) {
            tickRun(run, pos);
        }
    }

    /**
     * The deferred pass a scheduled tick runs: by default, publishing the run's pending contents,
     * light, and comparator signal.
     *
     * @param run the run containing the ticked block
     * @param tickPos the position the tick was scheduled on
     */
    protected void tickRun(StackRun<?> run, BlockPos tickPos) {
        run.publishPending();
    }

    /**
     * Invalidates the cached runs this block's arrival changes, then repairs their derived state
     * through {@link #afterRunAdded}. Block placement hooks run only on the server.
     */
    // onPlace is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for direct
    // calls.
    @SuppressWarnings("deprecation")
    @Override
    public void onPlace(
            BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!oldState.is(this)) {
            StackRun.invalidateAround(level, pos, this);
            afterRunAdded(level, pos);
        }
    }

    /**
     * Repairs run-wide state after this block joins a run and the affected caches are invalidated:
     * by default, publishing the comparator signal of the runs at and beside {@code pos}, since a
     * longer run changes the fill every one of its blocks reports.
     *
     * @param level the level the block was placed in
     * @param pos the placed block's position
     */
    protected void afterRunAdded(Level level, BlockPos pos) {
        StackRun.publishAround(level, pos, this::runAt);
    }

    // getCollisionShape is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for
    // direct calls.
    @SuppressWarnings("deprecation")
    @Override
    public VoxelShape getCollisionShape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return hasDynamicShape()
                ? getShape(state, level, pos, ctx)
                : super.getCollisionShape(state, level, pos, ctx);
    }

    // getFluidState is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for direct
    // calls.
    @SuppressWarnings("deprecation")
    @Override
    public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED)
                ? Fluids.WATER.getSource(false)
                : super.getFluidState(state);
    }

    /**
     * A dynamic-shape type uses the full cube so gaps and empty blocks remain clickable. The
     * separate outline shape may still be empty, allowing an empty block to omit the highlight box
     * without becoming unselectable.
     */
    // getInteractionShape is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for
    // direct calls.
    @SuppressWarnings("deprecation")
    @Override
    public VoxelShape getInteractionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return hasDynamicShape() ? Shapes.block() : super.getInteractionShape(state, level, pos);
    }

    // getRenderShape is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for
    // direct calls.
    @SuppressWarnings("deprecation")
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    /** A dynamic-shape type's outline follows its occupied cells. */
    // getShape is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for direct
    // calls.
    @SuppressWarnings("deprecation")
    @Override
    public VoxelShape getShape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if (!hasDynamicShape()) {
            return super.getShape(state, level, pos, ctx);
        }
        return level.getBlockEntity(pos) instanceof StackBlockEntity stack
                ? stack.getCachedShape()
                : Shapes.empty();
    }

    /**
     * A dynamic-shape type returns no visual occlusion, so empty space inside a partly filled block
     * neither suffocates a player nor fogs the camera. The occupied cells remain solid through the
     * collision shape.
     */
    // getVisualShape is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for
    // direct calls.
    @SuppressWarnings("deprecation")
    @Override
    public VoxelShape getVisualShape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return hasDynamicShape() ? Shapes.empty() : super.getVisualShape(state, level, pos, ctx);
    }

    // hasAnalogOutputSignal is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only
    // for direct calls.
    @SuppressWarnings("deprecation")
    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /**
     * Prevents pathfinding through a dynamic-shape type. Its collision shape never fills the cube,
     * so the inherited result would route mobs through occupied cells. This deliberately treats an
     * empty block as blocked as well.
     */
    // isPathfindable is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for
    // direct calls.
    @SuppressWarnings("deprecation")
    @Override
    public boolean isPathfindable(
            BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
        return !hasDynamicShape() && super.isPathfindable(state, level, pos, type);
    }

    // mirror is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for direct calls.
    @SuppressWarnings("deprecation")
    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.hasProperty(HORIZONTAL_FACING)
                ? rotate(state, mirror.getRotation(state.getValue(HORIZONTAL_FACING)))
                : state;
    }

    /**
     * The state a block of this type takes when it is put into the world at {@code pos},
     * waterlogged when it is going into water, with the default facing.
     *
     * <p>Stack blocks have no item, so vanilla's {@code getStateForPlacement} never runs for them:
     * every stack block reaches the world through a block-use gesture or automation-driven growth
     * instead. Player placement and growth both ask this, so that a stack placed in water displaces
     * it no more than a vanilla slab does.
     *
     * @param level the level the block is going into
     * @param pos the position it will occupy
     * @return the default state, waterlogged when {@code pos} holds water
     */
    // Fluids are registered singletons, so identity names the registered water fluid.
    @SuppressWarnings("ReferenceEquality")
    public BlockState placementState(LevelReader level, BlockPos pos) {
        return defaultBlockState()
                .setValue(WATERLOGGED, level.getFluidState(pos).getType() == Fluids.WATER);
    }

    /**
     * Records the breaking player before removal, so the cleanup a subclass's {@code onRemove}
     * starts removes blocks on that player's behalf rather than the automation identity's.
     */
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (player instanceof ServerPlayer breaker
                && level.getBlockEntity(pos) instanceof StackBlockEntity stack) {
            stack.noteBreakingPlayer(breaker);
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    // rotate is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for direct calls.
    @SuppressWarnings("deprecation")
    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.hasProperty(HORIZONTAL_FACING)
                ? state.setValue(
                        HORIZONTAL_FACING, rotation.rotate(state.getValue(HORIZONTAL_FACING)))
                : state;
    }

    // updateShape is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for direct
    // calls.
    @SuppressWarnings("deprecation")
    @Override
    public BlockState updateShape(
            BlockState state,
            Direction direction,
            BlockState neighborState,
            LevelAccessor level,
            BlockPos pos,
            BlockPos neighborPos) {
        if (state.getValue(WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    // use is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for direct calls.
    @SuppressWarnings("deprecation")
    @Override
    public InteractionResult use(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit) {
        if (!level.isClientSide
                && StackInteractions.handleExistingStack((ServerPlayer) player, hand, hit, type)) {
            return InteractionResult.CONSUME;
        }
        // The loader client callbacks consume every recognized gesture before block use, so a
        // click reaching here on either side is one no gesture claims.
        return InteractionResult.PASS;
    }
}
