package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.NeoForgeServerConfig;
import com.github.crittscott.somestacks.network.ConfigSyncPkt;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * The client half of NeoForge networking: the sender {@link ClientGestures} uses for gesture state,
 * and the receiver that installs server policy as NeoForge's native config sync delivers it.
 */
public final class NeoForgeClientNetworking {
    private NeoForgeClientNetworking() {}

    /**
     * Publishes server policy from the native config load and reload events and routes the shared
     * gesture-state sender to the server. Runs once from {@link NeoForgeClientSetup#init}.
     *
     * @param modBus the mod's event bus, from the mod constructor
     */
    public static void init(IEventBus modBus) {
        modBus.addListener((ModConfigEvent.Loading event) -> applyPolicy(event.getConfig()));
        modBus.addListener((ModConfigEvent.Reloading event) -> applyPolicy(event.getConfig()));
        ClientGestures.setSender(packet -> ClientPacketDistributor.sendToServer(packet));
    }

    private static void applyPolicy(ModConfig config) {
        NeoForgeServerConfig backend = NeoForgeServerConfig.INSTANCE;
        // A registered config holds the very spec object it was registered with.
        @SuppressWarnings("ReferenceEquality")
        boolean serverSpec = config.getSpec() == backend.spec;
        if (!serverSpec) return;
        ConfigSyncPkt snapshot = ConfigSyncPkt.fromSettings(backend.reload().orElseThrow());
        Minecraft client = Minecraft.getInstance();
        client.execute(() -> ClientServerSettings.apply(snapshot, client.player));
    }
}
