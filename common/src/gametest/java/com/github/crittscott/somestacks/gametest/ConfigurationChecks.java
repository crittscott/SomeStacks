package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.electronwill.nightconfig.toml.TomlParser;
import com.electronwill.nightconfig.toml.TomlWriter;
import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.TomlPolicyFile;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.renderconfig.ItemRenderConfig;
import com.github.crittscott.somestacks.renderconfig.OverrideJsonCodec;
import com.github.crittscott.somestacks.renderconfig.RenderMode;
import com.github.crittscott.somestacks.renderconfig.RenderOffset;
import com.github.crittscott.somestacks.server.ServerGestureState;
import com.github.crittscott.somestacks.util.StackMode;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

import javax.annotation.Nullable;

/**
 * Loader-neutral parsing and policy checks for the render JSON and server TOML configuration
 * surfaces.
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
                                "Minimum-scale override was skipped")
                        .scale(),
                "Parsed minimum scale");
        checkEquals(
                OverrideJsonCodec.MAX_SCALE,
                Objects.requireNonNull(
                                parsed.get(ResourceLocation.parse("minecraft:dirt")),
                                "Maximum-scale override was skipped")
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
     * Server policy loads independent fields, clamps numeric bounds, normalizes deny lists, and
     * validates TOML policy fields independently. To reproduce in-game on Fabric: edit the world's
     * {@code somestacks-server.toml}, run {@code /ss reload}, and verify the height limits, enabled
     * stack modes, denied deposits, gallery pacing, and Bar/Singles admission follow each valid
     * field while malformed fields revert independently to defaults.
     *
     * @param helper the GameTest helper running this test
     */
    public static void serverConfigLoadsBoundsAndLists(GameTestHelper helper) {
        Path serverConfigDir =
                helper.getLevel()
                        .getServer()
                        .getWorldPath(LevelResource.ROOT)
                        .resolve("serverconfig");
        ServerConfig.Backend original = ServerConfig.backend();
        Path fixture = serverConfigDir.resolve(SomeStacksCommon.MODID + "-gametest.toml");

        try {
            Files.createDirectories(serverConfigDir);
            Files.deleteIfExists(fixture);
            loadFixture(fixture);

            Files.writeString(fixture, configToml(999, -3, 0));
            loadFixture(fixture);

            checkEquals(64, ServerConfig.settings().maxPileHeight(), "Maximum pile-height clamp");
            checkEquals(
                    0,
                    ServerConfig.settings().galleryPermissionLevel(),
                    "Minimum gallery-permission clamp");
            checkEquals(
                    1,
                    ServerConfig.settings().renderGalleryPlacementsPerTick(),
                    "Minimum gallery placement budget");
            check(!ServerConfig.settings().enableStorageStackBlock(), "Storage enable flag");
            check(ServerConfig.settings().enableSinglesStackBlock(), "Singles enable flag");
            check(!ServerConfig.settings().enableBarStackBlock(), "Bar enable flag");
            check(ServerConfig.settings().galleryEnabled(), "Gallery enable flag");
            checkEquals(List.of("minecraft"), ServerConfig.GEN_MODS.get(), "Gallery mod list");
            checkEquals(
                    List.of("minecraft:stone"), ServerConfig.GEN_ITEMS.get(), "Gallery item list");
            check(
                    ServerConfig.isModDisabled("MINECRAFT"),
                    "Disabled mod lookup was not case-insensitive");
            check(ServerConfig.isModDisabled("examplemod"), "Disabled mod was not baked");
            check(
                    ServerConfig.isItemDisabled(ResourceLocation.parse("minecraft:stone")),
                    "Disabled item was not baked");
            Files.writeString(fixture, configToml(-9, 99, 7));
            loadFixture(fixture);
            checkEquals(1, ServerConfig.settings().maxPileHeight(), "Minimum pile-height clamp");
            checkEquals(
                    4,
                    ServerConfig.settings().galleryPermissionLevel(),
                    "Maximum gallery-permission clamp");
            checkEquals(
                    7,
                    ServerConfig.settings().renderGalleryPlacementsPerTick(),
                    "Positive gallery placement budget");
            Files.writeString(
                    fixture,
                    """
                    [piles]
                    max_pile_height = "not-a-number"

                    [stacks]
                    enable_storage_stack_block = false

                    [compatibility]
                    disable_mods = ["minecraft", 7]
                    """);
            check(ServerConfig.reload(), "Server config did not reload its current file");
            checkEquals(
                    8,
                    ServerConfig.settings().maxPileHeight(),
                    "Malformed height did not fall back independently");
            check(
                    !ServerConfig.settings().enableStorageStackBlock(),
                    "Valid field beside a malformed field was lost");
            check(
                    ServerConfig.settings().enableSinglesStackBlock(),
                    "Missing field retained the previous file's value");
            checkEquals(
                    List.of("minecraft"),
                    ServerConfig.DISABLE_MODS.get(),
                    "Malformed list member invalidated valid members");
            checkEquals(
                    ServerConfig.DEFAULT_DISABLE_ITEMS,
                    ServerConfig.DISABLE_ITEMS.get(),
                    "Missing list did not fall back to its default");
        } catch (IOException e) {
            throw new GameTestAssertException("Could not prepare server-config fixture: " + e);
        } finally {
            ServerConfig.install(original);
            ServerConfig.reload();
            try {
                Files.deleteIfExists(fixture);
            } catch (IOException e) {
                SomeStacksCommon.LOGGER.warn(
                        "Could not delete GameTest config fixture {}", fixture, e);
            }
        }
        helper.succeed();
    }

    /**
     * Exact-item denial applies to player deposits but not automation, namespace denial applies to
     * both, and contents already stored remain extractable. To reproduce in-game: deny one item,
     * try it by hand and by a pipe, then deny its namespace after storing it. The pipe can insert
     * through the exact-item rule, the namespace rule refuses new input, and the old contents can
     * still be removed.
     *
     * @param helper the GameTest helper running this test
     * @param playerFactory puts its argument in a fake player's main hand and returns that player
     */
    public static void denyPoliciesRespectPlayerAutomationAndExistingContents(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        ServerConfig.Backend original = ServerConfig.backend();
        Path fixture = serverConfigPath(helper, SomeStacksCommon.MODID + "-policy-gametest.toml");
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, GameTestScaffold.ORIGIN);
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.STONE, 4));
        try {
            Files.createDirectories(fixture.getParent());
            Files.writeString(
                    fixture,
                    policyToml(8, true, true, true, List.of(), List.of("minecraft:stone")));
            loadFixture(fixture);
            ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
            InteractionChecks.use(player, centerHit(storage.getBlockPos()));
            checkEquals(
                    4,
                    player.getMainHandItem().getCount(),
                    "Exact-item denial changed the player hand");
            checkEquals(
                    0,
                    GameTestScaffold.count(storage.getItems(), Items.STONE),
                    "Exact-item denial admitted a player deposit");

            checkEquals(
                    2,
                    Objects.requireNonNull(storage.itemRun(), "Storage run did not resolve")
                            .insertAt(0, new ItemStack(Items.STONE, 2), false),
                    "Exact-item denial reached automation");
            Files.writeString(
                    fixture, policyToml(8, true, true, true, List.of("minecraft"), List.of()));
            loadFixture(fixture);
            checkEquals(
                    0,
                    storage.itemRun().insertAt(1, new ItemStack(Items.STONE), false),
                    "Namespace denial did not reach automation");
            checkEquals(
                    2,
                    storage.itemRun().extract(0, 64, false).getCount(),
                    "Stored denied contents were not extractable");
        } catch (IOException e) {
            throw new GameTestAssertException("Could not prepare policy fixture: " + e);
        } finally {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
            restoreConfig(original, fixture);
        }
        helper.succeed();
    }

    /**
     * Disabled types and the maximum run height refuse placement and growth without spending the
     * input. To reproduce in-game: disable Bar placement, cap runs at one block, and try placement,
     * player growth, and automation growth. No second block appears and every held item remains.
     *
     * @param helper the GameTest helper running this test
     * @param playerFactory puts its argument in a fake player's main hand and returns that player
     */
    public static void disabledTypesAndHeightLimitsRefusePlacementAndGrowthAtomically(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        ServerConfig.Backend original = ServerConfig.backend();
        Path fixture = serverConfigPath(helper, SomeStacksCommon.MODID + "-limits-gametest.toml");
        try {
            Files.createDirectories(fixture.getParent());
            Files.writeString(fixture, policyToml(1, true, true, false, List.of(), List.of()));
            loadFixture(fixture);

            StorageStackBE storage = GameTestScaffold.placeStorage(helper, GameTestScaffold.ORIGIN);
            for (int slot = 0; slot < StorageStackBE.SLOTS; slot++) {
                storage.getItems().insertItem(slot, new ItemStack(Items.DIRT, 64), false);
            }
            checkEquals(
                    StorageStackBE.SLOTS,
                    Objects.requireNonNull(storage.itemRun(), "Storage run did not resolve")
                            .advertisedSlots(),
                    "Height-capped run advertised headroom");
            checkEquals(
                    0,
                    storage.itemRun()
                            .insertAt(StorageStackBE.SLOTS, new ItemStack(Items.STONE), false),
                    "Height-capped automation grew the run");
            ServerPlayer depositor = playerFactory.apply(new ItemStack(Items.STONE));
            ServerGestureState.set(depositor, StackMode.STORAGE_STACK, true);
            try {
                InteractionChecks.use(depositor, centerHit(storage.getBlockPos()));
                checkEquals(
                        1,
                        depositor.getMainHandItem().getCount(),
                        "Height-capped player deposit spent its input");
            } finally {
                depositor.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                ServerGestureState.clear(depositor.getUUID());
            }
            helper.assertBlockNotPresent(
                    CommonRegistry.storageStackBlock(), GameTestScaffold.ORIGIN.above());

            BlockPos supportRelative = GameTestScaffold.ORIGIN.east(4);
            BlockPos support = helper.absolutePos(supportRelative);
            helper.setBlock(supportRelative, Blocks.STONE);
            Item barItem = GameTestScaffold.firstBarItem();
            ServerPlayer player = playerFactory.apply(new ItemStack(barItem, 3));
            ServerGestureState.set(player, StackMode.BAR_STACK, true);
            try {
                InteractionChecks.use(
                        player,
                        new BlockHitResult(
                                new Vec3(
                                        support.getX() + 0.5,
                                        support.getY() + 1.0,
                                        support.getZ() + 0.5),
                                Direction.UP,
                                support,
                                false));
                checkEquals(
                        3,
                        player.getMainHandItem().getCount(),
                        "Disabled Bar placement spent the hand");
                helper.assertBlockNotPresent(
                        CommonRegistry.barStackBlock(), supportRelative.above());
            } finally {
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                ServerGestureState.clear(player.getUUID());
            }

            Files.writeString(fixture, policyToml(8, true, true, false, List.of(), List.of()));
            loadFixture(fixture);
            BarStackBE bars = GameTestScaffold.placeBar(helper, GameTestScaffold.ORIGIN.east(7));
            for (int slot = 0; slot < BarStackBE.SLOTS; slot++) {
                bars.getItems().insertItem(slot, new ItemStack(barItem), false);
            }
            checkEquals(
                    0,
                    Objects.requireNonNull(bars.itemRun(), "Bar run did not resolve")
                            .insertAt(BarStackBE.SLOTS, new ItemStack(barItem), false),
                    "Disabled Bar type allowed automation growth");

            Files.writeString(fixture, policyToml(8, true, true, true, List.of(), List.of()));
            loadFixture(fixture);
            ServerPlayer invalidPlayer = playerFactory.apply(new ItemStack(Items.STICK, 2));
            ServerGestureState.set(invalidPlayer, StackMode.BAR_STACK, true);
            try {
                InteractionChecks.use(
                        invalidPlayer,
                        new BlockHitResult(Vec3.atCenterOf(support), Direction.UP, support, false));
                checkEquals(
                        2,
                        invalidPlayer.getMainHandItem().getCount(),
                        "Invalid first Bar deposit spent the hand");
                helper.assertBlockNotPresent(
                        CommonRegistry.barStackBlock(), supportRelative.above());
            } finally {
                invalidPlayer.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                ServerGestureState.clear(invalidPlayer.getUUID());
            }
        } catch (IOException e) {
            throw new GameTestAssertException("Could not prepare limit fixture: " + e);
        } finally {
            restoreConfig(original, fixture);
        }
        helper.succeed();
    }

    /**
     * Server commands enforce permissions and save list edits immediately. To reproduce in-game:
     * try the administrative list commands without permission, then as an operator, and inspect
     * {@code somestacks-server.toml}. Only the operator edits succeed and they are already on disk.
     *
     * @param helper the GameTest helper running this test
     * @param playerFactory puts its argument in a fake player's main hand and returns that player
     */
    public static void serverCommandsEnforcePermissionsAndPersistEdits(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        ServerConfig.Backend original = ServerConfig.backend();
        Path fixture = serverConfigPath(helper, SomeStacksCommon.MODID + "-commands-gametest.toml");
        MinecraftServer server = helper.getLevel().getServer();
        try {
            Files.createDirectories(fixture.getParent());
            Files.writeString(fixture, policyToml(8, true, true, true, List.of(), List.of()));
            loadFixture(fixture);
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
                    !ServerConfig.DISABLE_ITEMS.get().contains("minecraft:stone"),
                    "Rejected command changed policy");

            var operator = server.createCommandSourceStack().withPermission(4);
            check(
                    execute(commands.getDispatcher(), operator, "ss deny item add minecraft:stone")
                            > 0,
                    "Operator deny command failed");
            check(
                    execute(commands.getDispatcher(), operator, "ss gen mod add examplemod") > 0,
                    "Operator gallery-list command failed");
            var written = new TomlParser().parse(Files.readString(fixture));
            check(
                    written.<List<String>>get("compatibility.disable_items")
                            .contains("minecraft:stone"),
                    "Deny command was not saved immediately");
            check(
                    ServerConfig.GEN_MODS.get().contains("examplemod"),
                    "Gen command did not update policy");

            Files.writeString(
                    fixture, policyToml(8, true, true, true, List.of(), List.of("minecraft:dirt")));
            checkEquals(
                    1,
                    execute(commands.getDispatcher(), operator, "ss reload"),
                    "Successful reload did not return command success");
            check(
                    ServerConfig.isItemDisabled(ResourceLocation.parse("minecraft:dirt")),
                    "Reload command did not apply the edited file");

            ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
            checkEquals(
                    0,
                    execute(
                            commands.getDispatcher(),
                            player.createCommandSourceStack().withPermission(4),
                            "ss gallery all"),
                    "Disabled gallery command ran");
        } catch (IOException e) {
            throw new GameTestAssertException("Could not prepare command fixture: " + e);
        } finally {
            restoreConfig(original, fixture);
        }
        helper.succeed();
    }

    /**
     * To reproduce in-game: add an item to somestacks:ingots with a data pack and reload. Bar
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
            check(BarStackBE.isValidBarItem(ingot), "Tag item was refused by Bar");
            check(!SinglesStackBE.isValidSinglesItem(ingot), "Tag item was admitted by Singles");
            ItemStack stick = new ItemStack(Items.STICK);
            check(
                    !stick.is(BarStackBE.INGOTS),
                    "Fixture stick unexpectedly belongs to the ingot tag");
            check(!BarStackBE.isValidBarItem(stick), "Non-tag item was admitted by Bar");
            check(SinglesStackBE.isValidSinglesItem(stick), "Non-tag item was refused by Singles");
        } finally {
            ServerConfig.apply(original);
        }
        helper.succeed();
    }

    private static BlockHitResult centerHit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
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

    private static Path serverConfigPath(GameTestHelper helper, String name) {
        return helper.getLevel()
                .getServer()
                .getWorldPath(LevelResource.ROOT)
                .resolve("serverconfig")
                .resolve(name);
    }

    private static String policyToml(
            int height,
            boolean storage,
            boolean singles,
            boolean bars,
            List<String> mods,
            List<String> items) {
        var config = CommentedConfig.of(TomlFormat.instance());
        config.set("piles.max_pile_height", height);
        config.set("stacks.enable_storage_stack_block", storage);
        config.set("stacks.enable_singles_stack_block", singles);
        config.set("stacks.enable_bar_stack_block", bars);
        config.set("compatibility.disable_mods", mods);
        config.set("compatibility.disable_items", items);
        return new TomlWriter().writeToString(config);
    }

    /**
     * Installs a test backend that reads and saves {@code fixture} through the TOML policy file.
     */
    private static void loadFixture(Path fixture) {
        TomlPolicyFile file = new TomlPolicyFile(fixture);
        ServerConfig.Backend backend =
                new ServerConfig.Backend() {
                    @Override
                    public ServerConfig.Settings loadFor(MinecraftServer server) {
                        return reload();
                    }

                    @Override
                    public ServerConfig.Settings reload() {
                        return file.read(ServerConfig.defaults());
                    }

                    @Override
                    public boolean save(ServerConfig.Settings settings) {
                        return file.write(settings);
                    }
                };
        ServerConfig.Settings loaded = backend.reload();
        ServerConfig.install(backend);
        ServerConfig.apply(loaded);
    }

    private static void restoreConfig(ServerConfig.Backend original, Path fixture) {
        ServerConfig.install(original);
        ServerConfig.reload();
        try {
            Files.deleteIfExists(fixture);
        } catch (IOException e) {
            SomeStacksCommon.LOGGER.warn("Could not delete GameTest config fixture {}", fixture, e);
        }
    }

    private static void checkOffsetEquals(
            @Nullable RenderOffset expected, @Nullable RenderOffset actual, String message) {
        checkEquals(expected, actual, message);
    }

    private static void checkConfigEquals(
            ItemRenderConfig expected, @Nullable ItemRenderConfig actual, String message) {
        if (actual == null) {
            throw new GameTestAssertException(message + ": missing override");
        }
        checkEquals(expected.mode(), actual.mode(), message + " mode");
        checkEquals(expected.scale(), actual.scale(), message + " scale");
        checkOffsetEquals(expected.offset(), actual.offset(), message + " offset");
    }

    private static String configToml(int height, int permission, int placements) {
        return """
        [piles]
        max_pile_height = %d

        [stacks]
        enable_storage_stack_block = false
        enable_singles_stack_block = true
        enable_bar_stack_block = false

        [compatibility]
        disable_mods = [" MineCraft ", "ExampleMod"]
        disable_items = ["minecraft:stone", "not an item id"]

        [render_gallery]
        placements_per_tick = %d
        enabled = true
        required_permission_level = %d
        gen_mods = ["minecraft"]
        gen_items = ["minecraft:stone"]
        """
                .formatted(height, placements, permission);
    }
}
