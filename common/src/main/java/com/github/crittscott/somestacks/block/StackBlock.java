package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.server.StackInteractions;
import com.github.crittscott.somestacks.util.BlockType;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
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

/** Block-state and interaction plumbing shared by all three stack blocks. */
public abstract class StackBlock extends Block implements EntityBlock, SimpleWaterloggedBlock {
    /** Mining time, shared by every stack type. */
    private static final float DESTROY_TIME = 0.5F;

    /** Blast resistance, shared by every stack type. */
    private static final float EXPLOSION_RESISTANCE = 6.0F;

    /** Light the block emits, 0 to 15, derived from the light levels of the items it holds. */
    public static final IntegerProperty LIGHT_LEVEL =
            IntegerProperty.create("light", 0, LightEngine.MAX_LEVEL);

    /** Whether the block holds water, as for any vanilla waterloggable block. */
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    /**
     * Horizontal direction the block faces; added to the state only by the Singles and Storage
     * blocks.
     */
    public static final EnumProperty<Direction> HORIZONTAL_FACING =
            BlockStateProperties.HORIZONTAL_FACING;

    /**
     * Creates a stack block whose default state is unlit and dry.
     *
     * @param properties the block properties, from one of this class's property factories
     */
    // Block's constructor has already built the state definition these calls read, as in every
    // vanilla block that registers its default state in its constructor.
    @SuppressWarnings("this-escape")
    protected StackBlock(Properties properties) {
        super(properties);
        registerDefaultState(
                defaultBlockState().setValue(LIGHT_LEVEL, 0).setValue(WATERLOGGED, false));
    }

    /**
     * Shared properties for the Bar Stack's dynamic occupied shape.
     *
     * @return new properties for registering the Bar Stack block
     */
    public static BlockBehaviour.Properties barProperties() {
        return commonProperties(MapColor.METAL).dynamicShape();
    }

    /**
     * Shared properties for the Singles Stack's dynamic occupied shape.
     *
     * @return new properties for registering the Singles Stack block
     */
    public static BlockBehaviour.Properties singlesProperties() {
        return commonProperties(MapColor.WOOD).dynamicShape();
    }

    /**
     * Shared properties for the Storage Stack's full-block shape.
     *
     * @return new properties for registering the Storage Stack block
     */
    public static BlockBehaviour.Properties storageProperties() {
        return commonProperties(MapColor.METAL);
    }

    private static BlockBehaviour.Properties commonProperties(MapColor mapColor) {
        return BlockBehaviour.Properties.of()
                .mapColor(mapColor)
                .noOcclusion()
                .pushReaction(PushReaction.BLOCK)
                .strength(DESTROY_TIME, EXPLOSION_RESISTANCE)
                .lightLevel(state -> state.getValue(LIGHT_LEVEL));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIGHT_LEVEL, WATERLOGGED);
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

    // Every StackBlock is one of the three registered stack blocks, each of which BlockType.of
    // maps.
    @SuppressWarnings("NullAway")
    @Override
    public InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            StackInteractions.handleExistingStack(
                    (ServerPlayer) player,
                    InteractionHand.MAIN_HAND,
                    hit,
                    BlockType.of(state.getBlock()));
        }
        return level.isClientSide ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
    }

    // Every StackBlock is one of the three registered stack blocks, each of which BlockType.of
    // maps.
    @SuppressWarnings("NullAway")
    @Override
    public ItemInteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit) {
        if (!level.isClientSide) {
            StackInteractions.handleExistingStack(
                    (ServerPlayer) player, hand, hit, BlockType.of(state.getBlock()));
        }
        return level.isClientSide ? ItemInteractionResult.SUCCESS : ItemInteractionResult.CONSUME;
    }

    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** Reports the whole run's fill, so a comparator reads the same value anywhere along it. */
    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof StackBlockEntity be
                        && be.itemRun() instanceof StackRun<?> run
                ? run.comparatorSignal()
                : 0;
    }

    /**
     * Records the breaking player on the block entity before vanilla removes the block, so the
     * removal hook can attribute the cleanup it causes (Bar collapse, Storage trimming) to that
     * player. Explosions, commands, and other mods' removals never call this and keep the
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
