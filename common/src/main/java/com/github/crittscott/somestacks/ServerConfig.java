package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.util.BarCubeIdx;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;
import com.github.crittscott.somestacks.util.StorageCubeIdx;

import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import javax.annotation.Nullable;

/**
 * Immutable server policy, its file declaration ({@link Section}, {@link Setting}), command edits,
 * and normalized admission lookups. Loader backends own persistence and build their files from the
 * declaration.
 */
public final class ServerConfig {
    private ServerConfig() {}

    /** Persistence and lifecycle supplied by the selected loader. */
    public interface Backend {
        /**
         * Loads validated policy for this world after loader installation and before world
         * activity.
         *
         * @param server the server whose world is starting
         * @return the validated policy for that world; empty when its file could not be read, after
         *     the backend logged which file and why
         */
        Optional<Settings> loadFor(MinecraftServer server);

        /**
         * Returns validated policy from disk or the loader's published values; a malformed field
         * falls back as the backend decides.
         *
         * @return the validated policy now on disk or published by the loader; empty when its file
         *     could not be read, after the backend logged which file and why
         */
        Optional<Settings> reload();

        /**
         * Persists the supplied policy; returns whether saving succeeded, without applying it here.
         *
         * @param settings the policy to write
         * @return true if the policy was saved; false if persistence failed
         */
        boolean save(Settings settings);
    }

    /** The server policy's TOML file name, in the instance config and world directories. */
    public static final String FILE_NAME = SomeStacksCommon.MODID + "-server.toml";

    /** Default tallest run of one stack type, in blocks. */
    public static final int DEFAULT_MAX_PILE_HEIGHT = 8;

    /** Smallest accepted {@code piles.max_pile_height}, in blocks. */
    public static final int MIN_PILE_HEIGHT = 1;

    /** Largest accepted {@code piles.max_pile_height}, in blocks. */
    public static final int MAX_PILE_HEIGHT_LIMIT = 64;

    /** Default number of stacks a render gallery places per server tick. */
    public static final int DEFAULT_GALLERY_PLACEMENTS_PER_TICK = 64;

    /** Smallest accepted {@code render_gallery.placements_per_tick}. */
    public static final int MIN_GALLERY_PLACEMENTS_PER_TICK = 1;

    /**
     * Vanilla's command permission checks, indexed by {@code
     * render_gallery.required_permission_level}. Declared before the levels derived from it.
     */
    private static final List<PermissionCheck> PERMISSION_LEVELS =
            List.of(
                    Commands.LEVEL_ALL,
                    Commands.LEVEL_MODERATORS,
                    Commands.LEVEL_GAMEMASTERS,
                    Commands.LEVEL_ADMINS,
                    Commands.LEVEL_OWNERS);

    /** Default gallery permission level: the index of vanilla's admin check. */
    public static final int DEFAULT_GALLERY_PERMISSION_LEVEL =
            PERMISSION_LEVELS.indexOf(Commands.LEVEL_ADMINS);

    /** Lowest gallery permission level, which lets everyone run the gallery commands. */
    public static final int MIN_GALLERY_PERMISSION_LEVEL =
            PERMISSION_LEVELS.indexOf(Commands.LEVEL_ALL);

    /** Vanilla's top operator level. */
    public static final int MAX_GALLERY_PERMISSION_LEVEL = PERMISSION_LEVELS.size() - 1;

    /**
     * Items barred by default. Each crashes the client when its plain {@link
     * net.minecraft.world.item.ItemStack} is drawn, as a gallery creates it and as extracting it
     * drops or hands it to the player:
     *
     * <ul>
     *   <li>{@code evilcraft:broom_part} (EvilCraft 1.2.62): its model throws {@code
     *       UnsupportedOperationException}.
     * </ul>
     */
    public static final List<String> DEFAULT_DISABLE_ITEMS = List.of("evilcraft:broom_part");

    /** Longest namespace accepted in {@code disable_mods} or {@code gen_mods}, in characters. */
    public static final int MAX_NAMESPACE_LENGTH = 256;

    /** Most distinct namespaces accepted in {@code disable_mods} or {@code gen_mods}. */
    public static final int MAX_NAMESPACE_ENTRIES = 256;

    // Set by each loader entry point's install call before any server starts.
    @SuppressWarnings("NullAway.Init")
    private static Backend backend;

