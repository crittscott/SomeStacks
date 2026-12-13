package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.client.renderconfig.RenderMode;
import com.github.crittscott.somestacks.client.renderconfig.RenderOffset;
import com.github.crittscott.somestacks.client.renderconfig.RenderProfile;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;
import com.github.crittscott.somestacks.util.StorageCubeIdx;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import javax.annotation.Nullable;

/**
 * Prepares and draws one stored item inside one cell according to its render profile. The Storage
 * and Singles renderers keep each cell's {@link PreparedItem} until the block's contents change or
 * {@link ItemRenderOverrides#profileGeneration()} advances, position a cell, and delegate here;
 * everything about how the item itself is presented lives in this class.
 *
 * <p>The {@code 3d}, {@code gui}, and {@code block} modes hand off to Minecraft's own renderers
 * with the model resolved at preparation. The {@code 2d} mode is the one implemented here: flat
 * item art projected onto the visible faces of a small background cube, which is what makes a wall
 * of stored items readable at a distance. Its backing and its art are drawn in separate calls, so a
 * renderer can draw every backing of a block before any art: each change between the two render
 * types ends the buffer source's batch.
 */
public final class CubeRenderHelper {
    private CubeRenderHelper() {}

    /** Block-atlas sprite of the background cube behind an item's {@code 2d} art. */
    public static final ResourceLocation STACK_CUBE_TEXTURE =
            new ResourceLocation(SomeStacksCommon.MODID, "block/stack_cube");

    /** Block-atlas sprite of the cube drawn in {@code 2d} mode when an item's art is missing. */
    public static final ResourceLocation STACK_CUBE_ERROR_TEXTURE =
            new ResourceLocation(SomeStacksCommon.MODID, "block/stack_cube_error");

    /** {@link Direction#values()} clones its array on every call, and this is a per-item loop. */
    private static final Direction[] DIRECTIONS = Direction.values();

    /** How far outside the cell face the projected art sits, clear of the background cube. */
    private static final float FACE_OFFSET = 0.001f;

    /**
     * How much of a quad's own depth survives the projection, keeping a multi-pass item's layers
     * apart.
     */
    private static final float FACE_DEPTH = 0.01f;

    /** Fraction of the face the art spans, leaving a one-pixel border. */
    private static final float ART_INSET = 0.875f;

    /**
     * Fraction of the cell the 2d background cube spans, leaving it visibly separated from its
     * neighbors.
     */
    private static final float CUBE_INSET = 0.9f;

    /** Block pixels an item's unit cube spans once a stack block's renderer has scaled it. */
    private static final float RENDER_UNIT_PIXELS = 8.0f;

    /**
     * Scale a stack block's renderer applies before handing a cell's contents here: an item's unit
     * cube becomes {@link #RENDER_UNIT_PIXELS} pixels of the 16-pixel block.
     */
    public static final float CELL_RENDER_SCALE = RENDER_UNIT_PIXELS / 16.0f;

    /**
     * Storage's own cell-render scale, grown by the ratio of a Storage cell to a Singles cell so a
     * cell's rendered content fills more of its larger cell, halving the gap between Storage's
     * cells. Storage-only: Singles' cells already tile edge to edge with no gap to absorb growth
     * into.
     */
    public static final float STORAGE_CELL_RENDER_SCALE =
            CELL_RENDER_SCALE * (float) (StorageCubeIdx.CELL_PIXELS / SinglesCubeIdx.CELL_PIXELS);

    /**
     * One Singles cell in those local units, where 1.0 is {@link #RENDER_UNIT_PIXELS}. Storage
     * cells occupy the same local size, because {@link #STORAGE_CELL_RENDER_SCALE} grows the whole
     * frame instead.
     */
    public static final float CELL_LOCAL_SIZE =
            (float) SinglesCubeIdx.CELL_PIXELS / RENDER_UNIT_PIXELS;

    /** The cell's center in the same units, which a cell's contents are drawn about. */
    public static final float CELL_LOCAL_CENTRE = CELL_LOCAL_SIZE / 2.0f;

    /**
     * Rotations mapping the baked model's +Z art plane onto each cube face. All are proper
     * rotations, preserving the art's orientation. SOUTH already matches the source plane and needs
     * none.
     */
    private static final Quaternionf[] FACE_ROTATIONS = new Quaternionf[DIRECTIONS.length];

