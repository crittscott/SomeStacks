package com.github.crittscott.somestacks.client.measure;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.client.ClientRenderPlatform;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Measures the geometry an item draws, by letting vanilla's item renderer draw it once into a
 * buffer that only records vertex positions. The same {@code renderStatic} call the {@code 3d} and
 * {@code gui} render paths make performs override resolution, the display transform (and any model
 * the loader substitutes for it), the -0.5 origin shift, every render pass, and the dispatch to a
 * custom item renderer, so a custom-drawn item such as a shield or chest is measured from what it
 * actually draws on both loaders.
 */
public final class ModelMeasurement {
    private static final Set<Item> REPORTED_FAILURES =
            Collections.newSetFromMap(new IdentityHashMap<>());

    // Each loader's client initializer installs this before anything is measured.
    @SuppressWarnings("NullAway.Init")
    private static Backend backend;

    private ModelMeasurement() {}

    /**
     * What a measurement found about an item's drawn geometry.
     *
     * @param gui3d the resolved baked model's own dimensionality signal
     * @param flatProjectionAvailable whether the shared 2-D renderer can draw the item, which it
     *     can only when the item's model exposes quads directly
     */
    public record Result(boolean gui3d, boolean flatProjectionAvailable, @Nullable AABB bounds) {}

    /** The loader's part of measurement, installed once by its client initializer. */
    public interface Backend {
        /**
         * Whether the model the item renderer draws for {@code model} in {@code context} reports
         * itself 3-D. A loader seam because Forge's renderer may substitute another model for the
         * display context, and the substitute is the one drawn.
         *
         * @param model the stack's item model, as {@code ItemRenderer.getModel} resolves it
         * @param context the display context the item is drawn in
         * @return true when the drawn model reports itself 3-D
         */
        boolean gui3d(BakedModel model, ItemDisplayContext context);
    }

    /** Accumulates the axis-aligned bounds of the points it is given. */
    private static final class BoundsCollector {
        private boolean any;
        private float maxX = Float.NEGATIVE_INFINITY;
        private float maxY = Float.NEGATIVE_INFINITY;
        private float maxZ = Float.NEGATIVE_INFINITY;
        private float minX = Float.POSITIVE_INFINITY;
        private float minY = Float.POSITIVE_INFINITY;
        private float minZ = Float.POSITIVE_INFINITY;

        void accept(float x, float y, float z) {
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
            maxZ = Math.max(maxZ, z);
            any = true;
        }

        /** The bounds of every point accepted, or null when there were none. */
        @Nullable
        AABB bounds() {
            return any ? new AABB(minX, minY, minZ, maxX, maxY, maxZ) : null;
        }
    }

    /** Hands every render type the same position-recording consumer. */
    private static final class CapturingBufferSource implements MultiBufferSource {
        private final CapturingConsumer consumer;

        CapturingBufferSource(BoundsCollector collector) {
            this.consumer = new CapturingConsumer(collector);
        }

        @Nonnull
        @Override
        public VertexConsumer getBuffer(@Nonnull RenderType type) {
            return consumer;
        }
    }

    /**
     * Records each vertex position and ignores every other attribute. Positions arrive here already
     * transformed by the pose the renderer was given: vanilla's quad and model-part writers apply
     * the pose before calling {@link #vertex(double, double, double)}.
     */
    private static final class CapturingConsumer implements VertexConsumer {
        private final BoundsCollector collector;

        CapturingConsumer(BoundsCollector collector) {
            this.collector = collector;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            collector.accept((float) x, (float) y, (float) z);
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }

        @Override
        public void endVertex() {}

        @Override
        public void defaultColor(int r, int g, int b, int a) {}

        @Override
        public void unsetDefaultColor() {}
    }

    /** Whether any render pass of {@code model} exposes quads the 2-D renderer can lay flat. */
    private static boolean exposesQuads(
            ItemStack stack, BakedModel model, ItemDisplayContext context) {
        RandomSource random = RandomSource.create();
        for (BakedModel pass : ClientRenderPlatform.renderPasses(model, stack, context)) {
            for (List<BakedQuad> group : ClientRenderPlatform.quadGroups(pass, random)) {
                if (!group.isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Measures {@code stack} as the {@code 3d} path draws it: the FIXED display context.
     *
     * @param stack the nonempty stack to measure
     * @return what was measured; on a model failure, not flat-projectable and with null bounds
     */
    public static Result measure(ItemStack stack) {
        return measure(stack, ItemDisplayContext.FIXED, false);
    }

    private static Result measure(
            ItemStack stack, ItemDisplayContext context, boolean counterRotate) {
        boolean gui3d = true;
        try {
            ItemRenderer renderer = Minecraft.getInstance().getItemRenderer();
            BakedModel model = renderer.getModel(stack, null, null, 0);
            gui3d = backend.gui3d(model, context);
            boolean flat = exposesQuads(stack, model, context);

            PoseStack pose = new PoseStack();
            if (counterRotate) {
                ClientRenderPlatform.applyGuiCounterRotation(pose);
            }
            BoundsCollector collector = new BoundsCollector();
            renderer.renderStatic(
                    stack,
                    context,
                    LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,
                    pose,
                    new CapturingBufferSource(collector),
                    null,
                    0);
            return new Result(gui3d, flat, collector.bounds());
        } catch (Exception e) {
            reportFailure(stack, context, e);
            return new Result(gui3d, false, null);
        }
    }

    /**
     * Measures {@code stack} as the {@code gui} path draws it: the GUI display context behind
     * {@link ClientRenderPlatform#applyGuiCounterRotation}, so the fit accounts for the
     * presentation.
     *
     * @param stack the nonempty stack to measure
     * @return what was measured; on a model failure, not flat-projectable and with null bounds
     */
    public static Result measureGui(ItemStack stack) {
        return measure(stack, ItemDisplayContext.GUI, true);
    }

    /** New models may fail differently after a resource reload. */
    public static void onResourceReload() {
        REPORTED_FAILURES.clear();
    }

    /** Reports exceptional model failures once per item until resources are reloaded. */
    private static void reportFailure(
            ItemStack stack, ItemDisplayContext context, Exception exception) {
        if (REPORTED_FAILURES.add(stack.getItem())) {
            SomeStacksCommon.LOGGER.warn(
                    "Item model measurement failed for {} in {}; using fallback presentation",
                    BuiltInRegistries.ITEM.getKey(stack.getItem()),
                    context,
                    exception);
        }
    }

    /**
     * Installs the loader's part; each loader's client initializer calls this once.
     *
     * @param backend the loader's implementation
     */
    public static void setBackend(Backend backend) {
        ModelMeasurement.backend = backend;
    }
}
