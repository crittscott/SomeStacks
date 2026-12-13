package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.policy;

import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.command.RenderGalleryGenerator;
import com.github.crittscott.somestacks.command.SsCommand;
import com.github.crittscott.somestacks.util.BlockType;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The render-gallery world builder: that a queued gallery lays out its floor and rows as described
 * and reports the totals it finished with, spread across ticks by the configured placement limit.
 */
public final class RenderGalleryChecks {
    /** Floor blocks under a one-item Storage gallery: one block past its stack on every side. */
    private static final int GALLERY_FLOOR = 9;

    private static final int GALLERY_PERMISSION = 3;

    /** Placements a one-item Storage gallery takes: its floor, then its one stack. */
    private static final int GALLERY_WORK = GALLERY_FLOOR + 1;

    private RenderGalleryChecks() {}

    /**
     * To reproduce: as a nonoperator, try /ss deny item add minecraft:stone and both gallery
     * commands; none may execute. As an operator, try galleries with enabled=false, then with
     * enabled=true and required_permission_level=3 at levels 2 and 3. Only the level-3 player may
     * start construction; a console source may not. At level 2, add/remove stone from the deny-item
     * list and confirm player deposits are refused/allowed respectively; an unknown item must not
     * alter policy. Use a clear gallery site and restore the original settings after checking.
     *
     * <p>The fixture executes a registered dispatcher, uses copied command sources rather than
     * changing operator records, and intercepts policy saves. The Bar gallery covers the {@code
     * minecraft} ingots, which fit one Bar Stack. Accepted jobs are drained through the generator's
     * tick entry point in this scenario; asynchronous construction is covered separately by the
     * queued-gallery test.
     *
     * @param helper the GameTest helper running this check
     * @param player a loader fake player, moved onto the test structure, that runs the commands
     */
    // The player scope only restores the fake player and session state on close; the body never
    // reads it.
    @SuppressWarnings("try")
    public static void commandsEnforcePolicyAndGalleryPermissions(
            GameTestHelper helper, ServerPlayer player) {
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        SsCommand.register(dispatcher);
        try (InteractionChecks.PlayerScope playerScope = new InteractionChecks.PlayerScope(player);
                CommandScope scope = new CommandScope()) {
            check(scope.jobs.isEmpty(), "Command batch started with unrelated gallery work");
            ServerConfig.start(
                    () -> Optional.of(commandSettings(false, List.of())),
                    scope.saved::add,
                    () -> {});
            check(
                    BlockType.BAR_STACK.admits(new ItemStack(Items.IRON_INGOT), null),
                    "Iron ingot is not Bar-valid");
            BlockPos playerPos = helper.absolutePos(ORIGIN);
            player.setPos(playerPos.getX() + 0.5, playerPos.getY(), playerPos.getZ() + 0.5);
            CommandSourceStack ordinary =
                    player.createCommandSourceStack().withPermission(0).withSuppressedOutput();
            CommandSourceStack admin = ordinary.withPermission(2);
            CommandSourceStack authorized = ordinary.withPermission(GALLERY_PERMISSION);
            CommandSourceStack console =
                    ordinary.getServer()
                            .createCommandSourceStack()
                            .withPermission(4)
                            .withSuppressedOutput();
            check(console.getEntity() == null, "Console fixture unexpectedly has an entity");
            BlockPos storageBase = playerPos.east();
            var floorBefore = helper.getLevel().getBlockState(storageBase.below());
            var stackBefore = helper.getLevel().getBlockState(storageBase);

            assertRefused(dispatcher, ordinary, "ss deny item add minecraft:stone", scope);
            for (String command : List.of("ss gallery items", "ss ingotgallery list")) {
                assertRefused(dispatcher, ordinary, command, scope);
                assertRefused(dispatcher, authorized.withPermission(4), command, scope);
            }
            ServerConfig.publish(commandSettings(true, List.of()));
            for (String command : List.of("ss gallery items", "ss ingotgallery list")) {
                assertRefused(dispatcher, ordinary, command, scope);
                assertRefused(dispatcher, admin, command, scope);
                assertRefused(dispatcher, console, command, scope);
            }
            RenderGalleryGenerator.onServerTick();
            checkEquals(
                    floorBefore,
                    helper.getLevel().getBlockState(storageBase.below()),
                    "Refusal changed floor");
            checkEquals(
                    stackBefore,
                    helper.getLevel().getBlockState(storageBase),
                    "Refusal placed a stack");

            ServerConfig.Settings clean = ServerConfig.settings();
            checkEquals(
                    1,
                    execute(dispatcher, admin, "ss deny item add minecraft:stone", scope),
                    "Authorized add");
            checkEquals(
                    commandSettings(true, List.of("minecraft:stone")),
                    ServerConfig.settings(),
                    "Deny command changed the wrong policy fields");
            check(
                    !BlockType.permitsPlayerItemAndNotify(new ItemStack(Items.STONE), player),
                    "Player admission ignored deny");
            check(
                    BlockType.STORAGE_STACK.admits(new ItemStack(Items.STONE), null),
                    "Player-only deny reached automation");
            checkEquals(1, scope.saved.size(), "Authorized add did not save once");
            checkEquals(
                    ServerConfig.settings(),
                    scope.saved.get(0),
                    "Saved policy differs from publication");

            ServerConfig.Settings denied = ServerConfig.settings();
            checkEquals(
                    0,
                    execute(
                            dispatcher,
                            admin,
                            "ss deny item add somestacks:missing_command_test_item",
                            scope),
                    "Unknown item was accepted");
            checkEquals(denied, ServerConfig.settings(), "Unknown item changed policy");
            checkEquals(1, scope.saved.size(), "Unknown item caused a save");
            // Retain 1.20.1 identifier constructors; Forge's warning concerns porting to 1.21.
            @SuppressWarnings("removal")
            ResourceLocation missingItem =
                    new ResourceLocation("somestacks", "missing_command_test_item");
            check(
                    !ServerConfig.isItemDisabled(missingItem),
                    "Unknown item reached admission state");
            checkEquals(
                    1,
                    execute(dispatcher, admin, "ss deny item remove minecraft:stone", scope),
                    "Authorized remove");
            checkEquals(
                    clean,
                    ServerConfig.settings(),
                    "Add/remove did not restore the intended policy");
            check(
                    BlockType.permitsPlayerItemAndNotify(new ItemStack(Items.STONE), player),
                    "Removal retained denial");
            checkEquals(2, scope.saved.size(), "Authorized remove did not save once");
            checkEquals(clean, scope.saved.get(1), "Removal saved the wrong policy");

            int queued = scope.jobs.size();
            checkEquals(
                    1,
                    execute(dispatcher, authorized, "ss gallery items", scope),
                    "Authorized Storage gallery");
            checkEquals(queued + 1, scope.jobs.size(), "Storage command did not enqueue one job");
            checkEquals(
                    stackBefore,
                    helper.getLevel().getBlockState(storageBase),
                    "Gallery built inside command");
            BlockPos barPlayerPos = playerPos.east(4);
            player.setPos(
                    barPlayerPos.getX() + 0.5, barPlayerPos.getY(), barPlayerPos.getZ() + 0.5);
            CommandSourceStack barSource =
                    player.createCommandSourceStack()
                            .withPermission(GALLERY_PERMISSION)
                            .withSuppressedOutput();
            checkEquals(
                    1,
                    execute(dispatcher, barSource, "ss ingotgallery list", scope),
                    "Authorized Bar gallery");
            checkEquals(queued + 2, scope.jobs.size(), "Bar command did not enqueue one job");
            RenderGalleryGenerator.onServerTick();
            check(
                    scope.jobs.isEmpty(),
                    "Small command galleries did not complete within their budget");
            check(
                    helper.getLevel().getBlockEntity(storageBase) instanceof StorageStackBE,
                    "Storage gallery missing");
            checkEquals(
                    1,
                    GameTestScaffold.heldAt(helper, storageBase, Items.STONE),
                    "Storage gallery contents");
            BlockPos barBase = barPlayerPos.east();
            check(
                    helper.getLevel().getBlockEntity(barBase) instanceof BarStackBE,
                    "Bar gallery missing");
            checkEquals(
                    1,
                    GameTestScaffold.heldAt(helper, barBase, Items.IRON_INGOT),
                    "Bar gallery contents");
            check(
                    helper.getLevel()
                            .getBlockState(storageBase.below())
                            .is(Blocks.SMOOTH_SANDSTONE),
                    "Storage floor");
            check(
                    helper.getLevel().getBlockState(barBase.below()).is(Blocks.SMOOTH_SANDSTONE),
                    "Bar floor");
        } catch (ReflectiveOperationException | CommandSyntaxException exception) {
            throw new AssertionError("Command scenario failed", exception);
        }
        helper.succeed();
    }

