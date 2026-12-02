package com.github.crittscott.somestacks.command;

import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.ServerLifecycle;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;

import javax.annotation.Nullable;

/**
 * The server-side {@code ss} command: render gallery generation, server list editing, and policy
 * reloading. Client-local render authoring lives in {@code ClientRenderCommands}.
 *
 * <p>Everything here is an administrative tool, so every subcommand but {@code help} requires a
 * vanilla permission level. The two gallery generators need a player because a gallery is built
 * where the sender stands.
 *
 * <p>The gallery generators sit a level above the rest. They overwrite a region of the world
 * outright, without the protection checks applied to placement gestures, which is a wider authority
 * than editing config. Because of that, they are also the one pair of subcommands gated by server
 * config rather than a fixed level: {@code render_gallery.enabled} (off by default) and {@code
 * render_gallery.required_permission_level} (default 3).
 *
 * <p>{@link SsHelp} carries each subcommand's forms, gate, and summary, and {@code ss help} is
 * gated by nothing, so a player who cannot run a subcommand can still read what it needs.
 *
 * <p>The public names here (the root, the top-level subcommands, the {@code all} and {@code list}
 * forms, the argument names, and the messages both trees send) are declared once for the server
 * tree, the client tree in {@code ClientRenderCommands}, and {@link SsHelp}, as is the namespace
 * selection rule both trees follow ({@link #selectNamespaces}).
 */
public final class SsCommand {
    /** The list-editing form of {@code ss deny} and {@code ss gen} that adds an entry. */
    private static final String ADD = "add";

    /** Vanilla's gamerule and world-editing level, the gate on the administrative subcommands. */
    private static final int ADMIN_PERMISSION_LEVEL = Commands.LEVEL_GAMEMASTERS;

    /** The form naming every namespace a gallery or dump can show. */
    public static final String ALL = "all";

    /** Failure when the {@code all} form leaves no namespace because every one is disabled. */
    public static final String ALL_MODS_DISABLED = "somestacks.command.all_mods_disabled";

    /** Name of the item id argument. */
    public static final String ARG_ITEM = "item";

    /** Name of the namespace (mod id) argument. */
    public static final String ARG_MODID = "modid";

    /** Subcommand that edits the server's disabled namespace and item lists. */
    public static final String DENY_COMMAND = "deny";

    /** Subcommand that builds a gallery of Storage Stacks. */
    public static final String GALLERY_COMMAND = "gallery";

    /** Subcommand that edits the gallery's gen mod and gen item lists. */
    public static final String GEN_COMMAND = "gen";

    /** Failure when the {@code list} form finds the gen mod list empty, taking no arguments. */
    public static final String GEN_MODS_EMPTY = "somestacks.command.gen_mods_empty";

    /** Subcommand that shows command help. */
    public static final String HELP_COMMAND = "help";

    /** Subcommand that builds a gallery of Bar Stacks. */
    public static final String INGOTGALLERY_COMMAND = "ingotgallery";

    /** Client-local subcommand that sets or resets one item's render profile. */
    public static final String ITEM_COMMAND = "item";

    /** The item-list half of {@code ss deny} and {@code ss gen}. */
    private static final String ITEM_ENTRIES = "item";

    /** The form naming the gen mod list, and the list-editing form that reports a list. */
    public static final String LIST = "list";

    /** Failure when a named namespace is disabled, taking the namespace. */
    public static final String MOD_DISABLED = "somestacks.command.mod_disabled";

    /** The namespace-list half of {@code ss deny} and {@code ss gen}. */
    private static final String MOD_ENTRIES = "mod";

    /** Administrative subcommand that reloads the server config. */
    public static final String RELOAD_COMMAND = "reload";

    /** The list-editing form of {@code ss deny} and {@code ss gen} that drops an entry. */
    private static final String REMOVE = "remove";

    /** Command root shared by the client and server trees. */
    public static final String ROOT = "ss";

    /** Report of disabled namespaces a bulk form skipped, taking the count and the list. */
    public static final String SKIPPED_DISABLED_MODS = "somestacks.command.skipped.disabled_mods";

