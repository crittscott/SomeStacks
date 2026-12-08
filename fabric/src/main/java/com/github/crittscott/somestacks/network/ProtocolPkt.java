package com.github.crittscott.somestacks.network;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.Set;

/**
 * Fabric-only configuration-phase registration marker used to require a compatible peer, and the
 * message each side disconnects with when the peer lacks it.
 */
public record ProtocolPkt() implements CustomPacketPayload {
    /** The one payload value; the payload carries no data. */
    public static final ProtocolPkt INSTANCE = new ProtocolPkt();

    private static final String PATH_PREFIX = "protocol_";

    /**
     * The payload type, whose id includes {@link SomeStacksCommon#PROTOCOL_VERSION} so peers with a
     * different protocol version do not share it.
     */
    public static final Type<ProtocolPkt> TYPE =
            new Type<>(
                    Identifier.fromNamespaceAndPath(
                            SomeStacksCommon.MODID,
                            PATH_PREFIX + SomeStacksCommon.PROTOCOL_VERSION));

    /** The codec, which writes nothing and always decodes to {@link #INSTANCE}. */
    public static final StreamCodec<FriendlyByteBuf, ProtocolPkt> STREAM_CODEC =
            StreamCodec.unit(INSTANCE);

    /** Lang key of the disconnect message for a peer without the mod. */
    public static final String MISSING_MOD_KEY = "somestacks.disconnect.protocol";

    /** Lang key of the disconnect message for a peer with a different protocol version. */
    public static final String VERSION_MISMATCH_KEY = "somestacks.disconnect.version";

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /**
     * Why this side refuses a peer that cannot receive this version's marker. A peer that declared
     * another version's marker has the mod at a different protocol, and the message names the
     * server's protocol; a peer that declared none lacks the mod. The text carries an English
     * fallback because the server builds it for a client that may lack the key.
     *
     * @param peerChannels the channels the peer declared it can receive
     * @param peerIsServer whether the peer is the server, whose protocol its marker then names
     * @return the disconnect message to show the player
     */
    public static Component refusal(Set<Identifier> peerChannels, boolean peerIsServer) {
        for (Identifier channel : peerChannels) {
            if (channel.getNamespace().equals(SomeStacksCommon.MODID)
                    && channel.getPath().startsWith(PATH_PREFIX)) {
                String serverProtocol =
                        peerIsServer
                                ? channel.getPath().substring(PATH_PREFIX.length())
                                : String.valueOf(SomeStacksCommon.PROTOCOL_VERSION);
                return Component.translatableWithFallback(
                        VERSION_MISMATCH_KEY,
                        "Some Stacks version mismatch: server uses network protocol %s; update Some Stacks to match the server",
                        serverProtocol);
            }
        }
        return Component.translatableWithFallback(
                MISSING_MOD_KEY,
                "Some Stacks protocol mismatch: the mod is required on both client and server");
    }
}
