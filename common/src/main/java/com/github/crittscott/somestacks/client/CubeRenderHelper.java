package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.renderconfig.RenderMode;
import com.github.crittscott.somestacks.renderconfig.RenderOffset;
import com.github.crittscott.somestacks.util.CubeGrid;
import com.github.crittscott.somestacks.util.QuarterTurns;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;
import com.github.crittscott.somestacks.util.SlotAccess;
import com.github.crittscott.somestacks.util.StorageCubeIdx;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntUnaryOperator;

import javax.annotation.Nullable;

/**
 * Draws stored items inside their cells according to their render profiles. {@link GridStackBER}
 * hands a Storage or Singles grid to {@link #renderGridItems}, which positions each cell;
 * everything about how the item itself is presented lives in this class.
 *
 * <p>The {@code 3d}, {@code gui}, and {@code block} modes hand off to Minecraft's own renderers.
 * The {@code 2d} mode is the one implemented here: flat item art projected onto the visible faces
 * of a small background cube, which is what makes a wall of stored items readable at a distance.
 *
 * <p>Work is done when something changes. Each distinct stack's profile, item model, and {@code 2d}
 * plates are shared by every grid showing it while retained in a bounded cache, until profiles or
 * resources change or the entry is evicted, so a model that changes with time, such as a compass,
 * shows its state from when it was prepared.
 */
public final class CubeRenderHelper {
    private CubeRenderHelper() {}

