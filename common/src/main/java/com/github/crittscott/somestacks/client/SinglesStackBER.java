package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.util.CubeGrid;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;
import com.github.crittscott.somestacks.util.StackItemStorage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.ItemStack;

/**
 * Loader-neutral renderer for a Singles Stack's 64 stored items. Each occupied cell is placed at
 * its corner, rotated with the block's layout, and handed to {@link CubeRenderHelper}, which
 * applies the item's own render profile.
 *
 * <p>Unlike Storage, each item also carries a rotation of its own, applied on top of the block's.
 */
public class SinglesStackBER implements BlockEntityRenderer<SinglesStackBE> {
    private final BlockRenderDispatcher blockRenderer;

    /**
     * Creates the renderer, keeping the context's block renderer for {@code block} mode items.
     *
     * @param ctx the block entity renderer context supplied at registration
     */
    public SinglesStackBER(BlockEntityRendererProvider.Context ctx) {
        this.blockRenderer = ctx.getBlockRenderDispatcher();
    }

    @Override
    public void render(
            SinglesStackBE be,
            float partialTick,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            int overlay) {
        StackItemStorage handler = be.getItems();

        int blockRotation = be.getRotation();

        for (int storageIndex = 0; storageIndex < SinglesStackBE.SLOTS; storageIndex++) {
            ItemStack stack = handler.getStackInSlot(storageIndex);
            if (stack.isEmpty()) continue;

            var box = SinglesCubeIdx.GRID.localBox(storageIndex, blockRotation);
            float sx = (float) box.minX;
            float sy = (float) box.minY;
            float sz = (float) box.minZ;
            float scale = CubeRenderHelper.CELL_RENDER_SCALE;

            pose.pushPose();
            pose.translate(sx, sy, sz);
            pose.scale(scale, scale, scale);

            int cubeRotation = be.getCubeRotation(storageIndex);
            float centre = CubeRenderHelper.CELL_LOCAL_CENTRE;
            pose.translate(centre, centre, centre);
            pose.mulPose(Axis.YP.rotationDegrees(cubeRotation * CubeGrid.DEGREES_PER_ROTATION));
            pose.translate(-centre, -centre, -centre);

            CubeRenderHelper.renderItemInCube(
                    stack, pose, buffers, light, blockRenderer, be.getLevel());

            pose.popPose();
        }
    }
}