    /** Corners of each cube face in cell space, wound to face outward. */
    private static final float[][] FACE_CORNERS = new float[DIRECTIONS.length][];

    static {
        FACE_ROTATIONS[Direction.NORTH.get3DDataValue()] = Axis.YP.rotationDegrees(180.0f);
        FACE_ROTATIONS[Direction.EAST.get3DDataValue()] = Axis.YP.rotationDegrees(90.0f);
        FACE_ROTATIONS[Direction.WEST.get3DDataValue()] = Axis.YP.rotationDegrees(-90.0f);
        FACE_ROTATIONS[Direction.UP.get3DDataValue()] = Axis.XP.rotationDegrees(-90.0f);
        FACE_ROTATIONS[Direction.DOWN.get3DDataValue()] = Axis.XP.rotationDegrees(90.0f);

        // spotless:off
        FACE_CORNERS[Direction.SOUTH.get3DDataValue()] = new float[]{0,0,1, 1,0,1, 1,1,1, 0,1,1};
        FACE_CORNERS[Direction.NORTH.get3DDataValue()] = new float[]{1,0,0, 0,0,0, 0,1,0, 1,1,0};
        FACE_CORNERS[Direction.EAST.get3DDataValue()] = new float[]{1,0,1, 1,0,0, 1,1,0, 1,1,1};
        FACE_CORNERS[Direction.WEST.get3DDataValue()] = new float[]{0,0,0, 0,0,1, 0,1,1, 0,1,0};
        FACE_CORNERS[Direction.UP.get3DDataValue()] = new float[]{0,1,1, 1,1,1, 1,1,0, 0,1,0};
        FACE_CORNERS[Direction.DOWN.get3DDataValue()] = new float[]{0,0,0, 1,0,0, 1,0,1, 0,0,1};
        // spotless:on
    }

    /** Reseeded before every quad group, so one instance serves the whole render thread. */
    private static final RandomSource RANDOM = RandomSource.create();

    private static final BakedQuad[] NO_PLATES = new BakedQuad[0];
    private static final BakedQuad[][] NO_ART = new BakedQuad[0][];

    /**
     * The quads of each render pass that survive flat projection. Identity keys match baked-model
     * lifetime: a resource reload replaces every model instance and clears this cache.
     */
    private static final IdentityHashMap<BakedModel, BakedQuad[]> PLATE_CACHE =
            new IdentityHashMap<>();

    /**
     * Items whose block form threw when drawn. Cached so the attempt is made once per bake rather
     * than once per frame for as long as the item is on screen: a renderer that throws partway
     * through a quad leaves the shared buffer mid-quad, and repeating that every frame compounds
     * it.
     */
    private static final Set<Item> BLOCK_RENDER_FAILURES =
            Collections.newSetFromMap(new IdentityHashMap<>());

    /**
     * Items whose model threw while its {@code 2d} art was gathered. Cached so the model is asked
     * once per bake; these draw the error cube until the next resource reload.
     */
    private static final Set<Item> FLAT_CAPTURE_FAILURES =
            Collections.newSetFromMap(new IdentityHashMap<>());

    /**
     * One cube face worth drawing, carrying the transform that lays a quad's art on it and the
     * face's outward normal in the frame the vertices are written in.
     */
    record FaceTarget(Direction face, Matrix4f art, float nx, float ny, float nz) {}

    /**
     * A {@code 2d} item: the plates of each render pass, empty when the model threw, and the
     * background cube's sprite, the error cube's in that case.
     */
    // art holds plate arrays PLATE_CACHE owns; drawing only reads them, and record equality of a
    // prepared item is never used.
    @SuppressWarnings("ArrayRecordComponent")
    record Flat(RenderProfile profile, BakedQuad[][] art, TextureAtlasSprite background)
            implements PreparedItem {}

    /** A {@code 3d}, {@code gui}, or {@code block} item with its model resolved for the stack. */
    record Modeled(RenderProfile profile, BakedModel model) implements PreparedItem {}

    /**
     * One cell's item presentation, resolved once per content, profile, or resource change and
     * drawn every frame. A prepared item holds the item's state at preparation, so a model that
     * changes with time, such as a compass, shows the state it had then.
     */
    sealed interface PreparedItem permits Flat, Modeled {}

