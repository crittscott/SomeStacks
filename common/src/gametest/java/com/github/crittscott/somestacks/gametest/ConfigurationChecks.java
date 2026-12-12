package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;

import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.SomeStacksServer;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.network.ConfigSyncPkt;
import com.github.crittscott.somestacks.renderconfig.ItemRenderConfig;
import com.github.crittscott.somestacks.renderconfig.OverrideJsonCodec;
import com.github.crittscott.somestacks.renderconfig.RenderMode;
import com.github.crittscott.somestacks.renderconfig.RenderOffset;
import com.github.crittscott.somestacks.util.BlockType;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Function;

import javax.annotation.Nullable;

/** Loader-neutral render-override parsing and server-policy checks. */
public final class ConfigurationChecks {
    /** The mod's language file, as a resource path. */
    private static final String LANGUAGE_FILE =
            "/assets/" + SomeStacksCommon.MODID + "/lang/en_us.json";

    /** A namespace the checks add to and remove from server lists. */
    private static final String EDITED_NAMESPACE = "examplemod";

    /**
     * Ticks a check that saves or reads the loader-managed config file waits before starting, for
     * the loader's file watcher to report any save an earlier test made. The watcher rereads the
     * file on its own thread, so a report arriving while a check saves can put the file's older
     * values back in place of those the check just set.
     */
    static final int FILE_WATCHER_SETTLE_TICKS = 20;

    /** The {@code /ss} lists {@link #listCommandRepliesExistInLanguageFile} edits, in order. */
    private static final List<String> EDITED_LISTS =
            List.of("deny mod", "deny item", "gen mod", "gen item");

    /**
     * Spaced steps of {@link #listCommandRepliesExistInLanguageFile}: two for each list, then the
     * distinct-replies check.
     */
    private static final int LIST_REPLY_STEPS = 2 * EDITED_LISTS.size() + 1;

    /** Spaced steps of {@link #serverCommandsEnforcePermissionsAndPersistEdits}. */
    private static final int SERVER_COMMAND_STEPS = 7;

    // Declared after the step counts it reads.
    /** Ticks {@link #listCommandRepliesExistInLanguageFile} may run; see {@link #spacedTimeout}. */
    static final int LIST_REPLIES_TIMEOUT_TICKS = spacedTimeout(LIST_REPLY_STEPS);

    /**
     * Ticks {@link #serverCommandsEnforcePermissionsAndPersistEdits} may run; see {@link
     * #spacedTimeout}.
     */
    static final int SERVER_COMMANDS_TIMEOUT_TICKS = spacedTimeout(SERVER_COMMAND_STEPS);

    private ConfigurationChecks() {}

    /**
     * Valid render-override fields round-trip in stable item-id order while malformed entries and
     * fields are skipped independently, and every entry with an unusable part is reported verbatim
     * for a writer to keep. No in-game reproduction applies: this directly verifies the JSON codec
     * rather than a player-visible action.
     *
     * @param helper the GameTest helper running this test
     */
    public static void overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes(
            GameTestHelper helper) {
        JsonObject root =
                JsonParser.parseString(
                                """
                                {
                                  "minecraft:stone": {
                                    "mode": "block",
                                    "scale": 1.25,
                                    "offset": [-1.0, 0.0, 1.0]
                                  },
                                  "minecraft:dirt": {
                                    "mode": "not-a-mode",
                                    "scale": 2.0
                                  },
                                  "not an item id": {"mode": "3d"},
                                  "minecraft:stick": {"offset": [0.0, 1.5]}
                                }
                                """)
                        .getAsJsonObject();

        OverrideJsonCodec.Document document = OverrideJsonCodec.parse(root, "GameTest fixture");
        Map<Identifier, ItemRenderConfig> parsed = document.entries();
        checkEquals(2, parsed.size(), "Parsed override count");
        checkEquals(
                List.of("minecraft:dirt", "minecraft:stick", "not an item id"),
                new ArrayList<>(document.malformed().keySet()),
                "Entries kept verbatim as malformed");

        ItemRenderConfig stone =
                Objects.requireNonNull(
                        parsed.get(Identifier.parse("minecraft:stone")),
                        "Stone override was skipped");
        checkEquals(RenderMode.BLOCK, stone.mode(), "Stone mode");
        checkEquals(1.25f, stone.scale(), "Stone scale");
        checkOffsetEquals(new RenderOffset(-1.0f, 0.0f, 1.0f), stone.offset(), "Stone offset");

        ItemRenderConfig dirt =
                Objects.requireNonNull(
                        parsed.get(Identifier.parse("minecraft:dirt")),
                        "Valid field in a partially malformed override was skipped");
        checkEquals(null, dirt.mode(), "Invalid mode survived parsing");
        checkEquals(2.0f, dirt.scale(), "Valid scale beside an invalid mode was lost");

        JsonObject serialized = OverrideJsonCodec.toJson(parsed);
        checkEquals(
                List.of("minecraft:dirt", "minecraft:stone"),
                new ArrayList<>(serialized.keySet()),
                "Serialized item-id order");
        Map<Identifier, ItemRenderConfig> reparsed =
                OverrideJsonCodec.parse(serialized, "GameTest round trip").entries();
        checkConfigEquals(
                stone, reparsed.get(Identifier.parse("minecraft:stone")), "Stone round trip");
        checkConfigEquals(
                dirt, reparsed.get(Identifier.parse("minecraft:dirt")), "Dirt round trip");
        helper.succeed();
    }