    private static volatile Settings settings = defaults();
    private static volatile Set<String> disabledMods = Set.of();
    private static volatile Set<Identifier> disabledItems = Set.of();

    /**
     * Installs loader persistence; each loader entry point calls this once, before any server
     * starts. Does not load or apply policy.
     *
     * @param implementation the loader's persistence backend
     */
    public static void install(Backend implementation) {
        backend = implementation;
    }

    /**
     * Installed loader persistence.
     *
     * @return the backend passed to {@link #install}
     */
    public static Backend backend() {
        return backend;
    }

    /**
     * Current immutable in-memory policy.
     *
     * @return the policy last applied
     */
    public static Settings settings() {
        return settings;
    }

    /**
     * Validates namespace lists and rebuilds admission sets; does not save or synchronize clients.
     *
     * @param policy the policy to make current; its namespace lists are normalized, malformed
     *     entries dropped
     * @throws IllegalArgumentException when a namespace list holds an overlong namespace or too
     *     many entries
     */
    public static void apply(Settings policy) {
        Settings prepared = policy;
        for (Setting setting : Setting.values()) {
            if (setting.holdsNamespaces()) {
                prepared =
                        prepared.with(
                                setting,
                                prepareNamespaces(setting.strings(policy), setting.path()));
            }
        }
        settings = prepared;
        bakeServerLists();
    }

    /**
     * Loads and applies this world's policy using the installed backend before world activity. When
     * the policy file cannot be read (the backend has logged which file and why) or the loaded
     * policy is rejected, the defaults stay active.
     *
     * @param server the server whose world is starting
     * @return true when the world's policy was applied; false when the defaults stay active
     */
    public static boolean loadFor(MinecraftServer server) {
        apply(defaults());
        Optional<Settings> stored = backend.loadFor(server);
        if (stored.isEmpty()) return false;
        try {
            apply(stored.get());
            return true;
        } catch (IllegalArgumentException rejected) {
            SomeStacksCommon.LOGGER.warn(
                    "Keeping default server policy: {}", rejected.getMessage());
            return false;
        }
    }

    /**
     * Refreshes policy without saving or sending packets; an unreadable file (the backend has
     * logged which file and why) or rejected namespaces preserve the active policy.
     *
     * @return true if the reloaded policy was applied; false if the file could not be read or the
     *     policy was rejected, and the previous policy kept
     */
    public static boolean reload() {
        Optional<Settings> stored = backend.reload();
        if (stored.isEmpty()) return false;
        try {
            apply(stored.get());
            return true;
        } catch (IllegalArgumentException rejected) {
            SomeStacksCommon.LOGGER.warn(
                    "Keeping previous server policy: {}", rejected.getMessage());
            return false;
        }
    }

    /**
     * Persists policy through the installed backend; false means persistence failed, which is
     * logged here as well as by the backend, which names the file and the cause.
     *
     * @return true if the current policy was saved
     */
    public static boolean save() {
        boolean saved = backend.save(settings);
        if (!saved) {
            SomeStacksCommon.LOGGER.warn(
                    "Changed server policy is in effect until the server stops but was not saved;"
                            + " repeat the change after fixing the file");
        }
        return saved;
    }

    /** What a command edit of one of the server's text lists did. */
    public enum ListEdit {
        /** The list already held the entry being added, or lacked the entry being removed. */
        UNCHANGED,
        /** The list changed and the changed policy was saved. */
        SAVED,
        /**
         * The list changed and is in effect until the server stops, but saving failed; {@link
         * #save} logged why.
         */
        UNSAVED
    }