    /**
     * To reproduce: enable galleries, run /ss deny item add minecraft:stone, then /ss gallery
     * minecraft on a clear site. The items read in id order and stone does not appear. Restore the
     * deny list afterward.
     *
     * @param helper the GameTest helper running this check
     */
    // Common GameTests run on both loaders; Fabric has no ForgeRegistries, so they read
    // the vanilla registry Forge 1.20.1 deprecates.
    @SuppressWarnings("deprecation")
    public static void galleryItemsAreInIdOrderWithoutDeniedItems(GameTestHelper helper) {
        ServerConfig.Settings policy = ServerConfig.settings();
        try {
            ServerConfig.publish(commandSettings(true, List.of("minecraft:stone")));
            List<ResourceLocation> ids =
                    Objects.requireNonNull(
                                    RenderGalleryGenerator.Kind.STORAGE
                                            .showableItems()
                                            .get("minecraft"),
                                    "Gallery has no minecraft namespace")
                            .stream()
                            .map(BuiltInRegistries.ITEM::getKey)
                            .toList();
            check(
                    !ids.contains(BuiltInRegistries.ITEM.getKey(Items.STONE)),
                    "Denied item stayed in the gallery");
            check(
                    ids.contains(BuiltInRegistries.ITEM.getKey(Items.DIRT)),
                    "Allowed item left the gallery");
            List<ResourceLocation> sorted = new ArrayList<>(ids);
            Collections.sort(sorted);
            checkEquals(sorted, ids, "Gallery items out of id order");
        } finally {
            ServerConfig.publish(policy);
        }
        helper.succeed();
    }

