package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.ItemOps;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;
import com.github.crittscott.somestacks.util.ViewRay;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * The Singles Stack block: the world-facing half of {@link SinglesStackBE}, holding the block
 * state, the layout facing, and the breaking behavior. Its dynamic shape follows the occupied
 * cells; see {@link StackBlock}.
 *
 * <p>It also carries the deferred publication tick that content edits schedule on the bottom block
 * of the column.
 */
public class SinglesStackBlock extends StackBlock {
    /**
     * Creates the Singles Stack block.
     *
     * @param props the block properties, normally from {@link #properties()}
     */
    public SinglesStackBlock(Properties props) {
        super(props, BlockType.SINGLES_STACK);
    }

    /**
     * Shared mining, lighting, collision, and piston settings for this stack type.
     *
     * @return new wood-colored stack properties with a dynamic shape
     */
    public static Properties properties() {
        return properties(MapColor.WOOD).dynamicShape();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(HORIZONTAL_FACING);
    }

    /**
     * The one cell the deposit would fill: the target along the ray in a new block, which is
     * unrotated, provided {@link #freshCellShape} finds it supported.
     */
    @Nullable
    @Override
    public VoxelShape firstDepositShape(Level level, BlockPos pos, BlockState state, ViewRay ray) {
        int index =
                ray.depositTarget(
                        pos, SinglesStackBE.SLOTS, i -> SinglesCubeIdx.GRID.localBox(i, 0), null);
        return index >= 0 ? freshCellShape(level, pos, index) : null;
    }

    /**
     * The cell's own shape in an unrotated block, provided it is supported: in an empty block, a
     * bottom cell over an occupied seam or the world.
     */
    @Nullable
    @Override
    public VoxelShape freshCellShape(Level level, BlockPos pos, int index) {
        return SinglesCubeIdx.isGrounded(
                        index, cell -> false, 0, SinglesStackBE.seamBeneath(level, pos))
                ? SinglesCubeIdx.GRID.localShape(index, 0)
                : null;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SinglesStackBE(pos, state);
    }

    /** Invalidates cached columns and schedules publication after this block joins a run. */
    // onPlace is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for direct
    // calls.
    @SuppressWarnings("deprecation")
    @Override
    public void onPlace(
            BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!oldState.is(this)) {
            SinglesColumn.invalidateAround(level, pos);
            SinglesColumn.publishAround(level, pos);
        }
    }

    // onRemove is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for direct
    // calls.
    @SuppressWarnings("deprecation")
    @Override
    public void onRemove(
            BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof SinglesStackBE ssbe) {
                ItemOps.dropAllItems(ssbe.getItems(), level, pos);
            }
            super.onRemove(state, level, pos, newState, isMoving);
            SinglesColumn.invalidateAround(level, pos);
            SinglesColumn.publishAround(level, pos);

            // Losing a block from the middle leaves two runs where there was one, and a publication
            // an edit deferred is scheduled on the bottom of the run as it stood. The upper run has
            // its own bottom now, which that tick will never reach, so both sides are scheduled
            // again.
            SinglesColumn.markDirtyAt(level, pos.below());
            SinglesColumn.markDirtyAt(level, pos.above());
        }
    }

    /**
     * Publishes deferred content, lighting, and comparator changes. Edits schedule this tick on the
     * column's bottom block, coalescing a burst of changes anywhere in the run into one pass.
     */
    // tick is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for direct calls.
    @SuppressWarnings("deprecation")
    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        SinglesColumn column = SinglesColumn.at(level, pos);
        if (column != null) {
            column.publishPending();
        }
    }
}
