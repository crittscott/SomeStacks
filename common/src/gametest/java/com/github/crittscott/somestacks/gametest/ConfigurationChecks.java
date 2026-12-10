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

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

import javax.annotation.Nullable;

/**
 * Loader-neutral render-override parsing and server-policy checks, run against any config backend.
 */
public final class ConfigurationChecks {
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
        Map<ResourceLocation, ItemRenderConfig> parsed = document.entries();
        checkEquals(2, parsed.size(), "Parsed override count");
        checkEquals(
                List.of("minecraft:dirt", "minecraft:stick", "not an item id"),
                new ArrayList<>(document.malformed().keySet()),
                "Entries kept verbatim as malformed");

        ItemRenderConfig stone =
                Objects.requireNonNull(
                        parsed.get(ResourceLocation.parse("minecraft:stone")),
                        "Stone override was skipped");
        checkEquals(RenderMode.BLOCK, stone.mode(), "Stone mode");
        checkEquals(1.25f, stone.scale(), "Stone scale");
        checkOffsetEquals(new RenderOffset(-1.0f, 0.0f, 1.0f), stone.offset(), "Stone offset");

        ItemRenderConfig dirt =
                Objects.requireNonNull(
                        parsed.get(ResourceLocation.parse("minecraft:dirt")),
                        "Valid field in a partially malformed override was skipped");
        checkEquals(null, dirt.mode(), "Invalid mode survived parsing");
        checkEquals(2.0f, dirt.scale(), "Valid scale beside an invalid mode was lost");

