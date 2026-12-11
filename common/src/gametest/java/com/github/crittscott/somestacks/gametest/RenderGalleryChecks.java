package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;

import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.command.RenderGalleryGenerator;
import com.github.crittscott.somestacks.command.SsCommand;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

import javax.annotation.Nullable;

/**
 * The render-gallery world builder: that a queued gallery lays out its floor and rows as described
 * and reports the totals it finished with, spread across ticks by the configured placement limit.
 */
public final class RenderGalleryChecks {
    private RenderGalleryChecks() {}

    /**
     * A queued Storage gallery builds its sandstone floor, one column per item group, and reports
     * planned and completed totals. To reproduce in-game: enable galleries and run an {@code /ss
     * gallery} form containing multiple groups. The rows begin east of the player on a sandstone
     * floor and the completion message reports the placed stacks and items.
     *
     * @param helper the GameTest helper running this test
     * @param player the player requesting the gallery; the check moves it to the test structure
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
     * Gallery placement obeys the configured per-tick budget. To reproduce in-game: lower {@code
     * render_gallery.placements_per_tick} and request a large Storage gallery. Construction visibly
     * progresses across multiple ticks rather than completing in one server tick. The automated
     * check uses two isolated jobs and a budget of four, including both phase boundaries.
     *
     * @param helper the GameTest helper running this test
     * @param player the player requesting the galleries; the check moves it beside each gallery's
     *     base
     */
    public static void queuedStorageGallerySpreadsWorkAcrossTicks(
            GameTestHelper helper, ServerPlayer player) {
        ServerConfig.Settings original = ServerConfig.settings();
        BlockPos playerPos = helper.absolutePos(ORIGIN);
        BlockPos[] bases = {playerPos.east(), playerPos.east(8)};
        RenderGalleryGenerator.Result[] completed = new RenderGalleryGenerator.Result[2];
        try {
            ServerConfig.apply(
                    GameTestScaffold.policy(
                            original, Map.of(ServerConfig.Setting.PLACEMENTS_PER_TICK, 4)));
            for (int job = 0; job < bases.length; job++) {
                int index = job;
                enqueueOneStoneGallery(
                        helper, player, bases[job], result -> completed[index] = result);
            }

            // Each job has nine floor positions followed by one stack. Tick three crosses
            // both the floor/stack boundary and the job boundary, sharing the same budget.
            for (int tick = 1; tick <= 5; tick++) {
                RenderGalleryGenerator.onServerTick();
                for (int job = 0; job < bases.length; job++) {
                    checkJobProgress(helper, bases[job], completed[job] != null, job, tick);
                }
            }
            for (RenderGalleryGenerator.Result result : completed) {
                checkEquals(1, result.totalStacks(), "Completed stack count");
                checkEquals(1, result.totalItems(), "Completed item count");
            }
        } finally {
            // This test runs in its own GameTest batch. Drain only its jobs even if an assertion
            // fails.
            try {
                for (int tick = 0;
                        tick < 5 && (completed[0] == null || completed[1] == null);
                        tick++) {
                    RenderGalleryGenerator.onServerTick();
                }
            } finally {
                ServerConfig.apply(original);
            }
        }
        helper.succeed();
    }