    /** Failure when an item id names no registered item, taking the id. */
    public static final String UNKNOWN_ITEM = "somestacks.command.unknown_item";

    /** Client-local subcommand that writes render profiles to files. */
    public static final String WRITE_COMMAND = "write";

    private SsCommand() {}

    /** Which namespaces a gallery or dump form asks for. */
    public enum NamespaceForm {
        /** Every namespace with something to show, skipping disabled ones. */
        ALL,

        /** The gen mod list, skipping disabled entries and those with nothing to show. */
        LIST,

        /** One named namespace, failing rather than skipping when it cannot be shown. */
        NAMED
    }

    /** The items one invocation acts on, with the gen item list entries it dropped and why. */
    private record ItemSelection(List<Item> items, List<Skips> skips) {}

    /**
     * The namespaces one gallery or dump acts on, in id order, with the ones dropped from the
     * request and why; or, when nothing remains, the failure to report instead.
     */
    public record NamespaceSelection(
            List<String> chosen,
            List<String> disabled,
            List<String> unusable,
            @Nullable Component failure) {
        /**
         * The skip report, worded for what {@code kind} shows.
         *
         * @param kind the gallery kind whose messages word the report
         * @return the disabled and the unusable skips, in that order; either may have no entries
         */
        public List<Skips> skips(RenderGalleryGenerator.Kind kind) {
            return List.of(
                    new Skips(SKIPPED_DISABLED_MODS, disabled),
                    new Skips(kind.skippedUnusableModsKey(), unusable));
        }
    }

    /**
     * Entries a bulk form left out for one reason. {@code key} is a whole sentence taking the count
     * and the comma-separated entries.
     */
    public record Skips(String key, List<String> entries) {
        /**
         * Sends one sentence for each reason that left anything out.
         *
         * @param skips the skips to report, in order; those with no entries send nothing
         * @param send delivers each message to the player
         */
        public static void report(List<Skips> skips, Consumer<Component> send) {
            for (Skips skip : skips) {
                if (!skip.entries().isEmpty()) {
                    send.accept(
                            Component.translatable(
                                    skip.key(),
                                    skip.entries().size(),
                                    String.join(", ", skip.entries())));
                }
            }
        }
    }

    /**
     * What one gallery covers, as the last part of its progress messages: one named namespace,
     * several namespaces counted, or the gen item list.
     */
    private record Subject(String id, List<Object> args) {
        private static final Subject GEN_ITEMS = new Subject("list", List.of());

        private static Subject of(List<String> modIds) {
            return modIds.size() == 1
                    ? new Subject("mod", List.of(modIds.get(0)))
                    : new Subject("mods", List.of(modIds.size()));
        }
    }

