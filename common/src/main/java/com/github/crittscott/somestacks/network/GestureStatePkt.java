package com.github.crittscott.somestacks.network;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.server.ServerGestureState;
import com.github.crittscott.somestacks.util.StackMode;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Client-to-server state needed to interpret the next vanilla block interaction.
 *
 * @param mode the client's selected stack mode
 * @param modifierDown whether the client's placement modifier is held
 */
public record GestureStatePkt(StackMode mode, boolean modifierDown) implements CustomPacketPayload {
    /** The payload type, identified as {@code somestacks:gesture_state}. */
    public static final Type<GestureStatePkt> TYPE =
            new Type<>(
                    ResourceLocation.fromNamespaceAndPath(SomeStacksCommon.MODID, "gesture_state"));

    /**
     * Encodes the mode by its wire id followed by the modifier flag. Decoding, on the network
     * thread, rejects an unknown mode id; this is the server's one trust boundary for client
     * gesture input.
     */
    public static final StreamCodec<ByteBuf, GestureStatePkt> STREAM_CODEC =
            StreamCodec.composite(
                    StackMode.STREAM_CODEC,
                    GestureStatePkt::mode,
                    ByteBufCodecs.BOOL,
                    GestureStatePkt::modifierDown,
                    GestureStatePkt::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /**
     * Records the sender's reported state; loaders call this on the server thread.
     *
     * @param packet the received state
     * @param player the player who sent it
     */
    public static void handleServer(GestureStatePkt packet, ServerPlayer player) {
        ServerGestureState.set(player, packet.mode, packet.modifierDown);
    }
}
