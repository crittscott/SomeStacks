package com.github.crittscott.somestacks.client.measure;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.client.CubeRenderHelper;
import com.github.crittscott.somestacks.client.ItemCapture;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;

/**
 * Measures the resolved item model through vanilla's declared extents, including the display
 * transform and origin shift. Submitted features determine whether flat projection is available.
 */
public final class ModelMeasurement {
    private ModelMeasurement() {}

    /**
     * What a measurement found about an item's drawn geometry.
     *
     * @param flatProjectionAvailable whether the shared 2-D renderer can draw the geometry that
     *     produced these bounds
     * @param bounds the drawn geometry's bounds, or null when nothing was drawn
     * @param failure why no usable bounds were measured, or null on success
     */
    public record Result(
            boolean flatProjectionAvailable, @Nullable AABB bounds, @Nullable String failure) {}

    /**
     * Measures as the {@code 3d} path draws: the FIXED display context.
     *
     * @param stack the item to measure
     * @return the measured bounds, or a failure reason when none could be measured
     */
    public static Result measure(ItemStack stack) {
        return measure(stack, ItemDisplayContext.FIXED, false);
    }

    /**
     * Measures as the {@code gui} path draws: the GUI display context behind the same
     * counter-rotation that path applies, so the fit accounts for the tilted presentation.
     *
     * @param stack the item to measure
     * @return the measured bounds, or a failure reason when none could be measured
     */
    public static Result measureGui(ItemStack stack) {
        return measure(stack, ItemDisplayContext.GUI, true);
    }

    private static Result measure(
            ItemStack stack, ItemDisplayContext context, boolean counterRotate) {
        try {
            PoseStack pose = new PoseStack();
            if (counterRotate) {
                CubeRenderHelper.applyGuiCounterRotation(pose);
            }
            ItemCapture capture = ItemCapture.capture(stack, context, null, pose);
            if (capture.isEmpty()) {
                return new Result(false, null, "item resolves to no model");
            }
            AABB bounds = capture.bounds();
            if (bounds == null) {
                return new Result(false, null, "item supplies no model extents");
            }
            // Only baked item quads can be laid onto a cube face; special features stay in 3-D.
            boolean flat = !capture.hasSpecialGeometry() && !capture.quads().isEmpty();
            return new Result(flat, bounds, null);
        } catch (Exception e) {
            // Callers cache the result per item until the next resource reload, so this logs once.
            SomeStacksCommon.LOGGER.warn(
                    "Could not measure {} in the {} display context; using {}",
                    BuiltInRegistries.ITEM.getKey(stack.getItem()),
                    context.getSerializedName(),
                    context == ItemDisplayContext.GUI
                            ? "the FIXED-context measurement"
                            : "the default 3-D profile",
                    e);
            return new Result(false, null, "measurement threw: " + e);
        }
    }
}
