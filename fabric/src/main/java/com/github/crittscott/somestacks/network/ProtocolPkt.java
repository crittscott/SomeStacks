package com.github.crittscott.somestacks.network;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Fabric-only configuration-phase registration marker used to require a compatible peer. */
public record ProtocolPkt() implements CustomPacketPayload {
    /** The only instance; the payload carries no data. */
    public static final ProtocolPkt INSTANCE = new ProtocolPkt();

    /**
     * Payload type whose path names {@link SomeStacksCommon#PROTOCOL_VERSION}, so peers on
     * different protocol versions register different channels.
     */
    public static final Type<ProtocolPkt> TYPE =
            new Type<>(
                    Identifier.fromNamespaceAndPath(
                            SomeStacksCommon.MODID,
                            "protocol_" + SomeStacksCommon.PROTOCOL_VERSION));

    /** Wire codec: encodes nothing and decodes to {@link #INSTANCE}. */
    public static final StreamCodec<FriendlyByteBuf, ProtocolPkt> STREAM_CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