    private static ServerConfig.Settings commandSettings(
            boolean galleryEnabled, List<String> disabledItems) {
        return policy(
                ServerConfig.Settings.defaults(),
                Map.of(
                        ServerConfig.Setting.ENABLE_STORAGE_STACK_BLOCK,
                        true,
                        ServerConfig.Setting.ENABLE_BAR_STACK_BLOCK,
                        true,
                        ServerConfig.Setting.DISABLE_MODS,
                        List.of(),
                        ServerConfig.Setting.DISABLE_ITEMS,
                        disabledItems,
                        ServerConfig.Setting.GALLERY_ENABLED,
                        galleryEnabled,
                        ServerConfig.Setting.REQUIRED_PERMISSION_LEVEL,
                        GALLERY_PERMISSION,
                        ServerConfig.Setting.GEN_MODS,
                        List.of("minecraft"),
                        ServerConfig.Setting.GEN_ITEMS,
                        List.of("minecraft:stone")));
    }

    private static void assertRefused(
            CommandDispatcher<CommandSourceStack> dispatcher,
            CommandSourceStack source,
            String command,
            CommandScope scope) {
        ServerConfig.Settings before = ServerConfig.settings();
        int savesBefore = scope.saved.size();
        int jobsBefore = scope.jobs.size();
        try {
            execute(dispatcher, source, command, scope);
            check(false, "Permission gate accepted " + command);
        } catch (CommandSyntaxException expected) {
            // Brigadier excludes command nodes whose source requirements fail.
        }
        checkEquals(before, ServerConfig.settings(), "Refused command changed policy");
        checkEquals(savesBefore, scope.saved.size(), "Refused command saved policy");
        checkEquals(jobsBefore, scope.jobs.size(), "Refused command queued a gallery");
    }

    private static int execute(
            CommandDispatcher<CommandSourceStack> dispatcher,
            CommandSourceStack source,
            String command,
            CommandScope scope)
            throws CommandSyntaxException {
        Set<Object> before = new HashSet<>(scope.jobs);
        try {
            return dispatcher.execute(command, source);
        } finally {
            for (Object job : scope.jobs) {
                if (!before.contains(job)) scope.ownedJobs.add(job);
            }
        }
    }

