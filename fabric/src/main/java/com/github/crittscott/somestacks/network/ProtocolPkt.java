package com.github.crittscott.somestacks.network;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Fabric-only configuration-phase registration marker used to require a compatible peer. */
public record ProtocolPkt() implements CustomPacketPayload {
    /** The single marker value; the payload carries no data. */
    public static final ProtocolPkt INSTANCE = new ProtocolPkt();

    /** The payload type, whose id embeds the protocol version so mismatched peers differ. */
    public static final Type<ProtocolPkt> TYPE =
            new Type<>(
                    ResourceLocation.fromNamespaceAndPath(
                            SomeStacksCommon.MODID,
                            "protocol_" + SomeStacksCommon.PROTOCOL_VERSION));

    /** Codec writing nothing and decoding to {@link #INSTANCE}. */
    public static final StreamCodec<FriendlyByteBuf, ProtocolPkt> STREAM_CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