    /**
     * Render scale and offset bounds are inclusive, finite, and shared by authored file values. No
     * in-game reproduction applies: this directly verifies validation at the serialization
     * boundary.
     *
     * @param helper the GameTest helper running this test
     */
    public static void overrideJsonUsesInclusiveBounds(GameTestHelper helper) {
        check(
                OverrideJsonCodec.inRange(
                        OverrideJsonCodec.MIN_SCALE,
                        OverrideJsonCodec.MIN_SCALE,
                        OverrideJsonCodec.MAX_SCALE),
                "Minimum scale was excluded");
        check(
                OverrideJsonCodec.inRange(
                        OverrideJsonCodec.MAX_SCALE,
                        OverrideJsonCodec.MIN_SCALE,
                        OverrideJsonCodec.MAX_SCALE),
                "Maximum scale was excluded");
        check(
                !OverrideJsonCodec.inRange(
                        Float.NaN, OverrideJsonCodec.MIN_SCALE, OverrideJsonCodec.MAX_SCALE),
                "NaN was accepted");
        check(
                !OverrideJsonCodec.inRange(
                        Float.POSITIVE_INFINITY,
                        OverrideJsonCodec.MIN_SCALE,
                        OverrideJsonCodec.MAX_SCALE),
                "Infinity was accepted");

        JsonObject root =
                JsonParser.parseString(
                                """
                                {
                                  "minecraft:stone": {
                                    "scale": 0.01,
                                    "offset": [-1.0, 0.0, 1.0]
                                  },
                                  "minecraft:dirt": {
                                    "scale": 20.0,
                                    "offset": [1.0, -1.0, 0.0]
                                  }
                                }
                                """)
                        .getAsJsonObject();
        Map<Identifier, ItemRenderConfig> parsed =
                OverrideJsonCodec.parse(root, "GameTest bounds fixture").entries();
        checkEquals(
                OverrideJsonCodec.MIN_SCALE,
                Objects.requireNonNull(
                                parsed.get(Identifier.parse("minecraft:stone")),
                                "Minimum-scale stone override was skipped")
                        .scale(),
                "Parsed minimum scale");
        checkEquals(
                OverrideJsonCodec.MAX_SCALE,
                Objects.requireNonNull(
                                parsed.get(Identifier.parse("minecraft:dirt")),
                                "Maximum-scale dirt override was skipped")
                        .scale(),
                "Parsed maximum scale");

        ItemRenderConfig sanitized =
                OverrideJsonCodec.sanitize(
                        new ItemRenderConfig(
                                RenderMode.GUI,
                                Float.NaN,
                                new RenderOffset(Float.NaN, 0.0f, 0.0f)));
        checkEquals(RenderMode.GUI, sanitized.mode(), "Sanitize dropped a valid mode");
        checkEquals(null, sanitized.scale(), "Sanitize retained an invalid scale");
        checkEquals(null, sanitized.offset(), "Sanitize retained an invalid offset");

        ItemRenderConfig edge =
                OverrideJsonCodec.sanitize(
                        new ItemRenderConfig(
                                null,
                                OverrideJsonCodec.MAX_SCALE,
                                new RenderOffset(
                                        OverrideJsonCodec.MIN_OFFSET,
                                        0.0f,
                                        OverrideJsonCodec.MAX_OFFSET)));
        checkEquals(OverrideJsonCodec.MAX_SCALE, edge.scale(), "Sanitize rejected maximum scale");
        checkOffsetEquals(
                new RenderOffset(-1.0f, 0.0f, 1.0f),
                edge.offset(),
                "Sanitize rejected endpoint offsets");
        helper.succeed();
    }

