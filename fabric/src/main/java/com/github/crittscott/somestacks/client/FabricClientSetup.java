package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.FabricRegistry;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

/**
 * Fabric's client entry point and client setup: the three block entity renderers, the key binding,
 * and the resource reload listeners behind render overrides, bar textures, and render caches; then
 * the client networking ({@link FabricClientNetworking}) and client events ({@link
 * FabricClientEvents}).
 */
public final class FabricClientSetup implements ClientModInitializer {
    /**
     * The stack modifier, {@code V} by default and rebindable. Held rather than pressed: every
     * gesture asks whether it is down at the moment of the click.
     */
    public static final KeyMapping STACK_MODE_KEY =
            new KeyMapping(
                    ClientGestures.STACK_MODE_KEY_TRANSLATION_KEY,
                    InputConstants.Type.KEYSYM,
                    ClientGestures.STACK_MODE_DEFAULT_KEY,
                    ClientGestures.KEY_CATEGORY_TRANSLATION_KEY);

    private static final ResourceLocation BAR_TEXTURES_LISTENER_ID =
            ResourceLocation.fromNamespaceAndPath(SomeStacksCommon.MODID, "bar_textures");

    private static final ResourceLocation ITEM_OVERRIDES_LISTENER_ID =
            ResourceLocation.fromNamespaceAndPath(SomeStacksCommon.MODID, "item_render_overrides");

    private static final ResourceLocation RENDER_CACHES_LISTENER_ID =
            ResourceLocation.fromNamespaceAndPath(SomeStacksCommon.MODID, "render_caches");

    /** Creates the client entry point; Fabric instantiates it from fabric.mod.json. */
    public FabricClientSetup() {}

    /** Fabric identity for the shared bar-texture reload listener. */
    private static final class BarTextureListener extends BarTextureStore
            implements IdentifiableResourceReloadListener {
        @Override
        public ResourceLocation getFabricId() {
            return BAR_TEXTURES_LISTENER_ID;
        }
    }

    /** Fabric identity for the shared item-render override reload listener. */
    private static final class ItemOverridesListener extends ItemRenderOverrides
            implements IdentifiableResourceReloadListener {
        @Override
        public ResourceLocation getFabricId() {
            return ITEM_OVERRIDES_LISTENER_ID;
        }
    }

    /** Clears baked-model-dependent render caches after a client resource reload. */
    private static final class RenderCacheListener
            implements IdentifiableResourceReloadListener, ResourceManagerReloadListener {
        @Override
        public ResourceLocation getFabricId() {
            return RENDER_CACHES_LISTENER_ID;
        }

        @Override
        public void onResourceManagerReload(ResourceManager resourceManager) {
            SomeStacksClient.onResourceReload();
        }
    }

    /**
     * Registers the renderers, the key binding, and the reload listeners, then the client
     * networking and client events. Fabric runs this once, on the physical client only.
     */
    @Override
    public void onInitializeClient() {
        BlockEntityRenderers.register(FabricRegistry.STORAGE_STACK_BE, GridStackBER::storage);
        BlockEntityRenderers.register(FabricRegistry.SINGLES_STACK_BE, GridStackBER::singles);
        BlockEntityRenderers.register(FabricRegistry.BAR_STACK_BE, BarStackBER::new);

        KeyBindingHelper.registerKeyBinding(STACK_MODE_KEY);

        ResourceManagerHelper clientResources =
                ResourceManagerHelper.get(PackType.CLIENT_RESOURCES);
        clientResources.registerReloadListener(new ItemOverridesListener());
        clientResources.registerReloadListener(new BarTextureListener());
        clientResources.registerReloadListener(new RenderCacheListener());

        FabricClientNetworking.init();
        FabricClientEvents.init();
    }
}