    /**
     * Immutable policy values. Lists are defensively copied; backends and other callers must
     * validate numeric ranges and list entries before application. This record does not validate
     * them.
     *
     * @param maxPileHeight tallest a run of one stack type may grow, in blocks
     * @param enableStorageStackBlock whether new Storage Stacks may be created or grown
     * @param enableSinglesStackBlock whether new Singles Stacks may be created or grown
     * @param enableBarStackBlock whether new Bar Stacks may be created or grown
     * @param disableMods item namespaces whose items may not be put into stacks
     * @param disableItems item ids players may not deposit into stacks
     * @param renderGalleryPlacementsPerTick stacks a render gallery places per server tick
     * @param galleryEnabled whether the render gallery commands are available
     * @param galleryPermissionLevel index into vanilla's permission checks that the gallery
     *     commands require, from {@link ServerConfig#MIN_GALLERY_PERMISSION_LEVEL} to {@link
     *     ServerConfig#MAX_GALLERY_PERMISSION_LEVEL}
     * @param genMods mod ids the gallery list form builds, one column per mod
     * @param genItems item ids the gallery items form builds as a single column
     */
    public record Settings(
            int maxPileHeight,
            boolean enableStorageStackBlock,
            boolean enableSinglesStackBlock,
            boolean enableBarStackBlock,
            List<String> disableMods,
            List<String> disableItems,
            int renderGalleryPlacementsPerTick,
            boolean galleryEnabled,
            int galleryPermissionLevel,
            List<String> genMods,
            List<String> genItems) {
        /**
         * Builds a policy snapshot, keeping immutable copies of the four lists.
         *
         * @param maxPileHeight the most Storage Stack blocks a pile may hold
         * @param enableStorageStackBlock whether Storage Stacks may be placed or grown
         * @param enableSinglesStackBlock whether Singles Stacks may be placed or grown
         * @param enableBarStackBlock whether Bar Stacks may be placed or grown
         * @param disableMods mod ids whose items cannot enter stacks
         * @param disableItems item ids that cannot enter stacks
         * @param renderGalleryPlacementsPerTick how many gallery placements run each server tick
         * @param galleryEnabled whether the gallery commands are available
         * @param galleryPermissionLevel the permission level the gallery commands require
         * @param genMods mod ids the gallery list form builds, one column per mod
         * @param genItems item ids the gallery items form builds as a single column
         */
        public Settings {
            disableMods = List.copyOf(disableMods);
            disableItems = List.copyOf(disableItems);
            genMods = List.copyOf(genMods);
            genItems = List.copyOf(genItems);
        }

        /**
         * Builds a policy from one raw value per declared setting, typed by its {@link
         * Setting.Kind}: an Integer, a Boolean, or a List of String.
         *
         * @param value supplies the raw value for each setting
         * @return the policy holding those values
         * @throws ClassCastException when a value does not match its setting's kind
         */
        @SuppressWarnings("unchecked")
        public static Settings from(Function<Setting, Object> value) {
            return new Settings(
                    (Integer) value.apply(Setting.MAX_PILE_HEIGHT),
                    (Boolean) value.apply(Setting.ENABLE_STORAGE_STACK_BLOCK),
                    (Boolean) value.apply(Setting.ENABLE_SINGLES_STACK_BLOCK),
                    (Boolean) value.apply(Setting.ENABLE_BAR_STACK_BLOCK),
                    (List<String>) value.apply(Setting.DISABLE_MODS),
                    (List<String>) value.apply(Setting.DISABLE_ITEMS),
                    (Integer) value.apply(Setting.PLACEMENTS_PER_TICK),
                    (Boolean) value.apply(Setting.GALLERY_ENABLED),
                    (Integer) value.apply(Setting.REQUIRED_PERMISSION_LEVEL),
                    (List<String>) value.apply(Setting.GEN_MODS),
                    (List<String>) value.apply(Setting.GEN_ITEMS));
        }

        /**
         * This policy with one setting replaced by {@code value}, typed as in {@link #from}.
         *
         * @param changed the setting to replace
         * @param value the new raw value for {@code changed}
         * @return a new policy; this one is unchanged
         */
        public Settings with(Setting changed, Object value) {
            return from(setting -> setting == changed ? value : setting.get(this));
        }
    }

    /**
     * The built-in policy: default pile height and gallery limits, every stack type enabled,
     * galleries off, the default barred items, and empty namespace and generation lists.
     *
     * @return a new default policy
     */
    public static Settings defaults() {
        return new Settings(
                DEFAULT_MAX_PILE_HEIGHT,
                true,
                true,
                true,
                List.of(),
                DEFAULT_DISABLE_ITEMS,
                DEFAULT_GALLERY_PLACEMENTS_PER_TICK,
                false,
                DEFAULT_GALLERY_PERMISSION_LEVEL,
                List.of(),
                List.of());
    }

    /** A table of the server policy file; its declaration order is the order in the file. */
    public enum Section {
        /** The {@code piles} table: limits on runs of stacks. */
        PILES("piles", "Stack piles: vertical runs of one stack type that share one inventory."),

