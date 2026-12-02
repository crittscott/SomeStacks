package com.github.crittscott.somestacks;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.electronwill.nightconfig.toml.TomlParser;
import com.electronwill.nightconfig.toml.TomlWriter;
import com.github.crittscott.somestacks.ServerConfig.Section;
import com.github.crittscott.somestacks.ServerConfig.Setting;
import com.github.crittscott.somestacks.ServerConfig.Settings;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

import javax.annotation.Nullable;

/**
 * Fabric's documented TOML world policy: one policy file, built from the shared {@link Setting}
 * declaration, with instance defaults and an optional world override. Fabric has no native config
 * system, so this reads, validates, and writes the file itself.
 */
public final class FabricServerConfig {
    private final Path file;

    /**
     * The policy file at {@code file}, which need not exist yet.
     *
     * @param file path of the TOML policy file this instance reads and writes
     */
    public FabricServerConfig(Path file) {
        this.file = file;
    }

    /**
     * Parses a policy table; a malformed field uses its default and an out-of-range number is
     * clamped to its declared bounds. Warnings name {@code source}, the file the table came from.
     */
    static Settings decode(UnmodifiableConfig root, Settings defaults, Path source) {
        return Settings.from(setting -> {
            Object fallback = setting.get(defaults);
            Object value = value(root, setting, source);
            if (value == null) return fallback;
            return switch (setting.kind()) {
                case INTEGER -> integer(value, setting, fallback, source);
                case BOOLEAN -> bool(value, setting, fallback, source);
                case STRINGS -> strings(value, setting, fallback, source);
            };
        });
    }

    static CommentedConfig encode(Settings settings) {
        CommentedConfig root = CommentedConfig.of(LinkedHashMap::new, TomlFormat.instance());
        for (Section section : Section.values()) {
            root.set(section.key(), root.createSubConfig());
            root.setComment(section.key(), String.join("\n", section.comment()));
            for (Setting setting : section.settings()) {
                List<String> comment = new ArrayList<>(setting.comment());
                if (setting.kind() == Setting.Kind.INTEGER) {
                    comment.add("Range: " + setting.min() + " ~ " + setting.max());
                }
                root.set(setting.path(), setting.get(settings));
                root.setComment(setting.path(), String.join("\n", comment));
            }
        }
        return root;
    }

    private static Object bool(Object value, Setting setting, Object fallback, Path source) {
        if (value instanceof Boolean) return value;
        SomeStacksCommon.LOGGER.warn(
                "Ignoring non-boolean server policy field {} in {}", setting.path(), source);
        return fallback;
    }

    /**
     * Writes documented defaults when the file is absent, so an admin finds every field explained.
     *
     * @return whether the file was absent
     */
    boolean createIfMissing(Settings defaults) {
        if (Files.exists(file)) return false;
        if (write(defaults)) {
            SomeStacksCommon.LOGGER.info("Created server policy at {}", file.toAbsolutePath());
        }
        return true;
    }

    private static Object integer(Object value, Setting setting, Object fallback, Path source) {
        if (value instanceof Integer || value instanceof Long) {
            long number = ((Number) value).longValue();
            int bounded = (int) Math.max(setting.min(), Math.min(setting.max(), number));
            if (number != bounded) {
                SomeStacksCommon.LOGGER.warn(
                        "Corrected {} in {} from {} to {}",
                        setting.path(),
                        source,
                        number,
                        bounded);
            }
            return bounded;
        }
        SomeStacksCommon.LOGGER.warn(
                "Ignoring non-integer server policy field {} in {}", setting.path(), source);
        return fallback;
    }