    /**
     * Resolves how the nonempty {@code stack} is drawn: its profile and, for {@code 2d}, its flat
     * art, otherwise its model. Everything is resolved before anything is drawn, so a model that
     * throws while its {@code 2d} art is gathered leaves no buffer mid-quad; such an item draws the
     * error cube until the next resource reload.
     *
     * @param stack the nonempty stack to prepare
     * @param level the block entity's level, or null; the model's overrides read it
     * @return the prepared presentation
     */
    static PreparedItem prepare(ItemStack stack, @Nullable Level level) {
        RenderProfile profile = ItemRenderOverrides.resolve(stack);
        if (profile.mode() != RenderMode.TWO_D) {
            return new Modeled(
                    profile,
                    Minecraft.getInstance().getItemRenderer().getModel(stack, level, null, 0));
        }
        Function<ResourceLocation, TextureAtlasSprite> atlas =
                Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        BakedQuad[][] art = captureFlatArt(stack, level);
        return art == null
                ? new Flat(profile, NO_ART, atlas.apply(STACK_CUBE_ERROR_TEXTURE))
                : new Flat(profile, art, atlas.apply(STACK_CUBE_TEXTURE));
    }

    /**
     * Draws a {@code 2d} item's background cube in the current cell and returns the faces the
     * camera can see, which {@link #drawFlatArt} then covers with the item's art. {@code pose} must
     * already be positioned at the cell and is left as it was.
     *
     * @param flat the prepared item
     * @param pose the pose stack, positioned at the cell
     * @param solid the solid-type consumer the backing is written to
     * @param light the packed light to draw with
     * @return the visible faces, each carrying its art transform; empty when none is visible
     */
    static List<FaceTarget> drawFlatBacking(
            Flat flat, PoseStack pose, VertexConsumer solid, int light) {
        pose.pushPose();
        pose.scale(CELL_LOCAL_SIZE, CELL_LOCAL_SIZE, CELL_LOCAL_SIZE);
        pose.translate(0.5f, 0.5f, 0.5f);
        pose.scale(CUBE_INSET, CUBE_INSET, CUBE_INSET);
        pose.translate(-0.5f, -0.5f, -0.5f);
        RenderProfile profile = flat.profile();
        List<FaceTarget> faces = visibleFaces(pose, profile.scale(), profile.offset());
        Matrix4f cube = pose.last().pose();
        for (FaceTarget target : faces) {
            emitBackgroundFace(cube, solid, flat.background(), light, target);
        }
        pose.popPose();
        return faces;
    }

    /**
     * Lays a {@code 2d} item's art on the faces {@link #drawFlatBacking} returned for it.
     *
     * @param flat the prepared item
     * @param stack the stack, whose color providers tint the art
     * @param faces the visible faces of its background cube
     * @param cutout the cutout-type consumer the art is written to
     * @param light the packed light to draw with
     */
    static void drawFlatArt(
            Flat flat, ItemStack stack, List<FaceTarget> faces, VertexConsumer cutout, int light) {
        for (BakedQuad[] plates : flat.art()) {
            emitQuads(cutout, stack, plates, light, faces);
        }
    }

    /**
     * Draws a {@code 3d}, {@code gui}, or {@code block} item in the current cell with its prepared
     * model. {@code pose} must already be positioned at the cell; this method only pushes and pops
     * the transforms the item's own presentation needs.
     *
     * @param modeled the prepared item
     * @param stack the stack being drawn
     * @param pose the pose stack, positioned at the cell; left as it was on return
     * @param buffers the buffers to draw into
     * @param light the packed light to draw with
     * @param blockRenderer the block renderer the {@code block} mode draws with
     */
    static void drawModeled(
            Modeled modeled,
            ItemStack stack,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            BlockRenderDispatcher blockRenderer) {
        RenderProfile profile = modeled.profile();
        float scale = profile.scale();
        RenderOffset offset = profile.offset();
        BakedModel model = modeled.model();
        switch (profile.mode()) {
            case GUI -> renderGuiItem(stack, model, pose, buffers, light, scale, offset);
            case BLOCK ->
                    renderBlockItem(
                            stack, model, pose, buffers, light, blockRenderer, scale, offset);
            // THREE_D: prepare gives every 2d item a Flat, so no Modeled is 2d.
            default -> render3DItem(stack, model, pose, buffers, light, scale, offset);
        }
    }