        /** The {@code stacks} table: which stack types may be created. */
        STACKS(
                "stacks",
                "Which stack types players and automation may create.",
                "Turning a type off blocks new placement and growth only; existing stacks keep working and their contents stay extractable."),

        /** The {@code compatibility} table: mods and items refused by stacks. */
        COMPATIBILITY(
                "compatibility",
                "Items refused by stacks. Disabling never removes or ejects existing contents."),

        /** The {@code render_gallery} table: gallery command availability and limits. */
        RENDER_GALLERY(
                "render_gallery",
                "Render galleries: /ss gallery and /ss ingotgallery build rows of stacks showing every item of chosen mods,",
                "for checking how items render. Galleries bypass placement protection, so they are off by default.");

        // List.of returns an unmodifiable copy of the constructor's lines.
        @SuppressWarnings("ImmutableEnumChecker")
        private final List<String> comment;

        private final String key;

        Section(String key, String... comment) {
            this.key = key;
            this.comment = List.of(comment);
        }

        /**
         * Explanation lines written above the table.
         *
         * @return the unmodifiable comment lines, in order
         */
        public List<String> comment() {
            return comment;
        }

        /**
         * The table name in the file.
         *
         * @return the table key, such as {@code piles}
         */
        public String key() {
            return key;
        }

        /**
         * This table's settings, in file order.
         *
         * @return the settings declared in this section
         */
        public List<Setting> settings() {
            return Arrays.stream(Setting.values()).filter(s -> s.section == this).toList();
        }
    }

    /**
     * One field of the server policy file: its table, key, kind, bounds, explanation, and the
     * {@link Settings} component it holds. Every loader builds its file, defaults, and range checks
     * from these; declaration order within a table is the order in the file.
     */
    public enum Setting {
        /** {@code piles.max_pile_height}: tallest a run of one stack type may grow, in blocks. */
        MAX_PILE_HEIGHT(
                Section.PILES,
                "max_pile_height",
                Settings::maxPileHeight,
                MIN_PILE_HEIGHT,
                MAX_PILE_HEIGHT_LIMIT,
                "Tallest a run of one stack type may grow, in blocks. Player deposits and automation stop growing a run at this height."),

        /** {@code stacks.enable_storage_stack_block}: whether Storage Stacks may be created. */
        ENABLE_STORAGE_STACK_BLOCK(
                Section.STACKS,
                "enable_storage_stack_block",
                Kind.BOOLEAN,
                Settings::enableStorageStackBlock,
                "Storage Stack: %d item stacks per block that merge, sort, and pack down."
                        .formatted(StorageCubeIdx.CELLS)),

        /** {@code stacks.enable_singles_stack_block}: whether Singles Stacks may be created. */
        ENABLE_SINGLES_STACK_BLOCK(
                Section.STACKS,
                "enable_singles_stack_block",
                Kind.BOOLEAN,
                Settings::enableSinglesStackBlock,
                "Singles Stack: a %d x %d x %d display grid holding one item per cell."
                        .formatted(
                                SinglesCubeIdx.GRID_EDGE,
                                SinglesCubeIdx.GRID_EDGE,
                                SinglesCubeIdx.GRID_EDGE)),

        /** {@code stacks.enable_bar_stack_block}: whether Bar Stacks may be created. */
        ENABLE_BAR_STACK_BLOCK(
                Section.STACKS,
                "enable_bar_stack_block",
                Kind.BOOLEAN,
                Settings::enableBarStackBlock,
                "Bar Stack: %d ingots per block in %d alternating layers; ingots are the %s item tag."
                        .formatted(
                                BarCubeIdx.CELLS,
                                BarCubeIdx.CELLS / BarCubeIdx.LAYER_SIZE,
                                BarStackBE.INGOTS.location())),

        /** {@code compatibility.disable_mods}: item namespaces refused by stacks. */
        DISABLE_MODS(
                Section.COMPATIBILITY,
                "disable_mods",
                Kind.STRINGS,
                Settings::disableMods,
                "Mod ids (item namespaces) whose items players and automation may not put into stacks, e.g. [\"examplemod\"].",
                "Galleries skip these mods. Edit in game with /ss deny."),

