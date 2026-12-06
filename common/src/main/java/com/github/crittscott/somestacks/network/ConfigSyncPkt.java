package com.github.crittscott.somestacks.network;

import com.github.crittscott.somestacks.ServerConfig;

import io.netty.handler.codec.DecoderException;

import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Complete server policy used by client mode cycling and local render-authoring commands. */
public record ConfigSyncPkt(
        boolean enableStorage,
        boolean enableSingles,
        boolean enableBar,
        List<String> genMods,
        List<String> disabledMods) {

    /**
     * Creates a snapshot holding unmodifiable copies of both namespace lists.
     *
     * @param enableStorage whether players may place Storage Stacks
     * @param enableSingles whether players may place Singles Stacks
     * @param enableBar whether players may place Bar Stacks
     * @param genMods the mod ids the gallery {@code list} form builds
     * @param disabledMods the namespaces whose items the server disables
     */
    public ConfigSyncPkt {
        genMods = List.copyOf(genMods);
        disabledMods = List.copyOf(disabledMods);
    }

    /**
     * Copies already prepared policy without changing it or emitting per-login diagnostics.
     *
     * @param settings the server's current validated settings
     * @return the snapshot to send to clients
     */
    public static ConfigSyncPkt snapshot(ServerConfig.Settings settings) {
        return new ConfigSyncPkt(
                settings.enableStorageStackBlock(),
                settings.enableSinglesStackBlock(),
                settings.enableBarStackBlock(),
                settings.genMods(),
                settings.disableMods());
    }

    /**
     * Writes the three type flags, then each namespace list as a count and its entries.
     *
     * @param packet the snapshot to write
     * @param buf the buffer to write into
     */
    public static void encode(ConfigSyncPkt packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.enableStorage);
        buf.writeBoolean(packet.enableSingles);
        buf.writeBoolean(packet.enableBar);
        buf.writeCollection(
                packet.genMods,
                (out, namespace) -> out.writeUtf(namespace, ServerConfig.MAX_NAMESPACE_LENGTH));
        buf.writeCollection(
                packet.disabledMods,
                (out, namespace) -> out.writeUtf(namespace, ServerConfig.MAX_NAMESPACE_LENGTH));
    }

    /**
     * Validates the entire snapshot on the network thread before any client state is changed.
     *
     * @param buf the buffer holding one encoded snapshot and nothing after it
     * @return the decoded snapshot
     * @throws DecoderException when a count or namespace is invalid, a namespace repeats, or bytes
     *     remain after the snapshot
     */
    public static ConfigSyncPkt decode(FriendlyByteBuf buf) {
        boolean enableStorage = buf.readBoolean();
        boolean enableSingles = buf.readBoolean();
        boolean enableBar = buf.readBoolean();
        List<String> genMods = readNamespaces(buf);
        List<String> disabledMods = readNamespaces(buf);
        if (buf.isReadable()) {
            throw new DecoderException("Trailing config synchronization data");
        }
        return new ConfigSyncPkt(enableStorage, enableSingles, enableBar, genMods, disabledMods);
    }

    private static List<String> readNamespaces(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > ServerConfig.MAX_NAMESPACE_ENTRIES) {
            throw new DecoderException("Invalid synchronized namespace count: " + count);
        }
        List<String> namespaces = new ArrayList<>(count);
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < count; i++) {
            String namespace = buf.readUtf(ServerConfig.MAX_NAMESPACE_LENGTH);
            if (!ServerConfig.isValidNamespace(namespace) || !seen.add(namespace)) {
                throw new DecoderException("Invalid or duplicate synchronized namespace");
            }
            namespaces.add(namespace);
        }
        return namespaces;
    }
}
