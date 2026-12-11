package com.github.crittscott.somestacks;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import javax.annotation.Nullable;

/**
 * One-time migration of the preceding release's world JSON policy into documented TOML, and the
 * report of custom ingot entries in a JSON policy that stays in the world.
 */
public final class ServerConfigMigration {
    private ServerConfigMigration() {}

    private static final Set<String> DEFAULT_INGOTS =
            Set.of("#forge:ingots*", "#c:ingots*", "#somestacks:ingots");

    /** The preceding release's world policy file name. */
    private static final String LEGACY_JSON_FILE_NAME = SomeStacksCommon.MODID + "-server.json";

    /**
     * The preceding release's {@code compatibility} field listing ingot matchers, now the {@code
     * somestacks:ingots} item tag.
     */
    private static final String LEGACY_INGOTS_FIELD = "ingots";

    /**
     * Converts the world policy before the loader selects its TOML override.
     *
     * @param server the starting server whose world holds the policy
     * @return the world's TOML override path, which may not exist
     * @throws IllegalStateException when a JSON policy exists but could not be converted
     */
    public static Path prepareWorld(MinecraftServer server) {
        Path directory = worldPolicyDirectory(server);
        Path json = directory.resolve(LEGACY_JSON_FILE_NAME);
        Path toml = directory.resolve(ServerConfig.FILE_NAME);
        if (!convertJson(json, toml, ServerConfig.defaults())) {
            throw new IllegalStateException(
                    "Could not migrate server policy "
                            + json
                            + " to "
                            + toml
                            + "; see the earlier warning");
        }
        return toml;
    }

    /**
     * Converts the JSON and keeps it as an archive; an existing TOML file is authoritative. A JSON
     * file that cannot be read, or whose TOML cannot be written, is left in place with a warning
     * naming the file.
     *
     * @param json the JSON policy to convert; nothing happens when it does not exist
     * @param toml the TOML policy to write; nothing happens when it already exists
     * @param defaults the settings used for fields the JSON lacks or holds malformed
     * @return false when the JSON remains unmigrated because it could not be read or the TOML could
     *     not be written; true when there was nothing to migrate or migration succeeded
     */
    public static boolean convertJson(Path json, Path toml, ServerConfig.Settings defaults) {
        if (Files.exists(toml) || !Files.exists(json)) return true;
        ServerConfig.Settings migrated = readJson(json, defaults);
        if (migrated == null || !new TomlPolicyFile(toml).write(migrated)) return false;
        archive(json);
        return true;
    }

    /**
     * Reports custom ingot entries in a world JSON policy still present after the loader read its
     * policy: one kept beside an authoritative world TOML, or one that only {@link #prepareWorld}
     * would have converted on a loader whose native config does not call it.
     *
     * @param server the running server whose world directory is checked
     */
    public static void reportRetainedIngots(MinecraftServer server) {
        Path file = worldPolicyDirectory(server).resolve(LEGACY_JSON_FILE_NAME);
        if (!Files.exists(file)) return;
        try {
            JsonElement root = JsonParser.parseString(Files.readString(file));
            if (!root.isJsonObject()) {
                SomeStacksCommon.LOGGER.warn(
                        "Could not inspect retained ingot policy {}: it is not a JSON object",
                        file);
                return;
            }
            JsonElement section =
                    root.getAsJsonObject().get(ServerConfig.Section.COMPATIBILITY.key());
            if (section != null && section.isJsonObject()) {
                JsonElement ingots = section.getAsJsonObject().get(LEGACY_INGOTS_FIELD);
                if (ingots != null) reportIngots(file, ingots);
            }
        } catch (IOException | JsonParseException exception) {
            SomeStacksCommon.LOGGER.warn(
                    "Could not inspect retained ingot policy {}", file, exception);
        }
    }

