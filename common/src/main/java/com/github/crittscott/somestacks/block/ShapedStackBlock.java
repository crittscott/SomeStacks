package com.github.crittscott.somestacks.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Occupied-content targeting and collision shared by Singles and Bar stacks. */
public abstract class ShapedStackBlock extends StackBlock {
    private static final VoxelShape FULL_BLOCK_SHAPE = Shapes.block();

    /**
     * Creates a stack block whose outline and collision follow its occupied contents.
     *
     * @param properties the block properties
     */
    protected ShapedStackBlock(Properties properties) {
        super(properties);
    }

    /**
     * Current local contents' collision shape on either side. Return an empty shape when the block
     * entity is absent or empty.
     *
     * @param level the level or view the shape is queried in, on either side
     * @param pos the position of this stack block
     * @return the block entity's cached contents shape, or an empty shape when there is no stack
     *     block entity at {@code pos}
     */
    protected VoxelShape occupiedShape(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof StackBlockEntity member
                ? member.getCachedShape()
                : Shapes.empty();
    }

    @Override
    public VoxelShape getShape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return occupiedShape(level, pos);
    }

    @Override
    public VoxelShape getCollisionShape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return occupiedShape(level, pos);
    }

    @Override
    public VoxelShape getInteractionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return FULL_BLOCK_SHAPE;
    }

    @Override
    public VoxelShape getVisualShape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    public boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }
}
