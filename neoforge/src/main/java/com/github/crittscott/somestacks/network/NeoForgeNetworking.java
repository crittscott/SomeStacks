package com.github.crittscott.somestacks.network;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Registers the shared gesture payload; NeoForge synchronizes policy through its config lifecycle.
 */
public final class NeoForgeNetworking {
    private NeoForgeNetworking() {}

    /**
     * Registers {@link GestureStatePkt} as a client-to-server payload under the mod's protocol
     * version, handled by {@link GestureStatePkt#handleServer}.
     *
     * @param event the NeoForge payload registration event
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
    }
}
