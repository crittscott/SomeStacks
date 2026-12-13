package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.util.BarCubeIdx;
import com.github.crittscott.somestacks.util.StackItemStorage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.function.Function;

/**
 * Loader-neutral renderer for a Bar Stack's 64 bars. It ignores the stored item's model entirely:
 * every bar is the same cuboid, drawn with a texture and tint looked up per item in {@link
 * BarTextureStore}, so a Bar Stack looks like bars rather than like stacked ingot items.
 *
 * <p>Bars go into the solid render type in one pass, and their vertices are wound per face so the
 * texture runs along each bar's long axis whichever way its layer lies.
 */
public class BarStackBER implements BlockEntityRenderer<BarStackBE> {
    /**
     * Units of the bar texture's layout grid per model pixel of bar face. Declared first because
     * the face sizes below are computed from it.
     */
    private static final float GRID_UNITS_PER_PIXEL = 4f;

    // Every bar has the same shape, whichever way its layer runs; layer 0 merely names one. The
    // texture lays the top (length x width), a long side (length x height), and an end cap
    // (width x height) one below another from the grid's top-left corner. Each rectangle below is
    // {u0, v0, u1, v1} on that grid, declared after the sizes it is computed from.

    /** A bar's height, in layout grid units. */
    private static final float BAR_GRID_HEIGHT =
            (float) BarCubeIdx.barHeight(0) * GRID_UNITS_PER_PIXEL;

    /** A bar's long-axis length, in layout grid units. */
    private static final float BAR_GRID_LENGTH =
            (float) Math.max(BarCubeIdx.barWidth(0), BarCubeIdx.barDepth(0)) * GRID_UNITS_PER_PIXEL;

    /** A bar's short horizontal span, in layout grid units. */
    private static final float BAR_GRID_WIDTH =
            (float) Math.min(BarCubeIdx.barWidth(0), BarCubeIdx.barDepth(0)) * GRID_UNITS_PER_PIXEL;

    private static final float[] TOP_BOTTOM_RECT = {0f, 0f, BAR_GRID_LENGTH, BAR_GRID_WIDTH};
    private static final float[] LONG_SIDE_RECT = {
        0f, BAR_GRID_WIDTH, BAR_GRID_LENGTH, BAR_GRID_WIDTH + BAR_GRID_HEIGHT
    };
    private static final float[] END_CAP_RECT = {
        0f, BAR_GRID_WIDTH + BAR_GRID_HEIGHT, BAR_GRID_WIDTH, BAR_GRID_WIDTH + 2 * BAR_GRID_HEIGHT
    };

    /**
     * Coordinates per corner, and floats per pose-space axis direction in {@code render}'s array.
     */
    private static final int COORDS = 3;

    private static final IdentityHashMap<TextureAtlasSprite, UvRegion[]> SPRITE_REGIONS =
            new IdentityHashMap<>();

    /** Units along each edge of the bar texture's layout grid, which spans the whole sprite. */
    private static final float TEXTURE_GRID = 32f;

    /** Advanced by each resource reload, expiring every block's prepared bars. */
    private static int resourceGeneration;

    /** Releases atlas coordinates and expires prepared bars when resource textures change. */
    public static void onResourceReload() {
        resourceGeneration++;
        SPRITE_REGIONS.clear();
    }

    // regions is the per-sprite array SPRITE_REGIONS owns; emitBar only reads it, and record
    // equality of these prepared bars is never used.
    /**
     * One prepared bar: its bounds in block coordinates, whether its layer runs north-south, its
     * atlas regions, and its tint.
     */
    @SuppressWarnings("ArrayRecordComponent")
    private record BarRenderData(
            float minX,
            float minY,
            float minZ,
            float maxX,
            float maxY,
            float maxZ,
            boolean rotated,
            UvRegion[] regions,
            int red,
            int green,
            int blue,
            int alpha) {}

    /** Prepared bars for one block's contents, valid until its contents or resources change. */
    private record BarCache(int generation, List<BarRenderData> bars) {}

    /**
     * One face of a bar: its corners, the texture region it shows, its outward axis and sign, and
     * whether its texture is turned a quarter. {@code corners} holds one bit per coordinate, in X,
     * Y, Z order for each of the four corners in winding order: clear for the bar's minimum on that
     * axis, set for its maximum.
     */
    private record BarFace(
            int corners, FaceRegion region, Direction.Axis axis, int sign, boolean turned) {}

