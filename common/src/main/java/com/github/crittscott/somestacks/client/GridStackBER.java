package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.util.CubeGrid;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;
import com.github.crittscott.somestacks.util.StackItemStorage;
import com.github.crittscott.somestacks.util.StorageCubeIdx;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;

/**
 * Loader-neutral renderer for the Storage and Singles cube grids. Each occupied cell is placed at
 * its corner, rotated with the block's layout, and handed to {@link CubeRenderHelper}, which
 * applies the item's own render profile. Singles items also carry a rotation of their own, applied
 * on top of the block's.
 *
 * <p>Each block keeps its cells prepared in its render cache: positions, rotations, profiles, and
 * resolved models or flat art, rebuilt when an accepted client update replaces its contents, its
 * rotation changes, or {@link ItemRenderOverrides#profileGeneration()} advances (every profile
 * change and every resource reload). Resolving models every frame is the dominant cost of drawing a
 * room of stacks, so an item whose model changes with time, such as a compass or a clock, shows the
 * state it had when the block's cells were prepared.
 *
 * <p>Every flat cell's background cube is drawn before any flat cell's art, and both before the
 * other cells: the two flat render types are not fixed buffers, so alternating them cell by cell
 * would end the buffer source's batch twice per cell.
 *
 * <p>A slot's item count does not affect what is drawn; one stack is one item's worth of art.
 *
 * @param <T> the block entity type rendered
 */
public final class GridStackBER<T extends StackBlockEntity> implements BlockEntityRenderer<T> {
    private final BlockRenderDispatcher blockRenderer;

    /**
     * Each flat cell's visible faces, kept from the backing pass for the art pass of the same
     * block. Renderers draw on the render thread only, so one list serves every block.
     */
    private final List<List<CubeRenderHelper.FaceTarget>> flatFaces = new ArrayList<>();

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
     * One occupied cell as prepared: its box, its item's own rotation, the stack, and its prepared
     * item.
     *
     * @param <I> the kind of prepared item
     */
    private record Cell<I extends CubeRenderHelper.PreparedItem>(
            AABB box, int rotation, ItemStack stack, I item) {}

    /**
     * One block's prepared cells, flat and other, valid for one prepared generation and block
     * rotation until the block's contents change.
     */
    private record GridCache(
            int generation,
            int blockRotation,
            List<Cell<CubeRenderHelper.Flat>> flat,
            List<Cell<CubeRenderHelper.Modeled>> other) {}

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
        GridCache cache = prepare(be);

        if (!cache.flat().isEmpty()) {
            VertexConsumer solid = buffers.getBuffer(RenderType.solid());
            boolean anyArt = false;
            for (Cell<CubeRenderHelper.Flat> cell : cache.flat()) {
                pose.pushPose();
                placeCell(pose, cell);
                List<CubeRenderHelper.FaceTarget> faces =
                        CubeRenderHelper.drawFlatBacking(cell.item(), pose, solid, light);
                pose.popPose();
                flatFaces.add(faces);
                anyArt |= !faces.isEmpty() && cell.item().art().length > 0;
            }
            if (anyArt) {
                VertexConsumer cutout = buffers.getBuffer(RenderType.cutout());
                for (int i = 0; i < cache.flat().size(); i++) {
                    Cell<CubeRenderHelper.Flat> cell = cache.flat().get(i);
                    CubeRenderHelper.drawFlatArt(
                            cell.item(), cell.stack(), flatFaces.get(i), cutout, light);
                }
            }
            flatFaces.clear();
        }

        for (Cell<CubeRenderHelper.Modeled> cell : cache.other()) {
            pose.pushPose();
            placeCell(pose, cell);
            CubeRenderHelper.drawModeled(
                    cell.item(), cell.stack(), pose, buffers, light, blockRenderer);
            pose.popPose();
        }
    }

    /** Moves {@code pose} from the block's corner to the cell's, in the cell's own rotation. */
    private void placeCell(PoseStack pose, Cell<?> cell) {
        AABB box = cell.box();
        pose.translate((float) box.minX, (float) box.minY, (float) box.minZ);
        pose.scale(scale, scale, scale);
        if (cell.rotation() != 0) {
            float centre = CubeRenderHelper.CELL_LOCAL_CENTRE;
            pose.translate(centre, centre, centre);
            pose.mulPose(Axis.YP.rotationDegrees(cell.rotation() * CubeGrid.DEGREES_PER_ROTATION));
            pose.translate(-centre, -centre, -centre);
        }
    }

    /** The block's prepared cells, rebuilt when they are missing or stale. */
    private GridCache prepare(T be) {
        int blockRotation = be.getRotation();
        if (be.renderCache() instanceof GridCache cache
                && cache.generation() == ItemRenderOverrides.profileGeneration()
                && cache.blockRotation() == blockRotation) {
            return cache;
        }
        StackItemStorage handler = be.getItems();
        IntUnaryOperator rotationOf = itemRotation.apply(be);
        List<Cell<CubeRenderHelper.Flat>> flat = new ArrayList<>();
        List<Cell<CubeRenderHelper.Modeled>> other = new ArrayList<>();
        for (int index = 0; index < slots; index++) {
            ItemStack stack = handler.getStackInSlot(index);
            if (stack.isEmpty()) continue;
            AABB box = grid.localBox(index, blockRotation);
            int rotation = rotationOf.applyAsInt(index);
            CubeRenderHelper.PreparedItem item = CubeRenderHelper.prepare(stack, be.getLevel());
            if (item instanceof CubeRenderHelper.Flat flatItem) {
                flat.add(new Cell<>(box, rotation, stack, flatItem));
            } else if (item instanceof CubeRenderHelper.Modeled modeledItem) {
                other.add(new Cell<>(box, rotation, stack, modeledItem));
            }
        }
        GridCache cache =
                new GridCache(
                        ItemRenderOverrides.profileGeneration(),
                        blockRotation,
                        List.copyOf(flat),
                        List.copyOf(other));
        be.setRenderCache(cache);
        return cache;
    }
}
