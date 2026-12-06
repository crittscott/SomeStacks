package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.network.ConfigSyncPkt;
import com.github.crittscott.somestacks.util.BarCubeIdx;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;
import com.github.crittscott.somestacks.util.StorageCubeIdx;

import net.minecraft.commands.Commands;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import javax.annotation.Nullable;

/**
 * Per-world immutable policy, its file declaration ({@link Section}, {@link Setting}), and resolved
 * admission sets; loaders own persistence.
 */
public final class ServerConfig {
    private ServerConfig() {}

    /** Smallest accepted maximum pile height, in blocks. */
    public static final int MIN_PILE_HEIGHT = 1;

    /** Smallest accepted number of stacks a gallery places per server tick. */
    public static final int MIN_PLACEMENTS_PER_TICK = 1;

    /** Lowest accepted gallery permission level: everyone. */
    public static final int MIN_GALLERY_PERMISSION_LEVEL = Commands.LEVEL_ALL;

    /** Maximum pile height, in blocks, when the policy file sets none. */
    public static final int DEFAULT_MAX_PILE_HEIGHT = 8;

    /** Stacks a gallery places per server tick when the policy file sets none. */
    public static final int DEFAULT_PLACEMENTS_PER_TICK = 64;

    /** Permission level the gallery commands require when the policy file sets none. */
    public static final int DEFAULT_GALLERY_PERMISSION_LEVEL = Commands.LEVEL_ADMINS;

    /** Largest accepted maximum pile height, in blocks. */
    public static final int MAX_PILE_HEIGHT_LIMIT = 64;

    /** Highest accepted gallery permission level: server owners. */
    public static final int GALLERY_PERMISSION_LEVEL_MAX = Commands.LEVEL_OWNERS;

    /** Bounds for each namespace list, shared by policy publication and the wire decoder. */
    public static final int MAX_NAMESPACE_ENTRIES = 256;

    /** Longest namespace, in characters, a namespace list may hold. */
    public static final int MAX_NAMESPACE_LENGTH = 256;

    /** Items whose models are known to crash clients when drawn. */
    public static final List<String> DEFAULT_DISABLE_ITEMS = List.of("evilcraft:broom_part");

    private static volatile Settings settings = Settings.defaults();
    @Nullable private static Supplier<Optional<Settings>> reader;
    @Nullable private static Consumer<Settings> saver;
    @Nullable private static Runnable syncClients;
    private static volatile Set<String> disabledMods = Set.of();
    private static volatile Set<ResourceLocation> disabledItems = Set.of();

