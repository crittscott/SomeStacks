package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.util.BarCubeIdx;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;

import javax.annotation.Nullable;

/**
 * Loader-neutral renderer for a Bar Stack's 64 bars. It ignores the stored item's model entirely:
 * every bar is the same cuboid, drawn with a texture and tint looked up per item in {@link
 * BarTextureStore}, so a Bar Stack looks like bars rather than like stacked ingot items.
 *
 * <p>Bars go into the solid render type in one pass, and their vertices are wound per face so the
 * texture runs along each bar's long axis whichever way its layer lies.
 */
public class BarStackBER implements BlockEntityRenderer<BarStackBE, BarStackBER.BarRenderState> {
    /**
     * Units of the bar texture's layout grid per model pixel of bar face. Declared first because
     * the face sizes below are computed from it.
     */
    private static final float GRID_UNITS_PER_PIXEL = 4f;

    // Every bar has the same shape, whichever way its layer runs; layer 0 merely names one. The
    // texture lays the top (length x width), a long side (length x height), and an end cap
    // (width x height) one below another from the grid's top-left corner. Each rectangle below is
    // {u0, v0, u1, v1} on that grid, declared after the sizes it is computed from.

    /** The faces of a bar, in the order its quads are written. */
    private static final Direction[] BAR_FACES = {
        Direction.SOUTH,
        Direction.NORTH,
        Direction.EAST,
        Direction.WEST,
        Direction.UP,
        Direction.DOWN
    };

    /** A bar's height, in layout grid units. */
    private static final float BAR_GRID_HEIGHT =
            (float) BarCubeIdx.barHeight(0) * GRID_UNITS_PER_PIXEL;

    /** A bar's long-axis length, in layout grid units. */
    private static final float BAR_GRID_LENGTH =
            (float) Math.max(BarCubeIdx.barWidth(0), BarCubeIdx.barDepth(0)) * GRID_UNITS_PER_PIXEL;

    /** A bar's short horizontal span, in layout grid units. */
    private static final float BAR_GRID_WIDTH =
            (float) Math.min(BarCubeIdx.barWidth(0), BarCubeIdx.barDepth(0)) * GRID_UNITS_PER_PIXEL;

    /** Coordinates per corner in a face's corner array: x, y, z. */
    private static final int CORNER_COORDINATES = 3;

    private static final float[] END_CAP_RECT = {
        0f, BAR_GRID_WIDTH + BAR_GRID_HEIGHT, BAR_GRID_WIDTH, BAR_GRID_WIDTH + 2 * BAR_GRID_HEIGHT
    };

    /** Corners, and so vertices, of one face. */
    private static final int FACE_VERTICES = 4;

    private static final float[] LONG_SIDE_RECT = {
        0f, BAR_GRID_WIDTH, BAR_GRID_LENGTH, BAR_GRID_WIDTH + BAR_GRID_HEIGHT
    };

    /** The corner a north-south layer's bottom face starts at, turning its texture a quarter. */
    private static final int ROTATED_BOTTOM_START_CORNER = 1;

    /**
     * The corner a north-south layer's top face starts at, one corner back from the first, turning
     * its texture a quarter.
     */
    private static final int ROTATED_TOP_START_CORNER = FACE_VERTICES - 1;

    private static final IdentityHashMap<TextureAtlasSprite, SpriteRegions> SPRITE_REGIONS =
            new IdentityHashMap<>();

    /** Units along each edge of the bar texture's layout grid, which spans the whole sprite. */
    private static final float TEXTURE_GRID = 32f;

    private static final float[] TOP_BOTTOM_RECT = {0f, 0f, BAR_GRID_LENGTH, BAR_GRID_WIDTH};

    private static int resourceGeneration;

    static void onResourceReload() {
        resourceGeneration++;
        SPRITE_REGIONS.clear();
    }

    private record BarRenderData(
            AABB bounds,
            int layer,
            SpriteRegions regions,
            BarTextureStore.BarTextureData texture) {}

    /** Prepared bars for one block's contents, valid until its contents or resources change. */
    private record BarCache(int generation, List<BarRenderData> bars) {}

    /**
     * One sprite's face regions on its layout grid: the top and bottom, the top with V reversed for
     * a north-south layer's top, a long side, and an end cap.
     */
    private record SpriteRegions(
            UvRegion top, UvRegion flippedTop, UvRegion longSide, UvRegion endCap) {}

    /**
     * Creates the renderer. It holds no per-instance state; textures come from {@link
     * BarTextureStore} and sprites from the block atlas at extraction time.
     *
     * @param ctx the renderer provider context, unused
     */
    public BarStackBER(BlockEntityRendererProvider.Context ctx) {}

    /** Prepared bars have resolved UVs and tints; submission never reads the level or inventory. */
    public static final class BarRenderState extends BlockEntityRenderState {
        private List<BarRenderData> bars = List.of();

        /** Creates an empty state with no bars; {@link #createRenderState()} calls this. */
        public BarRenderState() {}
    }

    @Override
    public BarRenderState createRenderState() {
        return new BarRenderState();
    }

