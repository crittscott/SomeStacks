package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.server.ServerGestureState;
import com.github.crittscott.somestacks.server.WorldEdits;
import com.github.crittscott.somestacks.util.StackMode;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The rules that keep a gesture from writing where it should not: build height, entity obstruction,
 * and native placement and interaction protection.
 *
 * <p>These fire the Forge events themselves, so they cover the order a consult and the commit that
 * follows must agree on.
 */
@GameTestHolder(SomeStacksCommon.MODID)
@PrefixGameTestTemplate(false)
public final class ProtectionGameTests {
    private ProtectionGameTests() {}

    /**
     * Loader entry point for {@link WorldEditChecks#placementGrowthAndCleanupNotify}; see that
     * method for the scenario and manual check.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void placementGrowthAndCleanupNotify(GameTestHelper helper) {
        WorldEditChecks.placementGrowthAndCleanupNotify(
                helper,
                FakePlayerFactory.getMinecraft(helper.getLevel()),
                ForgeGameTestSupport::click);
    }

    /**
     * Loader entry point for {@link WorldEditChecks#automationUsesSharedIdentity}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void automationUsesSharedIdentity(GameTestHelper helper) {
        WorldEditChecks.automationUsesSharedIdentity(helper);
    }

    /**
     * Loader entry point for {@link WorldEditChecks#cleanupOfWaterloggedStackKeepsTheWater}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void cleanupOfWaterloggedStackKeepsTheWater(GameTestHelper helper) {
        WorldEditChecks.cleanupOfWaterloggedStackKeepsTheWater(helper);
    }

    /**
     * Loader entry point for {@link WorldEditChecks#playerCausedCleanupCarriesThePlayer}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void playerCausedCleanupCarriesThePlayer(GameTestHelper helper) {
        WorldEditChecks.playerCausedCleanupCarriesThePlayer(
                helper, FakePlayerFactory.getMinecraft(helper.getLevel()));
    }

    /**
     * Loader entry point for {@link WorldEditChecks#breakingAStackChargesItsCleanupToTheBreaker}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void breakingAStackChargesItsCleanupToTheBreaker(GameTestHelper helper) {
        WorldEditChecks.breakingAStackChargesItsCleanupToTheBreaker(
                helper, FakePlayerFactory.getMinecraft(helper.getLevel()));
    }

    /**
     * Loader entry point for {@link
     * WorldEditChecks#checkedPlacementPlacesInBoundsAndRejectsOutsideBuildHeight}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void checkedPlacementPlacesInBoundsAndRejectsOutsideBuildHeight(
            GameTestHelper helper) {
        WorldEditChecks.checkedPlacementPlacesInBoundsAndRejectsOutsideBuildHeight(
                helper, ForgeGameTestSupport.players(helper).apply(ItemStack.EMPTY));
    }

    /**
     * Loader entry point for {@link WorldEditChecks#checkedPlacementRejectsAnObstructingEntity}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void checkedPlacementRejectsAnObstructingEntity(GameTestHelper helper) {
        WorldEditChecks.checkedPlacementRejectsAnObstructingEntity(
                helper, ForgeGameTestSupport.players(helper).apply(ItemStack.EMPTY));
    }

    /**
     * Loader entry point for {@link
     * WorldEditChecks#creativeDepositFillsTheStackWithoutSpendingTheHand}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void creativeDepositFillsTheStackWithoutSpendingTheHand(GameTestHelper helper) {
        WorldEditChecks.creativeDepositFillsTheStackWithoutSpendingTheHand(
                helper, ForgeGameTestSupport.players(helper), ForgeGameTestSupport::click);
    }

    /**
     * Loader entry point for {@link
     * InteractionChecks#settleKeepsAnEmptyTopBlockWhoseRemovalIsRefused}; see that method for the
     * scenario and manual check. The refusal is a {@code BlockEvent.BreakEvent} listener that
     * cancels the break at the refused position.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void settleKeepsAnEmptyTopBlockWhoseRemovalIsRefused(GameTestHelper helper) {
        withRemovalVeto((deny, allow) ->
                InteractionChecks.settleKeepsAnEmptyTopBlockWhoseRemovalIsRefused(
                        helper, deny, allow));
    }

    /**
     * Loader entry point for {@link InteractionChecks#refusedRemovalStillLetsTheBarsAboveComeDown};
     * see that method for the scenario and manual check. The refusal is a {@code
     * BlockEvent.BreakEvent} listener that cancels the break at the refused position.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void refusedRemovalStillLetsTheBarsAboveComeDown(GameTestHelper helper) {
        withRemovalVeto((deny, allow) ->
                InteractionChecks.refusedRemovalStillLetsTheBarsAboveComeDown(
                        helper,
                        ForgeGameTestSupport.players(helper),
                        ForgeGameTestSupport::click,
                        deny,
                        allow));
    }

    /**
     * Loader entry point for {@link
     * InteractionChecks#adventureModeRefusesRotationAndPermanenceButNotDepositOrExtraction}; see
     * that method for the scenario and manual check.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void adventureModeRefusesRotationAndPermanenceButNotDepositOrExtraction(
            GameTestHelper helper) {
        InteractionChecks.adventureModeRefusesRotationAndPermanenceButNotDepositOrExtraction(
                helper, ForgeGameTestSupport.players(helper), ForgeGameTestSupport::click);
    }

    /**
     * Loader entry point for {@link
     * InteractionChecks#adventureExtractionLeavesTheEmptiedBlockStanding}; see that method for the
     * scenario and manual check.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void adventureExtractionLeavesTheEmptiedBlockStanding(GameTestHelper helper) {
        InteractionChecks.adventureExtractionLeavesTheEmptiedBlockStanding(
                helper, ForgeGameTestSupport.players(helper), ForgeGameTestSupport::click);
    }

    /**
     * Loader entry point for {@link WorldEditChecks#placementIntoWaterKeepsTheWater}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void placementIntoWaterKeepsTheWater(GameTestHelper helper) {
        WorldEditChecks.placementIntoWaterKeepsTheWater(
                helper, ForgeGameTestSupport.players(helper), ForgeGameTestSupport::click);
    }

    /**
     * Loader entry point for {@link
     * WorldEditChecks#storageGrowthAnswersToProtectionInSimulationAndCommit}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void storageGrowthAnswersToProtectionInSimulationAndCommit(
            GameTestHelper helper) {
        WorldEditChecks.storageGrowthAnswersToProtectionInSimulationAndCommit(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * Loader entry point for {@link
     * WorldEditChecks#singlesGrowthAnswersToProtectionInSimulationAndCommit}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void singlesGrowthAnswersToProtectionInSimulationAndCommit(
            GameTestHelper helper) {
        WorldEditChecks.singlesGrowthAnswersToProtectionInSimulationAndCommit(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * Loader entry point for {@link
     * WorldEditChecks#barGrowthAnswersToProtectionInSimulationAndCommit}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void barGrowthAnswersToProtectionInSimulationAndCommit(GameTestHelper helper) {
        WorldEditChecks.barGrowthAnswersToProtectionInSimulationAndCommit(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * Loader entry point for {@link
     * WorldEditChecks#storageGrowthRejectsAnObstructingEntityInSimulationAndCommit}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void storageGrowthRejectsAnObstructingEntityInSimulationAndCommit(
            GameTestHelper helper) {
        WorldEditChecks.storageGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * Loader entry point for {@link
     * WorldEditChecks#singlesGrowthRejectsAnObstructingEntityInSimulationAndCommit}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void singlesGrowthRejectsAnObstructingEntityInSimulationAndCommit(
            GameTestHelper helper) {
        WorldEditChecks.singlesGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * Loader entry point for {@link
     * WorldEditChecks#barGrowthRejectsAnObstructingEntityInSimulationAndCommit}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void barGrowthRejectsAnObstructingEntityInSimulationAndCommit(
            GameTestHelper helper) {
        WorldEditChecks.barGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * Loader entry point for {@link
     * WorldEditChecks#completedShapesDistinguishOccupiedCellsFromEmptySpace}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void completedShapesDistinguishOccupiedCellsFromEmptySpace(
            GameTestHelper helper) {
        WorldEditChecks.completedShapesDistinguishOccupiedCellsFromEmptySpace(helper);
    }

    /**
     * Loader entry point for {@link InteractionChecks#blockUseDenialFreezesStackGestures}; see that
     * method for the scenario and manual check. The denial is a {@code RightClickBlock} listener at
     * the default priority that sets {@code setUseBlock(DENY)} for the fixture player at the
     * gesture's block, so it runs before the mod's own {@code LOWEST} listener, as a protection
     * mod's would.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void blockUseDenialFreezesStackGestures(GameTestHelper helper) {
        ServerPlayer[] deniedPlayer = {null};
        BlockPos[] deniedPosition = {null};
        // The listener matches the fixture's own live player object, so identity is the meaning.
        @SuppressWarnings("ReferenceEquality")
        Consumer<PlayerInteractEvent.RightClickBlock> veto =
                event -> {
                    if (event.getEntity() == deniedPlayer[0]
                            && event.getPos().equals(deniedPosition[0])) {
                        event.setUseBlock(Event.Result.DENY);
                    }
                };
        MinecraftForge.EVENT_BUS.addListener(veto);
        try {
            InteractionChecks.blockUseDenialFreezesStackGestures(
                    helper,
                    ForgeGameTestSupport.players(helper),
                    ForgeGameTestSupport::click,
                    (player, pos) -> {
                        deniedPlayer[0] = player;
                        deniedPosition[0] = pos;
                    },
                    () -> {
                        deniedPlayer[0] = null;
                        deniedPosition[0] = null;
                    });
        } finally {
            MinecraftForge.EVENT_BUS.unregister(veto);
        }
    }

    /**
     * Forge permission fixture: a RightClickBlock listener at an existing Storage block denies only
     * item use. Stack gestures are the block's own use, so a dirt deposit and an extraction both
     * still succeed. The block-use half is {@link #blockUseDenialFreezesStackGestures}.
     *
     * <p>To check manually, use a protection rule or test listener that denies item use at the
     * stack while allowing block use: V-deposit dirt, then release V and extract it; both work.
     *
     * @param helper the GameTest helper running this test
     */
    // The player scope only restores the fake player and session state on close; the body never
    // reads it.
    @SuppressWarnings("try")
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void itemUseDenialLeavesStackGesturesWorking(GameTestHelper helper) {
        var storage = GameTestScaffold.placeStorage(helper, ORIGIN);
        storage.getItems().setStackInSlot(0, new ItemStack(Items.STONE, 3));
        var player = FakePlayerFactory.getMinecraft(helper.getLevel());
        // The listener matches the fixture's own live player object, so identity is the meaning.
        @SuppressWarnings("ReferenceEquality")
        Consumer<PlayerInteractEvent.RightClickBlock> deny =
                event -> {
                    if (event.getEntity() == player
                            && event.getPos().equals(storage.getBlockPos())) {
                        event.setUseItem(Event.Result.DENY);
                    }
                };
        MinecraftForge.EVENT_BUS.addListener(deny);
        try (InteractionChecks.PlayerScope scope = new InteractionChecks.PlayerScope(player)) {
            var hit = InteractionChecks.aim(player, storage.getBlockPos(), 0.2, 0.2);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT));
            ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
            ForgeGameTestSupport.click(player, InteractionHand.MAIN_HAND, hit);
            checkEquals(
                    1,
                    GameTestScaffold.count(storage.getItems(), Items.DIRT),
                    "Item denial blocked deposit");
            ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
            ForgeGameTestSupport.click(player, InteractionHand.MAIN_HAND, hit);
            checkEquals(
                    Items.STONE,
                    player.getMainHandItem().getItem(),
                    "Item denial blocked extraction");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(deny);
        }
        helper.succeed();
    }

    /**
     * Native adjacent-deposit fixture: put stone west of an empty Singles block and aim through the
     * stone's east face toward its bottom cell. A Forge RightClickBlock listener denying block use
     * is applied first at the clicked stone and then at the Singles destination. Either veto
     * prevents deposit; allowing both deposits one stone.
     *
     * <p>To check manually, put an existing Singles block east of a stone block and aim through
     * that face while V-depositing stone. Configure protection to deny interaction at the clicked
     * block, then only at the destination, then at neither. Only the last configuration deposits;
     * loader-exact callback vetoes require a test listener if the protection mod lacks separate
     * rules.
     *
     * @param helper the GameTest helper running this test
     */
    // The player scope only restores the fake player and session state on close; the body never
    // reads it.
    @SuppressWarnings("try")
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void nativeAdjacentDepositConsultsBothPositions(GameTestHelper helper) {
        var singles = GameTestScaffold.placeSingles(helper, ORIGIN);
        BlockPos destination = singles.getBlockPos();
        BlockPos clicked = destination.west();
        helper.getLevel().setBlock(clicked, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        var player = FakePlayerFactory.getMinecraft(helper.getLevel());
        for (BlockPos denied : new BlockPos[] {clicked, destination}) {
            // The listener matches the fixture's own live player object, so identity is the
            // meaning.
            @SuppressWarnings("ReferenceEquality")
            Consumer<PlayerInteractEvent.RightClickBlock> veto =
                    event -> {
                        if (event.getEntity() == player && event.getPos().equals(denied))
                            event.setUseBlock(Event.Result.DENY);
                    };
            MinecraftForge.EVENT_BUS.addListener(veto);
            try (InteractionChecks.PlayerScope scope = new InteractionChecks.PlayerScope(player)) {
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE));
                ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
                var hit = InteractionChecks.aim(player, clicked, 0.125, 0.125);
                ForgeHooks.onRightClickBlock(
                        player,
                        InteractionHand.MAIN_HAND,
                        clicked,
                        new BlockHitResult(hit.getLocation(), Direction.EAST, clicked, false));
                checkEquals(
                        0,
                        GameTestScaffold.count(singles.getItems(), Items.STONE),
                        "Denied adjacent deposit");
            } finally {
                MinecraftForge.EVENT_BUS.unregister(veto);
            }
        }
        try (InteractionChecks.PlayerScope scope = new InteractionChecks.PlayerScope(player)) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE));
            ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
            var hit = InteractionChecks.aim(player, clicked, 0.125, 0.125);
            ForgeHooks.onRightClickBlock(
                    player,
                    InteractionHand.MAIN_HAND,
                    clicked,
                    new BlockHitResult(hit.getLocation(), Direction.EAST, clicked, false));
            checkEquals(
                    1,
                    GameTestScaffold.count(singles.getItems(), Items.STONE),
                    "Allowed adjacent deposit");
        }
        helper.succeed();
    }

    /**
     * To reproduce: inside a claim that refuses placement by the {@code [SomeStacks]} automation
     * actor, fill a Storage Stack and feed it from a hopper. The stack is offered space above it,
     * the claim refuses the growth, and no block appears; the hopper keeps its items. Remove the
     * claim and the stack grows on a later transfer.
     *
     * <p>Internally a Forge {@code EntityPlaceEvent} listener stands in for the claim. Within one
     * tick, simulation promises the headroom, the commit is refused, and the run then refuses every
     * later headroom offer in that tick, simulated or committed, without posting another placement
     * event. On the next tick, with the listener allowing it, the pile grows.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void vetoedAutomationGrowthIsRememberedForTheTick(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, ORIGIN);
        for (int slot = 0; slot < StorageStackBE.SLOTS; slot++) {
            storage.getItems().setStackInSlot(slot, new ItemStack(Items.DIRT, 64));
        }
        BlockPos above = storage.getBlockPos().above();
        int[] attempts = {0};
        boolean[] deny = {true};
        // The stand-in claim covers this test's one live level, not an equal one.
        @SuppressWarnings("ReferenceEquality")
        Consumer<BlockEvent.EntityPlaceEvent> claim =
                event -> {
                    if (event.getLevel() == level && event.getPos().equals(above)) {
                        attempts[0]++;
                        if (deny[0]) {
                            event.setCanceled(true);
                        }
                    }
                };
        MinecraftForge.EVENT_BUS.addListener(claim);
        GameTestScaffold.Automation hopper = ForgeGameTestSupport.automation(storage);
        ItemStack offered = new ItemStack(Items.STONE, 4);
        int headroom = StorageStackBE.SLOTS;
        try {
            GameTestScaffold.withPolicy(
                    Map.of(ServerConfig.Setting.MAX_PILE_HEIGHT, 2),
                    () -> {
                        checkEquals(
                                0,
                                hopper.insert(headroom, offered, true).getCount(),
                                "Simulation did not promise the headroom");
                        checkEquals(
                                4,
                                hopper.insert(headroom, offered, false).getCount(),
                                "Vetoed growth accepted items");
                        checkEquals(1, attempts[0], "Vetoed growth placement attempts");
                        checkEquals(
                                4,
                                hopper.insert(headroom, offered, true).getCount(),
                                "Simulation promised a refused growth");
                        checkEquals(
                                4,
                                hopper.insert(headroom + 1, offered, false).getCount(),
                                "Second headroom slot accepted items");
                        checkEquals(1, attempts[0], "Refused growth was attempted again");
                    });
            helper.assertBlockNotPresent(storage.getBlockState().getBlock(), ORIGIN.above());
        } catch (RuntimeException exception) {
            MinecraftForge.EVENT_BUS.unregister(claim);
            throw exception;
        }
        deny[0] = false;
        helper.runAfterDelay(
                1,
                () -> {
                    try {
                        GameTestScaffold.withPolicy(
                                Map.of(ServerConfig.Setting.MAX_PILE_HEIGHT, 2),
                                () ->
                                        checkEquals(
                                                0,
                                                hopper.insert(headroom, offered, false).getCount(),
                                                "Allowed growth refused on the next tick"));
                    } finally {
                        MinecraftForge.EVENT_BUS.unregister(claim);
                    }
                    helper.assertBlockPresent(storage.getBlockState().getBlock(), ORIGIN.above());
                    helper.succeed();
                });
    }

    /**
     * To reproduce: put an observer facing the spot above a stone block, and a sculk sensor nearby.
     * Where a protection mod refuses placement, select Storage and modifier-click the top of the
     * stone holding dirt: no stack appears, and neither the observer nor the sensor reacts. Where
     * placement is allowed, the same click places the stack, and both react.
     *
     * <p>Internally it places an empty Storage Stack into air through {@code
     * WorldEdits.placeChecked} under a Forge {@code EntityPlaceEvent} listener that cancels it, and
     * asserts that no neighbor notification is posted before or after the refusal, no game event is
     * emitted, the air is restored, and no snapshot capture state is left behind; with the listener
     * allowing it, the placement notifies neighbors only after the event accepted it.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void stackPlacementNotifiesNeighborsOnlyOnceAccepted(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(ORIGIN);
        BlockState stack = CommonRegistry.STORAGE_STACK_BLOCK.get().defaultBlockState();
        int[] neighbors = {0};
        boolean[] deny = {true};
        // The listener matches the fixture's own live level object, so identity is the meaning.
        @SuppressWarnings("ReferenceEquality")
        Consumer<BlockEvent.NeighborNotifyEvent> observe =
                event -> {
                    if (event.getLevel() == level && event.getPos().equals(target)) neighbors[0]++;
                };
        // The listener matches the fixture's own live level object, so identity is the meaning.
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
            var player = FakePlayerFactory.getMinecraft(level);
            try (var events = new WorldEditChecks.EventProbe(level, target)) {
                check(level.getBlockState(target).isAir(), "Fixture target is not air");
                check(
                        !WorldEdits.placeChecked(
                                player, level, target, stack, Direction.DOWN, Shapes.block()),
                        "Denied placement accepted");
                events.expectNone();
                check(level.getBlockState(target).isAir(), "Denied placement left a block");
                checkEquals(0, neighbors[0], "Denied placement notified neighbors");
                check(
                        !level.captureBlockSnapshots
                                && !level.restoringBlockSnapshots
                                && level.capturedBlockSnapshots.isEmpty(),
                        "Snapshot state leaked");
            }
            deny[0] = false;
            check(
                    WorldEdits.placeChecked(
                            player, level, target, stack, Direction.DOWN, Shapes.block()),
                    "Accepted placement rejected");
            check(neighbors[0] > 0, "Accepted placement never notified neighbors");
            helper.assertBlockPresent(CommonRegistry.STORAGE_STACK_BLOCK.get(), ORIGIN);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(observe);
            MinecraftForge.EVENT_BUS.unregister(placement);
        }
        helper.succeed();
    }

    /**
     * No in-game form: both halves need another mod acting from inside Forge's placement machinery.
     * It guards that {@code WorldEdits.placeChecked} refuses a nested call made from inside an
     * {@code EntityPlaceEvent} listener while the outer placement still succeeds, and that it
     * refuses to run while another party has {@code captureBlockSnapshots} set, leaving that
     * party's capture flag as it was.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void placementRefusesReentrancyAndForeignCapture(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(ORIGIN);
        var player = FakePlayerFactory.getMinecraft(level);
        // The listener matches the fixture's own live level object, so identity is the meaning.
        @SuppressWarnings("ReferenceEquality")
        Consumer<BlockEvent.EntityPlaceEvent> listener =
                event -> {
                    if (event.getLevel() == level && event.getPos().equals(target)) {
                        check(
                                !WorldEdits.placeChecked(
                                        player,
                                        level,
                                        target.east(),
                                        Blocks.STONE.defaultBlockState(),
                                        Direction.DOWN,
                                        Blocks.STONE
                                                .defaultBlockState()
                                                .getCollisionShape(
                                                        level,
                                                        target.east(),
                                                        CollisionContext.empty())),
                                "Reentrant placement accepted");
                    }
                };
        MinecraftForge.EVENT_BUS.addListener(listener);
        try {
            check(
                    WorldEdits.placeChecked(
                            player,
                            level,
                            target,
                            Blocks.STONE.defaultBlockState(),
                            Direction.DOWN,
                            Blocks.STONE
                                    .defaultBlockState()
                                    .getCollisionShape(level, target, CollisionContext.empty())),
                    "Outer placement failed");
            level.captureBlockSnapshots = true;
            check(
                    !WorldEdits.placeChecked(
                            player,
                            level,
                            target.east(),
                            Blocks.STONE.defaultBlockState(),
                            Direction.DOWN,
                            Blocks.STONE
                                    .defaultBlockState()
                                    .getCollisionShape(
                                            level, target.east(), CollisionContext.empty())),
                    "Foreign capture accepted");
            check(level.captureBlockSnapshots, "Foreign capture changed");
        } finally {
            level.captureBlockSnapshots = false;
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        helper.succeed();
    }

    /**
     * Runs {@code scenario} with a {@code BlockEvent.BreakEvent} listener that cancels every break
     * at the position its deny adapter names, until its allow adapter clears it.
     */
    private static void withRemovalVeto(
            BiConsumer<BiConsumer<ServerLevel, BlockPos>, Runnable> scenario) {
        ServerLevel[] deniedLevel = {null};
        BlockPos[] deniedPosition = {null};
        // The veto applies to the one live level the deny adapter names, not to an equal one.
        @SuppressWarnings("ReferenceEquality")
        Consumer<BlockEvent.BreakEvent> veto =
                event -> {
                    if (event.getLevel() == deniedLevel[0]
                            && event.getPos().equals(deniedPosition[0])) {
                        event.setCanceled(true);
                    }
                };
        MinecraftForge.EVENT_BUS.addListener(veto);
        try {
            scenario.accept(
                    (level, pos) -> {
                        deniedLevel[0] = level;
                        deniedPosition[0] = pos;
                    },
                    () -> {
                        deniedLevel[0] = null;
                        deniedPosition[0] = null;
                    });
        } finally {
            MinecraftForge.EVENT_BUS.unregister(veto);
        }
    }
}