    /**
     * Registers the server {@code ss} tree on the server's dispatcher; each loader calls it from
     * its command registration event. The client-local forms are registered separately by {@code
     * ClientRenderCommands}.
     *
     * @param dispatcher the server's command dispatcher
     */
    // spotless:off
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
                Commands.literal(ROOT)
                        .then(galleryTree(GALLERY_COMMAND, RenderGalleryGenerator.Kind.STORAGE)
                                .then(Commands.literal("items")
                                        .executes(SsCommand::galleryItems)))
                        .then(galleryTree(INGOTGALLERY_COMMAND, RenderGalleryGenerator.Kind.BAR))
                        .then(Commands.literal(RELOAD_COMMAND)
                                .requires(SsCommand::isAdmin)
                                .executes(SsCommand::reload))
                        .then(listEditTree(GEN_COMMAND,
                                ServerConfig.Setting.GEN_MODS, ServerConfig.Setting.GEN_ITEMS))
                        .then(listEditTree(DENY_COMMAND,
                                ServerConfig.Setting.DISABLE_MODS, ServerConfig.Setting.DISABLE_ITEMS))
                        .then(SsHelp.tree())
        );
    }
    // spotless:on

    /**
     * Rejects an item the registry does not know before it reaches one of the item lists. Both are
     * consulted by exact id, so a typo would sit in the list looking effective while barring
     * nothing or showing nothing.
     */
    private static int addItemEntry(
            CommandContext<CommandSourceStack> ctx, ServerConfig.Setting list) {
        ResourceLocation itemId = ResourceLocationArgument.getId(ctx, ARG_ITEM);
        if (!BuiltInRegistries.ITEM.containsKey(itemId)) {
            ctx.getSource().sendFailure(Component.translatable(UNKNOWN_ITEM, itemId.toString()));
            return 0;
        }
        return addEntry(ctx, list, itemId.toString());
    }

    private static int addEntry(
            CommandContext<CommandSourceStack> ctx, ServerConfig.Setting list, String entry) {
        boolean added;
        try {
            added = ServerConfig.addListEntry(list, entry);
        } catch (IllegalArgumentException rejected) {
            ctx.getSource()
                    .sendFailure(
                            Component.translatable(
                                    "somestacks.command.namespace_rejected",
                                    entry,
                                    ServerConfig.MAX_NAMESPACE_LENGTH,
                                    ServerConfig.MAX_NAMESPACE_ENTRIES));
            return 0;
        }
        if (!added) {
            ctx.getSource().sendFailure(Component.translatable(listKey(list, "contains"), entry));
            return 0;
        }

        ctx.getSource()
                .sendSuccess(() -> Component.translatable(listKey(list, "added"), entry), true);
        return 1;
    }

    /**
     * Builds the row of the {@code gen_items} server config list. One group means one column, so a
     * list longer than a stack holds runs on north exactly as a namespace with many items does.
     */
    private static int galleryItems(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();

        ItemSelection selection = selectItems(ctx);
        return selection == null
                ? 0
                : generate(
                        ctx,
                        player,
                        RenderGalleryGenerator.Kind.STORAGE,
                        List.of(selection.items()),
                        Subject.GEN_ITEMS,
                        selection.skips());
    }

    /**
     * Runs one namespace form of a gallery. The kind's showable items are built once here and serve
     * both the selection and the gallery's columns.
     */
    private static int galleryNamespaces(
            CommandContext<CommandSourceStack> ctx,
            RenderGalleryGenerator.Kind kind,
            NamespaceForm form,
            String named)
            throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();

        Map<String, List<Item>> showable = kind.showableItems();
        NamespaceSelection selection =
                selectNamespaces(
                        form,
                        named,
                        kind,
                        showable.keySet(),
                        ServerConfig.settings().genMods(),
                        ServerConfig::isModDisabled);
        Component failure = selection.failure();
        if (failure != null) {
            ctx.getSource().sendFailure(failure);
            return 0;
        }
        return generate(
                ctx,
                player,
                kind,
                selection.chosen().stream().map(showable::get).toList(),
                Subject.of(selection.chosen()),
                selection.skips(kind));
    }

    /**
     * Builds the {@code <modid>|all|list} subtree for one gallery kind. Storage adds the separate
     * {@code items} form; Bar galleries are selected by namespace. Gallery commands require a
     * player location and the higher world-editing permission because they overwrite blocks without
     * ordinary placement protection.
     */
    // spotless:off
    private static LiteralArgumentBuilder<CommandSourceStack> galleryTree(
            String name, RenderGalleryGenerator.Kind kind) {
        return Commands.literal(name)
                .requires(source -> {
                    ServerConfig.Settings settings = ServerConfig.settings();
                    return isPlayer(source)
                            && settings.galleryEnabled()
                            && source.hasPermission(settings.galleryPermissionLevel());
                })
                .then(Commands.literal(ALL)
                        .executes(ctx -> galleryNamespaces(ctx, kind, NamespaceForm.ALL, "")))
                .then(Commands.literal(LIST)
                        .executes(ctx -> galleryNamespaces(ctx, kind, NamespaceForm.LIST, "")))
                .then(Commands.argument(ARG_MODID, StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(kind.modIds(), builder))
                        .executes(ctx -> galleryNamespaces(ctx, kind, NamespaceForm.NAMED,
                                StringArgumentType.getString(ctx, ARG_MODID))));
    }
    // spotless:on

    /**
     * Queues one gallery, reports its planned contents and what was left out immediately, and
     * reports the actual result when the tick-budgeted generator finishes.
     */
    private static int generate(
            CommandContext<CommandSourceStack> ctx,
            ServerPlayer player,
            RenderGalleryGenerator.Kind kind,
            List<List<Item>> groups,
            Subject subject,
            List<Skips> skips) {
        RenderGalleryGenerator.Plan plan =
                RenderGalleryGenerator.enqueue(
                        player,
                        kind,
                        groups,
                        result ->
                                player.sendSystemMessage(
                                        result.totalStacks() < result.expectedStacks()
                                                ? galleryMessage(
                                                        kind,
                                                        "created_partial",
                                                        subject,
                                                        result.totalStacks(),
                                                        result.expectedStacks(),
                                                        result.totalItems())
                                                : galleryMessage(
                                                        kind,
                                                        "created",
                                                        subject,
                                                        result.totalStacks(),
                                                        result.totalItems())));

        Component building =
                galleryMessage(kind, "building", subject, plan.expectedStacks(), plan.totalItems());
        ctx.getSource().sendSuccess(() -> building, true);
        Skips.report(skips, line -> ctx.getSource().sendSuccess(() -> line, true));
        return 1;
    }

    /** One gallery progress sentence: the counts, then whatever names the subject. */
    private static Component galleryMessage(
            RenderGalleryGenerator.Kind kind, String phase, Subject subject, Object... counts) {
        Object[] args =
                Stream.concat(Stream.of(counts), subject.args().stream()).toArray(Object[]::new);
        return Component.translatable(kind.messageKey(phase, subject.id()), args);
    }

    private static boolean isAdmin(CommandSourceStack source) {
        return source.hasPermission(ADMIN_PERMISSION_LEVEL);
    }

    private static boolean isPlayer(CommandSourceStack source) {
        return source.getEntity() instanceof ServerPlayer;
    }

    /**
     * The {@code mod add|remove|list} and {@code item add|remove|list} subtree editing one
     * namespace list and one item list: {@code ss deny} edits the disabled lists, {@code ss gen}
     * the two lists the gallery commands build from. Describing a gallery is an ordinary config
     * edit and sits with the other list editors; building the gallery it describes needs the higher
     * level the gallery commands hold.
     *
     * <p>Namespace entries may name unloaded mods and are not checked against loaded namespaces;
     * adding one completes over every namespace that has items, since the gen list serves both
     * gallery kinds. Item ids are checked against the registry, since a typo would otherwise sit in
     * the list looking effective.
     */
    // spotless:off
    private static LiteralArgumentBuilder<CommandSourceStack> listEditTree(
            String name, ServerConfig.Setting mods, ServerConfig.Setting items) {
        return Commands.literal(name)
                .requires(SsCommand::isAdmin)
                .then(Commands.literal(MOD_ENTRIES)
                        .then(Commands.literal(ADD)
                                .then(Commands.argument(ARG_MODID, StringArgumentType.word())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                RenderGalleryGenerator.Kind.STORAGE.modIds(), builder))
                                        .executes(ctx -> addEntry(ctx, mods,
                                                StringArgumentType.getString(ctx, ARG_MODID)))))
                        .then(Commands.literal(REMOVE)
                                .then(Commands.argument(ARG_MODID, StringArgumentType.word())
                                        .suggests((ctx, builder) -> suggestEntries(mods, builder))
                                        .executes(ctx -> removeEntry(ctx, mods,
                                                StringArgumentType.getString(ctx, ARG_MODID)))))
                        .then(Commands.literal(LIST)
                                .executes(ctx -> listEntries(ctx, mods))))
                .then(Commands.literal(ITEM_ENTRIES)
                        .then(Commands.literal(ADD)
                                .then(Commands.argument(ARG_ITEM, ResourceLocationArgument.id())
                                        .suggests(SsCommand::suggestItems)
                                        .executes(ctx -> addItemEntry(ctx, items))))
                        .then(Commands.literal(REMOVE)
                                .then(Commands.argument(ARG_ITEM, ResourceLocationArgument.id())
                                        .suggests((ctx, builder) -> suggestEntries(items, builder))
                                        .executes(ctx -> removeEntry(ctx, items,
                                                ResourceLocationArgument.getId(ctx, ARG_ITEM).toString()))))
                        .then(Commands.literal(LIST)
                                .executes(ctx -> listEntries(ctx, items))));
    }
    // spotless:on

    /** Reports one of the server's text lists, sorted, since no list's order means anything. */
    private static int listEntries(
            CommandContext<CommandSourceStack> ctx, ServerConfig.Setting list) {
        List<String> entries = new ArrayList<>(list.strings(ServerConfig.settings()));
        if (entries.isEmpty()) {
            ctx.getSource()
                    .sendSuccess(() -> Component.translatable(listKey(list, "empty")), false);
            return 0;
        }

        Collections.sort(entries);
        ctx.getSource()
                .sendSuccess(
                        () ->
                                Component.translatable(
                                        listKey(list, "entries"),
                                        entries.size(),
                                        String.join(", ", entries)),
                        false);
        return entries.size();
    }

    /**
     * One message about one server list, a whole sentence naming that list: {@code added}, {@code
     * contains}, {@code empty}, {@code entries}, {@code missing}, or {@code removed}. The key is
     * named by the list's own config field.
     */
    private static String listKey(ServerConfig.Setting list, String message) {
        return "somestacks.command.list." + list.key() + "." + message;
    }

    /** Rereads world policy; a failed reload keeps the current policy and reports failure. */
    private static int reload(CommandContext<CommandSourceStack> ctx) {
        if (!ServerLifecycle.reloadPolicy(ctx.getSource().getServer(), true)) {
            ctx.getSource()
                    .sendFailure(Component.translatable("somestacks.command.policy_rejected"));
            return 0;
        }
        int online = ctx.getSource().getServer().getPlayerList().getPlayerCount();
        ctx.getSource()
                .sendSuccess(
                        () -> Component.translatable("somestacks.command.reloaded", online), true);
        return 1;
    }

    private static int removeEntry(
            CommandContext<CommandSourceStack> ctx, ServerConfig.Setting list, String entry) {
        if (!ServerConfig.removeListEntry(list, entry)) {
            ctx.getSource().sendFailure(Component.translatable(listKey(list, "missing"), entry));
            return 0;
        }

        ctx.getSource()
                .sendSuccess(() -> Component.translatable(listKey(list, "removed"), entry), true);
        return 1;
    }

    /**
     * The items of the {@code gen_items} server config list, sorted by mod id and then item name so
     * a row reads the same way however the list was built up. Like {@code all} and {@code list} and
     * unlike a single named namespace, an entry that cannot be used is skipped and reported rather
     * than failing the command. The two reasons are reported apart: an item barred by the
     * disabled-mod or disabled-item list is doing what the server was told, while one the registry
     * does not know is a typo, or a mod that has been removed since the entry was added.
     */
    @Nullable
    private static ItemSelection selectItems(CommandContext<CommandSourceStack> ctx) {
        List<ResourceLocation> itemIds = new ArrayList<>();
        List<String> disabledItems = new ArrayList<>();
        List<String> unknownItems = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (String entry : ServerConfig.settings().genItems()) {
            if (entry.isBlank()) {
                continue;
            }
            ResourceLocation itemId = ServerConfig.parseItemEntry(entry);
            String shown = itemId == null ? entry.trim() : itemId.toString();
            if (!seen.add(shown)) {
                continue;
            }

            if (itemId == null || !BuiltInRegistries.ITEM.containsKey(itemId)) {
                unknownItems.add(shown);
            } else if (ServerConfig.isModDisabled(itemId.getNamespace())
                    || ServerConfig.isItemDisabled(itemId)) {
                disabledItems.add(shown);
            } else {
                itemIds.add(itemId);
            }
        }

        if (itemIds.isEmpty()) {
            ctx.getSource()
                    .sendFailure(
                            seen.isEmpty()
                                    ? Component.translatable("somestacks.command.gen_items_empty")
                                    : Component.translatable(
                                            "somestacks.command.gen_items_unusable",
                                            disabledItems.size(),
                                            unknownItems.size()));
            return null;
        }

        itemIds.sort(
                Comparator.comparing(ResourceLocation::getNamespace)
                        .thenComparing(ResourceLocation::getPath));

        return new ItemSelection(
                itemIds.stream().map(BuiltInRegistries.ITEM::get).toList(),
                List.of(
                        new Skips("somestacks.command.skipped.disabled_items", disabledItems),
                        new Skips("somestacks.command.skipped.unknown_items", unknownItems)));
    }

    /**
     * Chooses the namespaces of one gallery or dump; the server gallery forms and the client dump
     * forms both decide through here. {@link NamespaceForm#ALL} and {@link NamespaceForm#LIST} skip
     * and report entries that cannot be used, since one bad entry should not withhold the rest; the
     * two reasons are reported apart, because a disabled namespace is doing what the server was
     * told, while one with nothing to show is usually a typo or an entry meant for the other kind.
     * {@link NamespaceForm#NAMED} fails instead, and checks for a disabled namespace first, since
     * admission would otherwise make it look merely empty. The named namespace is normalized as the
     * namespace lists are, so case does not matter.
     *
     * @param form which namespaces the command asks for
     * @param named the namespace a {@link NamespaceForm#NAMED} form gives; unused otherwise
     * @param kind whose messages to use
     * @param available the namespaces holding something {@code kind} shows
     * @param genMods the gen mod list {@link NamespaceForm#LIST} reads
     * @param isDisabled whether the server disabled a namespace
     * @return the chosen namespaces, sorted, with the skipped ones; a failure message when none was
     *     chosen
     */
    public static NamespaceSelection selectNamespaces(
            NamespaceForm form,
            String named,
            RenderGalleryGenerator.Kind kind,
            Set<String> available,
            List<String> genMods,
            Predicate<String> isDisabled) {
        String namespace = ServerConfig.normalizeNamespace(named);
        List<String> requested =
                switch (form) {
                    case ALL -> List.copyOf(available);
                    case LIST -> genMods;
                    case NAMED -> List.of(namespace);
                };
        List<String> chosen = new ArrayList<>();
        List<String> disabled = new ArrayList<>();
        List<String> unusable = new ArrayList<>();
        for (String entry : requested) {
            if (isDisabled.test(entry)) {
                disabled.add(entry);
            } else if (!available.contains(entry)) {
                unusable.add(entry);
            } else {
                chosen.add(entry);
            }
        }
        Collections.sort(chosen);

        Component failure = null;
        if (chosen.isEmpty()) {
            failure =
                    switch (form) {
                        case ALL -> Component.translatable(ALL_MODS_DISABLED);
                        case LIST ->
                                genMods.isEmpty()
                                        ? Component.translatable(GEN_MODS_EMPTY)
                                        : Component.translatable(
                                                kind.genModsUnusableKey(),
                                                disabled.size(),
                                                unusable.size());
                        case NAMED ->
                                disabled.isEmpty()
                                        ? Component.translatable(kind.unusableModKey(), namespace)
                                        : Component.translatable(MOD_DISABLED, namespace);
                    };
        }
        return new NamespaceSelection(chosen, disabled, unusable, failure);
    }

    private static CompletableFuture<Suggestions> suggestEntries(
            ServerConfig.Setting list, SuggestionsBuilder builder) {
        return SharedSuggestionProvider.suggest(list.strings(ServerConfig.settings()), builder);
    }

    /**
     * Item ids a Storage Stack accepts, matched as vanilla matches resource arguments: by full id,
     * or by path alone. The registry is streamed and filtered lazily, so a keystroke builds no
     * lists.
     */
    private static CompletableFuture<Suggestions> suggestItems(
            CommandContext<CommandSourceStack> ctx, SuggestionsBuilder builder) {
        return SharedSuggestionProvider.suggestResource(
                BuiltInRegistries.ITEM.keySet().stream()
                        .filter(itemId -> !ServerConfig.isItemDisabled(itemId)),
                builder);
    }
}