    private static void render3DItem(
            ItemStack stack,
            BakedModel model,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            float finalScale,
            RenderOffset offset) {
        pose.pushPose();
        applyProfileTransform(pose, finalScale, offset);

        Minecraft.getInstance()
                .getItemRenderer()
                .render(
                        stack,
                        ItemDisplayContext.FIXED,
                        false,
                        pose,
                        buffers,
                        light,
                        OverlayTexture.NO_OVERLAY,
                        model);

        pose.popPose();
    }

    private static void renderGuiItem(
            ItemStack stack,
            BakedModel model,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            float finalScale,
            RenderOffset offset) {
        pose.pushPose();
        applyProfileTransform(pose, finalScale, offset);

        ClientRenderPlatform.applyGuiCounterRotation(pose);

        Minecraft.getInstance()
                .getItemRenderer()
                .render(
                        stack,
                        ItemDisplayContext.GUI,
                        false,
                        pose,
                        buffers,
                        light,
                        OverlayTexture.NO_OVERLAY,
                        model);

        pose.popPose();
    }

    /**
     * The plates of each render pass {@code 2d} lays onto the cube, or null when the item's model
     * has thrown. Everything is resolved before anything is drawn, so a model that throws partway
     * leaves no buffer mid-quad.
     *
     * <p>Resolving the model and its passes stays per stack, so a stack's own state still chooses
     * both: a charged crossbow draws charged, a coated weapon draws its coating. The step from a
     * pass to the quads worth drawing depends on nothing but the pass, and is shared across stacks.
     */
    @Nullable
    private static BakedQuad[][] captureFlatArt(ItemStack stack, @Nullable Level level) {
        Item item = stack.getItem();
        if (FLAT_CAPTURE_FAILURES.contains(item)) {
            return null;
        }
        try {
            BakedModel model =
                    Minecraft.getInstance().getItemRenderer().getModel(stack, level, null, 0);
            List<BakedModel> passes =
                    ClientRenderPlatform.renderPasses(model, stack, ItemDisplayContext.FIXED);
            BakedQuad[][] art = new BakedQuad[passes.size()][];
            for (int i = 0; i < art.length; i++) {
                art[i] = plates(passes.get(i));
            }
            return art;
        } catch (RuntimeException e) {
            FLAT_CAPTURE_FAILURES.add(item);
            SomeStacksCommon.LOGGER.warn(
                    "Item model threw while gathering 2d art for {}; drawing the error cube instead",
                    BuiltInRegistries.ITEM.getKey(item),
                    e);
            return null;
        }
    }

    private static void renderBlockItem(
            ItemStack stack,
            BakedModel model,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            BlockRenderDispatcher blockRenderer,
            float finalScale,
            RenderOffset offset) {
        if (!(stack.getItem() instanceof BlockItem blockItem)) {
            // Block mode has no meaningful rendering path for a non-BlockItem.
            return;
        }

        BlockState blockState = blockItem.getBlock().defaultBlockState();

        // Only a MODEL block has a block form to draw here. Any other shape is drawn by a block
        // entity renderer, and the single-block path would hand our pose stack and a throwaway
        // ItemStack to that renderer with the NONE display context; 3d reaches the same renderer
        // with the real stack under FIXED, and cannot leave the pose stack unbalanced.
        if (blockState.getRenderShape() != RenderShape.MODEL
                || BLOCK_RENDER_FAILURES.contains(stack.getItem())) {
            render3DItem(stack, model, pose, buffers, light, finalScale, offset);
            return;
        }

        pose.pushPose();
        applyProfileTransform(pose, finalScale, offset);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.translate(-0.5, -0.5, -0.5);

        try {
            blockRenderer.renderSingleBlock(
                    blockState, pose, buffers, light, OverlayTexture.NO_OVERLAY);
        } catch (Exception e) {
            // A third-party block model that cannot be baked or drawn on its own. The model path
            // works from the pose it is handed and never pushes, so the stack is where we left it.
            pose.popPose();
            if (BLOCK_RENDER_FAILURES.add(stack.getItem())) {
                SomeStacksCommon.LOGGER.warn(
                        "Block rendering threw for {}; drawing it as 3d instead",
                        BuiltInRegistries.ITEM.getKey(stack.getItem()),
                        e);
            }
            render3DItem(stack, model, pose, buffers, light, finalScale, offset);
            return;
        }

        pose.popPose();
    }

