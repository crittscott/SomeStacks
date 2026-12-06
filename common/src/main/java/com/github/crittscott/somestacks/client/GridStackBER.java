package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.util.CubeGrid;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;
import com.github.crittscott.somestacks.util.StackItemStorage;
import com.github.crittscott.somestacks.util.StorageCubeIdx;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.util.function.Function;
import java.util.function.IntUnaryOperator;

/**
 * Loader-neutral renderer for the Storage and Singles cube grids. Each occupied cell is placed at
 * its corner, rotated with the block's layout, and handed to {@link CubeRenderHelper}, which
 * applies the item's own render profile. Singles items also carry a rotation of their own, applied
 * on top of the block's; rotations are read from the entity being rendered each frame.
 *
 * <p>A slot's item count does not affect what is drawn; one stack is one item's worth of art.
 *
 * @param <T> the block entity type rendered
 */
public final class GridStackBER<T extends StackBlockEntity> implements BlockEntityRenderer<T> {
    private final BlockRenderDispatcher blockRenderer;
    private final int slots;
    private final CubeGrid grid;
    private final float scale;
    private final Function<T, IntUnaryOperator> itemRotation;

    private GridStackBER(
            BlockEntityRendererProvider.Context context,
            int slots,
            CubeGrid grid,
            float scale,
            Function<T, IntUnaryOperator> itemRotation) {
        this.blockRenderer = context.getBlockRenderDispatcher();
        this.slots = slots;
        this.grid = grid;
        this.scale = scale;
        this.itemRotation = itemRotation;
    }

    /**
     * Creates the Storage cube renderer, whose items carry no rotation of their own.
     *
     * @param context the renderer provider context
     * @return a renderer for Storage stacks
     */
    public static GridStackBER<StorageStackBE> storage(
            BlockEntityRendererProvider.Context context) {
        return new GridStackBER<>(
                context,
                StorageStackBE.SLOTS,
                StorageCubeIdx.GRID,
                CubeRenderHelper.STORAGE_CELL_RENDER_SCALE,
                be -> index -> 0);
    }

    /**
     * Creates the Singles cube renderer, which applies each item's own rotation.
     *
     * @param context the renderer provider context
     * @return a renderer for Singles stacks
     */
    public static GridStackBER<SinglesStackBE> singles(
            BlockEntityRendererProvider.Context context) {
        return new GridStackBER<>(
                context,
                SinglesStackBE.SLOTS,
                SinglesCubeIdx.GRID,
                CubeRenderHelper.CELL_RENDER_SCALE,
                be -> be::getCubeRotation);
    }

    @Override
    public void render(
            T be,
            float partialTick,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            int overlay) {
        StackItemStorage handler = be.getItems();
        int blockRotation = be.getRotation();
        IntUnaryOperator rotationOf = itemRotation.apply(be);
        float centre = CubeRenderHelper.CELL_LOCAL_CENTRE;

        for (int index = 0; index < slots; index++) {
            ItemStack stack = handler.getStackInSlot(index);
            if (stack.isEmpty()) continue;

            AABB box = grid.localBox(index, blockRotation);

            pose.pushPose();
            pose.translate((float) box.minX, (float) box.minY, (float) box.minZ);
            pose.scale(scale, scale, scale);

            int cubeRotation = rotationOf.applyAsInt(index);
            if (cubeRotation != 0) {
                pose.translate(centre, centre, centre);
                pose.mulPose(Axis.YP.rotationDegrees(cubeRotation * CubeGrid.DEGREES_PER_ROTATION));
                pose.translate(-centre, -centre, -centre);
            }

            CubeRenderHelper.renderItemInCube(
                    stack, pose, buffers, light, blockRenderer, be.getLevel());

            pose.popPose();
        }
    }
}
