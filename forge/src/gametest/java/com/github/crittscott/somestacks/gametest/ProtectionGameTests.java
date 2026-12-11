package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.server.ForgeEditAuthority;
import com.github.crittscott.somestacks.server.ServerGestureState;
import com.github.crittscott.somestacks.server.WorldEdits;
import com.github.crittscott.somestacks.util.StackMode;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.gametest.GameTestHolder;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The rules that keep a gesture from writing where it should not: build height, entity obstruction,
 * loader-native interaction denial, and world protection.
 *
 * <p>These fire the Forge events themselves, so they cover the order a consult and the commit that
 * follows must agree on.
 */
@GameTestHolder(SomeStacksCommon.MODID)
public final class ProtectionGameTests {
    private ProtectionGameTests() {}

    /**
     * See {@link
     * ProtectionChecks#adventureModeRefusesRotationAndPermanenceButNotDepositOrExtraction}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void adventureModeRefusesRotationAndPermanenceButNotDepositOrExtraction(
            GameTestHelper helper) {
        ProtectionChecks.adventureModeRefusesRotationAndPermanenceButNotDepositOrExtraction(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ProtectionChecks#adventureExtractionKeepsEmptyBlock}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void adventureExtractionKeepsEmptyBlock(GameTestHelper helper) {
        ProtectionChecks.adventureExtractionKeepsEmptyBlock(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ProtectionChecks#automationUsesSharedIdentity}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void automationUsesSharedIdentity(GameTestHelper helper) {
        ProtectionChecks.automationUsesSharedIdentity(helper);
    }

    /**
     * No in-game reproduction applies: a protection listener may message the Forge automation actor
     * even though it has no client connection, and that message must be discarded safely.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void automationActorDiscardsClientMessages(GameTestHelper helper) {
        ForgeEditAuthority authority = new ForgeEditAuthority();
        ServerPlayer actor = authority.automationActor(helper.getLevel());
        actor.sendSystemMessage(Component.literal("ignored system message"));
        actor.displayClientMessage(Component.literal("ignored client message"), true);
        authority.clear();
        helper.succeed();
    }

    /**
     * See {@link ProtectionChecks#checkedPlacementPlacesInBoundsAndRejectsOutsideBuildHeight}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void checkedPlacementPlacesInBoundsAndRejectsOutsideBuildHeight(
            GameTestHelper helper) {
        ProtectionChecks.checkedPlacementPlacesInBoundsAndRejectsOutsideBuildHeight(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ProtectionChecks#checkedPlacementRejectsAnObstructingEntity}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void checkedPlacementRejectsAnObstructingEntity(GameTestHelper helper) {
        ProtectionChecks.checkedPlacementRejectsAnObstructingEntity(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ProtectionChecks#creativeDepositFillsTheStackWithoutSpendingTheHand}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void creativeDepositFillsTheStackWithoutSpendingTheHand(GameTestHelper helper) {
        ProtectionChecks.creativeDepositFillsTheStackWithoutSpendingTheHand(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    // Mod-driven removal under protection
    //
    // An unattended settle has no player actor, so it uses the level's automation player exactly
    // as growth does. A refusal must leave the block and the run model in step.

    /**
     * See {@link ProtectionChecks#settleKeepsAnEmptyTopBlockWhoseRemovalIsRefused}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void settleKeepsAnEmptyTopBlockWhoseRemovalIsRefused(GameTestHelper helper) {
        ProtectionChecks.settleKeepsAnEmptyTopBlockWhoseRemovalIsRefused(
                helper, ProtectionGameTests::observeRemoval);
    }

    /**
     * See {@link ProtectionChecks#playerExtractionUsesPlayerForCleanup}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void playerExtractionUsesPlayerForCleanup(GameTestHelper helper) {
        ProtectionChecks.playerExtractionUsesPlayerForCleanup(
                helper,
                ForgeGameTestSupport.playerFactory(helper),
                ProtectionGameTests::observeRemoval);
    }

    /**
     * See {@link ProtectionChecks#playerStorageSettlementUsesPlayerForCleanup}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE, timeoutTicks = 20)
    public static void playerStorageSettlementUsesPlayerForCleanup(GameTestHelper helper) {
        ProtectionChecks.playerStorageSettlementUsesPlayerForCleanup(
                helper,
                ForgeGameTestSupport.playerFactory(helper),
                ProtectionGameTests::observeRemoval);
    }

    // Waterlogging

    /**
     * See {@link ProtectionChecks#placementIntoWaterKeepsTheWater}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void placementIntoWaterKeepsTheWater(GameTestHelper helper) {
        ProtectionChecks.placementIntoWaterKeepsTheWater(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * Neighbor deposits consult protection at the destination and honor cancellation or either use
     * denial. To reproduce in-game: hold the modifier and click the support beneath an empty
     * Singles cell; it fills when allowed and preserves the held item when a claim denies use.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void adjacentStackConsultsDestinationProtection(GameTestHelper helper) {
        ServerPlayer player = ForgeGameTestSupport.fakePlayer(helper.getLevel());
        BlockPos target = helper.absolutePos(ORIGIN);
        AtomicInteger clicks = new AtomicInteger();
        AtomicInteger denial = new AtomicInteger();
        Consumer<PlayerInteractEvent.RightClickBlock> observe =
                event -> {
                    // Events from the live test level are told apart by identity.
                    @SuppressWarnings("ReferenceEquality")
                    boolean testLevel = event.getLevel() == helper.getLevel();
                    if (!testLevel || !event.getPos().equals(target)) return;
                    clicks.incrementAndGet();
                    check(
                            WorldEdits.isConsultingAdjacent(),
                            "Destination consultation lacks its gesture guard");
                    switch (denial.get()) {
                        case 1 -> event.setCanceled(true);
                        case 2 -> event.setUseBlock(Event.Result.DENY);
                        case 3 -> event.setUseItem(Event.Result.DENY);
                        default -> {}
                    }
                };
        MinecraftForge.EVENT_BUS.addListener(observe);
        try {
            check(WorldEdits.mayUseAdjacent(player, target), "Allowed destination was refused");
            checkEquals(1, clicks.get(), "Destination consultation count");
            helper.getLevel().removeBlock(target, false);
            ProtectionChecks.checkAdjacentAndDirectDeposits(
                    helper, ForgeGameTestSupport.playerFactory(helper), true);
            for (int reason = 1; reason <= 3; reason++) {
                denial.set(reason);
                check(!WorldEdits.mayUseAdjacent(player, target), "Destination denial was ignored");
                helper.getLevel().removeBlock(target, false);
                ProtectionChecks.checkAdjacentAndDirectDeposits(
                        helper, ForgeGameTestSupport.playerFactory(helper), false);
            }
            check(!WorldEdits.isConsultingAdjacent(), "Destination consultation guard leaked");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(observe);
        }
        helper.succeed();
    }

    /**
     * See {@link ProtectionChecks#adjacentDepositsFillGroundedCells}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void adjacentDepositsFillGroundedCells(GameTestHelper helper) {
        ProtectionChecks.adjacentDepositsFillGroundedCells(
                helper, ForgeGameTestSupport.playerFactory(helper));
        helper.succeed();
    }

    /**
     * See {@link ProtectionChecks#placementPublicationAnswersToVeto}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE, timeoutTicks = 30)
    public static void placementPublicationAnswersToVeto(GameTestHelper helper) {
        ProtectionChecks.placementPublicationAnswersToVeto(
                helper,
                ForgeGameTestSupport.playerFactory(helper),
                ProtectionGameTests::vetoPlacement);
    }

    /**
     * See {@link ProtectionChecks#playerPlacementAndGrowthAnswerToLoaderVeto}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void playerPlacementAndGrowthAnswerToLoaderVeto(GameTestHelper helper) {
        ProtectionChecks.playerPlacementAndGrowthAnswerToLoaderVeto(
                helper,
                ForgeGameTestSupport.playerFactory(helper),
                ProtectionGameTests::vetoPlacement);
    }

    /**
     * See {@link ProtectionChecks#playerBarExtractionUsesPlayerForCleanup}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void playerBarExtractionUsesPlayerForCleanup(GameTestHelper helper) {
        ProtectionChecks.playerBarExtractionUsesPlayerForCleanup(
                helper,
                ForgeGameTestSupport.playerFactory(helper),
                ProtectionGameTests::observeRemoval);
    }

    /**
     * See {@link ProtectionChecks#mixedStorageSettlementUsesAutomationForCleanup}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void mixedStorageSettlementUsesAutomationForCleanup(GameTestHelper helper) {
        ProtectionChecks.mixedStorageSettlementUsesAutomationForCleanup(
                helper,
                ForgeGameTestSupport.playerFactory(helper),
                ForgeGameTestSupport::automation,
                ProtectionGameTests::observeRemoval);
    }

    /**
     * See {@link ProtectionChecks#breakingAStackChargesItsCleanupToTheBreaker}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void breakingAStackChargesItsCleanupToTheBreaker(GameTestHelper helper) {
        ProtectionChecks.breakingAStackChargesItsCleanupToTheBreaker(
                helper,
                ForgeGameTestSupport.playerFactory(helper),
                ProtectionGameTests::observeRemoval);
    }

    /** Denies block use at {@code pos} from a default-priority listener, as a claim mod does. */
    private static Runnable denyBlockUse(ServerLevel level, BlockPos pos) {
        Consumer<PlayerInteractEvent.RightClickBlock> listener =
                event -> {
                    // Events from the live test level are told apart by identity.
                    @SuppressWarnings("ReferenceEquality")
                    boolean testLevel = event.getLevel() == level;
                    if (testLevel && event.getPos().equals(pos)) {
                        event.setUseBlock(Event.Result.DENY);
                    }
                };
        MinecraftForge.EVENT_BUS.addListener(listener);
        return () -> MinecraftForge.EVENT_BUS.unregister(listener);
    }

