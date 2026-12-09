package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.server.StackInteractions;
import com.github.crittscott.somestacks.util.BlockType;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nullable;

/**
 * Block-state and interaction plumbing shared by all three stack blocks.
 *
 * <p>There are deliberately no block items, recipes, or menus: stacks reach the world only through
 * a player gesture or automation-driven growth, and their contents are reached by clicking the
 * rendered cells rather than by opening a screen.
 */
public abstract class StackBlock extends Block implements EntityBlock, SimpleWaterloggedBlock {
    /** Mining time, shared by every stack type. */
    private static final float DESTROY_TIME = 0.5F;

    /** Blast resistance, shared by every stack type. */
    private static final float EXPLOSION_RESISTANCE = 6.0F;

    /**
     * The light the block emits, derived from the items it holds and set when its contents are
     * published.
     */
    public static final IntegerProperty LIGHT_LEVEL =
            IntegerProperty.create("light", 0, LightEngine.MAX_LEVEL);

    /** Whether the block holds a water source, as for any waterloggable block. */
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    /**
     * The layout facing of stacks whose type {@linkplain BlockType#rotates() rotates}; other stack
     * states do not have this property.
     */
    public static final EnumProperty<Direction> HORIZONTAL_FACING =
            BlockStateProperties.HORIZONTAL_FACING;

    /**
     * Creates a stack block whose default state is unlit, not waterlogged, and, where the type has
     * a facing, facing north.
     *
     * @param properties the block properties it is registered with
     */
    // Block's constructor has already built the state definition these calls read, and each
    // subclass's type() returns a constant, as in every vanilla block that registers its default
    // state in its constructor.
    @SuppressWarnings("this-escape")
    protected StackBlock(Properties properties) {
        super(properties);
        registerDefaultState(
                defaultBlockState().setValue(LIGHT_LEVEL, 0).setValue(WATERLOGGED, false));
        if (type().rotates()) {
            registerDefaultState(defaultBlockState().setValue(HORIZONTAL_FACING, Direction.NORTH));
        }
    }

    /**
     * State shared by player placement and automatic growth, including Storage facing inheritance.
     *
     * @param block the block being placed
     * @param level the level it is placed in
     * @param pos the position it is placed at
     * @return the block's default state, waterlogged when {@code pos} holds water, and for a
     *     Storage Stack facing the same way as the Storage Stack below or, failing that, above
     */
    public static BlockState placementState(Block block, LevelReader level, BlockPos pos) {
        // Fluids are registered singletons, so identity names the registered water fluid.
        @SuppressWarnings("ReferenceEquality")
        boolean water = level.getFluidState(pos).getType() == Fluids.WATER;
        BlockState state = block.defaultBlockState().setValue(WATERLOGGED, water);
        if (block instanceof StackBlock stack && stack.type() == BlockType.STORAGE_STACK) {
            StorageStackBE neighbour =
                    level.getBlockEntity(pos.below()) instanceof StorageStackBE below
                            ? below
                            : level.getBlockEntity(pos.above()) instanceof StorageStackBE above
                                    ? above
                                    : null;
            if (neighbour != null) {
                state =
                        state.setValue(
                                HORIZONTAL_FACING,
                                neighbour.getBlockState().getValue(HORIZONTAL_FACING));
            }
        }
        return state;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return placementState(this, context.getLevel(), context.getClickedPos());
    }

    /**
     * The stack behavior registered by this block.
     *
     * @return this block's stack type, a constant for each subclass
     */
    public abstract BlockType type();

    /**
     * Shared properties for the Bar Stack's dynamic occupied shape.
     *
     * @return new metal-colored properties with a dynamic shape
     */
    public static BlockBehaviour.Properties barProperties() {
        return commonProperties(MapColor.METAL).dynamicShape();
    }

    /**
     * Shared properties for the Singles Stack's dynamic occupied shape.
     *
     * @return new wood-colored properties with a dynamic shape
     */
    public static BlockBehaviour.Properties singlesProperties() {
        return commonProperties(MapColor.WOOD).dynamicShape();
    }

    /**
     * Shared properties for the Storage Stack's full-block shape.
     *
     * @return new metal-colored properties
     */
    public static BlockBehaviour.Properties storageProperties() {
        return commonProperties(MapColor.METAL);
    }

