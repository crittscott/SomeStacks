package com.github.crittscott.somestacks.network;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.Objects;
import java.util.function.BiConsumer;

import javax.annotation.Nullable;

/**
 * The mod's payloads and their handler registration. Every packet class is shared; this binds the
 * shared {@code TYPE}/{@code STREAM_CODEC} pair to NeoForge's payload system.
 *
 * <p>The server-to-client payload is delivered to {@link #clientReceiver}, which the physical
 * client installs from {@code NeoForgeClientSetup}; the dedicated server never touches a client
 * rendering class. NeoForge rejects peers whose registrar version does not match the shared
 * protocol version or which omit a required payload.
 */
public final class NeoForgeNetworking {
    private NeoForgeNetworking() {}

    @Nullable private static BiConsumer<ConfigSyncPkt, Player> clientReceiver;

    /**
     * Installed once by {@code NeoForgeClientSetup} on the physical client.
     *
     * @param receiver applies a received config snapshot for the receiving client player; not null
     */
    public static void setClientReceiver(BiConsumer<ConfigSyncPkt, Player> receiver) {
        clientReceiver = Objects.requireNonNull(receiver);
    }

    /**
     * Mod-bus listener that registers the gesture-state payload to the server and the config
     * snapshot to the client under the shared protocol version.
     *
     * @param event the payload registration event that supplies the registrar
     */
    public static void onRegisterPayloadHandlers(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar =
                event.registrar(Integer.toString(SomeStacksCommon.PROTOCOL_VERSION));

        registrar.playToServer(
                GestureStatePkt.TYPE,
                GestureStatePkt.STREAM_CODEC,
                toServer(GestureStatePkt::handleServer));

        registrar.playToClient(
                ConfigSyncPkt.TYPE, ConfigSyncPkt.STREAM_CODEC, NeoForgeNetworking::toClient);
    }

    private static <T extends CustomPacketPayload> IPayloadHandler<T> toServer(
            BiConsumer<T, ServerPlayer> handler) {
        return (payload, context) -> handler.accept(payload, (ServerPlayer) context.player());
    }

    private static void toClient(ConfigSyncPkt payload, IPayloadContext context) {
        Objects.requireNonNull(clientReceiver, "Client packet receiver has not been installed")
                .accept(payload, context.player());
    }
}