    /**
     * Server commands enforce permissions and save list edits immediately through the loader's
     * installed configuration. To reproduce in-game: try the administrative list commands without
     * permission, then as an operator, then run {@code /ss reload}. Only the operator edits
     * succeed, and they are already in the server config file, so the reload keeps them. As an
     * operator, {@code /ss deny mod add Minecraft} reports the mod added and Storage Stacks refuse
     * stone deposits; {@code /ss deny mod remove minecraft} reports it removed and stone deposits
     * again. Enable galleries and change their required permission while connected: command
     * availability updates without reconnecting.
     *
     * <p>Each step that saves the config runs {@link #FILE_WATCHER_SETTLE_TICKS} after the one
     * before, so a file-watcher reread of one save cannot put its values back over a later one.
     *
     * @param helper the GameTest helper running this test
     * @param playerFactory gives a Survival fake player holding the given main-hand stack
     */
    public static void serverCommandsEnforcePermissionsAndPersistEdits(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        ServerConfig.Settings original = ServerConfig.settings();
        ServerConfig.Settings blank =
                GameTestScaffold.policy(
                        ServerConfig.defaults(),
                        Map.of(
                                ServerConfig.Setting.DISABLE_MODS,
                                List.of(),
                                ServerConfig.Setting.DISABLE_ITEMS,
                                List.of()));
        MinecraftServer server = helper.getLevel().getServer();
        var dispatcher = server.getCommands().getDispatcher();
        var operator =
                server.createCommandSourceStack().withPermission(LevelBasedPermissionSet.OWNER);
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        var gallery = dispatcher.getRoot().getChild("ss").getChild("gallery");
        // Minecraft 26.1.2 deprecates LevelBasedPermissionSet.ALL, which is still the
        // permission-zero set an ordinary player's command source holds.
        @SuppressWarnings("deprecation")
        var ordinaryPlayer =
                player.createCommandSourceStack().withPermission(LevelBasedPermissionSet.ALL);
        // Set by the step that reloads the saved edits; later steps vary its gallery settings.
        ServerConfig.Settings[] baseline = {original};
        runSpacedBySaves(
                helper,
                SERVER_COMMAND_STEPS,
                List.of(
                        () -> {
                            ServerConfig.apply(blank);
                            // Minecraft 26.1.2 deprecates LevelBasedPermissionSet.ALL, which is
                            // still the permission-zero set this check needs a command source to
                            // hold.
                            @SuppressWarnings("deprecation")
                            var lowPermission =
                                    server.createCommandSourceStack()
                                            .withPermission(LevelBasedPermissionSet.ALL);
                            checkEquals(
                                    0,
                                    execute(
                                            dispatcher,
                                            lowPermission,
                                            "ss deny item add minecraft:stone"),
                                    "Permission-zero source ran an admin command");
                            check(
                                    !ServerConfig.settings()
                                            .disableItems()
                                            .contains("minecraft:stone"),
                                    "Rejected command changed policy");
                            check(
                                    execute(
                                                    dispatcher,
                                                    operator,
                                                    "ss deny item add minecraft:stone")
                                            > 0,
                                    "Operator deny command failed");
                        },
                        () ->
                                check(
                                        execute(dispatcher, operator, "ss gen mod add examplemod")
                                                > 0,
                                        "Operator gallery-list command failed"),
                        () -> {
                            checkEquals(
                                    1,
                                    execute(dispatcher, operator, "ss deny mod add ExampleMod"),
                                    "Operator deny mod command failed");
                            check(
                                    ServerConfig.isModDisabled("examplemod"),
                                    "Deny mod command did not bar the namespace in any case");
                        },
                        () -> {
                            checkEquals(
                                    1,
                                    execute(dispatcher, operator, "ss deny mod remove examplemod"),
                                    "Operator deny mod removal failed");
                            check(
                                    !ServerConfig.isModDisabled("examplemod"),
                                    "Deny mod removal left the namespace barred");
                            check(
                                    ServerConfig.settings().genMods().contains("examplemod"),
                                    "Gen command did not update policy");
                        },
                        () -> {
                            // Forget the edits in memory; reload must bring them back from the
                            // saved config.
                            ServerConfig.apply(blank);
                            checkEquals(
                                    1,
                                    execute(dispatcher, operator, "ss reload"),
                                    "Successful reload did not return command success");
                            check(
                                    ServerConfig.settings()
                                            .disableItems()
                                            .contains("minecraft:stone"),
                                    "Deny command was not saved immediately");
                            check(
                                    ServerConfig.settings().genMods().contains("examplemod"),
                                    "Gen command was not saved immediately");
                            checkEquals(
                                    0,
                                    execute(
                                            dispatcher,
                                            player.createCommandSourceStack()
                                                    .withPermission(LevelBasedPermissionSet.OWNER),
                                            "ss gallery all"),
                                    "Disabled gallery command ran");
                            baseline[0] = ServerConfig.settings();
                            ServerConfig.apply(galleryPolicy(baseline[0], true, 0));
                            check(ServerConfig.save(), "Could not save enabled gallery policy");
                            ServerConfig.apply(baseline[0]);
                            checkEquals(
                                    1,
                                    execute(dispatcher, operator, "ss reload"),
                                    "Successful reload did not return command success");
                            check(
                                    gallery.canUse(ordinaryPlayer),
                                    "Command reload did not enable gallery access");
                        },
                        () -> {
                            ServerConfig.apply(galleryPolicy(baseline[0], true, 4));
                            check(ServerConfig.save(), "Could not save restricted gallery policy");
                            ServerConfig.apply(galleryPolicy(baseline[0], true, 0));
                            SomeStacksServer.reloadPolicy(server);
                            check(
                                    !gallery.canUse(ordinaryPlayer),
                                    "Policy reload retained the previous gallery permission");
                            check(
                                    gallery.canUse(
                                            player.createCommandSourceStack()
                                                    .withPermission(LevelBasedPermissionSet.OWNER)),
                                    "Policy reload refused the required owner permission");
                        },
                        () -> {
                            ServerConfig.apply(galleryPolicy(baseline[0], false, 4));
                            check(ServerConfig.save(), "Could not save disabled gallery policy");
                            ServerConfig.apply(galleryPolicy(baseline[0], true, 4));
                            SomeStacksServer.reloadPolicy(server);
                            check(
                                    !gallery.canUse(
                                            player.createCommandSourceStack()
                                                    .withPermission(LevelBasedPermissionSet.OWNER)),
                                    "Policy reload left disabled galleries available");
                        }),
                () -> {
                    ServerConfig.apply(original);
                    ServerConfig.save();
                });
    }