    private static BakedQuad[] plates(BakedModel pass) {
        BakedQuad[] cached = PLATE_CACHE.get(pass);
        if (cached == null) {
            cached = gatherPlates(pass);
            PLATE_CACHE.put(pass, cached);
        }
        return cached;
    }

    /**
     * Collects the quads of one pass that the flat projection can show. An item model lays its art
     * on a front and a back plate and hangs a sliver off every span of the sprite's outline. The
     * slivers stand perpendicular to the plates to give a held item its thickness; flattened onto a
     * cell face they are edge-on and cover nothing, and they outnumber the plates by up to a
     * hundred to one.
     */
    private static BakedQuad[] gatherPlates(BakedModel pass) {
        List<BakedQuad> plates = new ArrayList<>(2);
        for (List<BakedQuad> group : ClientRenderPlatform.quadGroups(pass, RANDOM)) {
            collectPlates(group, plates);
        }
        return plates.isEmpty() ? NO_PLATES : plates.toArray(NO_PLATES);
    }

    private static void collectPlates(List<BakedQuad> quads, List<BakedQuad> plates) {
        for (BakedQuad quad : quads) {
            if (quad.getDirection().getAxis() == Direction.Axis.Z) {
                plates.add(quad);
            }
        }
    }

    /**
     * Clears geometry and failure state tied to baked models being replaced by a resource reload.
     */
    public static void onResourceReload() {
        PLATE_CACHE.clear();
        BLOCK_RENDER_FAILURES.clear();
        FLAT_CAPTURE_FAILURES.clear();
    }

    /**
     * The cube faces the camera can see. The level renderer has already translated by the camera
     * position, so the camera sits at this frame's origin and a face is visible exactly when the
     * cell center lies on the face's inward side. The faces that fail the test are behind the
     * opaque background cube, so skipping them removes nothing that could be seen.
     */
    private static List<FaceTarget> visibleFaces(PoseStack pose, float scale, RenderOffset offset) {
        Matrix3f cellNormal = pose.last().normal();
        Vector3f centre = pose.last().pose().transformPosition(new Vector3f(0.5f, 0.5f, 0.5f));

        List<FaceTarget> faces = new ArrayList<>(3);
        for (Direction face : DIRECTIONS) {
            Vector3f normal =
                    cellNormal.transform(
                            new Vector3f(face.getStepX(), face.getStepY(), face.getStepZ()));
            if (centre.dot(normal) >= 0.0f) {
                continue;
            }
            normal.normalize();
            faces.add(
                    new FaceTarget(
                            face,
                            artMatrix(pose, face, scale, offset),
                            normal.x(),
                            normal.y(),
                            normal.z()));
        }
        return faces;
    }

    /**
     * Scales the item by its profile and centers it in the cell, then applies the profile's offset,
     * for the presentations that hand the item to one of Minecraft's renderers.
     */
    private static void applyProfileTransform(PoseStack pose, float scale, RenderOffset offset) {
        pose.scale(scale, scale, scale);
        pose.translate(
                CELL_LOCAL_CENTRE / scale, CELL_LOCAL_CENTRE / scale, CELL_LOCAL_CENTRE / scale);
        pose.translate(offset.x() / scale, offset.y() / scale, offset.z() / scale);
    }

    /**
     * The transform from a baked quad's own coordinates onto one cube face: turn the +Z face onto
     * the target face, sit just outside it keeping a sliver of the quad's own depth, then shrink
     * the art about the face center to leave a border and apply the profile's offset.
     */
    private static Matrix4f artMatrix(
            PoseStack pose, Direction face, float scale, RenderOffset offset) {
        pose.pushPose();

        Quaternionf rotation = FACE_ROTATIONS[face.get3DDataValue()];
        if (rotation != null) {
            pose.translate(0.5f, 0.5f, 0.5f);
            pose.mulPose(rotation);
            pose.translate(-0.5f, -0.5f, -0.5f);
        }

        pose.translate(0.0f, 0.0f, 1.0f + FACE_OFFSET);
        pose.scale(1.0f, 1.0f, FACE_DEPTH);

        pose.translate(0.5f + offset.x(), 0.5f + offset.y(), 0.0f);
        pose.scale(ART_INSET * scale, ART_INSET * scale, 1.0f);
        pose.translate(-0.5f, -0.5f, 0.0f);

        Matrix4f art = new Matrix4f(pose.last().pose());
        pose.popPose();
        return art;
    }