    /** One immutable publication of server policy; lists cannot be changed by readers. */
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
         * Clamps the pile height, gallery placements per tick, and gallery permission level into
         * their accepted ranges, and copies every list into an unmodifiable one.
         *
         * @param maxPileHeight the tallest a run may grow, in blocks; clamped to {@link
         *     #MIN_PILE_HEIGHT} through {@link #MAX_PILE_HEIGHT_LIMIT}
         * @param enableStorageStackBlock whether new Storage Stacks may be created
         * @param enableSinglesStackBlock whether new Singles Stacks may be created
         * @param enableBarStackBlock whether new Bar Stacks may be created
         * @param disableMods mod ids whose items may not be put into stacks
         * @param disableItems item ids players may not deposit into stacks
         * @param renderGalleryPlacementsPerTick stacks a gallery places per server tick; raised to
         *     at least {@link #MIN_PLACEMENTS_PER_TICK}
         * @param galleryEnabled whether the gallery commands are available
         * @param galleryPermissionLevel permission level the gallery commands require; clamped to
         *     {@link #MIN_GALLERY_PERMISSION_LEVEL} through {@link #GALLERY_PERMISSION_LEVEL_MAX}
         * @param genMods mod ids the gallery's list form builds
         * @param genItems item ids the gallery's items form builds
         */
        public Settings {
            maxPileHeight = Mth.clamp(maxPileHeight, MIN_PILE_HEIGHT, MAX_PILE_HEIGHT_LIMIT);
            renderGalleryPlacementsPerTick =
                    Math.max(MIN_PLACEMENTS_PER_TICK, renderGalleryPlacementsPerTick);
            galleryPermissionLevel =
                    Mth.clamp(
                            galleryPermissionLevel,
                            MIN_GALLERY_PERMISSION_LEVEL,
                            GALLERY_PERMISSION_LEVEL_MAX);
            disableMods = List.copyOf(disableMods);
            disableItems = List.copyOf(disableItems);
            genMods = List.copyOf(genMods);
            genItems = List.copyOf(genItems);
        }

        /**
         * Builds a policy from one raw value per declared setting, typed by its {@link
         * Setting.Kind}.
         *
         * @param value gives each declared setting's raw value: an Integer, Boolean, or List of
         *     String as its kind requires
         * @return the policy built from those values, clamped and copied by the constructor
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
         * The policy a world runs with when its file sets nothing: every field's default.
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
                    DEFAULT_PLACEMENTS_PER_TICK,
                    false,
                    DEFAULT_GALLERY_PERMISSION_LEVEL,
                    List.of(),
                    List.of());
        }

        /**
         * This policy with {@code setting} replaced by {@code value}, of its kind's type.
         *
         * @param setting the setting to replace
         * @param value the new raw value: an Integer, Boolean, or List of String as the setting's
         *     kind requires
         * @return a new policy; this one is unchanged
         */
        public Settings with(Setting setting, Object value) {
            return from(s -> s == setting ? value : s.get(this));
        }
    }

    /** A table of the server policy file; its declaration order is the order in the file. */
    public enum Section {
        /** Pile height. */
        PILES("piles", "Stack piles: vertical runs of one stack type that share one inventory."),
        /** Which stack types are enabled. */
        STACKS(
                "stacks",
                "Which stack types players and automation may create.",
                "Turning a type off blocks new placement and growth only; existing stacks keep working and their contents stay extractable."),
        /** The mod and item deny lists. */
        COMPATIBILITY(
                "compatibility",
                "Items refused by stacks. Disabling never removes or ejects existing contents."),
        /** The render gallery commands. */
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
         * @return the lines, unmodifiable
         */
        public List<String> comment() {
            return comment;
        }

        /**
         * The table name in the policy file.
         *
         * @return the table key, such as {@code piles}
         */
        public String key() {
            return key;
        }

        /**
         * This table's settings, in file order.
         *
         * @return a new unmodifiable list of the settings in this table
         */
        public List<Setting> settings() {
            return Arrays.stream(Setting.values()).filter(s -> s.section == this).toList();
        }
    }

    /**
     * One field of the server policy file: its table, key, kind, bounds, explanation, and the
     * {@link Settings} component it holds. Each loader builds its file, defaults, and range checks
     * from these; declaration order within a table is the order in the file.
     */
    public enum Setting {
        /** The tallest a run may grow, in blocks. */
        MAX_PILE_HEIGHT(
                Section.PILES,
                "max_pile_height",
                Settings::maxPileHeight,
                MIN_PILE_HEIGHT,
                MAX_PILE_HEIGHT_LIMIT,
                "Tallest a run of one stack type may grow, in blocks. Player deposits and automation stop growing a run at this height."),
        /** Whether new Storage Stacks may be created. */
        ENABLE_STORAGE_STACK_BLOCK(
                Section.STACKS,
                "enable_storage_stack_block",
                Kind.BOOLEAN,
                Settings::enableStorageStackBlock,
                "Storage Stack: %d item stacks per block that merge, sort, and pack down."
                        .formatted(StorageCubeIdx.CELLS)),
        /** Whether new Singles Stacks may be created. */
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
        /** Whether new Bar Stacks may be created. */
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
        /** Mod ids whose items may not be put into stacks. */
        DISABLE_MODS(
                Section.COMPATIBILITY,
                "disable_mods",
                Kind.STRINGS,
                Settings::disableMods,
                "Mod ids (item namespaces) whose items players and automation may not put into stacks, e.g. [\"examplemod\"].",
                "Galleries skip these mods. Edit in game with /ss deny."),
        /** Item ids players may not deposit into stacks. */
        DISABLE_ITEMS(
                Section.COMPATIBILITY,
                "disable_items",
                Kind.STRINGS,
                Settings::disableItems,
                "Item ids players may not deposit into stacks, e.g. [\"minecraft:stone\"]. Automation is not affected.",
                "Galleries skip these items. The default lists items known to crash clients when drawn. Edit in game with /ss deny."),
        /** Whether the gallery commands are available. */
        GALLERY_ENABLED(
                Section.RENDER_GALLERY,
                "enabled",
                Kind.BOOLEAN,
                Settings::galleryEnabled,
                "Whether /ss gallery and /ss ingotgallery are available."),
        /** Permission level the gallery commands require. */
        REQUIRED_PERMISSION_LEVEL(
                Section.RENDER_GALLERY,
                "required_permission_level",
                Settings::galleryPermissionLevel,
                MIN_GALLERY_PERMISSION_LEVEL,
                GALLERY_PERMISSION_LEVEL_MAX,
                "Permission level needed to run the gallery commands (%d = everyone, %d = owner)."
                        .formatted(MIN_GALLERY_PERMISSION_LEVEL, GALLERY_PERMISSION_LEVEL_MAX)),
        /** Stacks a gallery places per server tick. */
        PLACEMENTS_PER_TICK(
                Section.RENDER_GALLERY,
                "placements_per_tick",
                Settings::renderGalleryPlacementsPerTick,
                MIN_PLACEMENTS_PER_TICK,
                Integer.MAX_VALUE,
                "Stacks a gallery places per server tick; lower values spread the work over more ticks."),
        /** Mod ids the gallery's list form builds. */
        GEN_MODS(
                Section.RENDER_GALLERY,
                "gen_mods",
                Kind.STRINGS,
                Settings::genMods,
                "Mod ids the gallery 'list' form builds, one column per mod. Edit in game with /ss gen."),
        /** Item ids the gallery's items form builds. */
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
            /** A true or false value. */
            BOOLEAN,
            /** A bounded integer. */
            INTEGER,
            /** A list of strings. */
            STRINGS
        }

        /**
         * Explanation lines written above the field, without any range line.
         *
         * @return the lines, unmodifiable
         */
        public List<String> comment() {
            return comment;
        }

        /**
         * This setting's value in {@code settings}: an Integer, Boolean, or List of String.
         *
         * @param settings the policy to read
         * @return the value of this setting's component
         */
        public Object get(Settings settings) {
            return component.apply(settings);
        }

        /**
         * Whether this {@link Kind#STRINGS} setting lists item namespaces, which publication
         * normalizes and bounds by {@link ServerConfig#MAX_NAMESPACE_ENTRIES} and {@link
         * ServerConfig#MAX_NAMESPACE_LENGTH}.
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
         * @return the upper bound; 0 for other kinds
         */
        public int max() {
            return max;
        }

        /**
         * Smallest accepted value of an {@link Kind#INTEGER} setting.
         *
         * @return the lower bound; 0 for other kinds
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

        /**
         * The value of a {@link Kind#STRINGS} setting in {@code settings}, unmodifiable.
         *
         * @param settings the policy to read
         * @return the setting's list
         */
        @SuppressWarnings("unchecked")
        public List<String> strings(Settings settings) {
            return (List<String>) component.apply(settings);
        }
    }

    /**
     * The currently published policy, which every server-side reader of a setting consults.
     *
     * @return the current policy; the defaults when no world has started one
     */
    public static Settings settings() {
        return settings;
    }

    /**
     * Starts a world with its loader's policy reader and command-save boundary, and publishes the
     * policy read now. A file that cannot be read, or whose namespace lists exceed their limits,
     * starts the world on the default policy.
     *
     * @param readPolicy reads the world's stored policy, or is empty when the file could not be
     *     read; the loader has already logged why
     * @param savePolicy writes a policy edited by command to the world's file
     * @param synchronizeClients sends the current policy to every connected player; run when a
     *     publication changes a field clients receive
     */
    public static void start(
            Supplier<Optional<Settings>> readPolicy,
            Consumer<Settings> savePolicy,
            Runnable synchronizeClients) {
        reader = readPolicy;
        saver = savePolicy;
        syncClients = synchronizeClients;
        try {
            install(readPrepared());
        } catch (IllegalArgumentException rejected) {
            SomeStacksCommon.LOGGER.warn(
                    "Using the default server policy: {}", rejected.getMessage());
            install(Settings.defaults());
        }
        logActivePolicy();
    }

    /**
     * Rereads the world's policy through its loader and publishes it.
     *
     * @return false, with the current policy left in effect and the reason logged, when the policy
     *     could not be read or its namespace lists exceed their limits
     */
    public static boolean reload() {
        try {
            install(readPrepared());
            return true;
        } catch (IllegalArgumentException rejected) {
            SomeStacksCommon.LOGGER.warn(
                    "Keeping the previous server policy: {}", rejected.getMessage());
            return false;
        }
    }

    /**
     * Publishes a policy; a replacement whose namespace lists exceed their limits leaves the
     * current policy intact.
     *
     * @param replacement the policy to publish; its namespace lists are normalized first
     * @return whether the replacement was published
     */
    public static boolean publish(Settings replacement) {
        try {
            install(prepare(replacement));
            return true;
        } catch (IllegalArgumentException rejected) {
            return false;
        }
    }

    /**
     * The stored policy, prepared for publication.
     *
     * @throws IllegalArgumentException naming the reason when the file could not be read or a
     *     namespace list exceeds its limits
     */
    // Reached only from start, which sets reader first, and reload, which runs while a world is up.
    @SuppressWarnings("NullAway")
    private static Settings readPrepared() {
        return prepare(
                reader.get()
                        .orElseThrow(() ->
                                new IllegalArgumentException("the policy file could not be read")));
    }

    /**
     * Normalizes every namespace list, omitting malformed entries with a warning.
     *
     * @throws IllegalArgumentException naming the list when one exceeds its limits
     */
    private static Settings prepare(Settings replacement) {
        Settings prepared = replacement;
        for (Setting setting : Setting.values()) {
            if (setting.holdsNamespaces()) {
                prepared =
                        prepared.with(
                                setting,
                                prepareNamespaces(setting.strings(replacement), setting.path()));
            }
        }
        return prepared;
    }

    /** Makes a prepared policy current and synchronizes clients when their fields changed. */
    // Reached only from start, which sets syncClients first, and from reload and publish while a
    // world is up, before clear runs.
    @SuppressWarnings("NullAway")
    private static void install(Settings prepared) {
        boolean syncedFieldsChanged =
                !ConfigSyncPkt.snapshot(settings).equals(ConfigSyncPkt.snapshot(prepared));
        settings = prepared;
        bakeServerLists();
        if (syncedFieldsChanged) {
            syncClients.run();
        }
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
                throw new IllegalArgumentException(
                        label
                                + " contains a namespace longer than "
                                + MAX_NAMESPACE_LENGTH
                                + " characters");
            }
            result.add(namespace);
            if (result.size() > MAX_NAMESPACE_ENTRIES) {
                throw new IllegalArgumentException(
                        label + " exceeds " + MAX_NAMESPACE_ENTRIES + " namespaces");
            }
        }
        return List.copyOf(result);
    }

    /**
     * The form a hand-typed namespace entry is stored and compared in: trimmed and lowercased. It
     * may still be malformed; {@link #isValidNamespace} decides that.
     *
     * @param entry the namespace as typed
     * @return the entry trimmed and lowercased; empty when it was blank
     */
    public static String normalizeNamespace(String entry) {
        return entry.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * The item id a hand-typed item list entry names, trimmed and lowercased, or null when it is
     * malformed. The item need not be registered.
     *
     * @param entry the item id as typed
     * @return the parsed id, or null when malformed
     */
    @Nullable
    public static ResourceLocation parseItemEntry(String entry) {
        return ResourceLocation.tryParse(entry.trim().toLowerCase(Locale.ROOT));
    }

    /**
     * Validates namespace syntax through the public identifier parser with a fixed valid path.
     *
     * @param namespace the namespace, already normalized
     * @return whether it is nonempty and a valid resource namespace
     */
    public static boolean isValidNamespace(String namespace) {
        return !namespace.isEmpty() && ResourceLocation.tryParse(namespace + ":_") != null;
    }

    /** Writes command edits through the current world's loader. */
    // Its callers edit the running world's policy, between start and clear.
    @SuppressWarnings("NullAway")
    public static void save() {
        saver.accept(settings);
    }

    /** Releases the world reader, saver, and derived admission state on server shutdown. */
    public static void clear() {
        reader = null;
        saver = null;
        syncClients = null;
        settings = Settings.defaults();
        disabledMods = Set.of();
        disabledItems = Set.of();
    }

    // --- Baking ---

    /**
     * Builds admission sets from prepared namespaces and free-form item ids. Malformed item ids are
     * reported here rather than reparsed on every deposit.
     */
    private static void bakeServerLists() {
        Set<ResourceLocation> items = new HashSet<>();
        for (String entry : settings.disableItems()) {
            ResourceLocation itemId = parseItemEntry(entry);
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
     * Reports active policy at startup, explicit reload, or a changed loader file reload. The deny
     * lists are named in full, since they are what makes an item refuse to stack.
     */
    public static void logActivePolicy() {
        Settings current = settings;
        SomeStacksCommon.LOGGER.info(
                "Server policy active: Storage={}, Singles={}, Bar={}; maximum pile height={}; disabled mods: {}; disabled items: {}; gallery enabled={}, gallery permission level={}, gallery placements per tick={}, gallery mods={}, gallery items={}",
                current.enableStorageStackBlock(),
                current.enableSinglesStackBlock(),
                current.enableBarStackBlock(),
                current.maxPileHeight(),
                describe(disabledMods),
                describe(disabledItems),
                current.galleryEnabled(),
                current.galleryPermissionLevel(),
                current.renderGalleryPlacementsPerTick(),
                current.genMods().size(),
                current.genItems().size());
    }

    /** A set's entries sorted and comma-separated, or "none". */
    private static String describe(Collection<?> entries) {
        return entries.isEmpty()
                ? "none"
                : entries.stream().map(Object::toString).sorted().collect(Collectors.joining(", "));
    }

    /**
     * Adds an entry to one of the server's text lists, re-bakes the lookup sets, and saves.
     *
     * @param list a {@link Setting.Kind#STRINGS} setting
     * @param entry the text to add, normalized first when {@code list} holds namespaces; an entry
     *     already present in any case is not added again
     * @return whether the entry was added; false when the list already contains it
     * @throws IllegalArgumentException if a namespace is malformed or exceeds policy limits
     */
    public static boolean addListEntry(Setting list, String entry) {
        if (list.holdsNamespaces()) {
            entry = normalizeNamespace(entry);
            if (!isValidNamespace(entry)) {
                throw new IllegalArgumentException("Invalid namespace");
            }
        }
        List<String> updated = new ArrayList<>(list.strings(settings));
        for (String existing : updated) {
            if (existing.equalsIgnoreCase(entry)) {
                return false;
            }
        }

        updated.add(entry);
        if (!publish(settings.with(list, updated))) {
            throw new IllegalArgumentException("Namespace list exceeds policy limits");
        }
        save();
        return true;
    }

    /**
     * Removes an entry from one of the server's text lists, re-bakes the lookup sets, and saves.
     *
     * @param list a {@link Setting.Kind#STRINGS} setting
     * @param entry the text to remove, matched ignoring case
     * @return whether an entry was removed; false when the list does not contain it
     */
    public static boolean removeListEntry(Setting list, String entry) {
        List<String> updated = new ArrayList<>(list.strings(settings));
        if (!updated.removeIf(existing -> existing.equalsIgnoreCase(entry))) {
            return false;
        }

        publish(settings.with(list, updated));
        save();
        return true;
    }

    /**
     * Whether items from {@code namespace}, in any case, are barred from stacks.
     *
     * @param namespace the item's namespace
     * @return whether the disabled mods list holds it
     */
    public static boolean isModDisabled(String namespace) {
        return disabledMods.contains(normalizeNamespace(namespace));
    }

    /**
     * Whether the item registered as {@code itemId} is barred from stacks.
     *
     * @param itemId the item's registry id
     * @return whether the disabled items list holds it
     */
    public static boolean isItemDisabled(ResourceLocation itemId) {
        return disabledItems.contains(itemId);
    }
}
