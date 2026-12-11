package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.NeoForgeRegistry;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;

/**
 * NeoForge client setup: the client networking ({@link NeoForgeClientNetworking}) and the mod-bus
 * registration of the three block entity renderers, the key binding, and the resource reload
 * listeners behind render overrides, bar textures, and measured profiles. Client game-bus listeners
 * live in {@link NeoForgeClientEvents}.
 */
public final class NeoForgeClientSetup {
    /** The mod's key-binding category, registered through {@code RegisterKeyMappingsEvent}. */
    private static final KeyMapping.Category CATEGORY =
            new KeyMapping.Category(ClientGestures.KEY_CATEGORY_ID);

    /**
     * The stack modifier, {@link ClientGestures#DEFAULT_STACK_MODE_KEY} by default and rebindable.
     * Held rather than pressed: every gesture asks whether it is down at the moment of the click.
     */
    public static final KeyMapping STACK_MODE_KEY =
            new KeyMapping(
                    ClientGestures.STACK_MODE_KEY_TRANSLATION_KEY,
                    KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYBOARD,
                    ClientGestures.DEFAULT_STACK_MODE_KEY,
                    CATEGORY);

    private static final Identifier BAR_TEXTURES_LISTENER_ID =
            Identifier.fromNamespaceAndPath(SomeStacksCommon.MODID, "bar_textures");

    private static final Identifier ITEM_OVERRIDES_LISTENER_ID =
            Identifier.fromNamespaceAndPath(SomeStacksCommon.MODID, "item_render_overrides");

    private static final Identifier RENDER_CACHES_LISTENER_ID =
            Identifier.fromNamespaceAndPath(SomeStacksCommon.MODID, "render_caches");

    private NeoForgeClientSetup() {}

    /**
     * Runs once from the mod constructor on the physical client: installs the client networking and
     * subscribes the renderer, key, and reload-listener registrations to the mod bus.
     *
     * @param modBus the mod's event bus
     */
    public static void init(IEventBus modBus) {
        NeoForgeClientNetworking.init(modBus);
        modBus.addListener(NeoForgeClientSetup::onRegisterRenderers);
        modBus.addListener(NeoForgeClientSetup::onRegisterKeys);
        modBus.addListener(NeoForgeClientSetup::onRegisterReloadListeners);
    }

    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers evt) {
        evt.registerBlockEntityRenderer(
                NeoForgeRegistry.STORAGE_STACK_BE.get(), GridStackBER::storage);
        evt.registerBlockEntityRenderer(
                NeoForgeRegistry.SINGLES_STACK_BE.get(), GridStackBER::singles);
        evt.registerBlockEntityRenderer(NeoForgeRegistry.BAR_STACK_BE.get(), BarStackBER::new);
    }

    private static void onRegisterKeys(RegisterKeyMappingsEvent evt) {
        evt.registerCategory(CATEGORY);
        evt.register(STACK_MODE_KEY);
    }

    private static void onRegisterReloadListeners(AddClientReloadListenersEvent evt) {
        evt.addListener(ITEM_OVERRIDES_LISTENER_ID, new ItemRenderOverrides());
        evt.addListener(BAR_TEXTURES_LISTENER_ID, new BarTextureStore());
        evt.addListener(
                RENDER_CACHES_LISTENER_ID,
                (ResourceManagerReloadListener) manager -> SomeStacksClient.onResourceReload());
    }
}