    /**
     * Every {@code /ss deny} and {@code /ss gen} list command answers with a sentence the language
     * file holds, a different one for each list and outcome. To reproduce in-game: as an operator,
     * with the list empty, run {@code /ss deny mod list}, {@code /ss deny mod add examplemod}
     * twice, {@code /ss deny mod list}, and {@code /ss deny mod remove examplemod} twice; do the
     * same for {@code /ss gen mod}, and for {@code /ss deny item} and {@code /ss gen item} with
     * {@code minecraft:diamond}. Every reply is a sentence naming its list, never a raw key such as
     * {@code somestacks.command.list.disable_mods.added}.
     *
     * <p>Each step that saves the config runs {@link #FILE_WATCHER_SETTLE_TICKS} after the one
     * before, so a file-watcher reread of one save cannot put its values back over a later one.
     *
     * @param helper the GameTest helper running this test
     */
    public static void listCommandRepliesExistInLanguageFile(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        CommandDispatcher<CommandSourceStack> dispatcher = server.getCommands().getDispatcher();
        ServerConfig.Settings original = ServerConfig.settings();
        List<Component> messages = new ArrayList<>();
        CommandSourceStack operator =
                server.createCommandSourceStack()
                        .withSource(messageRecorder(messages))
                        .withPermission(LevelBasedPermissionSet.OWNER);
        Set<String> language = languageKeys();
        Set<String> replies = new HashSet<>();
        AtomicInteger commands = new AtomicInteger();
        Consumer<String> reply =
                command -> {
                    messages.clear();
                    execute(dispatcher, operator, command);
                    checkEquals(1, messages.size(), "Replies to " + command);
                    String key = translationKey(messages.get(0));
                    check(
                            language.contains(key),
                            command + " replied with " + key + ", which en_us.json lacks");
                    replies.add(key);
                    commands.incrementAndGet();
                };
        ServerConfig.apply(
                GameTestScaffold.policy(
                        original,
                        Map.of(
                                ServerConfig.Setting.DISABLE_MODS, List.of(),
                                ServerConfig.Setting.DISABLE_ITEMS, List.of(),
                                ServerConfig.Setting.GEN_MODS, List.of(),
                                ServerConfig.Setting.GEN_ITEMS, List.of())));
        List<Runnable> steps = new ArrayList<>();
        for (String list : EDITED_LISTS) {
            String entry = list.endsWith("mod") ? EDITED_NAMESPACE : "minecraft:diamond";
            String prefix = "ss " + list + " ";
            // Each list in turn meets the list empty, adds, re-adds, lists, removes and re-removes,
            // so the six forms produce the six outcomes; the first add and the first remove save.
            steps.add(() -> {
                reply.accept(prefix + "list");
                reply.accept(prefix + "add " + entry);
            });
            steps.add(() -> {
                reply.accept(prefix + "add " + entry);
                reply.accept(prefix + "list");
                reply.accept(prefix + "remove " + entry);
                reply.accept(prefix + "remove " + entry);
            });
        }
        steps.add(() ->
                checkEquals(
                        commands.get(), replies.size(), "Distinct replies to the list commands"));
        runSpacedBySaves(
                helper,
                LIST_REPLY_STEPS,
                steps,
                () -> {
                    ServerConfig.apply(original);
                    ServerConfig.save();
                    execute(
                            dispatcher,
                            server.createCommandSourceStack()
                                    .withPermission(LevelBasedPermissionSet.OWNER),
                            "ss reload");
                });
    }

