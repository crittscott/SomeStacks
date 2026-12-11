package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.ServerConfig.Section;
import com.github.crittscott.somestacks.ServerConfig.Setting;
import com.github.crittscott.somestacks.ServerConfig.Settings;

import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Loader-managed server configuration exposed as one immutable common policy snapshot. The spec is
 * built from {@link ServerConfig}'s declaration of sections and settings.
 */
public final class NeoForgeServerConfig implements ServerConfig.Backend {
    /** The one backend, which the mod constructor registers and installs as server config. */
    public static final NeoForgeServerConfig INSTANCE = new NeoForgeServerConfig();

    /** The SERVER config spec built from {@link ServerConfig}'s sections and settings. */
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

    @Override
    public Optional<ServerConfig.Settings> loadFor(MinecraftServer server) {
        return reload();
    }

    private void onConfigChanged(ModConfig config) {
        // NeoForge hands back the spec object this backend registered, so identity selects it. The
        // backend test ignores this spec's own event while another backend is installed, as when a
        // GameTest's native save makes the file watcher post Reloading while PolicyParityChecks has
        // a temporary backend installed.
        @SuppressWarnings("ReferenceEquality")
        boolean ownSpec = config.getSpec() == spec;
        if (ownSpec && ServerConfig.backend() == this) SomeStacksServer.onConfigFileChanged();
    }

    /**
     * Mod-bus listener for the loader loading this spec's file. While a server is running with this
     * backend installed, reapplies the policy on the server thread; NeoForge's own config sync
     * carries the file to clients. A load of another spec's file is ignored.
     *
     * @param event the load event; a config other than this spec's is ignored
     */
    public void onLoading(ModConfigEvent.Loading event) {
        onConfigChanged(event.getConfig());
    }

    /**
     * Mod-bus listener for an edit to this spec's file. While a server is running with this backend
     * installed, reapplies the policy on the server thread; NeoForge's own config sync carries the
     * file to clients. A reload of another spec's file is ignored.
     *
     * @param event the reload event; a config other than this spec's is ignored
     */
    public void onReloading(ModConfigEvent.Reloading event) {
        onConfigChanged(event.getConfig());
    }

    /**
     * Reads the values published by the loader's load/reload lifecycle. The loader parses and
     * corrects the file itself, so a policy is always present.
     *
     * @return the policy the loader's current values hold
     */
    // The constructor defines a spec value for every setting of every section.
    @Override
    @SuppressWarnings("NullAway")
    public Optional<ServerConfig.Settings> reload() {
        return Optional.of(Settings.from(setting -> values.get(setting).get()));
    }

    // The constructor defines a spec value for every setting of every section.
    @Override
    @SuppressWarnings({"unchecked", "NullAway"})
    public boolean save(ServerConfig.Settings settings) {
        for (Setting setting : Setting.values()) {
            ((ModConfigSpec.ConfigValue<Object>) values.get(setting)).set(setting.get(settings));
        }
        spec.save();
        return true;
    }
}
