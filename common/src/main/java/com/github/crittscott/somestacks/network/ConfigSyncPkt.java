package com.github.crittscott.somestacks.network;

import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.SomeStacksCommon;

import io.netty.handler.codec.DecoderException;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashSet;
import java.util.List;

/**
 * Complete client policy snapshot, sent by every loader as one bounded play payload.
 *
 * @param enableStorage whether the server lets players create storage stacks
 * @param enableSingles whether the server lets players create singles stacks
 * @param enableBar whether the server lets players create bar stacks
 * @param genMods the server's render-gallery mod ids: distinct, valid namespaces, at most {@link
 *     #MAX_NAMESPACES}
 * @param disabledMods the mod ids whose items stacks refuse: distinct, valid namespaces, at most
 *     {@link #MAX_NAMESPACES}
 */
public record ConfigSyncPkt(
        boolean enableStorage,
        boolean enableSingles,
        boolean enableBar,
        List<String> genMods,
        List<String> disabledMods)
        implements CustomPacketPayload {
    /** ASCII namespaces: both lists together encode to at most about 130 KiB. */
    public static final int MAX_NAMESPACES = 256;

    /** Longest namespace either list may carry, in characters. */
    public static final int MAX_NAMESPACE_LENGTH = 256;

    /** The payload type, identified as {@code somestacks:config_sync}. */
    public static final Type<ConfigSyncPkt> TYPE =
            new Type<>(
                    ResourceLocation.fromNamespaceAndPath(SomeStacksCommon.MODID, "config_sync"));

    /**
     * Encodes the three flags and both namespace lists; decoding bounds each list's size and each
     * string's length, and the constructor validates the entries.
     */
    public static final StreamCodec<RegistryFriendlyByteBuf, ConfigSyncPkt> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL,
                    ConfigSyncPkt::enableStorage,
                    ByteBufCodecs.BOOL,
                    ConfigSyncPkt::enableSingles,
                    ByteBufCodecs.BOOL,
                    ConfigSyncPkt::enableBar,
                    ByteBufCodecs.stringUtf8(MAX_NAMESPACE_LENGTH)
                            .apply(ByteBufCodecs.list(MAX_NAMESPACES)),
                    ConfigSyncPkt::genMods,
                    ByteBufCodecs.stringUtf8(MAX_NAMESPACE_LENGTH)
                            .apply(ByteBufCodecs.list(MAX_NAMESPACES)),
                    ConfigSyncPkt::disabledMods,
                    ConfigSyncPkt::new);

    /**
     * Validates both namespace lists and stores unmodifiable copies of them.
     *
     * @param enableStorage whether the server lets players create storage stacks
     * @param enableSingles whether the server lets players create singles stacks
     * @param enableBar whether the server lets players create bar stacks
     * @param genMods the server's render-gallery mod ids
     * @param disabledMods the mod ids whose items stacks refuse
     * @throws DecoderException when a list holds more than {@link #MAX_NAMESPACES} entries, or an
     *     empty, overlong, invalid, or duplicate namespace
     */
    public ConfigSyncPkt {
        genMods = validated(genMods);
        disabledMods = validated(disabledMods);
    }

    private static List<String> validated(List<String> namespaces) {
        if (namespaces.size() > MAX_NAMESPACES)
            throw new DecoderException("Too many synchronized namespaces");
        var unique = new LinkedHashSet<String>();
        for (String namespace : namespaces) {
            if (namespace.isEmpty()
                    || namespace.length() > MAX_NAMESPACE_LENGTH
                    || !ServerConfig.isValidNamespace(namespace)
                    || !unique.add(namespace)) {
                throw new DecoderException("Invalid or duplicate synchronized namespace");
            }
        }
        return List.copyOf(namespaces);
    }

    /**
     * Normalizes the published policy into the client snapshot.
     *
     * @param settings the server policy to publish
     * @return the snapshot, with both mod lists trimmed, lowercased, and deduplicated; invalid
     *     entries are dropped with a warning and entries past {@link #MAX_NAMESPACES} are omitted
     */
    public static ConfigSyncPkt fromSettings(ServerConfig.Settings settings) {
        return new ConfigSyncPkt(
                settings.enableStorageStackBlock(),
                settings.enableSinglesStackBlock(),
                settings.enableBarStackBlock(),
                boundedNamespaces(settings.genMods(), "gallery mod"),
                boundedNamespaces(settings.disableMods(), "disabled mod"));
    }

    private static List<String> boundedNamespaces(List<String> entries, String label) {
        var result = new LinkedHashSet<String>();
        boolean omitted = false;
        for (String entry : entries) {
            String namespace = ServerConfig.normalizeNamespace(entry);
            if (namespace.isEmpty()) continue;
            if (namespace.length() > MAX_NAMESPACE_LENGTH
                    || !ServerConfig.isValidNamespace(namespace)) {
                SomeStacksCommon.LOGGER.warn(
                        "Ignoring invalid {} namespace '{}' in client policy", label, entry);
            } else if (!result.contains(namespace)) {
                if (result.size() < MAX_NAMESPACES) {
                    result.add(namespace);
                } else {
                    omitted = true;
                }
            }
        }
        if (omitted)
            SomeStacksCommon.LOGGER.warn(
                    "The {} list exceeds the client policy limit of {}; remaining entries are omitted",
                    label,
                    MAX_NAMESPACES);
        return List.copyOf(result);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
