package com.github.crittscott.somestacks.network;

import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.SomeStacksCommon;

import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.HashSet;
import java.util.List;
import java.util.function.Function;

/**
 * Complete client policy snapshot. Fabric sends it as one bounded play payload; NeoForge clients
 * build it from the synced SERVER config instead. Its namespace lists carry the limits {@link
 * ServerConfig} enforces on the policy itself: at most {@link ServerConfig#MAX_NAMESPACE_ENTRIES}
 * entries of up to {@link ServerConfig#MAX_NAMESPACE_LENGTH} characters each, so both ASCII lists
 * together encode to at most about 130 KiB.
 *
 * @param enableStorage whether the server allows placing Storage Stacks
 * @param enableSingles whether the server allows placing Singles Stacks
 * @param enableBar whether the server allows placing Bar Stacks
 * @param genMods the normalized namespaces in the server's render gallery mod list, valid and
 *     unique
 * @param disabledMods the normalized namespaces whose items the server keeps out of stacks, valid
 *     and unique
 */
public record ConfigSyncPkt(
        boolean enableStorage,
        boolean enableSingles,
        boolean enableBar,
        List<String> genMods,
        List<String> disabledMods)
        implements CustomPacketPayload {
    /** The payload type, {@code somestacks:config_sync}. */
    public static final Type<ConfigSyncPkt> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SomeStacksCommon.MODID, "config_sync"));

    /**
     * One namespace list on the wire. Decoding bounds the list's size and each entry's length, then
     * rejects an empty, invalid or duplicate namespace; encoding writes the list unchecked.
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
     * Keeps immutable copies of both namespace lists.
     *
     * @param enableStorage whether the server allows placing Storage Stacks
     * @param enableSingles whether the server allows placing Singles Stacks
     * @param enableBar whether the server allows placing Bar Stacks
     * @param genMods the namespaces in the server's render gallery mod list
     * @param disabledMods the namespaces whose items the server keeps out of stacks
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
     * ServerConfig#apply} has already normalized, deduplicated and bounded.
     *
     * @param settings the server policy being published
     * @return the snapshot to send to clients, carrying the flags and both lists unchanged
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
