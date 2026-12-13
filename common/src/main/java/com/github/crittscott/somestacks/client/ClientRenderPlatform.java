package com.github.crittscott.somestacks.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Loader-specific services used by shared client rendering code, and the vanilla item-rendering
 * facts the renderers and model measurers must agree on.
 */
public final class ClientRenderPlatform {
    /** Fixed quad-selection seed used by ItemRenderer for inventory model variants. */
    public static final long ITEM_MODEL_SEED = 42L;

    /** Vertices in one baked quad. */
    public static final int QUAD_VERTICES = 4;

    /**
     * Ints per vertex in a baked quad's vertex data, which is laid out in the block vertex format.
     * Position occupies the first three.
     */
    public static final int VERTEX_STRIDE =
            DefaultVertexFormat.BLOCK.getVertexSize() / Integer.BYTES;

    /**
     * Offset of a vertex's texture coordinates within its block-format data: after the three
     * position floats and the packed color.
     */
    public static final int VERTEX_UV_OFFSET = 4;

    /** {@link Direction#values()} clones its array on every call. */
    private static final Direction[] DIRECTIONS = Direction.values();

    // Each loader's client setup installs this before anything renders.
    @SuppressWarnings("NullAway.Init")
    private static Backend backend;

    private ClientRenderPlatform() {}

    /** One loader's implementation of the item-rendering services shared code needs. */
    public interface Backend {
        /**
         * The sequence of baked models to render for {@code stack} in {@code context}, resolved
         * through the loader's own item renderer so multi-layer items (e.g. a fabulous-graphics
         * double pass) render exactly as they would through vanilla's item rendering path.
         *
         * @param model the stack's item model, as {@code ItemRenderer.getModel} resolves it
         * @param stack the stack being drawn
         * @param context the display context the passes are drawn in
         * @return the models to draw in order; one entry for an ordinary item
         */
        List<BakedModel> renderPasses(
                BakedModel model, ItemStack stack, ItemDisplayContext context);

        /**
         * The tint for layer {@code tintIndex} of {@code stack}, or opaque white when the item has
         * no color provider. A loader seam because vanilla's {@code Minecraft} exposes no item
         * colors accessor in common code; each loader supplies its own route to the registered
         * providers.
         *
         * @param stack the stack whose color provider is asked
         * @param tintIndex the tint index of the quad being colored
         * @return the ARGB tint, opaque white when the item has no color provider
         */
        int itemColor(ItemStack stack, int tintIndex);

        /**
         * The decoded source image of a sprite, every animation frame included, as the atlas keeps
         * it. A loader seam because vanilla keeps the image in a private field: Forge exposes it,
         * Fabric reaches it through an accessor Mixin.
         *
         * @param contents the sprite contents whose image is read
         * @return the atlas-owned image; callers read it and never close it
         */
        NativeImage originalImage(SpriteContents contents);
    }

    private static final float GUI_Y_COUNTER_ROTATION_DEGREES = -45.0f;
    private static final float GUI_X_COUNTER_ROTATION_DEGREES = -30.0f;

    /**
     * Turns the pose so that an item drawn with the GUI display context faces as it does in a FIXED
     * display instead of tilted like an inventory icon: it cancels the 30-degree tilt and 45
     * degrees of the 225-degree turn of the GUI transform vanilla's block model parent gives. The
     * {@code gui} render path and both loaders' GUI measurement call this, so an item is fitted at
     * the angle it is drawn.
     *
     * @param pose the pose stack to rotate, before the item is drawn with the GUI display context
     */
    public static void applyGuiCounterRotation(PoseStack pose) {
        pose.mulPose(Axis.YP.rotationDegrees(GUI_Y_COUNTER_ROTATION_DEGREES));
        pose.mulPose(Axis.XP.rotationDegrees(GUI_X_COUNTER_ROTATION_DEGREES));
    }

    /**
     * The loader's tint for layer {@code tintIndex} of {@code stack}; see {@link
     * Backend#itemColor}.
     *
     * @param stack the stack whose color provider is asked
     * @param tintIndex the tint index of the quad being colored
     * @return the ARGB tint, opaque white when the item has no color provider
     */
    public static int itemColor(ItemStack stack, int tintIndex) {
        return backend.itemColor(stack, tintIndex);
    }

    /**
     * The decoded source image of a sprite; see {@link Backend#originalImage}. The image belongs to
     * the atlas, which closes it when its next reload uploads a replacement and replaces the models
     * that name this sprite in the same step, so a sprite reached through a current model is always
     * readable.
     *
     * @param contents the sprite contents whose image is read
     * @return the atlas-owned image; never close it
     */
    public static NativeImage originalImage(SpriteContents contents) {
        return backend.originalImage(contents);
    }

    /**
     * The quad groups of one render pass in the order {@code ItemRenderer} draws them: the six
     * culled direction groups, then the unculled group, each read with {@code random} reseeded to
     * {@link #ITEM_MODEL_SEED}. The {@code 2d} art, model measurement, and Bar tinting all read an
     * item's quads through this walk, so they read the same quads.
     *
     * @param pass one render pass's baked model
     * @param random the random source to reseed before each read; left seeded afterward
     * @return seven quad lists, the six direction groups in {@link Direction} order and then the
     *     unculled group; any may be empty
     */
    public static List<List<BakedQuad>> quadGroups(BakedModel pass, RandomSource random) {
        List<List<BakedQuad>> groups = new ArrayList<>(DIRECTIONS.length + 1);
        for (Direction direction : DIRECTIONS) {
            random.setSeed(ITEM_MODEL_SEED);
            groups.add(pass.getQuads(null, direction, random));
        }
        random.setSeed(ITEM_MODEL_SEED);
        groups.add(pass.getQuads(null, null, random));
        return groups;
    }

    /**
     * The loader's baked models to render for {@code stack}; see {@link Backend#renderPasses}.
     *
     * @param model the stack's item model, as {@code ItemRenderer.getModel} resolves it
     * @param stack the stack being drawn
     * @param context the display context the passes are drawn in
     * @return the models to draw in order; one entry for an ordinary item
     */
    public static List<BakedModel> renderPasses(
            BakedModel model, ItemStack stack, ItemDisplayContext context) {
        return backend.renderPasses(model, stack, context);
    }

    /**
     * Installs the loader-specific implementation; called once during client setup.
     *
     * @param backend the loader's implementation
     */
    public static void setBackend(Backend backend) {
        ClientRenderPlatform.backend = backend;
    }
}
