package com.github.crittscott.somestacks.command;

import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.SomeStacksServer;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.Collection;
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
 * The server-side {@code ss} command: render gallery generation, server list editing, and server
 * policy reloading. Client-local render authoring lives in {@code ClientRenderCommands}.
 *
 * <p>Everything here is an administrative tool, so every subcommand but {@code help} requires a
 * vanilla permission level. The two gallery generators need a player because a gallery is built
 * where the sender stands.
 *
 * <p>The gallery generators sit a level above the rest. They overwrite a region of the world
 * outright, without the protection checks applied to placement gestures, which is a wider authority
 * than editing config or tuning how an item is drawn. Because of that, they are also the one pair
 * of subcommands gated by server config rather than a fixed level: {@code render_gallery.enabled}
 * (off by default) and {@code render_gallery.required_permission_level} (default 3).
 *
 * <p>{@link SsHelp} carries each subcommand's forms, gate, and summary, and {@code ss help} is
 * gated by nothing, so a player who cannot run a subcommand can still read what it needs.
 *
 * <p>The command names and argument names are declared here for this tree, {@link SsHelp}, and the
 * client tree {@code ClientRenderCommands} registers; the messages both trees send are declared
 * here, as is the namespace selection rule both trees follow ({@link #selectNamespaces}).
 */
public final class SsCommand {
    /** The root literal of both the server and the client {@code ss} trees. */
    public static final String COMMAND_ROOT = "ss";

    /** The client subcommand that sets or resets one item's render override. */
    public static final String COMMAND_ITEM = "item";

    static final String COMMAND_GALLERY = "gallery";
    static final String COMMAND_INGOT_GALLERY = "ingotgallery";

    /** The client subcommand that writes render-override files. */
    public static final String COMMAND_WRITE = "write";

    static final String COMMAND_RELOAD = "reload";
    static final String COMMAND_GEN = "gen";
    static final String COMMAND_DENY = "deny";
    static final String COMMAND_HELP = "help";

    /** Argument name of an item id. */
    public static final String ARG_ITEM = "item";

    /** Argument name of the render mode id. */
    public static final String ARG_MODE = "mode";

    /** Argument name of a namespace. */
    public static final String ARG_MODID = "modid";

    /** Argument name of the render scale. */
    public static final String ARG_SCALE = "scale";

    /** Argument name of the X render offset. */
    public static final String ARG_X = "x";

    /** Argument name of the Y render offset. */
    public static final String ARG_Y = "y";

    /** Argument name of the Z render offset. */
    public static final String ARG_Z = "z";

    /** The list-editing form of {@code ss deny} and {@code ss gen} that adds an entry. */
    private static final String ADD = "add";

    /** The form naming every namespace a gallery or dump can show. */
    public static final String ALL = "all";

    /** The item-list half of {@code ss deny} and {@code ss gen}. */
    private static final String ITEM_ENTRIES = "item";

    /**
     * The form that reports a list, and the gallery or dump form naming the server's gen mod list.
     */
    public static final String LIST = "list";

    /** The namespace-list half of {@code ss deny} and {@code ss gen}. */
    private static final String MOD_ENTRIES = "mod";

    /** The list-editing form of {@code ss deny} and {@code ss gen} that drops an entry. */
    private static final String REMOVE = "remove";

    /**
     * Messages both this tree and the client tree in {@code ClientRenderCommands} send. This one
     * says every loaded namespace is disabled by the server config.
     */
    public static final String ALL_MODS_DISABLED = "somestacks.command.all_mods_disabled";

    /** Shared message saying the gen mod list is empty. */
    public static final String GEN_MODS_EMPTY = "somestacks.command.gen_mods_empty";

    /** Shared message saying a namespace is disabled by the server config, taking the namespace. */
    public static final String MOD_DISABLED = "somestacks.command.mod_disabled";

    /**
     * Shared {@link Skips} sentence for namespaces left out because the server config disables
     * them, taking the count and the namespace list.
     */
    public static final String SKIPPED_DISABLED_MODS = "somestacks.command.skipped.disabled_mods";

    /**
     * Prefix of the messages about each server list. Each message is a whole sentence naming its
     * list, keyed by the prefix, the list's setting key, and a {@link ListOutcome}.
     */
    private static final String LIST_MESSAGE_PREFIX = "somestacks.command.list.";

    private SsCommand() {}

    /** What a server list command found or did, the last part of its message key. */
    private enum ListOutcome {
        /** The entry was added. */
        ADDED("added"),

        /** The entry to add was already present. */
        CONTAINS("contains"),

        /** The list holds nothing. */
        EMPTY("empty"),

        /** The list's entries, counted and listed. */
        ENTRIES("entries"),

        /** The entry to remove was not present. */
        MISSING("missing"),

        /** The entry was removed. */
        REMOVED("removed");

        private final String id;

        ListOutcome(String id) {
            this.id = id;
        }
    }

    /** Which namespaces a gallery or dump form asks for. */
    public enum NamespaceForm {
        /** Every namespace with something to show, skipping disabled ones. */
        ALL,

        /** The gen mod list, skipping disabled entries and those with nothing to show. */
        LIST,

        /** One named namespace, failing rather than skipping when it cannot be shown. */
        NAMED
    }

    /**
     * The namespaces one gallery or dump acts on, in id order, with the ones dropped from the
     * request and why; or, when nothing remains, the failure to report instead.
     *
     * @param chosen the namespaces to act on, sorted
     * @param disabled requested namespaces the server disabled
     * @param unusable requested namespaces with nothing to show
     * @param failure the message to report instead when nothing was chosen; null otherwise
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

    // spotless:off
    /**
     * Registers the server side of {@code /ss}: the galleries, reload, the gen and deny lists, and
     * help.
     *
     * @param dispatcher the server command dispatcher
     * @param buildContext registry access for the item arguments of the list subcommands
     */
    // spotless:off
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher,
                                CommandBuildContext buildContext) {
        dispatcher.register(
                Commands.literal(COMMAND_ROOT)
                        .then(galleryTree(COMMAND_GALLERY, RenderGalleryGenerator.Kind.STORAGE)
                                .then(Commands.literal("items")
                                        .executes(SsCommand::galleryItems)))
                        .then(galleryTree(COMMAND_INGOT_GALLERY, RenderGalleryGenerator.Kind.BAR))
                        .then(Commands.literal(COMMAND_RELOAD)
                                .requires(SsCommand::isAdmin)
                                .executes(SsCommand::reload))
                        .then(listEditTree(COMMAND_GEN, buildContext,
                                ServerConfig.Setting.GEN_MODS, ServerConfig.Setting.GEN_ITEMS))
                        .then(listEditTree(COMMAND_DENY, buildContext,
                                ServerConfig.Setting.DISABLE_MODS, ServerConfig.Setting.DISABLE_ITEMS))
                        .then(SsHelp.tree())
        );
    }
    // spotless:on

    /**
     * Builds the {@code <modid>|all|list} subtree for one gallery kind; the caller adds Storage's
     * separate {@code items} form, and Bar galleries are selected by namespace. Gallery commands
     * require a player, {@code render_gallery.enabled}, and {@code
     * render_gallery.required_permission_level}, because they overwrite blocks without ordinary
     * placement protection.
     */
    // spotless:off
    private static LiteralArgumentBuilder<CommandSourceStack> galleryTree(
            String name, RenderGalleryGenerator.Kind kind) {
        return Commands.literal(name)
                .requires(source -> source.isPlayer() && ServerConfig.settings().galleryEnabled()
                        && ServerConfig.galleryPermission().check(source.permissions()))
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
     * The {@code mod add|remove|list} and {@code item add|remove|list} subtree editing one
     * namespace list and one item list: {@code ss deny} edits the two compatibility lists, {@code
     * ss gen} the two lists the gallery commands build from (the namespaces of {@code ss gallery
     * list} and {@code ss ingotgallery list}, and the items of {@code ss gallery items}).
     * Describing a gallery is an ordinary config edit and sits with the other list editors;
     * building the gallery it describes needs the higher level the gallery commands hold.
     *
     * <p>A namespace is lowercased and syntax-checked but need not be installed, since a server may
     * bar a mod it does not have yet; adding one completes over the namespaces that have items at
     * all, since the gen list serves both gallery kinds. An item id is checked against the
     * registry, where a typo would otherwise sit in the list looking effective.
     */
    // spotless:off
    private static LiteralArgumentBuilder<CommandSourceStack> listEditTree(
            String name,
            CommandBuildContext buildContext,
            ServerConfig.Setting mods,
            ServerConfig.Setting items) {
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
                                .then(Commands.argument(
                                                ARG_ITEM,
                                                ResourceArgument.resource(buildContext, Registries.ITEM))
                                        .executes(ctx -> addItemEntry(ctx, items))))
                        .then(Commands.literal(REMOVE)
                                .then(Commands.argument(ARG_ITEM, IdentifierArgument.id())
                                        .suggests((ctx, builder) -> suggestEntries(items, builder))
                                        .executes(ctx -> removeEntry(ctx, items,
                                                IdentifierArgument.getId(ctx, ARG_ITEM).toString()))))
                        .then(Commands.literal(LIST)
                                .executes(ctx -> listEntries(ctx, items))));
    }
    // spotless:on

    /** Vanilla's gamerule and world-editing level, the gate on the administrative subcommands. */
    private static boolean isAdmin(CommandSourceStack source) {
        return Commands.LEVEL_GAMEMASTERS.check(source.permissions());
    }

    private static CompletableFuture<Suggestions> suggestEntries(
            ServerConfig.Setting list, SuggestionsBuilder builder) {
        return SharedSuggestionProvider.suggest(list.strings(ServerConfig.settings()), builder);
    }

    /** The message about {@code list} for one {@code outcome}. */
    private static String listKey(ServerConfig.Setting list, ListOutcome outcome) {
        return LIST_MESSAGE_PREFIX + list.key() + "." + outcome.id;
    }

    /**
     * Entries a bulk form left out for one reason. {@code key} is a whole sentence taking the count
     * and the comma-separated entries.
     *
     * @param key translation key of the sentence reporting this reason
     * @param entries what was left out for this reason, possibly empty
     */
    public record Skips(String key, List<String> entries) {
        /**
         * Sends one sentence for each reason that left anything out.
         *
         * @param skips the reasons, in the order their sentences are sent
         * @param send receives each sentence
         */
        public static void report(List<Skips> skips, Consumer<Component> send) {
            for (Skips skip : skips) {
                if (!skip.entries().isEmpty()) {
                    send.accept(
                            Component.translatable(
                                    skip.key(), skip.entries().size(), formatList(skip.entries())));
                }
            }
        }
    }

    /**
     * A list of entries as a player reads it in chat: in the given order, comma-separated.
     *
     * @param entries the entries, in the order they are shown
     * @return the list as one component, empty when there are no entries
     */
    public static Component formatList(Collection<String> entries) {
        return ComponentUtils.formatList(entries, Component.literal(", "), Component::literal);
    }

    /**
     * What one gallery covers, as the last part of its progress messages: one named namespace,
     * several namespaces counted, or the gen item list.
     */
    private record Subject(String id, List<Object> args) {
        /** The subject id of a gallery of the gen item list. */
        private static final String GEN_ITEM_LIST = "list";

        private static final Subject GEN_ITEMS = new Subject(GEN_ITEM_LIST, List.of());

        /** The subject id of a gallery of one namespace, taking its name. */
        private static final String ONE_MOD = "mod";

        /** The subject id of a gallery of several namespaces, taking their count. */
        private static final String SEVERAL_MODS = "mods";

        private static Subject of(List<String> modIds) {
            return modIds.size() == 1
                    ? new Subject(ONE_MOD, List.of(modIds.get(0)))
                    : new Subject(SEVERAL_MODS, List.of(modIds.size()));
        }
    }

    /** The items one invocation acts on, with the gen item list entries it dropped and why. */
    private record ItemSelection(List<Item> items, List<Skips> skips) {}

    /**
     * Chooses the namespaces of one gallery or dump; the server gallery forms and the client dump
     * forms both decide through here. {@link NamespaceForm#ALL} and {@link NamespaceForm#LIST} skip
     * and report entries that cannot be used, since the list is edited ahead of use and one bad
     * entry should not withhold the rest; the two reasons are reported apart, because a disabled
     * namespace is doing what the server was told, while one that is unloaded or holds none of this
     * kind's items is usually a typo or an entry meant for the other kind. {@link
     * NamespaceForm#NAMED} fails instead, and checks for a disabled namespace first, since
     * admission would otherwise make it look merely empty. The named namespace is normalized as the
     * namespace lists are, so case does not matter.
     *
     * @param form which namespaces the command asks for
     * @param named the namespace a {@link NamespaceForm#NAMED} form gives; unused otherwise
     * @param kind whose messages to use
     * @param available the namespaces holding something {@code kind} shows
     * @param genMods the gen mod list {@link NamespaceForm#LIST} reads, already normalized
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
        List<Identifier> itemIds = new ArrayList<>();
        List<String> disabledItems = new ArrayList<>();
        List<String> unknownItems = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (String entry : ServerConfig.settings().genItems()) {
            if (entry.isBlank()) {
                continue;
            }
            Identifier itemId = ServerConfig.parseItemEntry(entry);
            String label = itemId == null ? entry.trim() : itemId.toString();
            if (!seen.add(label)) {
                continue;
            }

            if (itemId == null || !BuiltInRegistries.ITEM.containsKey(itemId)) {
                unknownItems.add(label);
            } else if (ServerConfig.isDenied(itemId)) {
                disabledItems.add(label);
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
                Comparator.comparing(Identifier::getNamespace).thenComparing(Identifier::getPath));

        return new ItemSelection(
                itemIds.stream().map(BuiltInRegistries.ITEM::getValue).toList(),
                List.of(
                        new Skips("somestacks.command.skipped.disabled_items", disabledItems),
                        new Skips("somestacks.command.skipped.unknown_items", unknownItems)));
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
                                                        RenderGalleryGenerator.Phase
                                                                .CREATED_PARTIAL,
                                                        subject,
                                                        result.totalStacks(),
                                                        result.expectedStacks(),
                                                        result.totalItems())
                                                : galleryMessage(
                                                        kind,
                                                        RenderGalleryGenerator.Phase.CREATED,
                                                        subject,
                                                        result.totalStacks(),
                                                        result.totalItems())));

        Component building =
                galleryMessage(
                        kind,
                        RenderGalleryGenerator.Phase.BUILDING,
                        subject,
                        plan.expectedStacks(),
                        plan.totalItems());
        ctx.getSource().sendSuccess(() -> building, true);
        Skips.report(skips, line -> ctx.getSource().sendSuccess(() -> line, true));
        return 1;
    }

    /** One gallery progress sentence: the counts, then whatever names the subject. */
    private static Component galleryMessage(
            RenderGalleryGenerator.Kind kind,
            RenderGalleryGenerator.Phase phase,
            Subject subject,
            Object... counts) {
        Object[] args =
                Stream.concat(Stream.of(counts), subject.args().stream()).toArray(Object[]::new);
        return Component.translatable(kind.messageKey(phase, subject.id()), args);
    }

    private static int reload(CommandContext<CommandSourceStack> ctx) {
        if (SomeStacksServer.reloadPolicy(ctx.getSource().getServer()) < 0) {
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

    /**
     * Rejects an item the registry does not know before it reaches one of the item lists. Both are
     * consulted by exact id, so a typo would sit in the list looking effective while barring
     * nothing or showing nothing.
     */
    private static int addItemEntry(
            CommandContext<CommandSourceStack> ctx, ServerConfig.Setting list)
            throws CommandSyntaxException {
        Identifier itemId = resourceItemId(ctx);
        return addEntry(ctx, list, itemId.toString());
    }

    private static Identifier resourceItemId(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        return ResourceArgument.getResource(ctx, ARG_ITEM, Registries.ITEM).key().identifier();
    }

    private static int addEntry(
            CommandContext<CommandSourceStack> ctx, ServerConfig.Setting list, String entry) {
        ServerConfig.ListEdit edit;
        try {
            edit = ServerConfig.addListEntry(list, entry);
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
        if (edit == ServerConfig.ListEdit.UNCHANGED) {
            ctx.getSource()
                    .sendFailure(
                            Component.translatable(listKey(list, ListOutcome.CONTAINS), entry));
            return 0;
        }

        ctx.getSource()
                .sendSuccess(
                        () -> Component.translatable(listKey(list, ListOutcome.ADDED), entry),
                        true);
        reportUnsaved(ctx, edit);
        // Keeps client-local `ss write list` inputs current.
        SomeStacksServer.publishPolicy(
                ctx.getSource().getServer(), SomeStacksServer.PolicyCause.CHANGED);
        return 1;
    }

    private static int removeEntry(
            CommandContext<CommandSourceStack> ctx, ServerConfig.Setting list, String entry) {
        ServerConfig.ListEdit edit = ServerConfig.removeListEntry(list, entry);
        if (edit == ServerConfig.ListEdit.UNCHANGED) {
            ctx.getSource()
                    .sendFailure(Component.translatable(listKey(list, ListOutcome.MISSING), entry));
            return 0;
        }

        ctx.getSource()
                .sendSuccess(
                        () -> Component.translatable(listKey(list, ListOutcome.REMOVED), entry),
                        true);
        reportUnsaved(ctx, edit);
        // Keeps client-local `ss write list` inputs current.
        SomeStacksServer.publishPolicy(
                ctx.getSource().getServer(), SomeStacksServer.PolicyCause.CHANGED);
        return 1;
    }

    /** Tells the command source that a list change is in effect but could not be saved. */
    private static void reportUnsaved(
            CommandContext<CommandSourceStack> ctx, ServerConfig.ListEdit edit) {
        if (edit == ServerConfig.ListEdit.UNSAVED) {
            ctx.getSource().sendFailure(Component.translatable("somestacks.command.list_unsaved"));
        }
    }

    /** Reports one of the server's text lists, sorted, since no list's order means anything. */
    private static int listEntries(
            CommandContext<CommandSourceStack> ctx, ServerConfig.Setting list) {
        List<String> entries = new ArrayList<>(list.strings(ServerConfig.settings()));
        if (entries.isEmpty()) {
            ctx.getSource()
                    .sendSuccess(
                            () -> Component.translatable(listKey(list, ListOutcome.EMPTY)), false);
            return 0;
        }

        Collections.sort(entries);
        ctx.getSource()
                .sendSuccess(
                        () ->
                                Component.translatable(
                                        listKey(list, ListOutcome.ENTRIES),
                                        entries.size(),
                                        formatList(entries)),
                        false);
        return entries.size();
    }
}
