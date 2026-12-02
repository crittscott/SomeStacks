package com.github.crittscott.somestacks;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.github.crittscott.somestacks.ServerConfig.Section;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import javax.annotation.Nullable;

/** One-time migration of the preceding Fabric release's world JSON policy into documented TOML. */
public final class ServerConfigMigration {
    private static final Set<String> DEFAULT_INGOTS =
            Set.of("#forge:ingots*", "#c:ingots*", "#somestacks:ingots");

    private ServerConfigMigration() {}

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

    /**
     * Migrates {@code json} to {@code toml} and keeps the JSON as an archive. Nothing is migrated
     * when there is no JSON, or when a TOML file exists, which is authoritative.
     *
     * @param json the legacy JSON policy file, which need not exist
     * @param toml the TOML policy file to create from it
     * @param defaults the values used for fields the JSON omits or holds malformed
     * @return false when the JSON remains unmigrated because it could not be read or the TOML could
     *     not be written; a warning naming the file has been logged
     */
    public static boolean convertJson(Path json, Path toml, ServerConfig.Settings defaults) {
        if (Files.exists(toml) || !Files.exists(json)) return true;
        ServerConfig.Settings migrated = readJson(json, defaults);
        if (migrated == null || !new FabricServerConfig(toml).write(migrated)) return false;
        archive(json);
        return true;
    }

    /** The JSON field as a TOML value, or null when it is neither a list nor a usable primitive. */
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

    /**
     * Reads the released JSON schema, whose sections and field names match the TOML file, and
     * reports the retired {@code compatibility.ingots} field, which now belongs in an item tag.
     *
     * @return null when the file cannot be read or parsed; a warning naming it has been logged
     */
    @Nullable
    private static ServerConfig.Settings readJson(Path file, ServerConfig.Settings defaults) {
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            CommentedConfig converted = CommentedConfig.of(TomlFormat.instance());
            for (Section section : Section.values()) {
                JsonElement element = root.get(section.key());
                if (element == null) continue;
                if (!element.isJsonObject()) {
                    SomeStacksCommon.LOGGER.warn(
                            "Ignoring non-object section {} in {}", section.key(), file);
                    continue;
                }
                for (var entry : element.getAsJsonObject().entrySet()) {
                    String key = section.key() + "." + entry.getKey();
                    if (key.equals("compatibility.ingots")) {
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
            return FabricServerConfig.decode(converted, defaults, file);
        } catch (IOException | RuntimeException exception) {
            SomeStacksCommon.LOGGER.warn(
                    "Cannot migrate server policy {}; leaving it intact for repair",
                    file,
                    exception);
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
}