        /** {@code compatibility.disable_items}: item ids players may not deposit. */
        DISABLE_ITEMS(
                Section.COMPATIBILITY,
                "disable_items",
                Kind.STRINGS,
                Settings::disableItems,
                "Item ids players may not deposit into stacks, e.g. [\"minecraft:stone\"]. Automation is not affected.",
                "Galleries skip these items. The default lists items known to crash clients when drawn. Edit in game with /ss deny."),

        /** {@code render_gallery.enabled}: whether the gallery commands are available. */
        GALLERY_ENABLED(
                Section.RENDER_GALLERY,
                "enabled",
                Kind.BOOLEAN,
                Settings::galleryEnabled,
                "Whether /ss gallery and /ss ingotgallery are available."),

        /**
         * {@code render_gallery.required_permission_level}: permission level the gallery commands
         * require.
         */
        REQUIRED_PERMISSION_LEVEL(
                Section.RENDER_GALLERY,
                "required_permission_level",
                Settings::galleryPermissionLevel,
                MIN_GALLERY_PERMISSION_LEVEL,
                MAX_GALLERY_PERMISSION_LEVEL,
                "Permission level needed to run the gallery commands (%d = everyone, %d = owner)."
                        .formatted(MIN_GALLERY_PERMISSION_LEVEL, MAX_GALLERY_PERMISSION_LEVEL)),

        /** {@code render_gallery.placements_per_tick}: stacks a gallery places per tick. */
        PLACEMENTS_PER_TICK(
                Section.RENDER_GALLERY,
                "placements_per_tick",
                Settings::renderGalleryPlacementsPerTick,
                MIN_GALLERY_PLACEMENTS_PER_TICK,
                Integer.MAX_VALUE,
                "Stacks a gallery places per server tick; lower values spread the work over more ticks."),

        /** {@code render_gallery.gen_mods}: mod ids the gallery list form builds. */
        GEN_MODS(
                Section.RENDER_GALLERY,
                "gen_mods",
                Kind.STRINGS,
                Settings::genMods,
                "Mod ids the gallery 'list' form builds, one column per mod. Edit in game with /ss gen."),

        /** {@code render_gallery.gen_items}: item ids the gallery items form builds. */
        GEN_ITEMS(
                Section.RENDER_GALLERY,
                "gen_items",
                Kind.STRINGS,
                Settings::genItems,
                "Item ids the gallery 'items' form builds as a single column. Edit in game with /ss gen.");

        // List.of returns an unmodifiable copy of the constructor's lines.
        @SuppressWarnings("ImmutableEnumChecker")
        private final List<String> comment;

        // Every constant passes a stateless Settings record accessor reference.
        @SuppressWarnings("ImmutableEnumChecker")
        private final Function<Settings, Object> component;

        private final String key;
        private final Kind kind;
        private final int max;
        private final int min;
        private final Section section;

        /** An unbounded boolean or string-list field. */
        Setting(
                Section section,
                String key,
                Kind kind,
                Function<Settings, Object> component,
                String... comment) {
            this(section, key, kind, component, 0, 0, comment);
        }

        /** A bounded integer field. */
        Setting(
                Section section,
                String key,
                Function<Settings, Object> component,
                int min,
                int max,
                String... comment) {
            this(section, key, Kind.INTEGER, component, min, max, comment);
        }

        Setting(
                Section section,
                String key,
                Kind kind,
                Function<Settings, Object> component,
                int min,
                int max,
                String... comment) {
            this.section = section;
            this.key = key;
            this.kind = kind;
            this.component = component;
            this.min = min;
            this.max = max;
            this.comment = List.of(comment);
        }

        /** The value type a loader stores for a setting. */
        public enum Kind {
            /** A true or false value, held as a {@link Boolean}. */
            BOOLEAN,

            /** A bounded whole number, held as an {@link Integer}. */
            INTEGER,

            /** A list of text entries, held as a {@code List<String>}. */
            STRINGS
        }

        /**
         * Explanation lines written above the field, without any range line.
         *
         * @return the unmodifiable comment lines, in order
         */
        public List<String> comment() {
            return comment;
        }

        /**
         * This setting's value in {@code policy}: an Integer, Boolean, or List of String.
         *
         * @param policy the policy to read
         * @return the value of this setting's component in {@code policy}
         */
        public Object get(Settings policy) {
            return component.apply(policy);
        }

