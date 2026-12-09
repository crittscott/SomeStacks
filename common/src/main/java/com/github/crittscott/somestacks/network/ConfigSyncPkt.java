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
                    ByteBufCodecs.stringUtf8(ServerConfig.MAX_NAMESPACE_LENGTH)
                            .apply(ByteBufCodecs.list(ServerConfig.MAX_NAMESPACE_ENTRIES)),
                    ConfigSyncPkt::genMods,
                    ByteBufCodecs.stringUtf8(ServerConfig.MAX_NAMESPACE_LENGTH)
                            .apply(ByteBufCodecs.list(ServerConfig.MAX_NAMESPACE_ENTRIES)),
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
     * @throws DecoderException when a list holds more than {@link
     *     ServerConfig#MAX_NAMESPACE_ENTRIES} entries, or an empty, overlong, invalid, or duplicate
     *     namespace
     */
    public ConfigSyncPkt {
        genMods = validated(genMods);
        disabledMods = validated(disabledMods);
    }

    private static List<String> validated(List<String> namespaces) {
        if (namespaces.size() > ServerConfig.MAX_NAMESPACE_ENTRIES)
            throw new DecoderException("Too many synchronized namespaces");
        var unique = new LinkedHashSet<String>();
        for (String namespace : namespaces) {
            if (namespace.length() > ServerConfig.MAX_NAMESPACE_LENGTH
                    || !ServerConfig.isValidNamespace(namespace)
                    || !unique.add(namespace)) {
                throw new DecoderException("Invalid or duplicate synchronized namespace");
            }
        }
        return List.copyOf(namespaces);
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
