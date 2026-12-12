package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.server.ServerGestureState;
import com.github.crittscott.somestacks.server.WorldEdits;
import com.github.crittscott.somestacks.util.StackMode;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.TriState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * NeoForge's protection hooks: the click, place and break listeners through which the shared checks
 * act as a claim mod does, and the tests that observe NeoForge's own place and neighbor events.
 */
public final class ProtectionGameTests {
    private ProtectionGameTests() {}

    /**
     * The tests here, which fire and observe NeoForge's own click, place and neighbor-notification
     * events.
     *
     * @return the tests
     */
    static List<GameTestCatalog.Test> tests() {
        return List.of(
                GameTestCatalog.Test.of(
                        "adjacentStackConsultsDestinationProtection",
                        ProtectionGameTests::adjacentStackConsultsDestinationProtection),
                GameTestCatalog.Test.of(
                        "stackPlacementNotifiesNeighborsOnlyOnceAccepted",
                        ProtectionGameTests::stackPlacementNotifiesNeighborsOnlyOnceAccepted),
                GameTestCatalog.Test.of(
                        "placeEventNamesTheBlockPlacedAgainst",
                        ProtectionGameTests::placeEventNamesTheBlockPlacedAgainst));
    }

    /**
     * Neighbor deposits consult protection at the destination and honor cancellation or either use
     * denial. To reproduce in-game: hold the modifier and click the support beneath an empty
     * Singles cell; it fills when allowed and preserves the held item when a claim denies use.
     *
     * @param helper the GameTest helper running this test
     */
    public static void adjacentStackConsultsDestinationProtection(GameTestHelper helper) {
        ServerPlayer player = NeoForgeGameTestSupport.fakePlayer(helper.getLevel());
        BlockPos target = helper.absolutePos(ORIGIN);
        AtomicInteger clicks = new AtomicInteger();
        AtomicInteger denial = new AtomicInteger();
        Consumer<PlayerInteractEvent.RightClickBlock> observe =
                event -> {
                    // The observer matches this test's one live level, not an equal one.
                    @SuppressWarnings("ReferenceEquality")
                    boolean otherLevel = event.getLevel() != helper.getLevel();
                    if (otherLevel || !event.getPos().equals(target)) return;
                    clicks.incrementAndGet();
                    check(
                            WorldEdits.isConsultingAdjacent(),
                            "Destination consultation lacks its gesture guard");
                    switch (denial.get()) {
                        case 1 -> event.setCanceled(true);
                        case 2 -> event.setUseBlock(TriState.FALSE);
                        case 3 -> event.setUseItem(TriState.FALSE);
                        default -> {}
                    }
                };
        NeoForge.EVENT_BUS.addListener(observe);
        try {
            check(WorldEdits.mayUseAdjacent(player, target), "Allowed destination was refused");
            checkEquals(1, clicks.get(), "Destination consultation count");
            helper.getLevel().removeBlock(target, false);
            ProtectionChecks.checkAdjacentAndDirectDeposits(
                    helper, NeoForgeGameTestSupport.HOOKS.playerFactory(helper), true);
            for (int reason = 1; reason <= 3; reason++) {
                denial.set(reason);
                check(!WorldEdits.mayUseAdjacent(player, target), "Destination denial was ignored");
                helper.getLevel().removeBlock(target, false);
                ProtectionChecks.checkAdjacentAndDirectDeposits(
                        helper, NeoForgeGameTestSupport.HOOKS.playerFactory(helper), false);
            }
            check(!WorldEdits.isConsultingAdjacent(), "Destination consultation guard leaked");
        } finally {
            NeoForge.EVENT_BUS.unregister(observe);
        }
        helper.succeed();
    }

