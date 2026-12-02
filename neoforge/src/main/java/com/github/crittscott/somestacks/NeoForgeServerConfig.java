package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.ServerConfig.Section;
import com.github.crittscott.somestacks.ServerConfig.Setting;
import com.github.crittscott.somestacks.ServerConfig.Settings;
import com.github.crittscott.somestacks.network.ConfigSyncNetwork;
import com.github.crittscott.somestacks.network.ConfigSyncPkt;

import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

/** Loader-managed server configuration exposed as one immutable common policy snapshot. */
public final class NeoForgeServerConfig implements ServerConfig.Backend {
    /** The single backend instance, built with its spec when this class loads. */
    public static final NeoForgeServerConfig INSTANCE = new NeoForgeServerConfig();

    // Set by the loader's Loading event for this spec, which precedes every path() read.
    @SuppressWarnings("NullAway.Init")
    private ModConfig loadedConfig;

    @Nullable private volatile MinecraftServer runningServer;

    /**
     * Returns the server config file the loader loaded for this spec.
     *
     * @return the full path of the loaded config file
     */
    public Path path() {
        return loadedConfig.getFullPath();
    }

    /** The loader config spec declaring every shared server setting, grouped by section. */
    public final ModConfigSpec spec;

    private final Map<Setting, ModConfigSpec.ConfigValue<?>> values = new EnumMap<>(Setting.class);

    private NeoForgeServerConfig() {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        Settings defaults = ServerConfig.defaults();
        for (Section section : Section.values()) {
            builder.comment(section.comment().toArray(String[]::new)).push(section.key());
            for (Setting setting : section.settings()) {
                builder.comment(setting.comment().toArray(String[]::new));
                values.put(setting, define(builder, setting, setting.get(defaults)));
            }
            builder.pop();
        }
        spec = builder.build();
    }

    /** Declares one shared setting; the spec adds the range line to bounded integers itself. */
    @SuppressWarnings("unchecked")
    private static ModConfigSpec.ConfigValue<?> define(
            ModConfigSpec.Builder builder, Setting setting, Object fallback) {
        return switch (setting.kind()) {
            case INTEGER ->
                    builder.defineInRange(
                            setting.key(), (int) (Integer) fallback, setting.min(), setting.max());
            case BOOLEAN -> builder.define(setting.key(), (boolean) (Boolean) fallback);
            case STRINGS ->
                    builder.defineListAllowEmpty(
                            setting.key(),
                            (List<String>) fallback,
                            () -> "",
                            value -> value instanceof String);
        };
    }

    /**
     * Mod-bus listener for the loader loading this spec's file. Records the loaded config and,
     * while a server is running with this backend installed, reapplies the policy and resyncs
     * clients on the server thread.
     *
     * @param event the loader's loading event; ignored unless it is for this backend's spec
     */
    // The loader's event carries the very spec instance this backend built and registered.
    @SuppressWarnings("ReferenceEquality")
    public void onLoading(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == spec) {
            loadedConfig = event.getConfig();
            if (ServerConfig.backend() != this) return;
            reloadRunningServer();
        }
    }

    /**
     * Mod-bus listener for an edit to this spec's file. Records the reloaded config and, while a
     * server is running with this backend installed, reapplies the policy and resyncs clients on
     * the server thread.
     *
     * @param event the loader's reloading event; ignored unless it is for this backend's spec
     */
    // The loader's event carries the very spec instance this backend built and registered.
    @SuppressWarnings("ReferenceEquality")
    public void onReloading(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == spec) {
            loadedConfig = event.getConfig();
            if (ServerConfig.backend() != this) return;
            reloadRunningServer();
        }
    }

    @Override
    public ServerConfig.Settings loadFor(MinecraftServer server) {
        runningServer = server;
        return reload();
    }

    /**
     * Forgets the running server on server stop, so a later file event does not reload or resync a
     * stopped server.
     */
    public void stop() {
        runningServer = null;
    }

    // The live server captured at queue time must still be the running one; identity is the
    // meaning.
    @SuppressWarnings("ReferenceEquality")
    private void reloadRunningServer() {
        MinecraftServer server = runningServer;
        if (server != null)
            server.execute(() -> {
                if (runningServer != server) return;
                ServerConfig.reload();
                ConfigSyncPkt.rebuildCurrent();
                ConfigSyncNetwork.syncAllPlayers(server);
            });
    }

    /** Reads the values published by the loader's load/reload lifecycle. */
    // The constructor defines a value for every setting, since every setting belongs to a section.
    @SuppressWarnings("NullAway")
    @Override
    public ServerConfig.Settings reload() {
        return Settings.from(setting -> values.get(setting).get());
    }

    // The constructor defines a value for every setting, since every setting belongs to a section.
    @SuppressWarnings({"unchecked", "NullAway"})
    @Override
    public boolean save(ServerConfig.Settings settings) {
        for (Setting setting : Setting.values()) {
            ((ModConfigSpec.ConfigValue<Object>) values.get(setting)).set(setting.get(settings));
        }
        spec.save();
        return true;
    }
}