    private static void emitQuads(
            VertexConsumer vc,
            ItemStack stack,
            BakedQuad[] plates,
            int light,
            List<FaceTarget> faces) {
        int tintIndex = Integer.MIN_VALUE;
        int r = 0xFF, g = 0xFF, b = 0xFF;

        // Both plates are kept and the render type's own back-face culling shows the outward one,
        // exactly as it does for an item in the hand.
        for (BakedQuad quad : plates) {
            // Every quad of a layer carries that layer's tint index, so a pass resolves its color
            // once rather than once per quad. Color cannot be cached with the geometry: a potion's
            // and a coated weapon's are per stack.
            if (quad.getTintIndex() != tintIndex) {
                tintIndex = quad.getTintIndex();
                int color =
                        tintIndex >= 0
                                ? ClientRenderPlatform.itemColor(stack, tintIndex)
                                : 0xFFFFFFFF;
                r = FastColor.ARGB32.red(color);
                g = FastColor.ARGB32.green(color);
                b = FastColor.ARGB32.blue(color);
            }

            int[] vertices = quad.getVertices();
            for (FaceTarget target : faces) {
                for (int i = 0; i < ClientRenderPlatform.QUAD_VERTICES; i++) {
                    int base = i * ClientRenderPlatform.VERTEX_STRIDE;
                    int uv = base + ClientRenderPlatform.VERTEX_UV_OFFSET;
                    vertex(
                            vc,
                            target.art(),
                            Float.intBitsToFloat(vertices[base]),
                            Float.intBitsToFloat(vertices[base + 1]),
                            Float.intBitsToFloat(vertices[base + 2]),
                            Float.intBitsToFloat(vertices[uv]),
                            Float.intBitsToFloat(vertices[uv + 1]),
                            r,
                            g,
                            b,
                            0xFF,
                            light,
                            target.nx(),
                            target.ny(),
                            target.nz());
                }
            }
        }
    }

    private static void emitBackgroundFace(
            Matrix4f cell, VertexConsumer vc, TextureAtlasSprite sp, int light, FaceTarget target) {
        float[] c = FACE_CORNERS[target.face().get3DDataValue()];
        float u0 = sp.getU0(), v0 = sp.getV0(), u1 = sp.getU1(), v1 = sp.getV1();

        float nx = target.nx(), ny = target.ny(), nz = target.nz();
        vertex(vc, cell, c[0], c[1], c[2], u0, v1, 0xFF, 0xFF, 0xFF, 0xFF, light, nx, ny, nz);
        vertex(vc, cell, c[3], c[4], c[5], u1, v1, 0xFF, 0xFF, 0xFF, 0xFF, light, nx, ny, nz);
        vertex(vc, cell, c[6], c[7], c[8], u1, v0, 0xFF, 0xFF, 0xFF, 0xFF, light, nx, ny, nz);
        vertex(vc, cell, c[9], c[10], c[11], u0, v0, 0xFF, 0xFF, 0xFF, 0xFF, light, nx, ny, nz);
    }

    /**
     * Writes one vertex with no overlay, for this class's {@code 2d} faces and the Bar renderer's
     * bars. The position is transformed here rather than through {@link
     * VertexConsumer#vertex(Matrix4f, float, float, float)}, which allocates a vector per call. The
     * normal is written as given, already in the frame of the written position: the {@code 2d}
     * faces pass the cube face's rather than the source quad's, so lighting reads the surface the
     * art lies on instead of the direction of an extruded sprite edge.
     */
    static void vertex(
            VertexConsumer vc,
            Matrix4f m,
            float x,
            float y,
            float z,
            float u,
            float v,
            int r,
            int g,
            int b,
            int a,
            int light,
            float nx,
            float ny,
            float nz) {
        vc.vertex(
                        m.m00() * x + m.m10() * y + m.m20() * z + m.m30(),
                        m.m01() * x + m.m11() * y + m.m21() * z + m.m31(),
                        m.m02() * x + m.m12() * y + m.m22() * z + m.m32())
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(nx, ny, nz)
                .endVertex();
    }
}
