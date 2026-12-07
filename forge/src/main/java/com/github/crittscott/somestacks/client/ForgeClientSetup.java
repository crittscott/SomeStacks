package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.ForgeRegistry;
import com.github.crittscott.somestacks.client.measure.AutoRenderProfiles;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.eventbus.api.bus.BusGroup;

import org.lwjgl.glfw.GLFW;

/**
 * Forge client setup: the client networking ({@link ForgeClientNetworking}) and the mod-bus
 * registration of the three block entity renderers, the key binding, and the resource reload
 * listeners behind render overrides, bar textures, and measured profiles. Client game-bus listeners
 * live in {@link ForgeClientEvents}.
 */
public final class ForgeClientSetup {
    /**
     * The stack modifier, {@code V} by default and rebindable. Held rather than pressed: every
     * gesture asks whether it is down at the moment of the click.
     */
    public static final KeyMapping STACK_MODE_KEY =
            new KeyMapping(
                    ClientGestures.STACK_MODE_KEY_TRANSLATION_KEY,
                    KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYSYM,
                    GLFW.GLFW_KEY_V,
                    ClientGestures.KEY_CATEGORY_TRANSLATION_KEY);

    private ForgeClientSetup() {}

    /**
     * Runs once from the mod constructor on the physical client: installs the client networking and
     * subscribes the renderer, key, and reload-listener registrations to the mod bus.
     *
     * @param modBus the mod's event bus group
     */
    public static void init(BusGroup modBus) {
        ForgeClientNetworking.init();
        EntityRenderersEvent.RegisterRenderers.getBus(modBus)
                .addListener(ForgeClientSetup::onRegisterRenderers);
        RegisterKeyMappingsEvent.getBus(modBus).addListener(ForgeClientSetup::onRegisterKeys);
        RegisterClientReloadListenersEvent.getBus(modBus)
                .addListener(ForgeClientSetup::onRegisterReloadListeners);
    }

    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers evt) {
        evt.registerBlockEntityRenderer(
                ForgeRegistry.STORAGE_STACK_BE.get(), GridStackBER::storage);
        evt.registerBlockEntityRenderer(
                ForgeRegistry.SINGLES_STACK_BE.get(), GridStackBER::singles);
        evt.registerBlockEntityRenderer(ForgeRegistry.BAR_STACK_BE.get(), BarStackBER::new);
    }

    private static void onRegisterKeys(RegisterKeyMappingsEvent evt) {
        evt.register(STACK_MODE_KEY);
    }

    private static void onRegisterReloadListeners(RegisterClientReloadListenersEvent evt) {
        evt.registerReloadListener(new ItemRenderOverrides());
        evt.registerReloadListener(new BarTextureStore());
        evt.registerReloadListener(
                (ResourceManagerReloadListener)
                        manager -> {
                            AutoRenderProfiles.onResourceReload();
                            CubeRenderHelper.onResourceReload();
                        });
    }
}
