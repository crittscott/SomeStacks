package com.github.crittscott.somestacks.network;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Fabric-only configuration-phase registration marker used to require a compatible peer. */
public record ProtocolPkt() implements CustomPacketPayload {
    /** The single instance; the marker carries no data. */
    public static final ProtocolPkt INSTANCE = new ProtocolPkt();

    /**
     * The payload type, whose id includes the protocol version, so only a peer with the same
     * version has registered it.
     */
    public static final Type<ProtocolPkt> TYPE =
            new Type<>(
                    ResourceLocation.fromNamespaceAndPath(
                            SomeStacksCommon.MODID,
                            "protocol_" + SomeStacksCommon.PROTOCOL_VERSION));

    /** The codec, which writes nothing and always decodes {@link #INSTANCE}. */
    public static final StreamCodec<FriendlyByteBuf, ProtocolPkt> STREAM_CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
