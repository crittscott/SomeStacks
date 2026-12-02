package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.ItemOps;
import com.github.crittscott.somestacks.util.ViewRay;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * The Storage Stack block: the world-facing half of {@link StorageStackBE}, holding the block
 * state, the layout facing, and breaking behavior. Unlike Singles and Bar, Storage keeps a
 * full-block shape regardless of which cells are occupied.
 *
 * <p>Breaking drops only this block's own contents. What that does to the rest of the pile, which
 * may need to settle or shrink around the gap, belongs to {@link StoragePile}.
 */
public class StorageStackBlock extends StackBlock {
    /**
     * Creates the Storage Stack block.
     *
     * @param props the block properties, normally from {@link #properties()}
     */
    public StorageStackBlock(Properties props) {
        super(props, BlockType.STORAGE_STACK);
    }

    /**
     * Shared mining, lighting, collision, and piston settings for this stack type.
     *
     * @return new metal-colored stack properties; the shape stays a full block
     */
    public static Properties properties() {
        return properties(MapColor.METAL);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(HORIZONTAL_FACING);
    }

    /** A Storage block takes any deposit and keeps its full collision whatever it holds. */
    @Override
    public VoxelShape firstDepositShape(Level level, BlockPos pos, BlockState state, ViewRay ray) {
        return state.getCollisionShape(level, pos, CollisionContext.empty());
    }

    // getLightBlock is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for direct
    // calls.
    @SuppressWarnings("deprecation")
    @Override
    public int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return 0;
    }

    // getShadeBrightness is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for
    // direct calls.
    @SuppressWarnings("deprecation")
    @Override
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StorageStackBE(pos, state);
    }

    /**
     * Repairs the run-wide state and derived values affected when this block joins a pile. Block
     * placement hooks run only on the server.
     */
    // onPlace is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for direct
    // calls.
    @SuppressWarnings("deprecation")
    @Override
    public void onPlace(
            BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!oldState.is(this)) {
            StoragePile.invalidateAround(level, pos);
            if (level.getBlockEntity(pos) instanceof StorageStackBE placed) {
                StoragePile.inheritNeighbourPermanence(level, pos, placed);
                StoragePile.markDirtyAt(level, pos);
            }
        }
    }

    // onRemove is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for direct
    // calls.
    @SuppressWarnings("deprecation")
    @Override
    public void onRemove(
            BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())) {
            ServerPlayer breaker = null;
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof StorageStackBE sbe) {
                breaker = sbe.takeBreakingPlayer();
                ItemOps.dropAllItems(sbe.getItems(), level, pos);
            }
            super.onRemove(state, level, pos, newState, isMoving);

            // Before anything resolves a pile again: what the neighbors hold describes a run this
            // block was part of.
            StoragePile.invalidateAround(level, pos);

            // Losing a block splits one pile into two, or shortens one. Settle both sides rather
            // than leaving the remains unpacked until something else touches them. A player's
            // break is charged with any block that settlement empties away.
            StoragePile.markDirtyAt(level, pos.below(), breaker);
            StoragePile.markDirtyAt(level, pos.above(), breaker);
        }
    }

    /**
     * A Storage block joining a pile takes the facing of the Storage block below it, else of the
     * one above it; otherwise the default facing.
     */
    @Override
    public BlockState placementState(LevelReader level, BlockPos pos) {
        BlockState state = super.placementState(level, pos);
        BlockState below = level.getBlockState(pos.below());
        BlockState above = level.getBlockState(pos.above());
        if (below.is(this)) {
            return state.setValue(HORIZONTAL_FACING, below.getValue(HORIZONTAL_FACING));
        }
        if (above.is(this)) {
            return state.setValue(HORIZONTAL_FACING, above.getValue(HORIZONTAL_FACING));
        }
        return state;
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    /**
     * Runs a pile pass scheduled at its base. Structural changes can leave an older tick at a
     * former base, so only the current base performs the settle.
     */
    // tick is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for direct calls.
    @SuppressWarnings("deprecation")
    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        StoragePile pile = StoragePile.at(level, pos);
        if (pile != null && pile.basePos().equals(pos)) {
            pile.settle();
        }
    }
}
