package com.github.crittscott.somestacks;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.core.io.ParsingException;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.electronwill.nightconfig.toml.TomlParser;
import com.electronwill.nightconfig.toml.TomlWriter;
import com.github.crittscott.somestacks.ServerConfig.Section;
import com.github.crittscott.somestacks.ServerConfig.Setting;
import com.github.crittscott.somestacks.ServerConfig.Settings;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

import javax.annotation.Nullable;

/**
 * The documented TOML policy file built from the shared {@link Setting} declaration. Fabric reads
 * and writes its policy through it; on every loader, world JSON migration writes its TOML with it.
 */
public final class TomlPolicyFile {
    private final Path file;

    /**
     * Creates a handle on one TOML policy file; nothing is read or written until a method is
     * called.
     *
     * @param file the TOML file's path, which need not exist yet
     */
    public TomlPolicyFile(Path file) {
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
     * @param defaults the settings to write when the file is absent
     * @return whether the file was absent, even when writing the defaults failed
     */
    public boolean createIfMissing(Settings defaults) {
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
     * A missing file is created with defaults. A file that cannot be read or parsed yields nothing,
     * and the caller decides which policy stays in effect.
     *
     * @param defaults the settings that replace a missing file and supply each malformed field
     * @return the file's policy, with malformed fields replaced by defaults and out-of-range
     *     numbers clamped, or {@code defaults} when the file was missing; empty when the file could
     *     not be read or parsed, which is logged with the file
     */
    public Optional<Settings> read(Settings defaults) {
        if (createIfMissing(defaults)) return Optional.of(defaults);
        try {
            return Optional.of(
                    decode(new TomlParser().parse(Files.readString(file)), defaults, file));
        } catch (IOException | ParsingException exception) {
            SomeStacksCommon.LOGGER.warn(
                    "Could not read server policy {}; the active policy stays in effect. Fix it and run /ss reload before editing lists by command, since a command edit rewrites the file",
                    file,
                    exception);
            return Optional.empty();
        }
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
     * Writes every field with its explanation and, for bounded numbers, its range.
     *
     * @param settings the policy values to write
     * @return whether the file was written; false when it could not be, after logging a warning
     */
    public boolean write(Settings settings) {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, new TomlWriter().writeToString(encode(settings)));
            return true;
        } catch (IOException exception) {
            SomeStacksCommon.LOGGER.warn("Failed to write server policy {}", file, exception);
            return false;
        }
    }
}