    /**
     * Runs {@code steps} in order, each {@link #FILE_WATCHER_SETTLE_TICKS} after the one before, so
     * the loader's file watcher has reported one step's save before the next step saves again; one
     * settle after the last step it runs {@code restore} and succeeds. A failing step runs {@code
     * restore} at once, and the test fails with that step's failure.
     *
     * @param helper the GameTest helper running the check
     * @param plannedSteps the step count the check's timeout allows for
     * @param steps the check's steps
     * @param restore puts back and saves the policy the check started from
     */
    private static void runSpacedBySaves(
            GameTestHelper helper, int plannedSteps, List<Runnable> steps, Runnable restore) {
        if (steps.size() != plannedSteps) {
            restore.run();
            throw new IllegalStateException(
                    "The check has "
                            + steps.size()
                            + " steps; its timeout allows for "
                            + plannedSteps);
        }
        runStep(helper, steps, 0, restore);
    }

    /** Runs step {@code index} of {@link #runSpacedBySaves} and schedules what follows it. */
    private static void runStep(
            GameTestHelper helper, List<Runnable> steps, int index, Runnable restore) {
        boolean passed = false;
        try {
            steps.get(index).run();
            passed = true;
        } finally {
            if (!passed) restore.run();
        }
        if (index + 1 < steps.size()) {
            helper.runAfterDelay(
                    FILE_WATCHER_SETTLE_TICKS, () -> runStep(helper, steps, index + 1, restore));
        } else {
            helper.runAfterDelay(
                    FILE_WATCHER_SETTLE_TICKS,
                    () -> {
                        restore.run();
                        helper.succeed();
                    });
        }
    }