        /**
         * This {@link Kind#STRINGS} setting's entries in {@code policy}.
         *
         * @param policy the policy to read
         * @return the list's entries, unmodifiable
         */
        @SuppressWarnings("unchecked")
        public List<String> strings(Settings policy) {
            return (List<String>) component.apply(policy);
        }

        /**
         * Whether this setting lists item namespaces, which publication normalizes and bounds by
         * {@link ServerConfig#MAX_NAMESPACE_LENGTH} and {@link ServerConfig#MAX_NAMESPACE_ENTRIES}.
         *
         * @return true for {@link #DISABLE_MODS} and {@link #GEN_MODS}
         */
        public boolean holdsNamespaces() {
            return this == DISABLE_MODS || this == GEN_MODS;
        }

        /**
         * The field name within its table.
         *
         * @return the field key, such as {@code max_pile_height}
         */
        public String key() {
            return key;
        }

        /**
         * The value type a loader stores for this setting.
         *
         * @return this setting's kind
         */
        public Kind kind() {
            return kind;
        }

        /**
         * Largest accepted value of an {@link Kind#INTEGER} setting.
         *
         * @return the inclusive upper bound; 0 for other kinds
         */
        public int max() {
            return max;
        }

        /**
         * Smallest accepted value of an {@link Kind#INTEGER} setting.
         *
         * @return the inclusive lower bound; 0 for other kinds
         */
        public int min() {
            return min;
        }

        /**
         * The dotted {@code table.field} path.
         *
         * @return the path, such as {@code piles.max_pile_height}
         */
        public String path() {
            return section.key + "." + key;
        }

        /**
         * The table this setting belongs to.
         *
         * @return this setting's section
         */
        public Section section() {
            return section;
        }
    }

    /**
     * The vanilla permission check the configured gallery permission level names.
     *
     * @return the check a source must pass to run the gallery commands
     */
    public static PermissionCheck galleryPermission() {
        return PERMISSION_LEVELS.get(settings.galleryPermissionLevel());
    }