    /**
     * Reads the shipped JSON schema, reporting fields that now belong in an item tag; null when the
     * file cannot be read or parsed.
     */
    @Nullable
    private static ServerConfig.Settings readJson(Path file, ServerConfig.Settings defaults) {
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(file));
            if (!parsed.isJsonObject()) {
                SomeStacksCommon.LOGGER.warn(
                        "Cannot migrate server policy {}: it is not a JSON object; leaving it intact for repair",
                        file);
                return null;
            }
            JsonObject root = parsed.getAsJsonObject();
            CommentedConfig converted = CommentedConfig.of(TomlFormat.instance());
            for (ServerConfig.Section section : ServerConfig.Section.values()) {
                JsonElement element = root.get(section.key());
                if (element == null) continue;
                if (!element.isJsonObject()) {
                    SomeStacksCommon.LOGGER.warn(
                            "Ignoring non-object section {} in {}", section.key(), file);
                    continue;
                }
                for (var entry : element.getAsJsonObject().entrySet()) {
                    String key = section.key() + "." + entry.getKey();
                    if (section == ServerConfig.Section.COMPATIBILITY
                            && entry.getKey().equals(LEGACY_INGOTS_FIELD)) {
                        reportIngots(file, entry.getValue());
                        continue;
                    }
                    Object value = jsonValue(entry.getValue(), file);
                    if (value != null) converted.set(key, value);
                    else
                        SomeStacksCommon.LOGGER.warn(
                                "Ignoring invalid JSON policy field {} in {}", key, file);
                }
            }
            return TomlPolicyFile.decode(converted, defaults, file);
        } catch (IOException | JsonParseException exception) {
            SomeStacksCommon.LOGGER.warn(
                    "Cannot migrate server policy {}; leaving it intact for repair",
                    file,
                    exception);
            return null;
        }
    }

    @Nullable
    private static Object jsonValue(JsonElement value, Path file) {
        if (value.isJsonArray()) {
            List<String> result = new ArrayList<>();
            for (JsonElement entry : value.getAsJsonArray()) {
                if (entry.isJsonPrimitive() && entry.getAsJsonPrimitive().isString())
                    result.add(entry.getAsString());
                else
                    SomeStacksCommon.LOGGER.warn(
                            "Ignoring non-string JSON policy list entry {} in {}", entry, file);
            }
            return result;
        }
        if (!value.isJsonPrimitive()) return null;
        var primitive = value.getAsJsonPrimitive();
        if (primitive.isBoolean()) return primitive.getAsBoolean();
        if (primitive.isString()) return primitive.getAsString();
        try {
            return primitive.getAsBigDecimal().longValueExact();
        } catch (ArithmeticException | NumberFormatException exception) {
            return null;
        }
    }

    private static void reportIngots(Path file, JsonElement value) {
        List<String> custom = new ArrayList<>();
        if (value.isJsonArray()) {
            for (JsonElement entry : value.getAsJsonArray()) {
                String text = entry.isJsonPrimitive() ? entry.getAsString() : entry.toString();
                if (!DEFAULT_INGOTS.contains(text)) custom.add(text);
            }
        } else custom.add(value.toString());
        if (!custom.isEmpty())
            SomeStacksCommon.LOGGER.warn(
                    "{} has custom compatibility.ingots entries {}. Add them to the somestacks:ingots item tag in a data pack; the original list is retained in the JSON file or its migration archive",
                    file,
                    custom);
    }

    /** Called only after TOML persistence has succeeded. */
    private static void archive(Path file) {
        try {
            Files.move(file, file.resolveSibling(file.getFileName() + ".migrated"));
            SomeStacksCommon.LOGGER.info(
                    "Migrated server policy {}; retained the original as .migrated", file);
        } catch (IOException exception) {
            SomeStacksCommon.LOGGER.warn(
                    "TOML saved but could not archive JSON policy {}", file, exception);
        }
    }

    private static Path worldPolicyDirectory(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("serverconfig");
    }
}
