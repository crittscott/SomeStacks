package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.FabricRegistry;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

/**
 * Fabric's client entry point and client setup: the three block entity renderers, the key binding,
 * and the resource reload listeners behind render overrides, bar textures, and render caches; then
 * the client networking ({@link FabricClientNetworking}) and client events ({@link
 * FabricClientEvents}).
 */
public final class FabricClientSetup implements ClientModInitializer {
    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(ClientGestures.KEY_CATEGORY_ID);

    /**
     * The stack modifier, {@link ClientGestures#DEFAULT_STACK_MODE_KEY} by default and rebindable.
     * Held rather than pressed: every gesture asks whether it is down at the moment of the click.
     */
    public static final KeyMapping STACK_MODE_KEY =
            new KeyMapping(
                    ClientGestures.STACK_MODE_KEY_TRANSLATION_KEY,
                    InputConstants.Type.KEYBOARD,
                    ClientGestures.DEFAULT_STACK_MODE_KEY,
                    CATEGORY);

    private static final Identifier BAR_TEXTURES_LISTENER_ID =
            Identifier.fromNamespaceAndPath(SomeStacksCommon.MODID, "bar_textures");

    private static final Identifier ITEM_OVERRIDES_LISTENER_ID =
            Identifier.fromNamespaceAndPath(SomeStacksCommon.MODID, "item_render_overrides");

    private static final Identifier RENDER_CACHES_LISTENER_ID =
            Identifier.fromNamespaceAndPath(SomeStacksCommon.MODID, "render_caches");

    /** Creates the client entry point; Fabric instantiates it from fabric.mod.json. */
    public FabricClientSetup() {}

    /**
     * Registers the renderers, the key binding, and the reload listeners, then the client
     * networking and client events. Fabric runs this once, on the physical client only.
     */
    @Override
    public void onInitializeClient() {
        BlockEntityRenderers.register(FabricRegistry.STORAGE_STACK_BE, GridStackBER::storage);
        BlockEntityRenderers.register(FabricRegistry.SINGLES_STACK_BE, GridStackBER::singles);
        BlockEntityRenderers.register(FabricRegistry.BAR_STACK_BE, BarStackBER::new);

        KeyMappingHelper.registerKeyMapping(STACK_MODE_KEY);

        ResourceLoader clientResources = ResourceLoader.get(PackType.CLIENT_RESOURCES);
        clientResources.registerReloadListener(
                ITEM_OVERRIDES_LISTENER_ID, new ItemRenderOverrides());
        clientResources.registerReloadListener(BAR_TEXTURES_LISTENER_ID, new BarTextureStore());
        clientResources.registerReloadListener(
                RENDER_CACHES_LISTENER_ID,
                (ResourceManagerReloadListener) manager -> SomeStacksClient.onResourceReload());

        FabricClientNetworking.init();
        FabricClientEvents.init();
    }
}