    /** The {@code 2d} background cube texture drawn behind captured item art. */
    public static final ResourceLocation STACK_CUBE_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SomeStacksCommon.MODID, "block/stack_cube");

    /** The {@code 2d} background drawn without art for an item whose model threw when captured. */
    public static final ResourceLocation STACK_CUBE_ERROR_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SomeStacksCommon.MODID, "block/stack_cube_error");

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
     * Singles' cell scale, applied by {@link #renderGridItems} at each cell's corner: an item's
     * unit cube becomes {@link #RENDER_UNIT_PIXELS} pixels of the 16-pixel block.
     */
    public static final float CELL_RENDER_SCALE = RENDER_UNIT_PIXELS / 16.0f;

    /**
     * Storage's own cell-render scale, grown by the ratio of a Storage cell to a Singles cell so a
     * cell's rendered content fills more of its cell, halving the gap between Storage's cells.
     * Storage-only: Singles' cells already tile edge to edge with no gap to absorb growth into.
     */
    public static final float STORAGE_CELL_RENDER_SCALE =
            CELL_RENDER_SCALE
                    * (float) StorageCubeIdx.CELL_PIXELS
                    / (float) SinglesCubeIdx.CELL_PIXELS;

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

    /**
     * Corners of each unit-cube face, wound to face outward, as four x, y, z triples starting at
     * the corner that takes the texture's lower-left.
     */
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

    /**
     * Draws every occupied position in a regular Storage or Singles cube grid. {@code pose} is at
     * the block origin; each cell is placed at its corner for {@code blockRotation}, scaled by
     * {@code renderScale}, and turned by {@code itemRotation}'s quarter turns for that slot. Every
     * cell is drawn with {@code cubeLight}.
     *
     * @param items the block's slots
     * @param slots how many slots, starting at 0, to draw
     * @param grid the cell layout of the block
     * @param blockRotation the block's quarter turns, which select each slot's cell
     * @param renderScale the scale applied to each cell's contents
     * @param itemRotation each slot's own quarter turns about the vertical axis, by slot index
     * @param level the level the block entity is in, used when an item's model is prepared; the
     *     item renderer also prepares models without one
     * @param cubeLight the packed light every cell is drawn with
     * @param pose the pose at the block origin
     * @param buffers the buffers to draw into
     * @param blockRenderer the dispatcher that draws items in their block form
     */
    public static void renderGridItems(
            SlotAccess items,
            int slots,
            CubeGrid grid,
            int blockRotation,
            float renderScale,
            IntUnaryOperator itemRotation,
            @Nullable Level level,
            int cubeLight,
            PoseStack pose,
            MultiBufferSource buffers,
            BlockRenderDispatcher blockRenderer) {
        for (int index = 0; index < slots; index++) {
            ItemStack stack = items.getStackInSlot(index);
            if (stack.isEmpty()) {
                continue;
            }

            AABB bounds = grid.localBox(index, blockRotation);

            pose.pushPose();
            pose.translate(bounds.minX, bounds.minY, bounds.minZ);
            pose.scale(renderScale, renderScale, renderScale);

            int quarterTurns = itemRotation.applyAsInt(index);
            if (quarterTurns != 0) {
                pose.translate(CELL_LOCAL_CENTRE, CELL_LOCAL_CENTRE, CELL_LOCAL_CENTRE);
                pose.mulPose(Axis.YP.rotationDegrees(QuarterTurns.degrees(quarterTurns)));
                pose.translate(-CELL_LOCAL_CENTRE, -CELL_LOCAL_CENTRE, -CELL_LOCAL_CENTRE);
            }

            renderItemInCube(stack, pose, buffers, cubeLight, blockRenderer, level);
            pose.popPose();
        }
    }

    /**
     * Items whose block form threw when drawn. Cached so the attempt is made once per bake rather
     * than once per frame for as long as the item is on screen: a renderer that throws partway
     * through a quad leaves the shared buffer mid-quad, and repeating that every frame compounds
     * it.
     */
    private static final Set<Item> BLOCK_RENDER_FAILURES =
            Collections.newSetFromMap(new IdentityHashMap<>());

    /**
     * Items whose model threw while its {@code 2d} art was captured. Cached so the model is asked
     * once per bake; these draw the error cube until the next resource reload.
     */
    private static final Set<Item> FLAT_CAPTURE_FAILURES =
            Collections.newSetFromMap(new IdentityHashMap<>());

    /** The pose {@code 2d} captures run under; render-thread only, and never pushed. */
    private static final PoseStack SCRATCH_POSE = new PoseStack();

    private record CaptureKey(Item item, DataComponentPatch components, int count) {
        static CaptureKey of(ItemStack stack) {
            return new CaptureKey(stack.getItem(), stack.getComponentsPatch(), stack.getCount());
        }
    }

    /**
     * One distinct stack's presentation. A {@code 2d} item carries its plates, or null when its
     * model threw and it draws the error cube; any other mode carries its resolved item model in
     * the GUI or FIXED context, which {@code block} also falls back to.
     */
    private record PreparedItem(
            RenderProfile profile,
            @Nullable List<ItemCapture.TintedQuad> plates,
            @Nullable PreparedModel item) {}

    private record PreparedModel(ItemStack stack, BakedModel model, ItemDisplayContext context) {}

    /** Maximum number of component/count-distinct prepared displays retained across all grids. */
    private static final int MAX_PREPARED_ITEMS = 2048;

    /** Prepared displays in access order, valid for {@link #preparedGeneration} of the profiles. */
    private static final Map<CaptureKey, PreparedItem> PREPARED =
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<CaptureKey, PreparedItem> eldest) {
                    return size() > MAX_PREPARED_ITEMS;
                }
            };

    private static int preparedGeneration = -1;

    // prepareItem resolves an item model for every mode but TWO_D, so item() is set where read.
    @SuppressWarnings("NullAway")
    private static void renderItemInCube(
            ItemStack stack,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            BlockRenderDispatcher blockRenderer,
            @Nullable Level level) {
        PreparedItem prepared = prepared(stack, level);
        RenderProfile profile = prepared.profile();
        float scale = profile.scale();
        RenderOffset offset = profile.offset();

        switch (profile.mode()) {
            case TWO_D -> render2DItem(prepared.plates(), pose, buffers, light, scale, offset);
            case THREE_D ->
                    renderModel(prepared.item(), pose, buffers, light, scale, offset, false);
            case BLOCK ->
                    renderBlockItem(
                            stack,
                            prepared.item(),
                            pose,
                            buffers,
                            light,
                            blockRenderer,
                            scale,
                            offset);
            case GUI -> renderModel(prepared.item(), pose, buffers, light, scale, offset, true);
        }
    }

    /**
     * The nonempty stack's shared presentation, prepared the first time any grid shows it since the
     * profiles or resources last changed or its entry was evicted.
     */
    private static PreparedItem prepared(ItemStack stack, @Nullable Level level) {
        int generation = ItemRenderOverrides.generation();
        if (generation != preparedGeneration) {
            PREPARED.clear();
            preparedGeneration = generation;
        }
        CaptureKey key = CaptureKey.of(stack);
        PreparedItem prepared = PREPARED.get(key);
        if (prepared == null) {
            prepared = prepareItem(stack.copy(), level);
            PREPARED.put(key, prepared);
        }
        return prepared;
    }

    private static PreparedItem prepareItem(ItemStack stack, @Nullable Level level) {
        RenderProfile profile = ItemRenderOverrides.resolve(stack);
        if (profile.mode() == RenderMode.TWO_D) {
            return new PreparedItem(profile, captureFlatArt(stack, level), null);
        }
        ItemDisplayContext context =
                profile.mode() == RenderMode.GUI
                        ? ItemDisplayContext.GUI
                        : ItemDisplayContext.FIXED;
        var model = Minecraft.getInstance().getItemRenderer().getModel(stack, level, null, 0);
        PreparedModel item = new PreparedModel(stack, model, context);
        return new PreparedItem(profile, null, item);
    }

    /** Draws a resolved {@code 3d} or {@code gui} item model centered in the cell. */
    private static void renderModel(
            PreparedModel item,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            float finalScale,
            RenderOffset offset,
            boolean gui) {
        pose.pushPose();
        applyProfileTransform(pose, finalScale, offset);
        if (gui) {
            applyGuiCounterRotation(pose);
        }
        Minecraft.getInstance()
                .getItemRenderer()
                .render(
                        item.stack(),
                        item.context(),
                        false,
                        pose,
                        buffers,
                        light,
                        OverlayTexture.NO_OVERLAY,
                        item.model());
        pose.popPose();
    }

    private static final float GUI_Y_COUNTER_ROTATION_DEGREES = -45.0f;
    private static final float GUI_X_COUNTER_ROTATION_DEGREES = -30.0f;

    /**
     * Turns the pose so that an item drawn with the GUI display context faces as it does in a FIXED
     * display instead of tilted like an inventory icon: it cancels the 30-degree tilt and 45
     * degrees of the 225-degree turn of the GUI transform vanilla's block model parent gives. The
     * {@code gui} render path and GUI measurement both call this, so an item is fitted at the angle
     * it is drawn.
     *
     * @param pose the pose to turn
     */
    public static void applyGuiCounterRotation(PoseStack pose) {
        pose.mulPose(Axis.YP.rotationDegrees(GUI_Y_COUNTER_ROTATION_DEGREES));
        pose.mulPose(Axis.XP.rotationDegrees(GUI_X_COUNTER_ROTATION_DEGREES));
    }

    private static void render2DItem(
            @Nullable List<ItemCapture.TintedQuad> quads,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            float scale,
            RenderOffset offset) {
        pose.pushPose();
        pose.scale(CELL_LOCAL_SIZE, CELL_LOCAL_SIZE, CELL_LOCAL_SIZE);
        pose.translate(0.5f, 0.5f, 0.5f);
        pose.scale(CUBE_INSET, CUBE_INSET, CUBE_INSET);
        pose.translate(-0.5f, -0.5f, -0.5f);
        if (quads == null) {
            render2DItemCube(
                    pose, buffers, List.of(), STACK_CUBE_ERROR_TEXTURE, light, scale, offset);
        } else {
            render2DItemCube(pose, buffers, quads, STACK_CUBE_TEXTURE, light, scale, offset);
        }
        pose.popPose();
    }

    /**
     * The plates {@code 2d} lays onto the cube, or null when the item's model has thrown. The
     * capture records without drawing, so a model that throws partway leaves no buffer mid-quad.
     *
     * <p>An item model lays its art on a front and a back plate and hangs a sliver off every span
     * of the sprite's outline. The slivers stand perpendicular to the plates to give a held item
     * its thickness; flattened onto a cell face they are edge-on and cover nothing, so only quads
     * facing along Z are kept. Both plates are kept and the render type's own back-face culling
     * shows the outward one, exactly as it does for an item in the hand.
     */
    @Nullable
    private static List<ItemCapture.TintedQuad> captureFlatArt(
            ItemStack stack, @Nullable Level level) {
        Item item = stack.getItem();
        if (FLAT_CAPTURE_FAILURES.contains(item)) {
            return null;
        }
        try {
            List<ItemCapture.TintedQuad> plates = new ArrayList<>();
            for (ItemCapture.TintedQuad tinted :
                    ItemCapture.captureQuads(stack, ItemDisplayContext.FIXED, level, SCRATCH_POSE)
                            .quads()) {
                if (tinted.quad().getDirection().getAxis() == Direction.Axis.Z) {
                    plates.add(tinted);
                }
            }
            return List.copyOf(plates);
        } catch (RuntimeException e) {
            FLAT_CAPTURE_FAILURES.add(item);
            SomeStacksCommon.LOGGER.warn(
                    "Item model threw while capturing 2d art for {}; drawing the error cube instead",
                    BuiltInRegistries.ITEM.getKey(item),
                    e);
            return null;
        }
    }

    /**
     * Block mode's half turn about the vertical axis, applied before recentering: it points the
     * block's north face along +Z, the side its south face would otherwise occupy.
     */
    private static final float BLOCK_MODE_Y_ROTATION_DEGREES = 180.0f;

    private static void renderBlockItem(
            ItemStack stack,
            PreparedModel item,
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
            renderModel(item, pose, buffers, light, finalScale, offset, false);
            return;
        }

        pose.pushPose();
        applyProfileTransform(pose, finalScale, offset);
        pose.mulPose(Axis.YP.rotationDegrees(BLOCK_MODE_Y_ROTATION_DEGREES));
        pose.translate(-0.5, -0.5, -0.5);

        try {
            blockRenderer.renderSingleBlock(
                    blockState, pose, buffers, light, OverlayTexture.NO_OVERLAY);
        } catch (RuntimeException e) {
            // A third-party block model that cannot be baked or drawn on its own. The model path
            // works from the pose it is handed and never pushes, so the stack is where we left it.
            pose.popPose();
            if (BLOCK_RENDER_FAILURES.add(stack.getItem())) {
                SomeStacksCommon.LOGGER.warn(
                        "Block rendering threw for {}; drawing it as 3d instead",
                        BuiltInRegistries.ITEM.getKey(stack.getItem()),
                        e);
            }
            renderModel(item, pose, buffers, light, finalScale, offset, false);
            return;
        }

        pose.popPose();
    }

    private static void render2DItemCube(
            PoseStack pose,
            MultiBufferSource buffers,
            List<ItemCapture.TintedQuad> quads,
            ResourceLocation background,
            int light,
            float scale,
            RenderOffset offset) {
        List<FaceTarget> faces = visibleFaces(pose, scale, offset);
        if (faces.isEmpty()) {
            return;
        }

        // Minecraft 1.21.1 names the block atlas, which holds the background sprite, as
        // TextureAtlas.LOCATION_BLOCKS; this checkout keeps that fixed-version reference.
        @SuppressWarnings("deprecation")
        TextureAtlasSprite backgroundSprite =
                Minecraft.getInstance()
                        .getTextureAtlas(TextureAtlas.LOCATION_BLOCKS)
                        .apply(background);
        VertexConsumer solidVc = buffers.getBuffer(RenderType.solid());
        for (FaceTarget target : faces) {
            emitBackgroundFace(pose.last().pose(), solidVc, backgroundSprite, light, target);
        }

        if (quads.isEmpty()) {
            return;
        }
        VertexConsumer vc = buffers.getBuffer(RenderType.cutout());
        emitPlates(vc, quads, light, faces);
    }

    /** Immediately discards prepared models and failure state tied to the replaced resources. */
    static void onResourceReload() {
        PREPARED.clear();
        BLOCK_RENDER_FAILURES.clear();
        FLAT_CAPTURE_FAILURES.clear();
    }

    /**
     * One cube face worth drawing, carrying the transform that lays a quad's art on it and the
     * face's outward normal in the frame the vertices are written in.
     */
    private record FaceTarget(Direction face, Matrix4f art, float nx, float ny, float nz) {}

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

    /** Lays the item's plates onto each visible face. */
    private static void emitPlates(
            VertexConsumer vc,
            List<ItemCapture.TintedQuad> quads,
            int light,
            List<FaceTarget> faces) {
        for (ItemCapture.TintedQuad tinted : quads) {
            BakedQuad quad = tinted.quad();
            int color = tinted.color();
            int r = FastColor.ARGB32.red(color);
            int g = FastColor.ARGB32.green(color);
            int b = FastColor.ARGB32.blue(color);

            int[] vertices = quad.getVertices();
            for (FaceTarget target : faces) {
                for (int i = 0; i < ItemCapture.QUAD_VERTICES; i++) {
                    int base = i * ItemCapture.BLOCK_VERTEX_STRIDE;
                    int position = base + ItemCapture.BLOCK_POSITION_OFFSET;
                    int uv = base + ItemCapture.BLOCK_UV_OFFSET;
                    vertex(
                            vc,
                            target.art(),
                            Float.intBitsToFloat(vertices[position]),
                            Float.intBitsToFloat(vertices[position + 1]),
                            Float.intBitsToFloat(vertices[position + 2]),
                            Float.intBitsToFloat(vertices[uv]),
                            Float.intBitsToFloat(vertices[uv + 1]),
                            r,
                            g,
                            b,
                            light,
                            target);
                }
            }
        }
    }

    private static void emitBackgroundFace(
            Matrix4f cell, VertexConsumer vc, TextureAtlasSprite sp, int light, FaceTarget target) {
        float[] c = FACE_CORNERS[target.face().get3DDataValue()];
        float u0 = sp.getU0(), v0 = sp.getV0(), u1 = sp.getU1(), v1 = sp.getV1();

        vertex(vc, cell, c[0], c[1], c[2], u0, v1, 0xFF, 0xFF, 0xFF, light, target);
        vertex(vc, cell, c[3], c[4], c[5], u1, v1, 0xFF, 0xFF, 0xFF, light, target);
        vertex(vc, cell, c[6], c[7], c[8], u1, v0, 0xFF, 0xFF, 0xFF, light, target);
        vertex(vc, cell, c[9], c[10], c[11], u0, v0, 0xFF, 0xFF, 0xFF, light, target);
    }

    /**
     * The corners of one unit-cube face, shared with {@link BarStackBER} so both draw a face with
     * the same winding. Callers only read the array.
     *
     * @param face the face
     * @return four x, y, z triples wound to face outward, starting at the corner that takes the
     *     texture's lower-left
     */
    static float[] faceCorners(Direction face) {
        return FACE_CORNERS[face.get3DDataValue()];
    }

    /**
     * Writes one vertex. The position is transformed here rather than through {@link
     * VertexConsumer#addVertex(Matrix4f, float, float, float)}, which allocates a vector per call,
     * and the normal is the cube face's rather than the source quad's, so lighting reads the
     * surface the art lies on instead of the direction of an extruded sprite edge.
     */
    private static void vertex(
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
            int light,
            FaceTarget target) {
        vc.addVertex(
                        m.m00() * x + m.m10() * y + m.m20() * z + m.m30(),
                        m.m01() * x + m.m11() * y + m.m21() * z + m.m31(),
                        m.m02() * x + m.m12() * y + m.m22() * z + m.m32())
                .setColor(r, g, b, 0xFF)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(target.nx(), target.ny(), target.nz());
    }
}