    /**
     * Reads the policy; a missing file is created with defaults.
     *
     * @param defaults the values used for a missing file and for absent or malformed fields
     * @return the defaults when the file was missing, otherwise the parsed policy; empty when the
     *     file cannot be read or parsed, after logging which file and why
     */
    public Optional<Settings> read(Settings defaults) {
        if (createIfMissing(defaults)) return Optional.of(defaults);
        try {
            return Optional.of(
                    decode(new TomlParser().parse(Files.readString(file)), defaults, file));
        } catch (IOException | RuntimeException exception) {
            SomeStacksCommon.LOGGER.warn(
                    "Could not read server policy {}. Fix it and run /ss reload before editing lists by command, since a command edit rewrites the file",
                    file,
                    exception);
            return Optional.empty();
        }
    }

    /**
     * Selects and starts the world's policy file. The world's {@code
     * serverconfig/somestacks-server.toml} is used when it exists, otherwise the instance's {@code
     * config/somestacks-server.toml}; the instance file is created with documented defaults either
     * way. A world {@code serverconfig/somestacks-server.json} from the preceding release is first
     * migrated to the world file through {@link ServerConfigMigration}. The selected file becomes
     * the reader and command-save boundary given to {@link ServerConfig#start}.
     *
     * @param server the starting server whose world folder holds the override and legacy files
     * @throws IllegalStateException when that JSON policy could not be migrated, which stops the
     *     server from starting on a policy the admin did not choose
     */
    public static void start(MinecraftServer server) {
        Settings defaults = Settings.defaults();
        Path world = server.getWorldPath(LevelResource.ROOT).resolve("serverconfig");
        Path override = world.resolve(SomeStacksCommon.MODID + "-server.toml");
        Path json = world.resolve(SomeStacksCommon.MODID + "-server.json");
        if (!ServerConfigMigration.convertJson(json, override, defaults)) {
            throw new IllegalStateException(
                    "Could not migrate server policy "
                            + json
                            + " to "
                            + override
                            + "; see the earlier warning");
        }
        Path global =
                FabricLoader.getInstance()
                        .getConfigDir()
                        .resolve(SomeStacksCommon.MODID + "-server.toml");
        // The instance file is created for discovery even while a world override is in effect,
        // but only the selected file is parsed, so its warnings are the only ones logged.
        new FabricServerConfig(global).createIfMissing(defaults);
        Path selected = Files.exists(override) ? override : global;
        FabricServerConfig persistence = new FabricServerConfig(selected);
        SomeStacksCommon.LOGGER.info("Reading server policy from {}", selected.toAbsolutePath());
        ServerConfig.start(
                () -> persistence.read(defaults),
                persistence::write,
                () -> ServerLifecycle.syncAllPlayers(server));
    }

    private static Object strings(Object value, Setting setting, Object fallback, Path source) {
        if (!(value instanceof List<?> list)) {
            SomeStacksCommon.LOGGER.warn(
                    "Ignoring non-list server policy field {} in {}", setting.path(), source);
            return fallback;
        }
        List<String> result = new ArrayList<>();
        for (Object entry : list) {
            if (entry instanceof String text) {
                result.add(text);
            } else {
                SomeStacksCommon.LOGGER.warn(
                        "Ignoring non-string entry in server policy field {} in {}",
                        setting.path(),
                        source);
            }
        }
        return List.copyOf(result);
    }

    /** The setting's raw value, or null when its section or field is absent or malformed. */
    @Nullable
    private static Object value(UnmodifiableConfig root, Setting setting, Path source) {
        Object section = root.get(setting.section().key());
        if (section == null) return null;
        if (section instanceof UnmodifiableConfig config) return config.get(setting.key());
        SomeStacksCommon.LOGGER.warn(
                "Ignoring non-table server policy section {} in {}",
                setting.section().key(),
                source);
        return null;
    }

    /**
     * Writes every field with its explanation and, for bounded numbers, its range, creating the
     * parent folder if needed.
     *
     * @param settings the policy to write
     * @return whether the file was written; a failure is logged
     */
    public boolean write(Settings settings) {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, new TomlWriter().writeToString(encode(settings)));
            return true;
        } catch (IOException | RuntimeException exception) {
            SomeStacksCommon.LOGGER.warn("Failed to write server policy {}", file, exception);
            return false;
        }
    }
}