    /**
     * Saves are recorded in memory, and the world's policy reader and saver are restored on close;
     * only jobs created by this scenario are removed on failure.
     */
    private static final class CommandScope implements AutoCloseable {
        private final ServerConfig.Settings policy = ServerConfig.settings();
        private final Field readerField;
        private final Object reader;
        private final Field saverField;
        private final Object saver;
        private final Field syncClientsField;
        private final Object syncClients;
        private final Deque<Object> jobs;
        private final Set<Object> ownedJobs = new HashSet<>();
        private final List<ServerConfig.Settings> saved = new ArrayList<>();

        @SuppressWarnings("unchecked")
        private CommandScope() throws ReflectiveOperationException {
            readerField = ServerConfig.class.getDeclaredField("reader");
            readerField.setAccessible(true);
            reader = readerField.get(null);
            saverField = ServerConfig.class.getDeclaredField("saver");
            saverField.setAccessible(true);
            saver = saverField.get(null);
            syncClientsField = ServerConfig.class.getDeclaredField("syncClients");
            syncClientsField.setAccessible(true);
            syncClients = syncClientsField.get(null);
            Field jobsField = RenderGalleryGenerator.class.getDeclaredField("jobs");
            jobsField.setAccessible(true);
            jobs = (Deque<Object>) jobsField.get(null);
        }

        @Override
        public void close() throws IllegalAccessException {
            try {
                jobs.removeAll(ownedJobs);
                ServerConfig.publish(policy);
            } finally {
                readerField.set(null, reader);
                saverField.set(null, saver);
                syncClientsField.set(null, syncClients);
            }
        }
    }

    /**
     * Internal gallery plan: enqueue ten ordinary items as one group and iron ingot as another;
     * after 60 ticks assert three Storage blocks, eleven total items, and smooth-sandstone flooring
     * east of the player, with rows extending north. Exact grouping and completion-callback values
     * have no direct command reproduction.
     *
     * <p>Nearest manual check: enable render_gallery.enabled and use a player with the configured
     * gallery permission. Set gen_items with /ss gen item add, then run /ss gallery items on a
     * clear site. Watch construction proceed across ticks according to placements_per_tick and
     * inspect the eastward floor and northward rows.
     *
     * @param helper the GameTest helper running this check
     * @param player a loader fake player, moved onto the test structure, that requests the gallery
     */
    public static void queuedStorageGalleryBuildsFloorRowsAndCompletionTotals(
            GameTestHelper helper, ServerPlayer player) {
        BlockPos playerPos = helper.absolutePos(ORIGIN);
        player.setPos(playerPos.getX() + 0.5, playerPos.getY(), playerPos.getZ() + 0.5);
        List<Item> firstGroup =
                List.of(
                        Items.STONE,
                        Items.DIRT,
                        Items.COBBLESTONE,
                        Items.APPLE,
                        Items.PAPER,
                        Items.STICK,
                        Items.GLASS,
                        Items.SAND,
                        Items.GRAVEL,
                        Items.COAL);
        List<Item> secondGroup = List.of(Items.IRON_INGOT);
        RenderGalleryGenerator.Result[] completed = new RenderGalleryGenerator.Result[1];

        RenderGalleryGenerator.Plan plan =
                RenderGalleryGenerator.enqueue(
                        player,
                        RenderGalleryGenerator.Kind.STORAGE,
                        List.of(firstGroup, secondGroup),
                        result -> completed[0] = result);

        checkEquals(3, plan.expectedStacks(), "Planned stack count");
        checkEquals(11, plan.totalItems(), "Planned item count");

        helper.runAfterDelay(
                60,
                () -> {
                    check(completed[0] != null, "Queued gallery did not complete");
                    checkEquals(3, completed[0].totalStacks(), "Placed stack count");
                    checkEquals(3, completed[0].expectedStacks(), "Completed expected count");
                    checkEquals(11, completed[0].totalItems(), "Completed item count");

                    BlockPos base = playerPos.east();
                    check(
                            helper.getLevel()
                                    .getBlockState(base.below())
                                    .is(Blocks.SMOOTH_SANDSTONE),
                            "Gallery floor was not built");
                    check(
                            helper.getLevel().getBlockEntity(base) instanceof StorageStackBE,
                            "First group first row missing");
                    check(
                            helper.getLevel().getBlockEntity(base.north())
                                    instanceof StorageStackBE,
                            "First group second row missing");
                    check(
                            helper.getLevel().getBlockEntity(base.east(2))
                                    instanceof StorageStackBE,
                            "Second group row missing");
                    helper.succeed();
                });
    }