    /** Which of a layer's texture regions a face shows. */
    private enum FaceRegion {
        TOP,
        X_FACE,
        Z_FACE
    }

    // The faces wound outward. North-south layers reorder the top and bottom vertices to turn the
    // top texture a quarter, so the texture runs along the bar.
    private static final BarFace PLUS_Z =
            new BarFace(corners("001 101 111 011"), FaceRegion.Z_FACE, Direction.Axis.Z, 1, false);
    private static final BarFace MINUS_Z =
            new BarFace(corners("100 000 010 110"), FaceRegion.Z_FACE, Direction.Axis.Z, -1, false);
    private static final BarFace PLUS_X =
            new BarFace(corners("101 100 110 111"), FaceRegion.X_FACE, Direction.Axis.X, 1, false);
    private static final BarFace MINUS_X =
            new BarFace(corners("000 001 011 010"), FaceRegion.X_FACE, Direction.Axis.X, -1, false);

    /** Faces of a bar in an east-west layer. */
    private static final List<BarFace> EW_FACES =
            List.of(
                    PLUS_Z,
                    MINUS_Z,
                    PLUS_X,
                    MINUS_X,
                    new BarFace(
                            corners("011 111 110 010"), FaceRegion.TOP, Direction.Axis.Y, 1, false),
                    new BarFace(
                            corners("000 100 101 001"),
                            FaceRegion.TOP,
                            Direction.Axis.Y,
                            -1,
                            false));

    /** Faces of a bar in a north-south layer. */
    private static final List<BarFace> NS_FACES =
            List.of(
                    PLUS_Z,
                    MINUS_Z,
                    PLUS_X,
                    MINUS_X,
                    new BarFace(
                            corners("010 011 111 110"), FaceRegion.TOP, Direction.Axis.Y, 1, true),
                    new BarFace(
                            corners("100 101 001 000"),
                            FaceRegion.TOP,
                            Direction.Axis.Y,
                            -1,
                            false));

    /**
     * Creates the Bar renderer. It keeps no per-instance state; each block's prepared bars live in
     * its render cache, and atlas regions are cached statically until {@link #onResourceReload()}.
     *
     * @param ctx the block entity renderer context supplied at registration; unused
     */
    public BarStackBER(BlockEntityRendererProvider.Context ctx) {}

    /**
     * Draws every bar straight from its block-coordinate bounds through the block's own pose, so no
     * per-bar pose is pushed. All six faces are written and culling is left to the GPU: a test
     * against the camera would also run in shader packs' shadow passes, which draw with the
     * player's pose and need the faces that point at the light.
     */
    @Override
    public void render(
            BarStackBE be,
            float partialTick,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            int overlay) {
        List<BarRenderData> bars = prepare(be);
        if (bars.isEmpty()) return;
        VertexConsumer vc = buffers.getBuffer(RenderType.solid());
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        // The pose-space directions of +X, +Y and +Z are the normal matrix's columns.
        float[] axes = {
            n.m00(), n.m01(), n.m02(), n.m10(), n.m11(), n.m12(), n.m20(), n.m21(), n.m22()
        };
        for (BarRenderData bar : bars) {
            emitBar(m, axes, vc, light, bar);
        }
    }

    /** Resolves textures, sprites, and UVs once per content or resource change. */
    private static List<BarRenderData> prepare(BarStackBE be) {
        if (be.renderCache() instanceof BarCache cache
                && cache.generation() == resourceGeneration) {
            return cache.bars();
        }
        StackItemStorage handler = be.getItems();
        Function<ResourceLocation, TextureAtlasSprite> atlas =
                Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        List<BarRenderData> bars = new ArrayList<>();
        for (int idx = 0; idx < BarStackBE.SLOTS; idx++) {
            ItemStack stack = handler.getStackInSlot(idx);
            if (stack.isEmpty()) continue;
            BarTextureStore.BarTextureData textureData = BarTextureStore.getTexture(stack);
            TextureAtlasSprite sprite = atlas.apply(textureData.texture());
            AABB box = BarCubeIdx.localBox(idx);
            bars.add(
                    new BarRenderData(
                            (float) box.minX,
                            (float) box.minY,
                            (float) box.minZ,
                            (float) box.maxX,
                            (float) box.maxY,
                            (float) box.maxZ,
                            !BarCubeIdx.isEWLayer(idx / BarCubeIdx.LAYER_SIZE),
                            regions(sprite),
                            textureData.red(),
                            textureData.green(),
                            textureData.blue(),
                            textureData.alpha()));
        }
        List<BarRenderData> prepared = List.copyOf(bars);
        be.setRenderCache(new BarCache(resourceGeneration, prepared));
        return prepared;
    }