    /**
     * Canonical spelling for configured item namespaces. The result may still be malformed; {@link
     * #isValidNamespace} decides that.
     *
     * @param namespace a namespace as written in the policy or a command
     * @return {@code namespace} trimmed and lowercased; empty if it was blank
     */
    public static String normalizeNamespace(String namespace) {
        return namespace.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * The item id a hand-written item list entry names, trimmed and lowercased. The item need not
     * be registered.
     *
     * @param entry the entry as written
     * @return the parsed item id, or null when the entry is malformed
     */
    @Nullable
    public static Identifier parseItemEntry(String entry) {
        return Identifier.tryParse(entry.trim().toLowerCase(Locale.ROOT));
    }

    /**
     * Rebuilds the disabled-mod and disabled-item lookup sets from the active policy, whose
     * namespaces {@link #apply} already prepared. Malformed item ids are skipped with a warning.
     */
    private static void bakeServerLists() {
        Set<Identifier> items = new HashSet<>();
        for (String entry : settings.disableItems()) {
            Identifier itemId = parseItemEntry(entry);
            if (itemId == null) {
                SomeStacksCommon.LOGGER.warn(
                        "Ignoring malformed item id \"{}\" in {}",
                        entry,
                        Setting.DISABLE_ITEMS.path());
                continue;
            }
            items.add(itemId);
        }

        disabledMods = Set.copyOf(settings.disableMods());
        disabledItems = Set.copyOf(items);
    }

    /**
     * Validates namespace syntax using the platform's public identifier parser.
     *
     * @param namespace an already normalized namespace
     * @return true if {@code namespace} is non-empty and forms a valid identifier namespace
     */
    public static boolean isValidNamespace(String namespace) {
        return !namespace.isEmpty() && Identifier.tryParse(namespace + ":_") != null;
    }

    private static List<String> prepareNamespaces(List<String> entries, String label) {
        Set<String> result = new LinkedHashSet<>();
        for (String entry : entries) {
            String namespace = normalizeNamespace(entry);
            if (namespace.isEmpty()) continue;
            if (!isValidNamespace(namespace)) {
                SomeStacksCommon.LOGGER.warn(
                        "Ignoring malformed namespace '{}' in {}", entry, label);
                continue;
            }
            if (namespace.length() > MAX_NAMESPACE_LENGTH) {
                throw new IllegalArgumentException(label + " contains an overlong namespace");
            }
            result.add(namespace);
            if (result.size() > MAX_NAMESPACE_ENTRIES) {
                throw new IllegalArgumentException(label + " exceeds the namespace entry limit");
            }
        }
        return List.copyOf(result);
    }

    /**
     * Adds an entry to one of the server's text lists, re-bakes the lookup sets, and saves.
     *
     * @param list the {@link Setting.Kind#STRINGS} setting to add to
     * @param entry the namespace or item id to add; namespaces are normalized first, and a
     *     case-insensitive duplicate is not added
     * @return {@link ListEdit#UNCHANGED} when the list already contains the entry; otherwise the
     *     entry is in effect, and the result tells whether it was saved
     * @throws IllegalArgumentException for an invalid or overlong namespace, or a full list
     */
    public static ListEdit addListEntry(Setting list, String entry) {
        if (list.holdsNamespaces()) {
            entry = normalizeNamespace(entry);
            if (entry.length() > MAX_NAMESPACE_LENGTH || !isValidNamespace(entry)) {
                throw new IllegalArgumentException("Invalid namespace");
            }
        }
        List<String> updated = new ArrayList<>(list.strings(settings));
        for (String existing : updated) {
            if (existing.equalsIgnoreCase(entry)) {
                return ListEdit.UNCHANGED;
            }
        }

        updated.add(entry);
        return applyListEdit(list, updated);
    }

    /**
     * Removes an entry from one of the server's text lists, re-bakes the lookup sets, and saves.
     *
     * @param list the {@link Setting.Kind#STRINGS} setting to remove from
     * @param entry the entry to remove, matched ignoring case
     * @return {@link ListEdit#UNCHANGED} when the list does not contain the entry; otherwise the
     *     removal is in effect, and the result tells whether it was saved
     */
    public static ListEdit removeListEntry(Setting list, String entry) {
        List<String> updated = new ArrayList<>(list.strings(settings));
        if (!updated.removeIf(existing -> existing.equalsIgnoreCase(entry))) {
            return ListEdit.UNCHANGED;
        }
        return applyListEdit(list, updated);
    }

    /** Puts a changed list into effect and saves the policy holding it. */
    private static ListEdit applyListEdit(Setting list, List<String> updated) {
        apply(settings.with(list, updated));
        return save() ? ListEdit.SAVED : ListEdit.UNSAVED;
    }

    /**
     * Whether items from {@code namespace} are barred from stacks.
     *
     * @param namespace a registry namespace, which is already in the lowercase form {@link
     *     #normalizeNamespace} gives the {@code disable_mods} entries
     * @return true if the namespace is in {@code disable_mods}
     */
    public static boolean isModDisabled(String namespace) {
        return disabledMods.contains(namespace);
    }

    /**
     * Whether the item registered as {@code itemId} is barred from stacks.
     *
     * @param itemId the item's registry id
     * @return true if the item is in {@code disable_items}
     */
    public static boolean isItemDisabled(Identifier itemId) {
        return disabledItems.contains(itemId);
    }

    /**
     * Whether a player may not deposit the item registered as {@code itemId}: its mod is in {@code
     * disable_mods} or the item itself is in {@code disable_items}.
     *
     * @param itemId the item's registry id
     * @return true when either deny list bars the item
     */
    public static boolean isDenied(Identifier itemId) {
        return isModDisabled(itemId.getNamespace()) || isItemDisabled(itemId);
    }

    /**
     * Refuses a player's deposit of {@code stack} when a deny list bars it, telling the player
     * which list does. Disabled contents may still be removed.
     *
     * @param stack the nonempty stack being deposited
     * @param player the player shown the refusal message
     * @return true when the deposit is refused
     */
    public static boolean refusesDeposit(ItemStack stack, Player player) {
        Identifier itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (isModDisabled(itemId.getNamespace())) {
            player.displayClientMessage(
                    Component.translatable(
                            "somestacks.message.disabled_mod", itemId.getNamespace()),
                    true);
            return true;
        }
        if (isItemDisabled(itemId)) {
            player.displayClientMessage(
                    Component.translatable("somestacks.message.disabled_item", itemId.toString()),
                    true);
            return true;
        }
        return false;
    }
}
