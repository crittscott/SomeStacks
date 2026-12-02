package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.client.ForgeClientSetup;
import com.github.crittscott.somestacks.command.RenderGalleryGenerator;
import com.github.crittscott.somestacks.command.SsCommand;
import com.github.crittscott.somestacks.network.ForgeNetworking;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/**
 * Forge's mod entry point. The constructor installs the platform services, then registers the
 * blocks, block entities, and sound events ({@link ForgeRegistry}), the server config ({@link
 * ForgeServerConfig}), and the network channel ({@link ForgeNetworking}); listeners for server
 * about-to-start and stopped, player login and logout, {@code /ss} command registration, and the
 * render-gallery server tick; and, on the physical client only, {@link ForgeClientSetup}, so the
 * dedicated server never touches client classes.
 *
 * <p>The mod must be present on both sides; there is no client-optional or server-optional mode.
 */
@Mod(SomeStacksCommon.MODID)
public class SomeStacksForge {
    /**
     * Constructed by Forge when it loads the mod; performs the installation and registration the
     * class description lists, then logs the mod version and network protocol.
     */
    // Retain the 1.20.1 mod loading context; Forge's removal warning concerns porting to 1.21.
    @SuppressWarnings("removal")
    public SomeStacksForge() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();

        PlatformServices.install(new ForgePlatformServices());

        ForgeRegistry.init(modBus);
        ForgeServerConfig.register(modBus);
        ForgeNetworking.init();
        MinecraftForge.EVENT_BUS.addListener(this::onServerAboutToStart);
        MinecraftForge.EVENT_BUS.addListener(this::onServerStopped);
        MinecraftForge.EVENT_BUS.addListener(this::onPlayerLogin);
        MinecraftForge.EVENT_BUS.addListener(this::onPlayerLogout);
        MinecraftForge.EVENT_BUS.addListener(this::onRegisterCommands);
        MinecraftForge.EVENT_BUS.addListener(this::onServerTick);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ForgeClientSetup.init(modBus));

        SomeStacksCommon.LOGGER.info(
                "Some Stacks {} initialized on Forge (network protocol {})",
                PlatformServices.modVersion(SomeStacksCommon.MODID),
                SomeStacksCommon.PROTOCOL_VERSION);
    }

    /** Starts common session state and publishes Forge's already-loaded world policy. */
    private void onServerAboutToStart(ServerAboutToStartEvent event) {
        ServerLifecycle.starting();
        ForgeServerConfig.start(event.getServer());
    }

    private void onServerStopped(ServerStoppedEvent event) {
        ForgeServerConfig.stop();
        ServerLifecycle.stopped();
    }

    private void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        ServerLifecycle.login((ServerPlayer) event.getEntity());
    }

    private void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ServerLifecycle.logout(event.getEntity().getUUID());
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        SsCommand.register(event.getDispatcher());
    }

    private void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            RenderGalleryGenerator.onServerTick();
        }
    }
}