    private static UvRegion[] regions(TextureAtlasSprite sp) {
        return SPRITE_REGIONS.computeIfAbsent(
                sp,
                sprite -> {
                    float u0 = sprite.getU0(), v0 = sprite.getV0();
                    float uRange = sprite.getU1() - u0, vRange = sprite.getV1() - v0;
                    return new UvRegion[] {
                        region(u0, v0, uRange, vRange, TOP_BOTTOM_RECT),
                        region(u0, v0, uRange, vRange, LONG_SIDE_RECT),
                        region(u0, v0, uRange, vRange, END_CAP_RECT)
                    };
                });
    }

    /**
     * Writes one bar's six faces. {@code axes} holds the pose-space directions of +X, +Y and +Z,
     * {@link #COORDS} floats each.
     */
    private static void emitBar(
            Matrix4f m, float[] axes, VertexConsumer vc, int light, BarRenderData bar) {
        UvRegion[] regions = bar.regions();
        UvRegion top = regions[0], longSide = regions[1], endCap = regions[2];

        // East-west layers lay their bars along X, so the Z faces are the long sides and the X
        // faces the end caps. North-south layers lay them along Z and the two trade places.
        UvRegion zFace = bar.rotated() ? endCap : longSide;
        UvRegion xFace = bar.rotated() ? longSide : endCap;

        for (BarFace face : bar.rotated() ? NS_FACES : EW_FACES) {
            UvRegion region =
                    switch (face.region()) {
                        case TOP -> top;
                        case X_FACE -> xFace;
                        case Z_FACE -> zFace;
                    };
            emitFace(m, vc, light, bar, face, region, axes);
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
     * Writes one face of {@code bar}. The vertices take UVs (u0, v1), (u1, v1), (u1, v0), (u0, v0)
     * in order, or (u0, v0), (u1, v0), (u1, v1), (u0, v1) for a turned face; the normal is the
     * face's axis direction from {@code axes}, times its sign.
     */
    private static void emitFace(
            Matrix4f m,
            VertexConsumer vc,
            int light,
            BarRenderData bar,
            BarFace face,
            UvRegion region,
            float[] axes) {
        int axis =
                switch (face.axis()) {
                    case X -> 0;
                    case Y -> COORDS;
                    case Z -> 2 * COORDS;
                };
        float nx = face.sign() * axes[axis];
        float ny = face.sign() * axes[axis + 1];
        float nz = face.sign() * axes[axis + 2];
        float vStart = face.turned() ? region.v0() : region.v1();
        float vEnd = face.turned() ? region.v1() : region.v0();
        int corners = face.corners();
        int r = bar.red(), g = bar.green(), b = bar.blue(), a = bar.alpha();
        for (int i = 0; i < ClientRenderPlatform.QUAD_VERTICES; i++) {
            int bit = i * COORDS;
            float x = (corners >> bit & 1) == 0 ? bar.minX() : bar.maxX();
            float y = (corners >> (bit + 1) & 1) == 0 ? bar.minY() : bar.maxY();
            float z = (corners >> (bit + 2) & 1) == 0 ? bar.minZ() : bar.maxZ();
            float u =
                    i == 0 || i == ClientRenderPlatform.QUAD_VERTICES - 1
                            ? region.u0()
                            : region.u1();
            float v = i < 2 ? vStart : vEnd;
            CubeRenderHelper.vertex(vc, m, x, y, z, u, v, r, g, b, a, light, nx, ny, nz);
        }
    }

    /**
     * Packs four corners written as {@code "xyz xyz xyz xyz"} digits, 0 for a minimum and 1 for a
     * maximum, into {@link BarFace#corners()} bits.
     */
    private static int corners(String digits) {
        String packed = digits.replace(" ", "");
        int bits = 0;
        for (int k = 0; k < packed.length(); k++) {
            if (packed.charAt(k) == '1') {
                bits |= 1 << k;
            }
        }
        return bits;
    }
}
