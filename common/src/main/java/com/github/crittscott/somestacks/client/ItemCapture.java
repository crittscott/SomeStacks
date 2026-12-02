package com.github.crittscott.somestacks.client;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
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
     * A baked quad together with its resolved layer tint and the render type the item submitted it
     * with, which binds the atlas holding the quad's sprite. Baked model geometry is immutable.
     *
     * @param quad the baked quad as the model holds it, untransformed by the capture pose
     * @param color the ARGB tint of the quad's tint layer, or -1 (opaque white) when it has none
     * @param renderType the render type the item submitted the quad with
     */
    public record TintedQuad(BakedQuad quad, int color, RenderType renderType) {}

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
     * @param context the display context to resolve the model for
     * @param level the level supplying model context, or null outside one
     * @param pose the pose the extents are transformed by and the item is submitted under
     * @return the capture, holding bounds, quads, and the special-geometry flag
     */
    public static ItemCapture capture(
            ItemStack stack, ItemDisplayContext context, @Nullable Level level, PoseStack pose) {
        return capture(stack, context, level, pose, true);
    }

    /**
     * Captures baked quads and tints without visiting unused bounds.
     *
     * @param stack the item to resolve
     * @param context the display context to resolve the model for
     * @param level the level supplying model context, or null outside one
     * @param pose the pose the item is submitted under
     * @return the capture, whose {@link #bounds()} is always null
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
                pose, collector, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
        capture.specialGeometry =
                collector.orders.values().stream().anyMatch(SubmitNodeCollection::wasUsed);
        return capture;
    }

    /**
     * Whether the resolved render state has no layers to draw; layers that declare no extents show
     * as null bounds instead.
     *
     * @return true when the item resolved to no layers
     */
    public boolean isEmpty() {
        return renderState.isEmpty();
    }

    /**
     * The baked quads the item submitted, in submission order.
     *
     * @return an unmodifiable copy; empty when the item submitted no baked quads
     */
    public List<TintedQuad> quads() {
        return List.copyOf(quads);
    }

    /**
     * Whether the item submitted anything other than baked quads, such as a special model or entity
     * geometry, which cannot be projected as flat art.
     *
     * @return true when some submission was not a baked item model
     */
    public boolean hasSpecialGeometry() {
        return specialGeometry;
    }

    /**
     * The model's declared extents under the capture pose, or null when none were supplied.
     *
     * @return the extents' bounding box, or null when no extents were visited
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

    private void acceptQuads(int[] tints, List<BakedQuad> submitted, RenderType renderType) {
        for (BakedQuad quad : submitted) {
            int index = quad.tintIndex();
            int tint = index >= 0 && index < tints.length ? tints[index] : -1;
            quads.add(new TintedQuad(quad, tint, renderType));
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
                                        RenderType renderType,
                                        ItemStackRenderState.FoilType foil) {
                                    acceptQuads(tints, submitted, renderType);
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
                RenderType renderType,
                ItemStackRenderState.FoilType foil) {
            acceptQuads(tints, submitted, renderType);
        }
    }
}