    /**
     * Properties every stack shares. A stack drops its contents, never itself, so it has no loot
     * table. Every stack blocks piston movement, since a moved stack would leave its block entity
     * behind; Singles and Bar add a dynamic shape, because theirs follows their contents.
     */
    private static BlockBehaviour.Properties commonProperties(MapColor mapColor) {
        return BlockBehaviour.Properties.of()
                .mapColor(mapColor)
                .noLootTable()
                .noOcclusion()
                .pushReaction(PushReaction.BLOCK)
                .strength(DESTROY_TIME, EXPLOSION_RESISTANCE)
                .lightLevel(state -> state.getValue(LIGHT_LEVEL));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIGHT_LEVEL, WATERLOGGED);
        if (type().rotates()) builder.add(HORIZONTAL_FACING);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.hasProperty(HORIZONTAL_FACING)
                ? state.setValue(
                        HORIZONTAL_FACING, rotation.rotate(state.getValue(HORIZONTAL_FACING)))
                : state;
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.hasProperty(HORIZONTAL_FACING)
                ? rotate(state, mirror.getRotation(state.getValue(HORIZONTAL_FACING)))
                : state;
    }

    @Nullable
    private StackRun<?> runAt(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(this)
                        && level.getBlockEntity(pos) instanceof StackBlockEntity member
                ? member.itemRun()
                : null;
    }

    /** Reports the whole run's fill, so a comparator reads the same value anywhere along it. */
    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        StackRun<?> run = runAt(level, pos);
        return run == null ? 0 : run.comparatorSignal();
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        StackRun<?> run = runAt(level, pos);
        if (run != null) tickRun(run, pos);
    }

    /**
     * Runs the deferred pass a scheduled tick asks for; this publishes the run's pending contents,
     * light, and comparator signal.
     *
     * @param run the run containing the ticked block
     * @param tickPos the position of the block the tick was scheduled on
     */
    protected void tickRun(StackRun<?> run, BlockPos tickPos) {
        run.publishPending();
    }

    @Override
    public void onPlace(
            BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        super.onPlace(state, level, pos, oldState, moving);
        if (!oldState.is(this)) {
            StackRun.invalidateAround(level, pos, this);
            afterRunAdded(level, pos);
        }
    }

    /**
     * Reacts to this block being placed where it was not before, after the affected run caches are
     * invalidated; this publishes the comparator signal of the runs at and beside {@code pos}.
     *
     * @param level the level the block was placed in, on either side
     * @param pos the placed block's position
     */
    protected void afterRunAdded(Level level, BlockPos pos) {
        StackRun.publishAround(level, pos, this::runAt);
    }

    /**
     * Drops the departing block's contents while its entity is still attached, then repairs the
     * runs it leaves behind. A state change that keeps this block, such as a light update, is not a
     * removal.
     */
    @Override
    public void onRemove(
            BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (newState.is(this) || !(level instanceof ServerLevel serverLevel)) {
            super.onRemove(state, level, pos, newState, moving);
            return;
        }
        if (level.getBlockEntity(pos) instanceof StackBlockEntity member) {
            member.dropContentsOnRemoval(serverLevel, pos);
        }
        StackRun.invalidateAround(level, pos, this);
        super.onRemove(state, level, pos, newState, moving);
        afterRunRemoved(serverLevel, pos);
        StackRun.markDirtyAt(level, pos.below(), this::runAt);
        StackRun.markDirtyAt(level, pos.above(), this::runAt);
    }

    /**
     * Reacts to this block being removed, after the affected run caches are invalidated and
     * neighbors are notified; this publishes the comparator signal of the runs beside {@code pos}.
     *
     * @param level the server level the block was removed from
     * @param pos the removed block's position
     */
    protected void afterRunRemoved(ServerLevel level, BlockPos pos) {
        StackRun.publishAround(level, pos, this::runAt);
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED)
                ? Fluids.WATER.getSource(false)
                : super.getFluidState(state);
    }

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

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide
                && StackInteractions.handleExistingStack(
                        (ServerPlayer) player, InteractionHand.MAIN_HAND, hit, type())) {
            return InteractionResult.CONSUME;
        }
        // Client callbacks consume recognized gestures before native block use.
        return InteractionResult.PASS;
    }

    @Override
    public ItemInteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit) {
        if (!level.isClientSide
                && StackInteractions.handleExistingStack(
                        (ServerPlayer) player, hand, hit, type())) {
            return ItemInteractionResult.CONSUME;
        }
        return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /**
     * Records the breaking player on the block entity before vanilla removes the block, so the
     * removal side effects can attribute the cleanup they cause (Bar collapse, Storage trimming) to
     * that player. Explosions, commands, and other mods' removals never call this and keep the
     * automation actor.
     */
    @Override
    public BlockState playerWillDestroy(
            Level level, BlockPos pos, BlockState state, Player player) {
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof StackBlockEntity be) {
            be.noteBreakingPlayer(serverPlayer);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
}