    /**
     * To reproduce in-game: enable render_gallery.enabled, then with ten ordinary items as one
     * group and one item as another, run a Storage gallery on a clear site. The floor runs one
     * block past each column on every side, diagonals included, so the one-stack column has a 3x3
     * floor while the two-row column beside it has a 3x4 one, and nothing fills the corner north of
     * the short column.
     *
     * <p>The check clears the 5x4 area the floor could cover, queues the gallery with the per-tick
     * budget pinned and drives the gallery tick itself, then counts the floor: 18 blocks, against
     * 20 for a rectangle under the deepest column.
     *
     * @param helper the GameTest helper running this check
     * @param player a loader fake player, moved onto the test structure, that requests the gallery
     */
    public static void galleryFloorFollowsEachColumn(GameTestHelper helper, ServerPlayer player) {
        BlockPos playerPos = helper.absolutePos(ORIGIN);
        BlockPos base = playerPos.east();
        for (int x = -1; x <= 3; x++) {
            for (int z = -2; z <= 1; z++) {
                helper.getLevel()
                        .setBlock(
                                base.offset(x, -1, z),
                                Blocks.AIR.defaultBlockState(),
                                Block.UPDATE_ALL);
            }
        }
        player.setPos(playerPos.getX() + 0.5, playerPos.getY(), playerPos.getZ() + 0.5);
        List<Item> deepGroup =
                List.of(
                        Items.STONE,
                        Items.DIRT,
                        Items.COBBLESTONE,
                        Items.APPLE,
                        Items.PAPER,
                        Items.STICK,
                        Items.GLASS,
                        Items.SAND,
                        Items.GRAVEL,
                        Items.COAL);
        RenderGalleryGenerator.Result[] completed = new RenderGalleryGenerator.Result[1];
        GameTestScaffold.withPolicy(
                Map.of(ServerConfig.Setting.PLACEMENTS_PER_TICK, GALLERY_WORK),
                () -> {
                    RenderGalleryGenerator.Plan plan =
                            RenderGalleryGenerator.enqueue(
                                    player,
                                    RenderGalleryGenerator.Kind.STORAGE,
                                    List.of(deepGroup, List.of(Items.IRON_INGOT)),
                                    result -> completed[0] = result);
                    checkEquals(3, plan.expectedStacks(), "Planned stack count");
                    // 18 floor blocks and 3 stacks take three ticks at this budget; the rest
                    // are spare.
                    for (int tick = 0; tick < 5 && completed[0] == null; tick++) {
                        RenderGalleryGenerator.onServerTick();
                    }
                });
        check(completed[0] != null, "Gallery did not complete");
        int floor = 0;
        for (int x = -1; x <= 3; x++) {
            for (int z = -2; z <= 1; z++) {
                if (helper.getLevel()
                        .getBlockState(base.offset(x, -1, z))
                        .is(Blocks.SMOOTH_SANDSTONE)) {
                    floor++;
                }
            }
        }
        checkEquals(18, floor, "Floor blocks under two columns of different depths");
        check(
                helper.getLevel().getBlockState(base.offset(3, -1, -1)).is(Blocks.SMOOTH_SANDSTONE),
                "Short column's border is missing");
        check(
                helper.getLevel()
                        .getBlockState(base.offset(-1, -1, -2))
                        .is(Blocks.SMOOTH_SANDSTONE),
                "Deep column's border is missing");
        check(
                !helper.getLevel()
                        .getBlockState(base.offset(3, -1, -2))
                        .is(Blocks.SMOOTH_SANDSTONE),
                "Floor reaches past the short column's border");
        helper.succeed();
    }

