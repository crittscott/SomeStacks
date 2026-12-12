package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.PlatformServices;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.server.EditAuthority;
import com.github.crittscott.somestacks.server.WorldEdits;

import eu.pb4.common.protection.api.CommonProtection;
import eu.pb4.common.protection.api.ProtectionProvider;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

import javax.annotation.Nullable;

/**
 * Fabric's protection hooks: the test's Common Protection API provider and the block-use and break
 * callbacks through which the shared checks act as a claim mod does, and the tests that arm that
 * provider: destination consultation, unclaimed placement, and automation growth refused by a
 * placement query.
 */
public final class ProtectionGameTests {
    private static final Map<TestTarget, RemovalProbe> REMOVAL_PROBES = new ConcurrentHashMap<>();
    private static final Map<TestTarget, InteractionResult> ADJACENT_USE_RESULTS =
            new ConcurrentHashMap<>();

    private static final Set<TestTarget> PLACEMENT_REFUSALS = ConcurrentHashMap.newKeySet();

    private static final Set<TestTarget> GROWTH_REFUSALS = ConcurrentHashMap.newKeySet();

    private static final Set<TestTarget> BLOCK_USE_DENIALS = ConcurrentHashMap.newKeySet();

    private ProtectionGameTests() {}

    /**
     * Registers the test's Common Protection API provider, which refuses placement or interaction
     * at the positions a test arms and allows everything else, and the block-use and break
     * callbacks through which a test denies use or observes removal.
     */
    static void registerHooks() {
        CommonProtection.register(
                Identifier.fromNamespaceAndPath("somestacks_gametest", "protection"),
                new ProtectionProvider() {
                    @Override
                    public boolean isProtected(Level level, BlockPos pos) {
                        return false;
                    }

                    @Override
                    public boolean isAreaProtected(Level level, AABB area) {
                        return false;
                    }

                    @Override
                    public boolean canPlaceBlock(
                            Level level,
                            BlockPos pos,
                            NameAndId identity,
                            @Nullable Player player) {
                        if (PLACEMENT_REFUSALS.contains(new TestTarget(level, pos))) return false;
                        if (!GROWTH_REFUSALS.contains(new TestTarget(level, pos))) return true;
                        // The growth query must name the level's cached automation fake player.
                        @SuppressWarnings("ReferenceEquality")
                        boolean automationAsked =
                                player == WorldEdits.automationActor((ServerLevel) level);
                        check(
                                automationAsked,
                                "Growth query used someone other than the automation actor");
                        return false;
                    }

                    @Override
                    public boolean canInteractBlock(
                            Level level,
                            BlockPos pos,
                            NameAndId identity,
                            @Nullable Player player) {
                        return !ADJACENT_USE_RESULTS.containsKey(new TestTarget(level, pos));
                    }
                });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (BLOCK_USE_DENIALS.contains(new TestTarget(level, hit.getBlockPos()))) {
                return InteractionResult.FAIL;
            }
            check(
                    !GROWTH_REFUSALS.contains(new TestTarget(level, hit.getBlockPos()))
                            && !ADJACENT_USE_RESULTS.containsKey(
                                    new TestTarget(level, hit.getBlockPos())),
                    "A protection query invoked a gameplay block-use callback");
            return InteractionResult.PASS;
        });
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            RemovalProbe probe = REMOVAL_PROBES.get(new TestTarget(level, pos));
            if (probe != null) {
                probe.actor().accept(player);
                return probe.allowed().test(player);
            }
            return true;
        });
    }

    /**
     * The tests here, which arm this class's Common Protection API provider or read Fabric's own
     * automation actor, for which NeoForge has no counterpart.
     *
     * @return the tests
     */
    static List<GameTestCatalog.Test> tests() {
        return List.of(
                GameTestCatalog.Test.of(
                        "automationActorUsesVersionSpecificPlayer",
                        ProtectionGameTests::automationActorUsesVersionSpecificPlayer),
                GameTestCatalog.Test.of(
                        "adjacentDepositsHonorProtectionQueries",
                        ProtectionGameTests::adjacentDepositsHonorProtectionQueries),
                GameTestCatalog.Test.of(
                        "playerPlacementConsultsDestination",
                        ProtectionGameTests::playerPlacementConsultsDestination),
                GameTestCatalog.Test.of(
                        "placementAndAdjacentDepositsWorkWithoutClaims",
                        ProtectionGameTests::placementAndAdjacentDepositsWorkWithoutClaims),
                GameTestCatalog.Test.of(
                        "storageGrowthAnswersToProtectionQueries",
                        ProtectionGameTests::storageGrowthAnswersToProtectionQueries),
                GameTestCatalog.Test.of(
                        "singlesGrowthAnswersToProtectionQueries",
                        ProtectionGameTests::singlesGrowthAnswersToProtectionQueries),
                GameTestCatalog.Test.of(
                        "barGrowthAnswersToProtectionQueries",
                        ProtectionGameTests::barGrowthAnswersToProtectionQueries));
    }

    /**
     * No in-game form: this guards that Fabric backs the shared SomeStacks automation identity with
     * Fabric API's fake player, which protection mods recognize as a machine and whose connection
     * discards the packets vanilla code sends it.
     *
     * @param helper the GameTest helper running this check
     */
    public static void automationActorUsesVersionSpecificPlayer(GameTestHelper helper) {
        ServerPlayer actor = PlatformServices.editAuthority().automationActor(helper.getLevel());
        check(
                actor.getGameProfile().equals(EditAuthority.AUTOMATION_PROFILE),
                "Fabric automation actor did not use the shared Some Stacks identity");
        check(
                actor instanceof FakePlayer,
                "Fabric automation actor is not Fabric API's FakePlayer");
        check(actor.connection != null, "Automation actor lacks a packet listener");
        actor.connection.send(
                new ClientboundBlockUpdatePacket(helper.getLevel(), helper.absolutePos(ORIGIN)));
        helper.succeed();
    }

    /**
     * Destination protection queries can refuse neighboring deposits. To reproduce in-game: deny
     * block use at a stack with a protection mod, then modifier-click its support through an empty
     * cell. No item moves.
     *
     * @param helper the GameTest helper running this check
     */
    public static void adjacentDepositsHonorProtectionQueries(GameTestHelper helper) {
        TestTarget key = new TestTarget(helper.getLevel(), helper.absolutePos(ORIGIN));
        try {
            for (InteractionResult result :
                    List.of(InteractionResult.FAIL, InteractionResult.SUCCESS)) {
                ADJACENT_USE_RESULTS.put(key, result);
                helper.getLevel().removeBlock(key.pos(), false);
                ProtectionChecks.checkAdjacentAndDirectDeposits(
                        helper, FabricGameTestSupport.HOOKS.playerFactory(helper), false);
                check(!WorldEdits.isConsultingAdjacent(), "Destination consultation guard leaked");
            }
        } finally {
            ADJACENT_USE_RESULTS.remove(key);
        }
        helper.succeed();
    }

    /**
     * Player placement checks the destination independently of the clicked block. To reproduce
     * in-game: allow use on the origin side of a claim border and deny placement across the border.
     * A modified Storage placement preserves both the destination and the held item.
     *
     * @param helper the GameTest helper running this check
     */
    public static void playerPlacementConsultsDestination(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos destination = helper.absolutePos(ORIGIN);
        BlockPos origin = destination.below();
        level.setBlock(origin, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        ServerPlayer player =
                FabricGameTestSupport.HOOKS.playerFactory(helper).apply(new ItemStack(Items.DIRT));
        var key = new TestTarget(level, destination);
        PLACEMENT_REFUSALS.add(key);
        com.github.crittscott.somestacks.server.ServerGestureState.set(
                player, com.github.crittscott.somestacks.util.StackMode.STORAGE_STACK, true);
        try {
            check(
                    !WorldEdits.mayPlace(player, level, destination, Direction.DOWN),
                    "Player destination query ignored denial");
            check(
                    com.github.crittscott.somestacks.server.StackInteractions.handleUnroutedClick(
                            player,
                            net.minecraft.world.InteractionHand.MAIN_HAND,
                            new net.minecraft.world.phys.BlockHitResult(
                                    net.minecraft.world.phys.Vec3.atCenterOf(origin),
                                    Direction.UP,
                                    origin,
                                    false),
                            true,
                            true),
                    "Placement click was not consumed");
            check(
                    level.getBlockState(destination).isAir(),
                    "Denied placement changed the destination");
            checkEquals(
                    1, player.getMainHandItem().getCount(), "Denied placement spent the held item");
        } finally {
            PLACEMENT_REFUSALS.remove(key);
            com.github.crittscott.somestacks.server.ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * A block position in one level, the key under which a test arms a protection response that
     * this class's loader listeners answer.
     *
     * @param level the level holding the position
     * @param pos the absolute block position
     */
    record TestTarget(Level level, BlockPos pos) {}

    private record RemovalProbe(Predicate<Player> allowed, Consumer<Player> actor) {}

    /**
     * Placement and neighboring deposits are allowed when no protection provider objects.
     *
     * <p>To reproduce in-game outside any claim: place a stack against an ordinary block, then
     * modifier-click through empty grounded cells at their support. Both placement and neighboring
     * deposits work when no protection provider objects.
     *
     * @param helper the GameTest helper running this test
     */
    public static void placementAndAdjacentDepositsWorkWithoutClaims(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(ORIGIN);
        ServerPlayer player = FakePlayer.get(helper.getLevel());
        check(
                WorldEdits.mayPlace(player, helper.getLevel(), pos, Direction.DOWN),
                "Unprotected placement was denied");
        check(WorldEdits.mayUseAdjacent(player, pos), "Unprotected neighboring deposit was denied");
        check(
                WorldEdits.placeChecked(
                        player,
                        helper.getLevel(),
                        pos,
                        Blocks.STONE.defaultBlockState(),
                        Direction.DOWN,
                        Shapes.block()),
                "Unprotected placement failed");
        helper.assertBlockPresent(Blocks.STONE, ORIGIN);
        helper.getLevel().removeBlock(pos, false);
        ProtectionChecks.checkAdjacentAndDirectDeposits(
                helper, FabricGameTestSupport.HOOKS.playerFactory(helper), true);
        helper.succeed();
    }

    /**
     * Refuses Common Protection API placement queries at {@code pos} through this class's provider,
     * as a claim mod does.
     *
     * @param level the level the refusal applies in
     * @param pos the refused position, in world coordinates
     * @return an action that lifts the refusal
     */
    static Runnable vetoPlacement(ServerLevel level, BlockPos pos) {
        TestTarget key = new TestTarget(level, pos);
        PLACEMENT_REFUSALS.add(key);
        return () -> PLACEMENT_REFUSALS.remove(key);
    }

    /**
     * Denies block use at {@code pos} by failing the default-phase {@code UseBlockCallback}, which
     * runs before the mod's gesture phase, as a claim mod does.
     *
     * @param level the level holding the position
     * @param pos the absolute position to deny
     * @return an action that lifts the denial
     */
    static Runnable denyBlockUse(ServerLevel level, BlockPos pos) {
        TestTarget key = new TestTarget(level, pos);
        BLOCK_USE_DENIALS.add(key);
        return () -> BLOCK_USE_DENIALS.remove(key);
    }

    /**
     * Observes Fabric's before-break callback at {@code pos}, refusing the break for an actor
     * {@code allowed} refuses, as a claim mod does.
     *
     * @param level the level whose removals are observed
     * @param pos the absolute position whose removals are observed
     * @param observed receives the actor of each removal attempt at {@code pos}
     * @param allowed decides whether that actor's removal may proceed
     * @return an action that stops observing
     */
    static Runnable observeRemoval(
            ServerLevel level, BlockPos pos, Consumer<Player> observed, Predicate<Player> allowed) {
        TestTarget key = new TestTarget(level, pos);
        REMOVAL_PROBES.put(key, new RemovalProbe(allowed, observed));
        return () -> REMOVAL_PROBES.remove(key);
    }

    /**
     * To reproduce in-game: with a protection mod that denies placement to [SomeStacks] above a
     * full Storage pile, insert through item automation; nothing is accepted and no block is
     * created.
     *
     * @param helper the GameTest helper running this check
     */
    public static void storageGrowthAnswersToProtectionQueries(GameTestHelper helper) {
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, ORIGIN);
        for (int slot = 0; slot < StorageStackBE.SLOTS; slot++) {
            storage.getItems().insertItem(slot, new ItemStack(Items.DIRT, 64));
        }
        checkRefusedGrowth(
                helper,
                FabricGameTestSupport.storage(storage),
                StorageStackBE.SLOTS,
                new ItemStack(Items.STONE, 4),
                CommonRegistry.storageStackBlock());
    }

    /**
     * To reproduce in-game: with a protection mod that denies placement to [SomeStacks] above a
     * full Singles column, insert through item automation; nothing is accepted and no block is
     * created.
     *
     * @param helper the GameTest helper running this check
     */
    public static void singlesGrowthAnswersToProtectionQueries(GameTestHelper helper) {
        SinglesStackBE singles = GameTestScaffold.placeSingles(helper, ORIGIN);
        for (int slot = 0; slot < SinglesStackBE.SLOTS; slot++) {
            singles.getItems().insertItem(slot, new ItemStack(Items.STONE));
        }
        checkRefusedGrowth(
                helper,
                FabricGameTestSupport.storage(singles),
                SinglesStackBE.SLOTS,
                new ItemStack(Items.STONE, 4),
                CommonRegistry.singlesStackBlock());
    }

    /**
     * To reproduce in-game: with a protection mod that denies placement to [SomeStacks] above a
     * full Bar column, insert through item automation; nothing is accepted and no block is created.
     *
     * @param helper the GameTest helper running this check
     */
    public static void barGrowthAnswersToProtectionQueries(GameTestHelper helper) {
        BarStackBE bars = GameTestScaffold.placeBar(helper, ORIGIN);
        Item bar = GameTestScaffold.firstBarItem();
        for (int slot = 0; slot < BarStackBE.SLOTS; slot++) {
            bars.getItems().insertItem(slot, new ItemStack(bar));
        }
        checkRefusedGrowth(
                helper,
                FabricGameTestSupport.storage(bars),
                BarStackBE.SLOTS,
                new ItemStack(bar, 4),
                CommonRegistry.barStackBlock());
    }

    /**
     * Offers {@code offered} to the headroom slot while a provider refuses automation placement.
     */
    private static void checkRefusedGrowth(
            GameTestHelper helper,
            SlottedStorage<ItemVariant> storage,
            int headroom,
            ItemStack offered,
            Block stackBlock) {
        TestTarget above = new TestTarget(helper.getLevel(), helper.absolutePos(ORIGIN.above()));
        GROWTH_REFUSALS.add(above);
        try {
            checkEquals(
                    4,
                    FabricGameTestSupport.insertAt(storage, headroom, offered, false).getCount(),
                    "Committed remainder");
        } finally {
            GROWTH_REFUSALS.remove(above);
        }
        checkEquals(4, offered.getCount(), "Input stack must not be mutated");
        check(!WorldEdits.isConsultingAdjacent(), "Growth consultation guard leaked");
        helper.assertBlockNotPresent(stackBlock, ORIGIN.above());
        helper.succeed();
    }
}