    /**
     * Ticks a check of {@code steps} spaced steps may run: the settle before it, the settle before
     * each later step and before its restore, and the default timeout as margin for the steps
     * themselves.
     */
    private static int spacedTimeout(int steps) {
        return FILE_WATCHER_SETTLE_TICKS * (steps + 1) + GameTestCatalog.DEFAULT_TIMEOUT_TICKS;
    }

    /**
     * The keys of the mod's {@code en_us.json}, read from the mod's own resources. A dedicated
     * GameTest server's {@code Language} need not hold mod lang files, so the file is read
     * directly.
     *
     * @return every key the file defines
     */
    static Set<String> languageKeys() {
        try (InputStream stream = SomeStacksCommon.class.getResourceAsStream(LANGUAGE_FILE)) {
            if (stream == null) {
                throw new GameTestAssertException(
                        Component.literal("The mod's resources lack " + LANGUAGE_FILE), 0);
            }
            return Set.copyOf(
                    JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                            .getAsJsonObject()
                            .keySet());
        } catch (IOException e) {
            throw new GameTestAssertException(
                    Component.literal("Could not read " + LANGUAGE_FILE + ": " + e), 0);
        }
    }

    /**
     * The key of the first translatable part of {@code message}, searching its siblings too, since
     * a command failure arrives wrapped in a styled empty component; the text when no part is.
     */
    private static String translationKey(Component message) {
        String key = translatableKey(message);
        return key != null ? key : message.getString();
    }

    @Nullable
    private static String translatableKey(Component message) {
        if (message.getContents() instanceof TranslatableContents translatable) {
            return translatable.getKey();
        }
        for (Component sibling : message.getSiblings()) {
            String key = translatableKey(sibling);
            if (key != null) return key;
        }
        return null;
    }

    /** A command output that keeps every message it is sent and informs no admins. */
    private static CommandSource messageRecorder(List<Component> messages) {
        return new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                messages.add(message);
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
    }

    /**
     * A deny or gen list edit by command is saved through the loader's server config at once and
     * read back as server policy.
     *
     * <p>To reproduce in-game: use /ss deny item add minecraft:diamond as an operator and inspect
     * {@code somestacks-server.toml} (on NeoForge the loader-managed {@code
     * config/somestacks-server.toml}), then reopen the world. The denial is already saved there and
     * is in force after the reopen.
     *
     * @param helper the GameTest helper running this test
     * @param savedFile the file the loader writes the server config to, read here as text, where
     *     the backend's reload returns the loader's in-memory values rather than rereading the
     *     file; null where that reload rereads the file itself
     */
    public static void serverPolicyPersistsCommandLists(
            GameTestHelper helper, @Nullable Path savedFile) {
        ServerConfig.Backend backend = ServerConfig.backend();
        ServerConfig.Settings original = backend.reload().orElseThrow();
        MinecraftServer server = helper.getLevel().getServer();
        try {
            ServerConfig.apply(original);
            checkEquals(
                    1,
                    server.getCommands()
                            .getDispatcher()
                            .execute(
                                    "ss deny item add minecraft:diamond",
                                    server.createCommandSourceStack()
                                            .withPermission(LevelBasedPermissionSet.OWNER)
                                            .withSuppressedOutput()),
                    "Operator deny command failed");
            check(
                    backend.reload().orElseThrow().disableItems().contains("minecraft:diamond"),
                    "Command edit did not reach the server config");
            if (savedFile != null) {
                check(
                        Files.readString(savedFile).contains("minecraft:diamond"),
                        "Command edit did not reach " + savedFile);
            }
        } catch (IOException | CommandSyntaxException e) {
            throw helper.assertionException(
                    Component.literal("Could not run the command or read the config: " + e));
        } finally {
            backend.save(original);
            ServerConfig.reload();
        }
        helper.succeed();
    }

