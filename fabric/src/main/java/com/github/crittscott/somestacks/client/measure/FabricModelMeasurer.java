package com.github.crittscott.somestacks.client.measure;

import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;

/** Fabric's part of {@link ModelMeasurement}. */
public final class FabricModelMeasurer implements ModelMeasurement.Backend {
    /** Fabric's item renderer draws the model it resolved, whatever the display context. */
    @Override
    public boolean gui3d(BakedModel model, ItemDisplayContext context) {
        return model.isGui3d();
    }
}
