package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.client.NeoForgeClientSetup;
import com.github.crittscott.somestacks.network.NeoForgeNetworking;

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
 * NeoForge entry point: installs the platform services and the native server config, which NeoForge
 * synchronizes to clients, with its loading and reloading listeners, registers content and the
 * item-resource capability through {@link NeoForgeRegistry} and the payload handlers through {@link
 * NeoForgeNetworking}, and subscribes server about-to-start and stopped, player logout, {@code /ss}
 * command registration, and the end-of-tick server work. Client registration is deferred to {@link
 * NeoForgeClientSetup} so the dedicated server never touches it.
 */
@Mod(SomeStacksCommon.MODID)
public class SomeStacksNeoForge {

    /**
     * Installs the platform services, registers the server config, and subscribes the registers,
     * payloads, and listeners the mod needs.
     *
     * @param modBus the mod's event bus
     * @param container the mod's container, which the server config is registered with
     */
    public SomeStacksNeoForge(IEventBus modBus, ModContainer container) {
        PlatformServices.install(new NeoForgePlatformServices());
        NeoForgeServerConfig config = NeoForgeServerConfig.INSTANCE;
        // Named explicitly: worlds from the preceding release keep their somestacks-server.toml.
        container.registerConfig(
                ModConfig.Type.SYNCED, config.spec, SomeStacksCommon.MODID + "-server.toml");
        ServerConfig.install(config);
        modBus.addListener(config::onLoading);
        modBus.addListener(config::onReloading);

        NeoForgeRegistry.init(modBus);
        modBus.addListener(NeoForgeNetworking::onRegisterPayloadHandlers);

        NeoForge.EVENT_BUS.addListener(this::onServerAboutToStart);
        NeoForge.EVENT_BUS.addListener(this::onPlayerLogout);
        NeoForge.EVENT_BUS.addListener(this::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(this::onServerTick);
        NeoForge.EVENT_BUS.addListener(this::onServerStopped);

        if (FMLEnvironment.getDist() == Dist.CLIENT) {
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