        JsonObject serialized = OverrideJsonCodec.toJson(parsed);
        checkEquals(
                List.of("minecraft:dirt", "minecraft:stone"),
                new ArrayList<>(serialized.keySet()),
                "Serialized item-id order");
        Map<ResourceLocation, ItemRenderConfig> reparsed =
                OverrideJsonCodec.parse(serialized, "GameTest round trip").entries();
        checkConfigEquals(
                stone, reparsed.get(ResourceLocation.parse("minecraft:stone")), "Stone round trip");
        checkConfigEquals(
                dirt, reparsed.get(ResourceLocation.parse("minecraft:dirt")), "Dirt round trip");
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
        Map<ResourceLocation, ItemRenderConfig> parsed =
                OverrideJsonCodec.parse(root, "GameTest bounds fixture").entries();
        checkEquals(
                OverrideJsonCodec.MIN_SCALE,
                Objects.requireNonNull(
                                parsed.get(ResourceLocation.parse("minecraft:stone")),
                                "Minimum-scale stone override was skipped")
                        .scale(),
                "Parsed minimum scale");
        checkEquals(
                OverrideJsonCodec.MAX_SCALE,
                Objects.requireNonNull(
                                parsed.get(ResourceLocation.parse("minecraft:dirt")),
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
     * Server commands enforce permissions and save list edits immediately. To reproduce in-game:
     * try the administrative list commands without permission, then as an operator, and run {@code
     * /ss reload}. Only the operator edits succeed, and they are already in the loader's server
     * config file, so the reload keeps them. As an operator, {@code /ss deny mod add Minecraft}
     * reports the mod added and Storage Stacks refuse stone deposits; {@code /ss deny mod remove
     * minecraft} reports it removed and stone deposits again. Enable galleries and change their
     * required permission while connected: command availability updates without reconnecting.
     *
     * @param helper the GameTest helper running this test
     * @param playerFactory makes this loader's fake player holding the given stack in its main hand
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
        try {
            ServerConfig.apply(blank);
            var commands = server.getCommands();
            var lowPermission = server.createCommandSourceStack().withPermission(0);
            checkEquals(
                    0,
                    execute(
                            commands.getDispatcher(),
                            lowPermission,
                            "ss deny item add minecraft:stone"),
                    "Permission-zero source ran an admin command");
            check(
                    !ServerConfig.settings().disableItems().contains("minecraft:stone"),
                    "Rejected command changed policy");

            var operator = server.createCommandSourceStack().withPermission(4);
            check(
                    execute(commands.getDispatcher(), operator, "ss deny item add minecraft:stone")
                            > 0,
                    "Operator deny command failed");
            check(
                    execute(commands.getDispatcher(), operator, "ss gen mod add examplemod") > 0,
                    "Operator gallery-list command failed");
            checkEquals(
                    1,
                    execute(commands.getDispatcher(), operator, "ss deny mod add ExampleMod"),
                    "Operator deny mod command failed");
            check(
                    ServerConfig.isModDisabled("examplemod"),
                    "Deny mod command did not bar the namespace in any case");
            checkEquals(
                    1,
                    execute(commands.getDispatcher(), operator, "ss deny mod remove examplemod"),
                    "Operator deny mod removal failed");
            check(
                    !ServerConfig.isModDisabled("examplemod"),
                    "Deny mod removal left the namespace barred");
            check(
                    ServerConfig.settings().genMods().contains("examplemod"),
                    "Gen command did not update policy");

            ServerConfig.apply(blank);
            // Successful reloads report command success even when nobody is online.
            checkEquals(
                    1,
                    execute(commands.getDispatcher(), operator, "ss reload"),
                    "Successful reload did not return command success");
            check(
                    ServerConfig.isItemDisabled(ResourceLocation.parse("minecraft:stone")),
                    "Deny command was not saved immediately");
            check(
                    ServerConfig.settings().genMods().contains("examplemod"),
                    "Gen command was not saved immediately");

            ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
            checkEquals(
                    0,
                    execute(
                            commands.getDispatcher(),
                            player.createCommandSourceStack().withPermission(4),
                            "ss gallery all"),
                    "Disabled gallery command ran");
            var baseline = ServerConfig.settings();
            var gallery = commands.getDispatcher().getRoot().getChild("ss").getChild("gallery");
            var ordinaryPlayer = player.createCommandSourceStack().withPermission(0);
            ServerConfig.apply(galleryPolicy(baseline, true, 0));
            check(ServerConfig.save(), "Could not save enabled gallery policy");
            ServerConfig.apply(baseline);
            checkEquals(
                    1,
                    execute(commands.getDispatcher(), operator, "ss reload"),
                    "Successful reload did not return command success");
            check(gallery.canUse(ordinaryPlayer), "Command reload did not enable gallery access");
            ServerConfig.apply(galleryPolicy(baseline, true, 4));
            check(ServerConfig.save(), "Could not save restricted gallery policy");
            ServerConfig.apply(galleryPolicy(baseline, true, 0));
            SomeStacksServer.reloadPolicy(server);
            check(
                    !gallery.canUse(ordinaryPlayer),
                    "Policy reload retained the previous gallery permission");
            check(
                    gallery.canUse(player.createCommandSourceStack().withPermission(4)),
                    "Policy reload refused the required owner permission");
            ServerConfig.apply(galleryPolicy(baseline, false, 4));
            check(ServerConfig.save(), "Could not save disabled gallery policy");
            ServerConfig.apply(galleryPolicy(baseline, true, 4));
            SomeStacksServer.reloadPolicy(server);
            check(
                    !gallery.canUse(player.createCommandSourceStack().withPermission(4)),
                    "Policy reload left disabled galleries available");
        } finally {
            ServerConfig.apply(original);
            ServerConfig.save();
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
        CommandSourceStack operator = server.createCommandSourceStack().withPermission(4);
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
            List<Optional<ConfigSyncPkt>> changed = configSnapshots(sent);
            checkEquals(1, changed.size(), "Snapshots sent for a mod denial");
            changed.get(0)
                    .ifPresent(snapshot ->
                            check(
                                    snapshot.disabledMods().contains("examplemod"),
                                    "Mod denial snapshot lacks the new namespace"));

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
     * The mod's policy snapshots among {@code sent}, in order. Fabric and NeoForge send the
     * snapshot itself as the custom payload; Forge's {@code SimpleChannel} wraps it in a payload of
     * the mod's channel, so there only its arrival is visible, as an empty entry.
     */
    private static List<Optional<ConfigSyncPkt>> configSnapshots(List<Packet<?>> sent) {
        List<Optional<ConfigSyncPkt>> snapshots = new ArrayList<>();
        for (Packet<?> packet : sent) {
            if (packet instanceof ClientboundCustomPayloadPacket custom
                    && custom.payload().type().id().getNamespace().equals(SomeStacksCommon.MODID)) {
                snapshots.add(
                        custom.payload() instanceof ConfigSyncPkt snapshot
                                ? Optional.of(snapshot)
                                : Optional.empty());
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
