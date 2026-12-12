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
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * NeoForge's own protection GameTests, which listen to its block-use, place, and neighbor
 * notification events directly, and the event listeners through which the catalog tests deny block
 * use, veto placement, and observe removal on NeoForge.
 */
public final class ProtectionGameTests {
    private ProtectionGameTests() {}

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
                    boolean testLevel = event.getLevel() == helper.getLevel();
                    if (!testLevel || !event.getPos().equals(target)) return;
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
     * @param level the level it applies in
     * @param pos the absolute position the denial covers
     * @return removes the denial
     */
    static Runnable denyBlockUse(ServerLevel level, BlockPos pos) {
        Consumer<PlayerInteractEvent.RightClickBlock> listener =
                event -> {
                    // The denial covers the one live level it was installed for, not an equal one.
                    @SuppressWarnings("ReferenceEquality")
                    boolean deniedLevel = event.getLevel() == level;
                    if (deniedLevel && event.getPos().equals(pos)) {
                        event.setUseBlock(TriState.FALSE);
                    }
                };
        NeoForge.EVENT_BUS.addListener(listener);
        return () -> NeoForge.EVENT_BUS.unregister(listener);
    }

    /**
     * Cancels NeoForge's place event at {@code pos}, as a claim mod refusing placement does.
     *
     * @param level the level it applies in
     * @param pos the absolute position the veto covers
     * @return removes the veto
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
     * Reports each player NeoForge's break event names at {@code pos} to {@code observed}, and
     * cancels the break when {@code allowed} rejects that player, as a claim mod does.
     *
     * @param level the level it applies in
     * @param pos the absolute position whose removal is observed
     * @param observed receives each player named as removing the block
     * @param allowed answers whether that player may remove it
     * @return removes the observation
     */
    static Runnable observeRemoval(
            ServerLevel level, BlockPos pos, Consumer<Player> observed, Predicate<Player> allowed) {
        Consumer<BlockEvent.BreakEvent> listener =
                event -> {
                    // The listener matches the fixture's own live level, not an equal one.
                    @SuppressWarnings("ReferenceEquality")
                    boolean observedLevel = event.getLevel() == level;
                    if (observedLevel && event.getPos().equals(pos)) {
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

    /**
     * See {@link AutomationChecks#vetoedAutomationGrowthIsRememberedForTheTick}. NeoForge only:
     * Fabric has no placement event, and a Common Protection API refusal is a query growth asks
     * before it offers anything.
     *
     * @param helper the GameTest helper running this check
     */
    public static void vetoedAutomationGrowthIsRememberedForTheTick(GameTestHelper helper) {
        BlockPos above = helper.absolutePos(GameTestScaffold.ORIGIN.above());
        AtomicInteger refused = new AtomicInteger();
        Consumer<BlockEvent.EntityPlaceEvent> deny =
                event -> {
                    if (event.getPos().equals(above)) {
                        refused.incrementAndGet();
                        event.setCanceled(true);
                    }
                };
        // The transfer's tentative placement fires the event inside the uncommitted transaction.
        AutomationChecks.vetoedAutomationGrowthIsRememberedForTheTick(
                helper,
                NeoForgeGameTestSupport::automation,
                () -> NeoForge.EVENT_BUS.addListener(deny),
                () -> NeoForge.EVENT_BUS.unregister(deny),
                refused::get);
    }
}
