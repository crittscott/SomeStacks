package com.github.crittscott.somestacks.mixin;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.renderer.texture.SpriteContents;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Reads a sprite's decoded source image, which Bar auto-tinting averages. Vanilla keeps the image
 * in a private field with no getter, Fabric API offers none, and the Fabric module has no access
 * widener, so an accessor is the one way to read the image the atlas already decoded instead of
 * decoding the texture file again.
 */
@Mixin(SpriteContents.class)
public interface SpriteContentsAccessor {
    /**
     * The sprite's decoded source image, every animation frame included. The atlas owns and closes
     * it.
     *
     * @return the atlas-owned image
     */
    @Accessor("originalImage")
    NativeImage getOriginalImage();
}
