package com.github.crittscott.somestacks.network;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.client.ClientServerSettings;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The mod's payloads and their handler registration. Every packet class is shared; this binds the
 * shared {@code TYPE}/{@code STREAM_CODEC} pair to NeoForge's payload system.
 *
 * <p>The server-to-client payload goes straight to the shared {@link ClientServerSettings}, which
 * uses no client-only Minecraft class and receives the context player as a plain {@code Player}, so
 * a dedicated server registering the handler loads nothing client-only. NeoForge rejects peers
 * whose registrar version does not match the shared protocol version or which omit a required
 * payload.
 */
public final class NeoForgeNetworking {
    private NeoForgeNetworking() {}

    /**
     * Mod-bus listener that registers the gesture-state payload to the server and the config
     * snapshot to the client under the shared protocol version.
     *
     * @param event the payload registration event that supplies the registrar
     */
    public static void onRegisterPayloadHandlers(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar =
                event.registrar(Integer.toString(SomeStacksCommon.PROTOCOL_VERSION));

        // A play-to-server payload's context player is the sending server player.
        registrar.playToServer(
                GestureStatePkt.TYPE,
                GestureStatePkt.STREAM_CODEC,
                (payload, context) ->
                        GestureStatePkt.handleServer(payload, (ServerPlayer) context.player()));

        registrar.playToClient(
                ConfigSyncPkt.TYPE,
                ConfigSyncPkt.STREAM_CODEC,
                (payload, context) -> ClientServerSettings.apply(payload, context.player()));
    }
}