    /**
     * A joining player receives the policy players see once; afterwards a change to it reaches
     * every connected player once, while a server-only change or a reload that changes nothing
     * sends nothing. To reproduce in-game: with a second player connected, run {@code /ss deny mod
     * add minecraft} as an operator; without reconnecting, that player's {@code /ss write} and
     * stack hints treat minecraft items as disabled at once. The packet counts themselves have no
     * in-game form: this guards that an item denial, which clients never use, and an unchanged
     * {@code /ss reload} resend nothing.
     *
     * @param helper the GameTest helper running this test
     * @param join fires this loader's own player-join event for a player already on the server's
     *     player list
     */
    public static void policyReachesConnectedPlayersOnlyWhenItChanges(
            GameTestHelper helper, Consumer<ServerPlayer> join) {
        MinecraftServer server = helper.getLevel().getServer();
        CommandDispatcher<CommandSourceStack> dispatcher = server.getCommands().getDispatcher();
        CommandSourceStack operator =
                server.createCommandSourceStack().withPermission(LevelBasedPermissionSet.OWNER);
        ServerConfig.Settings original = ServerConfig.settings();
        List<Packet<?>> sent = new ArrayList<>();
        ServerPlayer player = GameTestScaffold.recordingPlayer(helper.getLevel(), sent);
        List<ServerPlayer> players = GameTestScaffold.playerListBacking(server.getPlayerList());
        try {
            ServerConfig.apply(
                    GameTestScaffold.policy(
                            original,
                            Map.of(
                                    ServerConfig.Setting.DISABLE_MODS,
                                    List.of(),
                                    ServerConfig.Setting.DISABLE_ITEMS,
                                    List.of())));
            check(ServerConfig.save(), "Could not save the starting policy");
            check(execute(dispatcher, operator, "ss reload") > 0, "Starting policy reload failed");
            players.add(player);
            join.accept(player);
            checkEquals(1, configSnapshots(sent).size(), "Snapshots sent on join");

            sent.clear();
            check(
                    execute(dispatcher, operator, "ss deny item add minecraft:diamond") > 0,
                    "Item denial command failed");
            checkEquals(0, configSnapshots(sent).size(), "Snapshots sent for an item denial");

            check(
                    execute(dispatcher, operator, "ss deny mod add examplemod") > 0,
                    "Mod denial command failed");
            List<ConfigSyncPkt> changed = configSnapshots(sent);
            checkEquals(1, changed.size(), "Snapshots sent for a mod denial");
            check(
                    changed.get(0).disabledMods().contains("examplemod"),
                    "Mod denial snapshot lacks the new namespace");

            sent.clear();
            check(execute(dispatcher, operator, "ss reload") > 0, "Unchanged reload failed");
            checkEquals(0, configSnapshots(sent).size(), "Snapshots sent for an unchanged reload");
        } finally {
            players.remove(player);
            ServerConfig.apply(original);
            ServerConfig.save();
            execute(dispatcher, operator, "ss reload");
        }
        helper.succeed();
    }