    /**
     * Clears the floor and stack positions of a one-stack gallery at {@code base} and queues a
     * Storage gallery of one stone there, with the player beside it.
     */
    private static void enqueueOneStoneGallery(
            GameTestHelper helper,
            ServerPlayer player,
            BlockPos base,
            Consumer<RenderGalleryGenerator.Result> onComplete) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                helper.getLevel()
                        .setBlock(
                                base.offset(x, -1, z),
                                Blocks.AIR.defaultBlockState(),
                                Block.UPDATE_ALL);
            }
        }
        helper.getLevel().setBlock(base, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        player.setPos(base.getX() - 0.5, base.getY(), base.getZ() + 0.5);
        RenderGalleryGenerator.Plan plan =
                RenderGalleryGenerator.enqueue(
                        player,
                        RenderGalleryGenerator.Kind.STORAGE,
                        List.of(List.of(Items.STONE)),
                        onComplete);
        checkEquals(1, plan.expectedStacks(), "Planned stack count");
    }

    /**
     * Checks how far gallery job {@code job}, based at {@code base}, has got after {@code tick}
     * ticks of four placements each, spent on the jobs in order: its nine floor positions first,
     * then its stack, and completion with the stack.
     */
    private static void checkJobProgress(
            GameTestHelper helper, BlockPos base, boolean completed, int job, int tick) {
        int jobWork = Math.max(0, Math.min(10, tick * 4 - job * 10));
        int floorCount = 0;
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (helper.getLevel()
                        .getBlockState(base.offset(x, -1, z))
                        .is(Blocks.SMOOTH_SANDSTONE)) floorCount++;
            }
        }
        checkEquals(Math.min(9, jobWork), floorCount, "Floor count after tick " + tick);
        checkEquals(
                jobWork == 10,
                helper.getLevel().getBlockEntity(base) instanceof StorageStackBE,
                "Stack placement after tick " + tick);
        checkEquals(jobWork == 10, completed, "Completion after tick " + tick);
    }

    /**
     * A Bar gallery lays out rows and fills each block up to its capacity before starting the next.
     * To reproduce in-game: enable galleries and run {@code /ss ingotgallery} for more than one
     * block's worth of one ingot. The first row is full and the next holds the remainder.
     *
     * @param helper the GameTest helper running this test
     * @param player the player requesting the gallery; the check moves it to the test structure
     */
    public static void queuedBarGalleryBuildsRowsAndFillsBars(
            GameTestHelper helper, ServerPlayer player) {
        BlockPos playerPos = helper.absolutePos(ORIGIN);
        player.setPos(playerPos.getX() + 0.5, playerPos.getY(), playerPos.getZ() + 0.5);
        Item barItem = GameTestScaffold.firstBarItem();
        RenderGalleryGenerator.Result[] completed = new RenderGalleryGenerator.Result[1];

        RenderGalleryGenerator.Plan plan =
                RenderGalleryGenerator.enqueue(
                        player,
                        RenderGalleryGenerator.Kind.BAR,
                        List.of(Collections.nCopies(9, barItem)),
                        result -> completed[0] = result);
        checkEquals(2, plan.expectedStacks(), "Planned Bar stack count");
        checkEquals(9, plan.totalItems(), "Planned Bar item count");

        helper.runAfterDelay(
                60,
                () -> {
                    check(completed[0] != null, "Queued Bar gallery did not complete");
                    checkEquals(2, completed[0].totalStacks(), "Placed Bar stack count");
                    checkEquals(9, completed[0].totalItems(), "Completed Bar item count");

                    BlockPos base = playerPos.east();
                    check(
                            helper.getLevel().getBlockEntity(base) instanceof BarStackBE,
                            "First Bar gallery row missing");
                    check(
                            helper.getLevel().getBlockEntity(base.north()) instanceof BarStackBE,
                            "Second Bar gallery row missing");
                    BarStackBE first =
                            (BarStackBE)
                                    Objects.requireNonNull(
                                            helper.getLevel().getBlockEntity(base),
                                            "First Bar gallery row missing");
                    BarStackBE second =
                            (BarStackBE)
                                    Objects.requireNonNull(
                                            helper.getLevel().getBlockEntity(base.north()),
                                            "Second Bar gallery row missing");
                    checkEquals(
                            8,
                            GameTestScaffold.count(first.getItems(), barItem),
                            "First Bar gallery row contents");
                    checkEquals(
                            1,
                            GameTestScaffold.count(second.getItems(), barItem),
                            "Second Bar gallery row contents");
                    helper.succeed();
                });
    }

    /**
     * The gallery and dump forms choose namespaces by one rule that ignores the case of a named
     * namespace and reports skipped list entries by reason. To reproduce in-game: enable galleries
     * and, as an operator, run {@code /ss gallery Minecraft} and {@code /ss write Minecraft}; both
     * act on the minecraft namespace. Run {@code /ss gen mod add examplemod}, {@code /ss gen mod
     * add minecraft}, and {@code /ss deny mod add minecraft}, then {@code /ss gallery list}: it
     * fails, counting one disabled and one unusable namespace, and {@code /ss gallery Minecraft}
     * says the mod is disabled.
     *
     * @param helper the GameTest helper running this test
     */
    public static void namespaceSelectionIgnoresCaseAndReportsSkips(GameTestHelper helper) {
        RenderGalleryGenerator.Kind kind = RenderGalleryGenerator.Kind.STORAGE;
        Set<String> available = Set.of("minecraft", "othermod");

        SsCommand.NamespaceSelection named =
                SsCommand.selectNamespaces(
                        SsCommand.NamespaceForm.NAMED,
                        "Minecraft",
                        kind,
                        available,
                        List.of(),
                        namespace -> false);
        checkEquals(List.of("minecraft"), named.chosen(), "Named namespace in another case");
        check(named.failure() == null, "A usable named namespace failed");

        SsCommand.NamespaceSelection list =
                SsCommand.selectNamespaces(
                        SsCommand.NamespaceForm.LIST,
                        "",
                        kind,
                        available,
                        List.of("othermod", "examplemod", "minecraft"),
                        "minecraft"::equals);
        checkEquals(List.of("othermod"), list.chosen(), "Chosen gen list entries");
        checkEquals(List.of("minecraft"), list.disabled(), "Disabled gen list entries");
        checkEquals(List.of("examplemod"), list.unusable(), "Unusable gen list entries");

        SsCommand.NamespaceSelection nothingUsable =
                SsCommand.selectNamespaces(
                        SsCommand.NamespaceForm.LIST,
                        "",
                        kind,
                        available,
                        List.of("examplemod", "minecraft"),
                        "minecraft"::equals);
        checkEquals(
                kind.genModsUnusableKey(),
                failureKey(nothingUsable.failure()),
                "Gen list with nothing usable");

        SsCommand.NamespaceSelection denied =
                SsCommand.selectNamespaces(
                        SsCommand.NamespaceForm.NAMED,
                        "MINECRAFT",
                        kind,
                        available,
                        List.of(),
                        "minecraft"::equals);
        checkEquals(
                SsCommand.MOD_DISABLED, failureKey(denied.failure()), "Disabled named namespace");

        SsCommand.NamespaceSelection all =
                SsCommand.selectNamespaces(
                        SsCommand.NamespaceForm.ALL,
                        "",
                        kind,
                        available,
                        List.of(),
                        namespace -> true);
        checkEquals(
                SsCommand.ALL_MODS_DISABLED, failureKey(all.failure()), "Every namespace disabled");
        helper.succeed();
    }

    /**
     * Every gallery sentence the gallery commands can send is in the language file, for each kind,
     * phase and subject. To reproduce in-game: enable galleries and, as an operator, run {@code /ss
     * gallery minecraft}, {@code /ss gallery all}, {@code /ss gallery items} with a gen item list,
     * {@code /ss ingotgallery minecraft} and {@code /ss ingotgallery all}, then {@code /ss gallery
     * examplemod} and {@code /ss gallery list} with only {@code examplemod} in the gen mod list,
     * and the same two for {@code /ss ingotgallery}. Every building, finished and skip report is a
     * sentence, never a raw key such as {@code somestacks.command.gallery.bar.building.mods}.
     *
     * @param helper the GameTest helper running this test
     */
    public static void galleryMessagesExistInLanguageFile(GameTestHelper helper) {
        Set<String> language = ConfigurationChecks.languageKeys();
        List<String> keys = new ArrayList<>();
        for (RenderGalleryGenerator.Kind kind : RenderGalleryGenerator.Kind.values()) {
            keys.add(kind.genModsUnusableKey());
            keys.add(kind.skippedUnusableModsKey());
            keys.add(kind.unusableModKey());
            // The subjects SsCommand names a gallery by: one namespace, several, and the gen item
            // list, which only the Storage gallery's items form builds from.
            List<String> subjects =
                    kind == RenderGalleryGenerator.Kind.STORAGE
                            ? List.of("mod", "mods", "list")
                            : List.of("mod", "mods");
            for (RenderGalleryGenerator.Phase phase : RenderGalleryGenerator.Phase.values()) {
                for (String subject : subjects) {
                    keys.add(kind.messageKey(phase, subject));
                }
            }
        }
        checkEquals(
                List.of(),
                keys.stream().filter(key -> !language.contains(key)).toList(),
                "Gallery message keys missing from en_us.json");
        helper.succeed();
    }

    @Nullable
    private static String failureKey(@Nullable Component failure) {
        return failure != null && failure.getContents() instanceof TranslatableContents contents
                ? contents.getKey()
                : null;
    }
}
