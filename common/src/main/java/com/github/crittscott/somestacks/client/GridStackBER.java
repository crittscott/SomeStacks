package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.util.CubeGrid;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;
import com.github.crittscott.somestacks.util.StorageCubeIdx;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

import java.util.function.Function;
import java.util.function.IntUnaryOperator;
import java.util.function.ToIntFunction;

/**
 * Loader-neutral renderer for the Storage and Singles cube grids. {@link
 * CubeRenderHelper#renderGridItems} places each occupied cell at its corner, rotated with the
 * block's layout, and applies the item's own render profile. Singles items also carry a rotation of
 * their own, applied on top of the block's; rotations are read from the entity being rendered each
 * frame.
 *
 * @param <T> the block entity type rendered
 */
public final class GridStackBER<T extends StackBlockEntity> implements BlockEntityRenderer<T> {
    private final BlockRenderDispatcher blockRenderer;
    private final int slots;
    private final CubeGrid grid;
    private final float scale;
    private final ToIntFunction<T> rotation;
    private final Function<T, IntUnaryOperator> itemRotation;

    private GridStackBER(
            BlockEntityRendererProvider.Context context,
            int slots,
            CubeGrid grid,
            float scale,
            ToIntFunction<T> rotation,
            Function<T, IntUnaryOperator> itemRotation) {
        this.blockRenderer = context.getBlockRenderDispatcher();
        this.slots = slots;
        this.grid = grid;
        this.scale = scale;
        this.rotation = rotation;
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
                StorageStackBE::getRotation,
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
                SinglesStackBE::getRotation,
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
        if (be.getLevel() != null) {
            CubeRenderHelper.renderGridItems(
                    be.getItems(),
                    slots,
                    grid,
                    rotation.applyAsInt(be),
                    scale,
                    itemRotation.apply(be),
                    be.getLevel(),
                    light,
                    pose,
                    buffers,
                    blockRenderer);
        }
    }

    @Override
    public boolean shouldRenderOffScreen(T be) {
        return false;
    }
}