    /**
     * An edit to the loader-managed server config file reaches the running server once the loader
     * reports the file reloaded, while the loader's report of another config file changes nothing.
     * To reproduce in-game: on a NeoForge server, add {@code minecraft} to {@code disable_mods} in
     * {@code somestacks-server.toml} and save the file; the server log records the reloaded policy
     * and minecraft items no longer stack, while saving another mod's config file changes nothing.
     *
     * <p>NeoForge delivers server policy to clients through its own config sync, not the mod's
     * snapshot payload, so this checks only the server's policy. The check moves the active policy
     * away from the file's values rather than rewriting the file, so the loader's file watcher has
     * no save of this test's own to report while it runs. It first waits for any save made by an
     * earlier batch to be reported. The listener hands its reload to the server thread, where the
     * check runs, so the reload runs before the hand-over returns.
     *
     * @param helper the GameTest helper running this test
     * @param backend the loader-managed backend whose file the events report
     * @param ownReload hands the backend's listener the loader's reload event for the mod's server
     *     config
     * @param foreignReload hands the same listener the loader's reload event for another config
     */
    public static void configFileReloadReachesTheRunningServer(
            GameTestHelper helper,
            ServerConfig.Backend backend,
            Runnable ownReload,
            Runnable foreignReload) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerConfig.Backend previous = ServerConfig.backend();
        ServerConfig.Settings original = ServerConfig.settings();
        helper.runAfterDelay(
                FILE_WATCHER_SETTLE_TICKS,
                () -> {
                    try {
                        ServerConfig.Settings file = backend.reload().orElseThrow();
                        check(
                                !file.disableMods().contains(EDITED_NAMESPACE),
                                "Fixture namespace is already disabled in the config file");
                        List<String> disabled = new ArrayList<>(file.disableMods());
                        disabled.add(EDITED_NAMESPACE);
                        ServerConfig.Settings active =
                                GameTestScaffold.policy(
                                        file, Map.of(ServerConfig.Setting.DISABLE_MODS, disabled));
                        ServerConfig.install(backend);
                        ServerConfig.apply(active);
                        SomeStacksServer.publishPolicy(
                                server, SomeStacksServer.PolicyCause.CHANGED);

                        foreignReload.run();
                        checkEquals(
                                active,
                                ServerConfig.settings(),
                                "Another config's reload replaced the policy");

                        ownReload.run();
                        checkEquals(
                                file,
                                ServerConfig.settings(),
                                "The config file's reload left the policy");
                    } finally {
                        ServerConfig.install(previous);
                        ServerConfig.apply(original);
                        SomeStacksServer.publishPolicy(
                                server, SomeStacksServer.PolicyCause.CHANGED);
                    }
                    helper.succeed();
                });
    }

    /**
     * The mod's policy snapshots among {@code sent}, in order. Fabric sends the snapshot itself as
     * the custom payload; NeoForge carries policy in its own config sync and sends none.
     */
    private static List<ConfigSyncPkt> configSnapshots(List<Packet<?>> sent) {
        List<ConfigSyncPkt> snapshots = new ArrayList<>();
        for (Packet<?> packet : sent) {
            if (packet instanceof ClientboundCustomPayloadPacket custom
                    && custom.payload() instanceof ConfigSyncPkt snapshot) {
                snapshots.add(snapshot);
            }
        }
        return snapshots;
    }

    /**
     * The {@code somestacks:ingots} tag alone decides admission between Bar and Singles.
     *
     * <p>To reproduce in-game: add an item to somestacks:ingots with a data pack and reload. Bar
     * accepts that item and Singles refuses it; items outside the tag follow the opposite admission
     * rule.
     *
     * @param helper the GameTest helper running this test
     */
    public static void ingotTagControlsBarAndSinglesAdmission(GameTestHelper helper) {
        ServerConfig.Settings original = ServerConfig.settings();
        try {
            ServerConfig.apply(ServerConfig.defaults());
            ItemStack ingot = new ItemStack(GameTestScaffold.firstBarItem());
            check(ingot.is(BarStackBE.INGOTS), "Bar item was not in the ingot tag");
            check(BlockType.BAR_STACK.admits(ingot), "Tag item was refused by Bar");
            check(!BlockType.SINGLES_STACK.admits(ingot), "Tag item was admitted by Singles");
            ItemStack stick = new ItemStack(Items.STICK);
            check(
                    !stick.is(BarStackBE.INGOTS),
                    "Fixture stick unexpectedly belongs to the ingot tag");
            check(!BlockType.BAR_STACK.admits(stick), "Non-tag item was admitted by Bar");
            check(BlockType.SINGLES_STACK.admits(stick), "Non-tag item was refused by Singles");
        } finally {
            ServerConfig.apply(original);
        }
        helper.succeed();
    }

    private static ServerConfig.Settings galleryPolicy(
            ServerConfig.Settings policy, boolean enabled, int permission) {
        return GameTestScaffold.policy(
                policy,
                Map.of(
                        ServerConfig.Setting.GALLERY_ENABLED,
                        enabled,
                        ServerConfig.Setting.REQUIRED_PERMISSION_LEVEL,
                        permission));
    }

    private static int execute(
            CommandDispatcher<CommandSourceStack> dispatcher,
            CommandSourceStack source,
            String command) {
        try {
            return dispatcher.execute(command, source);
        } catch (CommandSyntaxException ignored) {
            return 0;
        }
    }

    private static void checkOffsetEquals(
            @Nullable RenderOffset expected, @Nullable RenderOffset actual, String message) {
        checkEquals(expected, actual, message);
    }

    private static void checkConfigEquals(
            ItemRenderConfig expected, @Nullable ItemRenderConfig actual, String message) {
        Objects.requireNonNull(actual, message + ": missing override");
        checkEquals(expected.mode(), actual.mode(), message + " mode");
        checkEquals(expected.scale(), actual.scale(), message + " scale");
        checkOffsetEquals(expected.offset(), actual.offset(), message + " offset");
    }
}