    @Override
    public void extractRenderState(
            BarStackBE be,
            BarRenderState state,
            float partialTick,
            Vec3 cameraPos,
            @Nullable ModelFeatureRenderer.CrumblingOverlay crumblingOverlay) {
        BlockEntityRenderer.super.extractRenderState(
                be, state, partialTick, cameraPos, crumblingOverlay);
        if (be.renderCache() instanceof BarCache cache
                && cache.generation() == resourceGeneration) {
            state.bars = cache.bars();
            return;
        }
        List<BarRenderData> bars = new ArrayList<>();
        for (int idx = 0; idx < BarStackBE.SLOTS; idx++) {
            ItemStack stack = be.getItems().getStackInSlot(idx);
            if (stack.isEmpty()) {
                continue;
            }
            BarTextureStore.BarTextureData texture = BarTextureStore.getTexture(stack);
            TextureAtlasSprite sprite =
                    Minecraft.getInstance()
                            .getAtlasManager()
                            .getAtlasOrThrow(AtlasIds.BLOCKS)
                            .getSprite(texture.texture());
            bars.add(
                    new BarRenderData(
                            BarCubeIdx.localBox(idx),
                            idx / BarCubeIdx.LAYER_SIZE,
                            regions(sprite),
                            texture));
        }
        state.bars = List.copyOf(bars);
        be.setRenderCache(new BarCache(resourceGeneration, state.bars));
    }

    @Override
    public void submit(
            BarRenderState state,
            PoseStack pose,
            SubmitNodeCollector collector,
            CameraRenderState camera) {
        List<BarRenderData> bars = state.bars;
        if (bars.isEmpty()) {
            return;
        }
        int light = state.lightCoords;
        collector.submitCustomGeometry(
                pose,
                RenderTypes.solidMovingBlock(),
                (snapshot, vc) -> {
                    PoseStack barPose = new PoseStack();
                    barPose.last().pose().set(snapshot.pose());
                    barPose.last().normal().set(snapshot.normal());
                    for (BarRenderData bar : bars) {
                        AABB bounds = bar.bounds();
                        barPose.pushPose();
                        barPose.translate(bounds.minX, bounds.minY, bounds.minZ);
                        barPose.scale(
                                (float) bounds.getXsize(),
                                (float) bounds.getYsize(),
                                (float) bounds.getZsize());
                        emitBar(barPose, vc, bar.regions(), light, bar.layer(), bar.texture());
                        barPose.popPose();
                    }
                });
    }

    private static SpriteRegions regions(TextureAtlasSprite sp) {
        return SPRITE_REGIONS.computeIfAbsent(
                sp,
                sprite -> {
                    float u0 = sprite.getU0(), v0 = sprite.getV0();
                    float uRange = sprite.getU1() - u0, vRange = sprite.getV1() - v0;
                    UvRegion top = region(u0, v0, uRange, vRange, TOP_BOTTOM_RECT);
                    return new SpriteRegions(
                            top,
                            new UvRegion(top.u0(), top.v1(), top.u1(), top.v0()),
                            region(u0, v0, uRange, vRange, LONG_SIDE_RECT),
                            region(u0, v0, uRange, vRange, END_CAP_RECT));
                });
    }

    private static void emitBar(
            PoseStack pose,
            VertexConsumer vc,
            SpriteRegions regions,
            int light,
            int layer,
            BarTextureStore.BarTextureData color) {
        // East-west layers lay their bars along X, so the Z faces are the long sides and the X
        // faces the end caps. North-south layers lay them along Z and the two trade places, and
        // their top and bottom start one corner along, turning the texture a quarter turn so it
        // still runs along the bar. The top also flips V.
        boolean rotated = !BarCubeIdx.isEWLayer(layer);
        UvRegion zFace = rotated ? regions.endCap() : regions.longSide();
        UvRegion xFace = rotated ? regions.longSide() : regions.endCap();

        for (Direction face : BAR_FACES) {
            float[] corners = CubeRenderHelper.faceCorners(face);
            switch (face) {
                case NORTH, SOUTH -> quad(pose, vc, corners, 0, zFace, face, light, color);
                case EAST, WEST -> quad(pose, vc, corners, 0, xFace, face, light, color);
                case UP ->
                        quad(
                                pose,
                                vc,
                                corners,
                                rotated ? ROTATED_TOP_START_CORNER : 0,
                                rotated ? regions.flippedTop() : regions.top(),
                                face,
                                light,
                                color);
                case DOWN ->
                        quad(
                                pose,
                                vc,
                                corners,
                                rotated ? ROTATED_BOTTOM_START_CORNER : 0,
                                regions.top(),
                                face,
                                light,
                                color);
            }
        }
    }

    /** A sub-rectangle of a sprite, in atlas UV coordinates. */
    private record UvRegion(float u0, float v0, float u1, float v1) {}

    /** Maps a rectangle of the sprite's layout grid onto its place in the atlas. */
    private static UvRegion region(
            float u0, float v0, float uRange, float vRange, float[] rectangle) {
        return new UvRegion(
                u0 + uRange * (rectangle[0] / TEXTURE_GRID),
                v0 + vRange * (rectangle[1] / TEXTURE_GRID),
                u0 + uRange * (rectangle[2] / TEXTURE_GRID),
                v0 + vRange * (rectangle[3] / TEXTURE_GRID));
    }

    /**
     * Writes one face. Vertex {@code i} sits at corner {@code start + i}, wrapping, of {@code
     * corners} and takes the region's lower-left, lower-right, upper-right, then upper-left.
     */
    private static void quad(
            PoseStack pose,
            VertexConsumer vc,
            float[] corners,
            int start,
            UvRegion uv,
            Direction normal,
            int light,
            BarTextureStore.BarTextureData color) {
        var last = pose.last();
        var m = last.pose();
        for (int i = 0; i < FACE_VERTICES; i++) {
            int c = ((start + i) % FACE_VERTICES) * CORNER_COORDINATES;
            vc.addVertex(m, corners[c], corners[c + 1], corners[c + 2])
                    .setColor(color.red(), color.green(), color.blue(), color.alpha())
                    .setUv(i == 1 || i == 2 ? uv.u1() : uv.u0(), i < 2 ? uv.v1() : uv.v0())
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light)
                    .setNormal(last, normal.getStepX(), normal.getStepY(), normal.getStepZ());
        }
    }
}