    /** Cancels Forge's place event at {@code pos}, as a claim mod refusing placement there does. */
    private static Runnable vetoPlacement(ServerLevel level, BlockPos pos) {
        // The listener matches the fixture's own live level object, so identity is the meaning.
        @SuppressWarnings("ReferenceEquality")
        Consumer<BlockEvent.EntityPlaceEvent> listener =
                event -> {
                    if (event.getLevel() == level && event.getPos().equals(pos)) {
                        event.setCanceled(true);
                    }
                };
        MinecraftForge.EVENT_BUS.addListener(listener);
        return () -> MinecraftForge.EVENT_BUS.unregister(listener);
    }

    private static Runnable observeRemoval(
            ServerLevel level, BlockPos pos, Consumer<Player> observed, Predicate<Player> allowed) {
        Consumer<BlockEvent.BreakEvent> listener =
                event -> {
                    // Events from the live test level are told apart by identity.
                    @SuppressWarnings("ReferenceEquality")
                    boolean testLevel = event.getLevel() == level;
                    if (testLevel && event.getPos().equals(pos)) {
                        observed.accept(event.getPlayer());
                        if (!allowed.test(event.getPlayer())) {
                            event.setCanceled(true);
                        }
                    }
                };
        MinecraftForge.EVENT_BUS.addListener(listener);
        return () -> MinecraftForge.EVENT_BUS.unregister(listener);
    }

