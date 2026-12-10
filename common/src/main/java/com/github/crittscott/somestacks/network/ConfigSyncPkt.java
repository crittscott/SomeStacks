package com.github.crittscott.somestacks.network;

import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.SomeStacksCommon;

import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.HashSet;
import java.util.List;
import java.util.function.Function;

/**
 * Complete client policy snapshot, sent by every loader as one bounded play payload. Its namespace
 * lists carry the limits {@link ServerConfig} enforces on the policy itself: at most {@link
 * ServerConfig#MAX_NAMESPACE_ENTRIES} entries of up to {@link ServerConfig#MAX_NAMESPACE_LENGTH}
 * characters each, so both ASCII lists together encode to at most about 130 KiB.
 *
 * @param enableStorage whether the server lets players create storage stacks
 * @param enableSingles whether the server lets players create singles stacks
 * @param enableBar whether the server lets players create bar stacks
 * @param genMods the server's render-gallery mod ids: distinct, valid namespaces
 * @param disabledMods the mod ids whose items stacks refuse: distinct, valid namespaces
 */
public record ConfigSyncPkt(
        boolean enableStorage,
        boolean enableSingles,
        boolean enableBar,
        List<String> genMods,
        List<String> disabledMods)
        implements CustomPacketPayload {
    /** The payload type, identified as {@code somestacks:config_sync}. */
    public static final Type<ConfigSyncPkt> TYPE =
            new Type<>(
                    ResourceLocation.fromNamespaceAndPath(SomeStacksCommon.MODID, "config_sync"));

    /**
     * One namespace list on the wire. Decoding bounds the list's size and each string's length,
     * then rejects an empty, invalid, or duplicate namespace; encoding writes the list unchecked.
     */
    private static final StreamCodec<ByteBuf, List<String>> NAMESPACES =
            ByteBufCodecs.stringUtf8(ServerConfig.MAX_NAMESPACE_LENGTH)
                    .apply(ByteBufCodecs.list(ServerConfig.MAX_NAMESPACE_ENTRIES))
                    .map(ConfigSyncPkt::validated, Function.identity());

    /** Encodes the three flags and both namespace lists, validating the lists only on decode. */
    public static final StreamCodec<RegistryFriendlyByteBuf, ConfigSyncPkt> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL,
                    ConfigSyncPkt::enableStorage,
                    ByteBufCodecs.BOOL,
                    ConfigSyncPkt::enableSingles,
                    ByteBufCodecs.BOOL,
                    ConfigSyncPkt::enableBar,
                    NAMESPACES,
                    ConfigSyncPkt::genMods,
                    NAMESPACES,
                    ConfigSyncPkt::disabledMods,
                    ConfigSyncPkt::new);

    /**
     * Stores unmodifiable copies of both namespace lists.
     *
     * @param enableStorage whether the server lets players create storage stacks
     * @param enableSingles whether the server lets players create singles stacks
     * @param enableBar whether the server lets players create bar stacks
     * @param genMods the server's render-gallery mod ids
     * @param disabledMods the mod ids whose items stacks refuse
     */
    public ConfigSyncPkt {
        genMods = List.copyOf(genMods);
        disabledMods = List.copyOf(disabledMods);
    }

    /**
     * Accepts a decoded namespace list whose entries are all valid and distinct.
     *
     * @param namespaces the decoded list, already bounded in size and entry length
     * @return the same list
     * @throws DecoderException when an entry is empty, not a valid namespace, or repeated
     */
    private static List<String> validated(List<String> namespaces) {
        var unique = new HashSet<String>();
        for (String namespace : namespaces) {
            if (!ServerConfig.isValidNamespace(namespace) || !unique.add(namespace)) {
                throw new DecoderException("Invalid or duplicate synchronized namespace");
            }
        }
        return namespaces;
    }

    /**
     * The client snapshot of the applied server policy, whose namespace lists {@link
     * ServerConfig#apply} has already normalized, deduplicated, and bounded.
     *
     * @param settings the applied server policy to publish
     * @return the snapshot carrying the policy's enablement flags and both mod lists unchanged
     */
    public static ConfigSyncPkt fromSettings(ServerConfig.Settings settings) {
        return new ConfigSyncPkt(
                settings.enableStorageStackBlock(),
                settings.enableSinglesStackBlock(),
                settings.enableBarStackBlock(),
                settings.genMods(),
                settings.disableMods());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
