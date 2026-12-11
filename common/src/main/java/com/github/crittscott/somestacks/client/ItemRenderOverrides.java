package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.PlatformServices;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.client.measure.AutoRenderProfiles;
import com.github.crittscott.somestacks.renderconfig.ItemRenderConfig;
import com.github.crittscott.somestacks.renderconfig.OverrideJsonCodec;
import com.github.crittscott.somestacks.renderconfig.RenderMode;
import com.github.crittscott.somestacks.renderconfig.RenderOffset;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import javax.annotation.Nullable;

/**
 * The client's item render configuration, layered by authority. The first matching entry owns the
 * presentation, and only a mode it omits is measured: the user's override file, then bundled
 * resource overrides. Items absent from every layer use measured profiles.
 *
 * <p>A bundled resource-override file is named for the namespace whose items it covers, and covers
 * no other. The bundled data spans mods, most of which any one client cannot use, so a file naming
 * a namespace this client does not have is skipped without parsing or retention. A file whose name
 * is not a namespace therefore applies to nothing.
 */
public class ItemRenderOverrides
        extends SimplePreparableReloadListener<Map<Identifier, ItemRenderConfig>> {
    /** The user override file's name, in the mod config folder. */
    private static final String USER_FILE_NAME = "item_overrides.json";

    /** The name of the directory, in the mod config folder, that namespace dumps are written to. */
    private static final String GENERATED_DIR_NAME = "generated_overrides";

    private static final Gson GSON = new GsonBuilder().create();
    private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path userFile = PlatformServices.modConfigFolder().resolve(USER_FILE_NAME);
    private static Path generatedDir =
            PlatformServices.modConfigFolder().resolve(GENERATED_DIR_NAME);

    /** Bundled override files: {@code assets/<namespace>/item_render_overrides/**.json}. */
    private static final FileToIdConverter FILES = FileToIdConverter.json("item_render_overrides");

    /** Bundled resource overrides, from client resource reload. */
    public static final Map<Identifier, ItemRenderConfig> CONFIG_MAP = new HashMap<>();

    /** The user's own overrides: {@code ss item} changes plus the loaded user file. */
    private static final Map<Identifier, ItemRenderConfig> USER_OVERRIDES = new HashMap<>();

    /**
     * User file entries that could not be fully used, verbatim under their own keys. A write puts
     * each back unchanged unless this session set or reset that item.
     */
    private static final Map<String, JsonElement> USER_SET_ASIDE = new TreeMap<>();

    /** Items this session set or reset, which outrank the user file's entries for them. */
    private static final Set<Identifier> SESSION_EDITS = new HashSet<>();

    private static final Map<Item, RenderProfile> RESOLVED_PROFILES = new HashMap<>();

    /**
     * The item registry's namespaces, built on first use and kept: the registry does not change
     * while the client runs. Volatile because resource reloads read it off the render thread.
     */
    @Nullable private static volatile Set<String> cachedNamespaces;

    /** Counts discards of the resolved profiles, so prepared presentation can tell it is stale. */
    private static int generation;

    private static UserFileState userFileState = UserFileState.UNREAD;

    /**
     * Creates the reload listener each loader registers with the client resources. The override
     * layers are static, so every instance reads and writes the same data.
     */
    public ItemRenderOverrides() {}

    /**
     * Whether the user file has been read. An unreadable file is never overwritten: rendering does
     * not retry it, and each write retries it so a fixed file is picked up.
     */
    private enum UserFileState {
        LOADED,
        UNREAD,
        UNREADABLE
    }

    /**
     * Whether {@link #writeUserFile} wrote the file, and the message reporting it.
     *
     * @param written whether the user file was written
     * @param message the text to show the player, naming the file and saying why when it was not
     *     written
     */
    public record WriteResult(boolean written, Component message) {}

    static void clearResolvedProfiles() {
        RESOLVED_PROFILES.clear();
        generation++;
    }

    /**
     * Changes whenever any item's resolved profile may have changed, including on resource reload.
     */
    static int generation() {
        return generation;
    }

    /**
     * Runs the override layers against a scratch directory with empty layers, so a check can edit,
     * write, and reload them without touching the player's files. Closing restores the previous
     * files and layer contents.
     */
    public static final class Sandbox implements AutoCloseable {
        private final Path savedUserFile = userFile;
        private final Path savedGeneratedDir = generatedDir;
        private final UserFileState savedState = userFileState;
        private final Map<Identifier, ItemRenderConfig> savedUser = new HashMap<>(USER_OVERRIDES);
        private final Map<String, JsonElement> savedSetAside = new TreeMap<>(USER_SET_ASIDE);
        private final Set<Identifier> savedSessionEdits = new HashSet<>(SESSION_EDITS);
        private final Map<Identifier, ItemRenderConfig> savedBundled = new HashMap<>(CONFIG_MAP);

        /**
         * Redirects the user file and generated-overrides directory into {@code directory}, empties
         * the bundled and user layers, and forgets this session's edits.
         *
         * @param directory the scratch directory to hold the sandboxed files
         */
        // The sandbox's purpose is to redirect the process-wide override files and layers; close()
        // restores them.
        @SuppressWarnings("StaticAssignmentInConstructor")
        public Sandbox(Path directory) {
            userFile = directory.resolve(USER_FILE_NAME);
            generatedDir = directory.resolve(GENERATED_DIR_NAME);
            CONFIG_MAP.clear();
            reloadUserFile();
        }

        /**
         * The user file the sandboxed layer reads and writes.
         *
         * @return the user override file's path inside the sandbox directory
         */
        public Path userFile() {
            return userFile;
        }

        /**
         * Discards the in-memory user layer and this session's edits, as a new session would, so
         * the next use reads the user file afresh.
         */
        public void reloadUserFile() {
            USER_OVERRIDES.clear();
            USER_SET_ASIDE.clear();
            SESSION_EDITS.clear();
            userFileState = UserFileState.UNREAD;
            clearResolvedProfiles();
        }

        @Override
        public void close() {
            userFile = savedUserFile;
            generatedDir = savedGeneratedDir;
            userFileState = savedState;
            USER_OVERRIDES.clear();
            USER_OVERRIDES.putAll(savedUser);
            USER_SET_ASIDE.clear();
            USER_SET_ASIDE.putAll(savedSetAside);
            SESSION_EDITS.clear();
            SESSION_EDITS.addAll(savedSessionEdits);
            CONFIG_MAP.clear();
            CONFIG_MAP.putAll(savedBundled);
            clearResolvedProfiles();
        }
    }

    @Override
    protected Map<Identifier, ItemRenderConfig> prepare(
            ResourceManager resourceManager, ProfilerFiller profiler) {
        Map<Identifier, ItemRenderConfig> configMap = new HashMap<>();

        Map<Identifier, Resource> resources = FILES.listMatchingResources(resourceManager);
        Set<String> present = installedNamespaces();
        int read = 0;
        int failed = 0;
        int skipped = 0;

        // Read in file order so that two files covering one item resolve the same way every reload.
        for (Map.Entry<Identifier, Resource> fileEntry : new TreeMap<>(resources).entrySet()) {
            Identifier fileLocation = fileEntry.getKey();
            if (!present.contains(coveredNamespace(fileLocation))) {
                skipped++;
                continue;
            }
            try (BufferedReader reader =
                    new BufferedReader(
                            new InputStreamReader(
                                    fileEntry.getValue().open(), StandardCharsets.UTF_8))) {
                JsonObject json = GSON.fromJson(reader, JsonObject.class);
                if (json != null) {
                    configMap.putAll(
                            OverrideJsonCodec.parse(json, fileLocation.toString()).entries());
                }
                read++;
            } catch (IOException | JsonParseException e) {
                failed++;
                SomeStacksCommon.LOGGER.warn(
                        "Failed to process file {}: {}", fileLocation, e.getMessage());
            }
        }

        SomeStacksCommon.LOGGER.info(
                "Loaded {} render override(s) from {} file(s); {} file(s) failed; skipped {} for"
                        + " absent namespaces",
                configMap.size(),
                read,
                failed,
                skipped);
        return configMap;
    }

    /**
     * The namespace a bundled override file covers: its file name without the {@code .json},
     * wherever it sits under {@code item_render_overrides}.
     */
    private static String coveredNamespace(Identifier fileLocation) {
        String path = FILES.fileToId(fileLocation).getPath();
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /**
     * The namespaces represented in the item registry, in id order. Client resource reloads run
     * after item registration, so a bundled override file outside this set covers nothing the
     * client can render, and a dump of a namespace outside it has nothing to write. Built on the
     * first call, which comes after registration for the same reason, and kept: command suggestions
     * read it on every keystroke.
     *
     * @return the item registry's namespaces, sorted and unmodifiable
     */
    public static Set<String> installedNamespaces() {
        Set<String> namespaces = cachedNamespaces;
        if (namespaces == null) {
            Set<String> built = new TreeSet<>();
            for (Identifier itemId : BuiltInRegistries.ITEM.keySet()) {
                built.add(itemId.getNamespace());
            }
            namespaces = Collections.unmodifiableSet(built);
            cachedNamespaces = namespaces;
        }
        return namespaces;
    }

    @Override
    protected void apply(
            Map<Identifier, ItemRenderConfig> prepared,
            ResourceManager resourceManager,
            ProfilerFiller profiler) {
        CONFIG_MAP.clear();
        CONFIG_MAP.putAll(prepared);
        clearResolvedProfiles();
    }

    /**
     * Changes one in-memory user override; {@link #writeUserFile()} persists the layer.
     *
     * @param itemId the item to override
     * @param config its new user override, replacing any earlier one
     */
    public static void putUser(Identifier itemId, ItemRenderConfig config) {
        ensureUserFileLoaded();
        USER_OVERRIDES.put(itemId, config);
        recordSessionEdit(itemId);
        clearResolvedProfiles();
    }

    /**
     * The user's own override for one item, or null when the user layer has none.
     *
     * @param itemId the item to look up
     * @return its user override, or null when the user layer has none
     */
    @Nullable
    public static ItemRenderConfig userOverride(Identifier itemId) {
        ensureUserFileLoaded();
        return USER_OVERRIDES.get(itemId);
    }

    /**
     * Removes one in-memory user override; {@link #writeUserFile()} persists the layer.
     *
     * @param itemId the item whose user override is removed; nothing changes in the layer when it
     *     has none, but the item still counts as edited this session
     */
    public static void removeUser(Identifier itemId) {
        ensureUserFileLoaded();
        USER_OVERRIDES.remove(itemId);
        recordSessionEdit(itemId);
        clearResolvedProfiles();
    }

    /** Lets a session edit outrank the user file's entry for that item, set aside or not. */
    private static void recordSessionEdit(Identifier itemId) {
        SESSION_EDITS.add(itemId);
        USER_SET_ASIDE.keySet().removeIf(key -> Objects.equals(itemId, Identifier.tryParse(key)));
    }

    /**
     * Resolves the item's presentation through the override layers. The first layer with an entry
     * owns the presentation: only a missing mode is measured, because scale and offset mean
     * different things from one mode to the next; missing scale and offset take plain defaults.
     *
     * @param stack the nonempty stack to resolve; only its item matters, and the profile is cached
     *     per item
     * @return the complete profile
     */
    public static RenderProfile resolve(ItemStack stack) {
        ensureUserFileLoaded();

        return RESOLVED_PROFILES.computeIfAbsent(
                stack.getItem(), ignored -> resolveUncached(stack));
    }

    private static RenderProfile resolveUncached(ItemStack stack) {
        Identifier itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        ItemRenderConfig entry = USER_OVERRIDES.get(itemId);
        if (entry == null) {
            entry = CONFIG_MAP.get(itemId);
        }
        if (entry == null) {
            return AutoRenderProfiles.get(stack);
        }

        RenderMode mode =
                entry.mode() != null ? entry.mode() : AutoRenderProfiles.get(stack).mode();
        float scale = entry.scale() != null ? entry.scale() : OverrideJsonCodec.DEFAULT_SCALE;
        RenderOffset offset = entry.offset() != null ? entry.offset() : RenderOffset.ZERO;
        return new RenderProfile(mode, scale, offset);
    }

    /**
     * Writes the user layer to the user override file. The map contains only entries the user
     * explicitly set, so the file never accumulates measured or bundled values, and reset entries
     * disappear from it. Entries the file held but could not fully use are written back verbatim
     * unless this session set or reset that item.
     *
     * <p>A file that could not be read is read again first, and is not written while it stays
     * unreadable, so a typo in a hand-edited file never costs the player its contents.
     *
     * @return whether the file was written, with the message reporting the outcome
     */
    public static WriteResult writeUserFile() {
        if (userFileState == UserFileState.UNREADABLE) {
            userFileState = UserFileState.UNREAD;
        }
        ensureUserFileLoaded();
        if (userFileState == UserFileState.UNREADABLE) {
            return new WriteResult(
                    false,
                    Component.translatable(
                            "somestacks.command.write.unreadable", userFile.toString()));
        }

        // A set-aside entry under a full item id replaces the usable part parsed from it.
        JsonObject root = OverrideJsonCodec.toJson(USER_OVERRIDES);
        USER_SET_ASIDE.forEach(root::add);
        try {
            Files.createDirectories(userFile.getParent());
            Files.writeString(userFile, PRETTY_GSON.toJson(root));
        } catch (IOException e) {
            SomeStacksCommon.LOGGER.error("Failed to write {}", userFile, e);
            // A translatable component shows a null argument as text, so a message-less failure
            // still reports.
            @SuppressWarnings("NullAway")
            Component failure =
                    Component.translatable(
                            "somestacks.command.write.failure",
                            userFile.toString(),
                            e.getMessage());
            return new WriteResult(false, failure);
        }
        return new WriteResult(
                true,
                Component.translatable(
                        "somestacks.command.write.success", root.size(), userFile.toString()));
    }

    /**
     * Dumps the resolved presentation of every item in these namespaces, one file per namespace
     * under {@code generated_overrides}, and reports the result to the player. Entries are
     * complete. The generated directory is output only, not an active override layer, so dumping a
     * modpack does not freeze its current profiles into the user layer. Each file can be edited and
     * copied into a resource pack's {@code item_render_overrides}.
     *
     * <p>Every item a layer does not configure is measured here rather than at first sight of it,
     * so a dump of a large pack is the measurement pass for all of it. The results reach the
     * measured cache, which is saved once the dump is done rather than waiting for logout.
     *
     * @param namespaces members of {@link #installedNamespaces()} chosen by the client commands
     */
    public static void handleDumpRequest(List<String> namespaces) {
        Map<String, Map<Identifier, ItemRenderConfig>> byNamespace = new LinkedHashMap<>();
        for (String namespace : namespaces) {
            byNamespace.put(namespace, new HashMap<>());
        }

        for (Map.Entry<ResourceKey<Item>, Item> entry : BuiltInRegistries.ITEM.entrySet()) {
            Identifier itemId = entry.getKey().identifier();
            Map<Identifier, ItemRenderConfig> namespaceEntries =
                    byNamespace.get(itemId.getNamespace());
            if (namespaceEntries == null) {
                continue;
            }

            // Air's stack is empty; it has no presentation to write.
            ItemStack stack = new ItemStack(entry.getValue());
            if (stack.isEmpty()) {
                continue;
            }
            RenderProfile profile = resolve(stack);
            namespaceEntries.put(
                    itemId,
                    new ItemRenderConfig(profile.mode(), profile.scale(), profile.offset()));
        }

        AutoRenderProfiles.saveCache();

        int itemCount = 0;
        List<String> failed = new ArrayList<>();
        try {
            Files.createDirectories(generatedDir);
        } catch (IOException e) {
            SomeStacksCommon.LOGGER.error("Failed to create {}", generatedDir, e);
            // A translatable component shows a null argument as text, so a message-less failure
            // still reports.
            @SuppressWarnings("NullAway")
            Component failure =
                    Component.translatable(
                            "somestacks.command.dump.create_failure",
                            generatedDir.toString(),
                            e.getMessage());
            report(failure);
            return;
        }

        for (Map.Entry<String, Map<Identifier, ItemRenderConfig>> entry : byNamespace.entrySet()) {
            // An installed namespace holds no path separator, so the file stays in the directory.
            Path file = generatedDir.resolve(entry.getKey() + ".json");
            try {
                Files.writeString(
                        file, PRETTY_GSON.toJson(OverrideJsonCodec.toJson(entry.getValue())));
                itemCount += entry.getValue().size();
            } catch (IOException e) {
                SomeStacksCommon.LOGGER.error("Failed to write {}", file, e);
                failed.add(entry.getKey());
            }
        }

        report(
                failed.isEmpty()
                        ? Component.translatable(
                                "somestacks.command.dump.success",
                                itemCount,
                                byNamespace.size(),
                                generatedDir.toString())
                        : Component.translatable(
                                "somestacks.command.dump.partial",
                                itemCount,
                                byNamespace.size() - failed.size(),
                                generatedDir.toString(),
                                failed.size(),
                                String.join(", ", failed)));
    }

    private static void report(Component message) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            player.displayClientMessage(message, false);
        }
    }

    /**
     * Reads the user file once. Edits this session made while the file was unreadable take
     * precedence over its entries for the same items.
     */
    private static void ensureUserFileLoaded() {
        if (userFileState != UserFileState.UNREAD) {
            return;
        }
        if (!Files.exists(userFile)) {
            userFileState = UserFileState.LOADED;
            return;
        }

        JsonObject json;
        try {
            json = GSON.fromJson(Files.readString(userFile), JsonObject.class);
        } catch (IOException | JsonParseException e) {
            userFileState = UserFileState.UNREADABLE;
            SomeStacksCommon.LOGGER.warn(
                    "Ignoring user render overrides in {} until it is fixed: {}. Resource-pack and"
                            + " measured profiles stay in effect, and /ss write changed will not"
                            + " overwrite the file.",
                    userFile,
                    e.getMessage());
            return;
        }
        userFileState = UserFileState.LOADED;

        OverrideJsonCodec.Document document =
                json == null
                        ? new OverrideJsonCodec.Document(Map.of(), Map.of())
                        : OverrideJsonCodec.parse(json, userFile.toString());
        document.entries()
                .forEach((itemId, config) -> {
                    if (!SESSION_EDITS.contains(itemId)) {
                        USER_OVERRIDES.put(itemId, config);
                    }
                });
        document.malformed()
                .forEach((key, value) -> {
                    Identifier itemId = Identifier.tryParse(key);
                    if (itemId == null || !SESSION_EDITS.contains(itemId)) {
                        USER_SET_ASIDE.put(key, value);
                    }
                });
        clearResolvedProfiles();
        SomeStacksCommon.LOGGER.info(
                "Loaded {} user render override(s) from {}; {} malformed entr(ies) kept in the"
                        + " file unchanged",
                document.entries().size(),
                userFile,
                USER_SET_ASIDE.size());
    }
}
