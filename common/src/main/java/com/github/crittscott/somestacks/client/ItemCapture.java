package com.github.crittscott.somestacks.client;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import javax.annotation.Nullable;

/**
 * Resolves an item through vanilla's model pipeline, visits its declared extents, and records its
 * submitted baked quads and layer tints without drawing. Other submitted features identify special
 * geometry that cannot be projected as flat item art. Each result owns its captured state.
 */
public final class ItemCapture {
    /**
     * A baked quad together with its resolved layer tint. The quad's item render type binds the
     * atlas holding its sprite. Baked model geometry is immutable.
     *
     * @param quad the submitted baked quad
     * @param color the ARGB tint of the quad's tint layer; -1 (opaque white) when the quad is
     *     untinted or its tint index has no layer tint
     */
    public record TintedQuad(BakedQuad quad, int color) {}

    private final ItemStackRenderState renderState = new ItemStackRenderState();
    private final List<TintedQuad> quads = new ArrayList<>();
    private boolean specialGeometry;
    private boolean bounded;
    private float minX = Float.POSITIVE_INFINITY,
            minY = Float.POSITIVE_INFINITY,
            minZ = Float.POSITIVE_INFINITY;
    private float maxX = Float.NEGATIVE_INFINITY,
            maxY = Float.NEGATIVE_INFINITY,
            maxZ = Float.NEGATIVE_INFINITY;

    private ItemCapture() {}

    /**
     * Captures model extents under the supplied pose, including the item's display transform.
     *
     * @param stack the item to resolve
     * @param context the display context the model is resolved for
     * @param level the level used for model resolution, or null when there is none
     * @param pose the pose the extents are transformed by
     * @return the capture, holding quads, tints, special-geometry state, and bounds
     */
    public static ItemCapture capture(
            ItemStack stack, ItemDisplayContext context, @Nullable Level level, PoseStack pose) {
        return capture(stack, context, level, pose, true);
    }

    /**
     * Captures baked quads and tints without visiting unused bounds.
     *
     * @param stack the item to resolve
     * @param context the display context the model is resolved for
     * @param level the level used for model resolution, or null when there is none
     * @param pose the pose passed to the render state's submission
     * @return the capture, holding quads, tints, and special-geometry state; its bounds are null
     */
    public static ItemCapture captureQuads(
            ItemStack stack, ItemDisplayContext context, @Nullable Level level, PoseStack pose) {
        return capture(stack, context, level, pose, false);
    }

    private static ItemCapture capture(
            ItemStack stack,
            ItemDisplayContext context,
            @Nullable Level level,
            PoseStack pose,
            boolean bounds) {
        ItemCapture capture = new ItemCapture();
        Minecraft.getInstance()
                .getItemModelResolver()
                .updateForTopItem(capture.renderState, stack, context, level, null, 0);
        if (capture.renderState.isEmpty()) {
            return capture;
        }
        if (bounds) {
            Vector3f point = new Vector3f();
            capture.renderState.visitExtents(extent -> {
                point.set(extent);
                pose.last().pose().transformPosition(point);
                capture.accept(point.x(), point.y(), point.z());
            });
        }
        CaptureCollector collector = capture.new CaptureCollector();
        capture.renderState.submit(
                pose, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
        capture.specialGeometry =
                collector.orders.values().stream().anyMatch(SubmitNodeCollection::wasUsed);
        return capture;
    }

    /**
     * Whether the resolved render state has no layers to draw; layers that declare no extents show
     * as null bounds instead.
     *
     * @return true if the resolved render state is empty
     */
    public boolean isEmpty() {
        return renderState.isEmpty();
    }

    /**
     * The baked quads the item submitted, in submission order, each with its tint.
     *
     * @return an unmodifiable copy of the captured quads; empty when none were submitted
     */
    public List<TintedQuad> quads() {
        return List.copyOf(quads);
    }

    /**
     * Whether the item submitted anything other than baked item quads, such as a special model
     * renderer, so it cannot be drawn as flat item art.
     *
     * @return true if any non-quad submission was recorded
     */
    public boolean hasSpecialGeometry() {
        return specialGeometry;
    }

    /**
     * The model's declared extents under the capture pose, or null when none were supplied.
     *
     * @return the bounding box of the declared extents, or null when none were visited
     */
    @Nullable
    public AABB bounds() {
        return bounded ? new AABB(minX, minY, minZ, maxX, maxY, maxZ) : null;
    }

    private void accept(float x, float y, float z) {
        minX = Math.min(minX, x);
        minY = Math.min(minY, y);
        minZ = Math.min(minZ, z);
        maxX = Math.max(maxX, x);
        maxY = Math.max(maxY, y);
        maxZ = Math.max(maxZ, z);
        bounded = true;
    }

    private void acceptQuads(int[] tints, List<BakedQuad> submitted) {
        for (BakedQuad quad : submitted) {
            int index = quad.materialInfo().tintIndex();
            int tint = index >= 0 && index < tints.length ? tints[index] : -1;
            quads.add(new TintedQuad(quad, tint));
        }
    }

    /** Native storage retains special submissions for classification; no features are rendered. */
    private final class CaptureCollector extends SubmitNodeStorage {
        private final Map<Integer, SubmitNodeCollection> orders = new TreeMap<>();

        @Override
        public SubmitNodeCollection order(int order) {
            return orders.computeIfAbsent(
                    order,
                    ignored ->
                            new SubmitNodeCollection(this) {
                                @Override
                                public void submitItem(
                                        PoseStack pose,
                                        ItemDisplayContext context,
                                        int light,
                                        int overlay,
                                        int outline,
                                        int[] tints,
                                        List<BakedQuad> submitted,
                                        ItemStackRenderState.FoilType foil) {
                                    acceptQuads(tints, submitted);
                                }
                            });
        }

        @Override
        public void submitItem(
                PoseStack pose,
                ItemDisplayContext context,
                int light,
                int overlay,
                int outline,
                int[] tints,
                List<BakedQuad> submitted,
                ItemStackRenderState.FoilType foil) {
            acceptQuads(tints, submitted);
        }
    }
}
