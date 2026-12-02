package com.github.crittscott.somestacks.network;

import com.github.crittscott.somestacks.SomeStacksCommon;

import io.netty.handler.codec.DecoderException;

import net.fabricmc.fabric.api.networking.v1.FabricPacket;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PacketType;
import net.fabricmc.fabric.api.networking.v1.ServerLoginConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerLoginNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Fabric's login handshake and the Fabric packet types around the shared packet codecs. */
public final class FabricNetworking {
    /** Channel id of the login query and answer that carry the protocol version handshake. */
    public static final ResourceLocation HANDSHAKE = id("handshake");

    private static final int MAX_PROTOCOL_LENGTH = 16;

    /** Lang key of the disconnect message for a peer without the mod. */
    public static final String MISSING_MOD_KEY = "somestacks.disconnect.protocol";

    private static final String PROTOCOL = String.valueOf(SomeStacksCommon.PROTOCOL_VERSION);
    private static final String VERSION_MISMATCH_KEY = "somestacks.disconnect.version";

    private FabricNetworking() {}

    /** {@link ConfigSyncPkt} as a Fabric packet, decoded on the network thread. */
    public record ConfigSync(ConfigSyncPkt packet) implements FabricPacket {
        /** Fabric packet type for the policy sync packet, sent on the config_sync channel. */
        public static final PacketType<ConfigSync> TYPE =
                PacketType.create(
                        id("config_sync"), buf -> new ConfigSync(ConfigSyncPkt.decode(buf)));

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            ConfigSyncPkt.encode(packet, buf);
        }
    }

    /** {@link GestureStatePkt} as a Fabric packet, decoded on the network thread. */
    public record GestureState(GestureStatePkt packet) implements FabricPacket {
        /** Fabric packet type for the gesture state packet, sent on the gesture_state channel. */
        public static final PacketType<GestureState> TYPE =
                PacketType.create(
                        id("gesture_state"), buf -> new GestureState(GestureStatePkt.decode(buf)));

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            GestureStatePkt.encode(packet, buf);
        }
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(SomeStacksCommon.MODID, path);
    }

    /**
     * Registers the server half of the protocol: every login is queried with the protocol version
     * and disconnected, with an English fallback message, when the client does not understand the
     * query (the mod is missing) or answers a different version (the message names the server's
     * protocol); the gesture-state receiver runs its handler on the server thread. Runs once from
     * the common entry point.
     */
    public static void initServer() {
        ServerLoginConnectionEvents.QUERY_START.register((handler, server, sender, synchronizer) ->
                sender.sendPacket(HANDSHAKE, protocolPayload()));
        ServerLoginNetworking.registerGlobalReceiver(
                HANDSHAKE,
                (server, handler, understood, buf, synchronizer, responseSender) -> {
                    if (!understood) {
                        handler.disconnect(
                                Component.translatableWithFallback(
                                        MISSING_MOD_KEY,
                                        "Some Stacks protocol mismatch: the mod is required on both client and server"));
                    } else if (!matchesProtocol(buf)) {
                        handler.disconnect(
                                Component.translatableWithFallback(
                                        VERSION_MISMATCH_KEY,
                                        "Some Stacks version mismatch: server uses network protocol %s; update Some Stacks to match the server",
                                        PROTOCOL));
                    }
                });
        ServerPlayNetworking.registerGlobalReceiver(
                GestureState.TYPE,
                (packet, player, responseSender) ->
                        GestureStatePkt.handleServer(packet.packet(), player));
    }

    /**
     * Whether a received handshake payload is exactly this side's protocol version with nothing
     * after it; a malformed payload is a mismatch, not an error.
     *
     * @param buf the received handshake payload, read from its current position
     * @return true only when the payload holds exactly this side's protocol version
     */
    public static boolean matchesProtocol(FriendlyByteBuf buf) {
        try {
            return PROTOCOL.equals(buf.readUtf(MAX_PROTOCOL_LENGTH)) && !buf.isReadable();
        } catch (DecoderException | IndexOutOfBoundsException malformed) {
            return false;
        }
    }

    /**
     * A fresh handshake payload holding this side's protocol version, for either direction.
     *
     * @return a new buffer holding the protocol version string
     */
    public static FriendlyByteBuf protocolPayload() {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeUtf(PROTOCOL, MAX_PROTOCOL_LENGTH);
        return buf;
    }
}