    /**
     * A placement the Forge place event refuses leaves the world as it was and notifies no
     * neighbor; an allowed one notifies neighbors only after the event accepted it.
     *
     * <p>To reproduce in-game: put an observer facing the spot above a stone block. Where a
     * protection mod refuses placement there, select Storage and modifier-click the top of the
     * stone holding dirt: no stack appears and the observer does not pulse. Where placement is
     * allowed, the same click places the stack.
     *
     * <p>Internally it places an empty Storage Stack into air through {@code
     * WorldEdits.placeChecked} under an {@code EntityPlaceEvent} listener that cancels it, and
     * asserts that no neighbor notification is posted before or after the refusal, the air is
     * restored, and no snapshot capture state is left behind; with the listener allowing it, the
     * placement notifies neighbors only after the event accepted it.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void stackPlacementNotifiesNeighborsOnlyOnceAccepted(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(ORIGIN);
        BlockState stack = CommonRegistry.storageStackBlock().defaultBlockState();
        int[] neighbors = {0};
        boolean[] deny = {true};
        // The listeners match the fixture's own live level object, so identity is the meaning.
        @SuppressWarnings("ReferenceEquality")
        Consumer<BlockEvent.NeighborNotifyEvent> observe =
                event -> {
                    if (event.getLevel() == level && event.getPos().equals(target)) {
                        neighbors[0]++;
                    }
                };
        @SuppressWarnings("ReferenceEquality")
        Consumer<BlockEvent.EntityPlaceEvent> placement =
                event -> {
                    if (event.getLevel() == level && event.getPos().equals(target)) {
                        checkEquals(0, neighbors[0], "Placement published before acceptance");
                        if (deny[0]) {
                            event.setCanceled(true);
                        }
                    }
                };
        MinecraftForge.EVENT_BUS.addListener(observe);
        MinecraftForge.EVENT_BUS.addListener(placement);
        try {
            ServerPlayer player = ForgeGameTestSupport.fakePlayer(level);
            check(level.getBlockState(target).isAir(), "Fixture target is not air");
            check(
                    !WorldEdits.placeChecked(
                            player, level, target, stack, Direction.DOWN, Shapes.block()),
                    "Denied placement accepted");
            check(level.getBlockState(target).isAir(), "Denied placement left a block");
            checkEquals(0, neighbors[0], "Denied placement notified neighbors");
            check(
                    !level.captureBlockSnapshots
                            && !level.restoringBlockSnapshots
                            && level.capturedBlockSnapshots.isEmpty(),
                    "Snapshot state leaked");
            deny[0] = false;
            check(
                    WorldEdits.placeChecked(
                            player, level, target, stack, Direction.DOWN, Shapes.block()),
                    "Accepted placement rejected");
            check(neighbors[0] > 0, "Accepted placement never notified neighbors");
            helper.assertBlockPresent(CommonRegistry.storageStackBlock(), ORIGIN);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(observe);
            MinecraftForge.EVENT_BUS.unregister(placement);
        }
        helper.succeed();
    }

    /**
     * The Forge place event names the block a stack is placed against, so a protection or logging
     * mod judging the support sees the clicked block.
     *
     * <p>To reproduce in-game with a mod that logs the block each placement is against: select
     * Storage and modifier-click the top of a stone block holding dirt; the new stack's entry names
     * the stone. Then modifier-click a Storage Stack filled with full stacks of stone, holding
     * dirt; the pile grows a block and that entry names the Storage Stack below it.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void placeEventNamesTheBlockPlacedAgainst(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos support = helper.absolutePos(ORIGIN);
        BlockPos placed = support.above();
        level.setBlock(support, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        StorageStackBE pile = GameTestScaffold.placeStorage(helper, ORIGIN.east(3));
        GameTestScaffold.fill(pile, Items.STONE);
        BlockPos grown = pile.getBlockPos().above();
        Map<BlockPos, BlockState> against = new HashMap<>();
        // The listener matches the fixture's own live level object, so identity is the meaning.
        @SuppressWarnings("ReferenceEquality")
        Consumer<BlockEvent.EntityPlaceEvent> listener =
                event -> {
                    if (event.getLevel() == level) {
                        against.put(event.getPos().immutable(), event.getPlacedAgainst());
                    }
                };
        ServerPlayer player =
                ForgeGameTestSupport.playerFactory(helper).apply(new ItemStack(Items.DIRT, 2));
        ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
        MinecraftForge.EVENT_BUS.addListener(listener);
        try {
            GameTestScaffold.withPolicy(
                    Map.of(
                            ServerConfig.Setting.MAX_PILE_HEIGHT,
                            2,
                            ServerConfig.Setting.ENABLE_STORAGE_STACK_BLOCK,
                            true),
                    () -> {
                        InteractionChecks.use(
                                player, InteractionChecks.aimDown(player, support, 0.5, 0.5));
                        check(
                                level.getBlockState(placed).is(CommonRegistry.storageStackBlock()),
                                "Gesture placement was refused");
                        BlockState placedAgainst = against.get(placed);
                        check(
                                placedAgainst != null && placedAgainst.is(Blocks.STONE),
                                "Gesture placement was against " + placedAgainst);
                        player.setItemInHand(
                                InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT, 2));
                        InteractionChecks.use(
                                player,
                                InteractionChecks.aimDown(player, pile.getBlockPos(), 0.5, 0.5));
                        check(
                                level.getBlockState(grown).is(CommonRegistry.storageStackBlock()),
                                "Deposit growth was refused");
                        BlockState grownAgainst = against.get(grown);
                        check(
                                grownAgainst != null
                                        && grownAgainst.is(CommonRegistry.storageStackBlock()),
                                "Deposit growth was against " + grownAgainst);
                    });
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    // Growth under protection
    //
    // A capability insertion aimed at a slot past what the run holds is the one that grows it, and
    // it checks the position above the run before promising the caller anything, so a simulation
    // and the commit that follows agree about a position growth cannot have. The three tests below
    // stage that with the world border. Spawn protection, the other half of the same predicate,
    // cannot be staged here: it is implemented on DedicatedServer, and the server running these
    // tests is not one.

    /**
     * See {@link ProtectionChecks#storageGrowthAnswersToProtectionInSimulationAndCommit}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void storageGrowthAnswersToProtectionInSimulationAndCommit(
            GameTestHelper helper) {
        ProtectionChecks.storageGrowthAnswersToProtectionInSimulationAndCommit(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * See {@link ProtectionChecks#singlesGrowthAnswersToProtectionInSimulationAndCommit}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void singlesGrowthAnswersToProtectionInSimulationAndCommit(
            GameTestHelper helper) {
        ProtectionChecks.singlesGrowthAnswersToProtectionInSimulationAndCommit(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * See {@link ProtectionChecks#barGrowthAnswersToProtectionInSimulationAndCommit}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void barGrowthAnswersToProtectionInSimulationAndCommit(GameTestHelper helper) {
        ProtectionChecks.barGrowthAnswersToProtectionInSimulationAndCommit(
                helper, ForgeGameTestSupport::automation);
    }

    // Growth through entities

    /**
     * See {@link ProtectionChecks#storageGrowthRejectsAnObstructingEntityInSimulationAndCommit}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void storageGrowthRejectsAnObstructingEntityInSimulationAndCommit(
            GameTestHelper helper) {
        ProtectionChecks.storageGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * See {@link ProtectionChecks#singlesGrowthRejectsAnObstructingEntityInSimulationAndCommit}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void singlesGrowthRejectsAnObstructingEntityInSimulationAndCommit(
            GameTestHelper helper) {
        ProtectionChecks.singlesGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * See {@link ProtectionChecks#barGrowthRejectsAnObstructingEntityInSimulationAndCommit}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void barGrowthRejectsAnObstructingEntityInSimulationAndCommit(
            GameTestHelper helper) {
        ProtectionChecks.barGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * See {@link InteractionChecks#deniedCleanupEmitsOnlyBlockChange}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void deniedCleanupEmitsOnlyBlockChange(GameTestHelper helper) {
        InteractionChecks.deniedCleanupEmitsOnlyBlockChange(
                helper,
                ForgeGameTestSupport.playerFactory(helper),
                ProtectionGameTests::observeRemoval);
    }

    /**
     * See {@link ProtectionChecks#placementReplacesClickedVegetation}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void placementReplacesClickedVegetation(GameTestHelper helper) {
        ProtectionChecks.placementReplacesClickedVegetation(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ProtectionChecks#refusedRemovalStillLetsTheBarsAboveComeDown}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void refusedRemovalStillLetsTheBarsAboveComeDown(GameTestHelper helper) {
        ProtectionChecks.refusedRemovalStillLetsTheBarsAboveComeDown(
                helper,
                ForgeGameTestSupport.playerFactory(helper),
                ProtectionGameTests::observeRemoval);
    }

    /**
     * See {@link InteractionChecks#blockUseDenialFreezesStackGestures}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void blockUseDenialFreezesStackGestures(GameTestHelper helper) {
        InteractionChecks.blockUseDenialFreezesStackGestures(
                helper,
                ForgeGameTestSupport.playerFactory(helper),
                ProtectionGameTests::denyBlockUse);
    }
}