    /**
     * Gallery construction spends exactly the configured per-tick placement budget, one budget
     * shared by every queued gallery. To reproduce in-game: set {@code
     * render_gallery.placements_per_tick} to 4 and run /ss reload; with one item in gen_items (/ss
     * gen item add), run /ss gallery items on a clear site. The nine-block floor appears four
     * blocks per tick and the stack follows on the third tick. Two galleries sharing one tick's
     * budget have no in-game form, since two commands cannot be issued in one tick.
     *
     * <p>The check queues two one-item galleries eight blocks apart, drives the gallery tick
     * directly five times, and counts floor blocks, stacks, and completions after each: the first
     * gallery's stack shares the third tick with the start of the second gallery's floor, and both
     * finish by the fifth. It runs in its own GameTest batch, so no other gallery shares the queue
     * it ticks.
     *
     * @param helper the GameTest helper running this check
     * @param player a loader fake player that requests both galleries; the check moves it beside
     *     each gallery's base
     */
    public static void queuedStorageGallerySpreadsWorkAcrossTicks(
            GameTestHelper helper, ServerPlayer player) {
        BlockPos playerPos = helper.absolutePos(ORIGIN);
        BlockPos[] bases = {playerPos.east(), playerPos.east(8)};
        RenderGalleryGenerator.Result[] completed = new RenderGalleryGenerator.Result[2];
        int budget = 4;
        GameTestScaffold.withPolicy(
                Map.of(ServerConfig.Setting.PLACEMENTS_PER_TICK, budget),
                () -> {
                    try {
                        for (int job = 0; job < bases.length; job++) {
                            clearGallerySite(helper, bases[job]);
                            player.setPos(
                                    bases[job].getX() - 0.5,
                                    bases[job].getY(),
                                    bases[job].getZ() + 0.5);
                            int index = job;
                            RenderGalleryGenerator.Plan plan =
                                    RenderGalleryGenerator.enqueue(
                                            player,
                                            RenderGalleryGenerator.Kind.STORAGE,
                                            List.of(List.of(Items.STONE)),
                                            result -> completed[index] = result);
                            checkEquals(1, plan.expectedStacks(), "Planned stack count");
                        }
                        for (int tick = 1; tick <= 5; tick++) {
                            RenderGalleryGenerator.onServerTick();
                            for (int job = 0; job < bases.length; job++) {
                                checkGalleryProgress(
                                        helper,
                                        bases[job],
                                        completed[job] != null,
                                        tick * budget - job * GALLERY_WORK,
                                        "gallery " + job + " after tick " + tick);
                            }
                        }
                        for (RenderGalleryGenerator.Result result : completed) {
                            checkEquals(1, result.totalStacks(), "Completed stack count");
                            checkEquals(1, result.totalItems(), "Completed item count");
                        }
                    } finally {
                        // A failed assertion leaves this check's jobs queued; drain them here,
                        // under the pinned budget, so they do not keep building during later tests.
                        for (int tick = 0;
                                tick < 5 && (completed[0] == null || completed[1] == null);
                                tick++) {
                            RenderGalleryGenerator.onServerTick();
                        }
                    }
                });
        helper.succeed();
    }

    /**
     * Checks a one-item Storage gallery at {@code base} after {@code budgetSpent} placements were
     * available to it: its 3x3 floor fills one block per placement, then its stack takes one more
     * placement, which completes it.
     */
    private static void checkGalleryProgress(
            GameTestHelper helper,
            BlockPos base,
            boolean completed,
            int budgetSpent,
            String context) {
        int work = Math.max(0, Math.min(GALLERY_WORK, budgetSpent));
        int floor = 0;
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (helper.getLevel()
                        .getBlockState(base.offset(x, -1, z))
                        .is(Blocks.SMOOTH_SANDSTONE)) {
                    floor++;
                }
            }
        }
        checkEquals(Math.min(GALLERY_FLOOR, work), floor, "Floor count of " + context);
        checkEquals(
                work == GALLERY_WORK,
                helper.getLevel().getBlockEntity(base) instanceof StorageStackBE,
                "Stack of " + context);
        checkEquals(work == GALLERY_WORK, completed, "Completion of " + context);
    }

    /** Clears the stack position at {@code base} and the 3x3 floor beneath it. */
    private static void clearGallerySite(GameTestHelper helper, BlockPos base) {
        helper.getLevel().setBlock(base, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                helper.getLevel()
                        .setBlock(
                                base.offset(x, -1, z),
                                Blocks.AIR.defaultBlockState(),
                                Block.UPDATE_ALL);
            }
        }
    }
}