    /**
     * Denies block use at {@code pos} from a default-priority listener, as a claim mod does.
     *
     * @param level the level holding the position
     * @param pos the absolute position to deny
     * @return an action that unregisters the listener
     */
    static Runnable denyBlockUse(ServerLevel level, BlockPos pos) {
        Consumer<PlayerInteractEvent.RightClickBlock> listener =
                event -> {
                    // The claim covers the one live level it was given, not an equal one.
                    @SuppressWarnings("ReferenceEquality")
                    boolean sameLevel = event.getLevel() == level;
                    if (sameLevel && event.getPos().equals(pos)) {
                        event.setUseBlock(TriState.FALSE);
                    }
                };
        NeoForge.EVENT_BUS.addListener(listener);
        return () -> NeoForge.EVENT_BUS.unregister(listener);
    }

    /**
     * Cancels NeoForge's place event at {@code pos}, as a claim mod refusing placement does.
     *
     * @param level the level the refusal applies in
     * @param pos the refused position, in world coordinates
     * @return an action that unregisters the listener
     */
    static Runnable vetoPlacement(ServerLevel level, BlockPos pos) {
        // The listener matches the fixture's own live level object, so identity is the meaning.
        @SuppressWarnings("ReferenceEquality")
        Consumer<BlockEvent.EntityPlaceEvent> listener =
                event -> {
                    if (event.getLevel() == level && event.getPos().equals(pos)) {
                        event.setCanceled(true);
                    }
                };
        NeoForge.EVENT_BUS.addListener(listener);
        return () -> NeoForge.EVENT_BUS.unregister(listener);
    }

    /**
     * Observes NeoForge's break event at {@code pos}, canceling it for an actor {@code allowed}
     * refuses, as a claim mod does.
     *
     * @param level the level whose removals are observed
     * @param pos the absolute position whose removals are observed
     * @param observed receives the actor of each removal attempt at {@code pos}
     * @param allowed decides whether that actor's removal may proceed
     * @return an action that unregisters the listener
     */
    static Runnable observeRemoval(
            ServerLevel level, BlockPos pos, Consumer<Player> observed, Predicate<Player> allowed) {
        Consumer<BlockEvent.BreakEvent> listener =
                event -> {
                    // The observer matches the one live level of the removal, not an equal one.
                    @SuppressWarnings("ReferenceEquality")
                    boolean sameLevel = event.getLevel() == level;
                    if (sameLevel && event.getPos().equals(pos)) {
                        observed.accept(event.getPlayer());
                        if (!allowed.test(event.getPlayer())) {
                            event.setCanceled(true);
                        }
                    }
                };
        NeoForge.EVENT_BUS.addListener(listener);
        return () -> NeoForge.EVENT_BUS.unregister(listener);
    }

    /**
     * A placement the NeoForge place event refuses leaves the world as it was and notifies no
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
        NeoForge.EVENT_BUS.addListener(observe);
        NeoForge.EVENT_BUS.addListener(placement);
        try {
            ServerPlayer player = NeoForgeGameTestSupport.fakePlayer(level);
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
            NeoForge.EVENT_BUS.unregister(observe);
            NeoForge.EVENT_BUS.unregister(placement);
        }
        helper.succeed();
    }

    /**
     * The NeoForge place event names the block a stack is placed against, so a protection or
     * logging mod judging the support sees the clicked block.
     *
     * <p>To reproduce in-game with a mod that logs the block each placement is against: select
     * Storage and modifier-click the top of a stone block holding dirt; the new stack's entry names
     * the stone. Then modifier-click a Storage Stack filled with full stacks of stone, holding
     * dirt; the pile grows a block and that entry names the Storage Stack below it.
     *
     * @param helper the GameTest helper running this test
     */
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
                NeoForgeGameTestSupport.HOOKS
                        .playerFactory(helper)
                        .apply(new ItemStack(Items.DIRT, 2));
        ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
        NeoForge.EVENT_BUS.addListener(listener);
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
            NeoForge.EVENT_BUS.unregister(listener);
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

    // Growth through entities
}
