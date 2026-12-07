package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.client.NeoForgeClientSetup;
import com.github.crittscott.somestacks.network.NeoForgeNetworking;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * NeoForge entry point: installs the platform services and the native server config with its
 * loading and reloading listeners, registers content and the item-handler capability through {@link
 * NeoForgeRegistry} and the payload handlers through {@link NeoForgeNetworking}, and subscribes
 * server about-to-start and stopped, player login and logout, {@code /ss} command registration, and
 * the end-of-tick server work. Client registration is deferred to {@link NeoForgeClientSetup} so
 * the dedicated server never touches it.
 */
@Mod(SomeStacksCommon.MODID)
public class SomeStacksNeoForge {

    /**
     * Installs the platform services and the server config, registers content and the payload
     * handlers, subscribes the server lifecycle, player, command, and tick listeners, and on the
     * physical client runs {@link NeoForgeClientSetup#init}. NeoForge constructs this once from the
     * {@code @Mod} annotation.
     *
     * @param modBus the mod's event bus
     * @param container the mod's container, which registers the server config
     */
    public SomeStacksNeoForge(IEventBus modBus, ModContainer container) {
        PlatformServices.install(new NeoForgePlatformServices());
        NeoForgeServerConfig config = NeoForgeServerConfig.INSTANCE;
        container.registerConfig(ModConfig.Type.SERVER, config.spec);
        ServerConfig.install(config);
        modBus.addListener(config::onLoading);
        modBus.addListener(config::onReloading);

        NeoForgeRegistry.init(modBus);
        modBus.addListener(NeoForgeNetworking::onRegisterPayloadHandlers);

        NeoForge.EVENT_BUS.addListener(this::onServerAboutToStart);
        NeoForge.EVENT_BUS.addListener(this::onPlayerLogin);
        NeoForge.EVENT_BUS.addListener(this::onPlayerLogout);
        NeoForge.EVENT_BUS.addListener(this::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(this::onServerTick);
        NeoForge.EVENT_BUS.addListener(this::onServerStopped);

        if (FMLEnvironment.dist == Dist.CLIENT) {
            NeoForgeClientSetup.init(modBus);
        }

        PlatformServices.logStartup("NeoForge");
    }

    private void onServerAboutToStart(ServerAboutToStartEvent event) {
        SomeStacksServer.onServerStarting(event.getServer());
    }

    private void onServerStopped(ServerStoppedEvent event) {
        SomeStacksServer.onServerStopped();
        NeoForgeServerConfig.INSTANCE.stop();
    }

    private void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        SomeStacksServer.onPlayerJoined((ServerPlayer) event.getEntity());
    }

    private void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SomeStacksServer.onPlayerLeft(event.getEntity().getUUID());
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        SomeStacksServer.registerCommands(event.getDispatcher(), event.getBuildContext());
    }

    private void onServerTick(ServerTickEvent.Post event) {
        SomeStacksServer.onServerTickEnd();
    }
}
