package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.server.WorldEdits;
import com.github.crittscott.somestacks.util.BarCubeIdx;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.ViewRay;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * The Bar Stack block: the world-facing half of {@link BarStackBE}, holding the block state and the
 * breaking behavior. Its dynamic shape follows the occupied bars; see {@link StackBlock}.
 *
 * <p>Removing one of these takes the support out from under the bars above, so breaking collapses
 * the column onto the gap. It also carries the deferred publication tick that content edits
 * schedule on the bottom block of the column.
 */
public class BarStackBlock extends StackBlock {
    /**
     * Creates the Bar Stack block.
     *
     * @param props the block properties, normally from {@link #properties()}
     */
    public BarStackBlock(Properties props) {
        super(props, BlockType.BAR_STACK);
    }

    /**
     * Shared mining, lighting, collision, and piston settings for this stack type.
     *
     * @return new metal-colored stack properties with a dynamic shape
     */
    public static Properties properties() {
        return properties(MapColor.METAL).dynamicShape();
    }

    /**
     * The one bar the deposit would place: the target along the ray in a new block, provided {@link
     * #freshCellShape} finds it supported.
     */
    @Nullable
    @Override
    public VoxelShape firstDepositShape(Level level, BlockPos pos, BlockState state, ViewRay ray) {
        int index = ray.depositTarget(pos, BarStackBE.SLOTS, BarCubeIdx::localBox, null);
        return index >= 0 ? freshCellShape(level, pos, index) : null;
    }

    /**
     * The bar's own shape, provided it is supported: in an empty block, a bottom position over an
     * occupied seam or the world. Only a bottom position reads the block below.
     */
    @Nullable
    @Override
    public VoxelShape freshCellShape(Level level, BlockPos pos, int index) {
        return BarCubeIdx.isGrounded(
                        index,
                        cell -> false,
                        index < BarCubeIdx.LAYER_SIZE ? BarStackBE.seamBeneath(level, pos) : null)
                ? BarCubeIdx.shapeFor(index)
                : null;
    }

    /**
     * Drops this block's contents and collapses the column above onto the gap. Block removal hooks
     * run only on the server.
     */
    // onRemove is a Minecraft 1.20.1 BlockBehaviour override point, deprecated only for direct
    // calls.
    @SuppressWarnings("deprecation")
    @Override
    public void onRemove(
            BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())) {
            boolean cascading = false;
            ServerPlayer breaker = null;
            BarStackBE.DropBatch drops = new BarStackBE.DropBatch();

            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof BarStackBE barBe) {
                cascading = barBe.wasRemovedByCascade();
                breaker = barBe.takeBreakingPlayer();
                drops.addAll(pos, barBe.getItems());
            }
            super.onRemove(state, level, pos, newState, isMoving);
            StackRun.invalidateAround(level, pos, this);

            // Removing a block removes the supporting seam beneath the column above. A cascade
            // already walks upward itself, so only an external removal starts another collapse,
            // charged to the player whose break removed the block, if one did. An undone placement
            // (a Forge placement trial or vetoed placement rolled back) held nothing up; Forge
            // still runs this hook for it, since only onPlace waits for the snapshot, and a
            // collapse would bring down a Bar Stack standing on the world just above.
            if (!isMoving && !cascading && !WorldEdits.isUndoingPlacement()) {
                BarStackBE.collapseAbove((ServerLevel) level, pos, drops, breaker);
            }

            publishRemovalIfOwed(level, pos, cascading);
            drops.spawn(level);
        }
    }
}
