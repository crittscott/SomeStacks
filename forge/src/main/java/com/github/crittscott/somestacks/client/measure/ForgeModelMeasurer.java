package com.github.crittscott.somestacks.client.measure;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraftforge.client.ForgeHooksClient;

/** Forge's part of {@link ModelMeasurement}. */
public final class ForgeModelMeasurer implements ModelMeasurement.Backend {
    /**
     * Reads the flag off the model Forge's camera-transform hook substitutes for {@code context},
     * which is the one the item renderer draws. The hook transforms the pose it is given, so it
     * gets a scratch pose.
     */
    @Override
    public boolean gui3d(BakedModel model, ItemDisplayContext context) {
        return ForgeHooksClient.handleCameraTransforms(new PoseStack(), model, context, false)
                .isGui3d();
    }
}
