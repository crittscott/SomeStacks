package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.PlatformServices;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.server.EditAuthority;
import com.github.crittscott.somestacks.server.WorldEdits;
import com.mojang.authlib.GameProfile;

import eu.pb4.common.protection.api.CommonProtection;
import eu.pb4.common.protection.api.ProtectionProvider;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Predicate;

import javax.annotation.Nullable;

/**
 * The rules that keep a gesture from writing where it should not: build height, entity obstruction,
 * destination consultation, actor-preserving cleanup, and growth checks in simulation and commit.
 *
 * <p>This holder registers the test's Common Protection API provider, which answers placement and
 * interaction queries through {@link #consult}.
 */
public final class ProtectionGameTests {
    /**
     * Placement probes keyed by level and absolute position; a test installs one to answer and
     * record the protection consultation and block-use callback at that position.
     */
    static final Map<TestTarget, PlacementProbe> PLACEMENT_PROBES = new ConcurrentHashMap<>();

    private static final Map<TestTarget, RemovalProbe> REMOVAL_PROBES = new ConcurrentHashMap<>();
    private static final Set<TestTarget> BLOCK_USE_DENIALS = ConcurrentHashMap.newKeySet();

    static {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (BLOCK_USE_DENIALS.contains(new TestTarget(level, hit.getBlockPos()))) {
                return InteractionResult.FAIL;
            }
            PlacementProbe probe = PLACEMENT_PROBES.get(new TestTarget(level, hit.getBlockPos()));
            if (probe != null) probe.syntheticClick().set(true);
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
        CommonProtection.register(
                Identifier.fromNamespaceAndPath("somestacks", "test_protection"),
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
                            GameProfile profile,
                            @Nullable Player player) {
                        return consult(level, pos, player);
                    }

                    @Override
                    public boolean canInteractBlock(
                            Level level,
                            BlockPos pos,
                            GameProfile profile,
                            @Nullable Player player) {
                        return consult(level, pos, player);
                    }

                    @Override
                    public boolean canBreakBlock(
                            Level level,
                            BlockPos pos,
                            GameProfile profile,
                            @Nullable Player player) {
                        return true;
                    }
                });
    }

    /**
     * Creates the GameTest holder that Fabric's GameTest API instantiates from the {@code
     * fabric-gametest} entrypoint.
     */
    public ProtectionGameTests() {}

    /**
     * Answers a placement or interaction query from the Common Protection API provider this holder
     * registers. With no probe at the position the query is allowed; otherwise this records on the
     * probe that it ran, whether the position was air, and the player asked about, and allows only
     * when the probe's result is {@code PASS}.
     *
     * @param level the level being consulted
     * @param pos the absolute position being consulted
     * @param player the player the consultation is for, or null when none is known
     * @return true when the action is allowed: always when no probe is installed at the position,
     *     otherwise only when the probe's result is {@code PASS}
     */
    static boolean consult(Level level, BlockPos pos, @Nullable Player player) {
        PlacementProbe probe = PLACEMENT_PROBES.get(new TestTarget(level, pos));
        if (probe == null) return true;
        probe.invoked().set(true);
        probe.sawAir().set(level.getBlockState(pos).isAir());
        probe.actor().set(player);
        // Each probe holds the InteractionResult singleton its test chose.
        @SuppressWarnings("ReferenceEquality")
        boolean allowed = probe.result() == InteractionResult.PASS;
        return allowed;
    }

    /**
     * Automation growth asks the Common Protection API with the automation actor before placing,
     * without inventing a block-use callback. No in-game form for which actor the query names.
     *
     * <p>To reproduce in-game: deny [SomeStacks] placement in a Common Protection API claim, then
     * insert into a full Storage pile through automation. Growth accepts nothing and keeps the
     * input.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void automationGrowthConsultsProtectionWithoutSyntheticClick(GameTestHelper helper) {
        StorageStackBE base = GameTestScaffold.placeStorage(helper, ORIGIN);
        for (int slot = 0; slot < StorageStackBE.SLOTS; slot++) {
            base.getItems().insertItem(slot, new ItemStack(Items.STONE, 64));
        }
        BlockPos target = base.getBlockPos().above();
        TestTarget key = new TestTarget(helper.getLevel(), target);
        PlacementProbe probe =
                new PlacementProbe(
                        InteractionResult.FAIL,
                        new AtomicBoolean(),
                        new AtomicBoolean(),
                        new AtomicReference<>(),
                        new AtomicBoolean());
        PLACEMENT_PROBES.put(key, probe);
        try {
            ItemStack offered = new ItemStack(Items.STONE, 4);
            checkEquals(
                    4,
                    FabricGameTestSupport.insertAt(
                                    FabricGameTestSupport.storage(base),
                                    StorageStackBE.SLOTS,
                                    offered,
                                    false)
                            .getCount(),
                    "Denied growth remainder");
            check(probe.invoked().get(), "Automation skipped the placement query");
            // Fabric's FakePlayer.get caches one player per level and profile.
            @SuppressWarnings("ReferenceEquality")
            boolean askedByActor =
                    probe.actor().get()
                            == PlatformServices.editAuthority().automationActor(helper.getLevel());
            check(askedByActor, "Protection query lost the automation actor");
            check(probe.sawAir().get(), "Automation queried protection after placement");
            check(!probe.syntheticClick().get(), "Automation fabricated a block-use callback");
            helper.assertBlockNotPresent(CommonRegistry.storageStackBlock(), ORIGIN.above());
        } finally {
            PLACEMENT_PROBES.remove(key);
        }
        helper.succeed();
    }

    /**
     * See {@link
     * ProtectionChecks#adventureModeRefusesRotationAndPermanenceButNotDepositOrExtraction}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void adventureModeRefusesRotationAndPermanenceButNotDepositOrExtraction(
            GameTestHelper helper) {
        ProtectionChecks.adventureModeRefusesRotationAndPermanenceButNotDepositOrExtraction(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ProtectionChecks#adventureExtractionKeepsEmptyBlock}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void adventureExtractionKeepsEmptyBlock(GameTestHelper helper) {
        ProtectionChecks.adventureExtractionKeepsEmptyBlock(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ProtectionChecks#placementReplacesClickedVegetation}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void placementReplacesClickedVegetation(GameTestHelper helper) {
        ProtectionChecks.placementReplacesClickedVegetation(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ProtectionChecks#automationUsesSharedIdentity}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void automationUsesSharedIdentity(GameTestHelper helper) {
        ProtectionChecks.automationUsesSharedIdentity(helper);
    }

    /**
     * No in-game form: this guards that Fabric backs the shared SomeStacks automation identity with
     * Fabric API's fake player, which protection mods recognize as a machine and whose connection
     * discards the packets vanilla code sends it.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void automationActorUsesVersionSpecificPlayer(GameTestHelper helper) {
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
     * A neighboring deposit consults protection for its destination before anything is placed
     * there.
     *
     * <p>To reproduce in-game: stand outside a claim and click toward a denied destination inside
     * it. Fabric consults that destination while it is still air and places nothing there.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void destinationConsultationRunsBeforePlacement(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = FakePlayer.get(level);
        BlockPos target = helper.absolutePos(ORIGIN);
        TestTarget key = new TestTarget(level, target);
        PlacementProbe probe =
                new PlacementProbe(
                        InteractionResult.FAIL,
                        new AtomicBoolean(),
                        new AtomicBoolean(),
                        new AtomicReference<>(),
                        new AtomicBoolean());
        PLACEMENT_PROBES.put(key, probe);
        try {
            check(
                    !WorldEdits.placeChecked(
                            player,
                            level,
                            target,
                            Blocks.STONE.defaultBlockState(),
                            Direction.DOWN,
                            Shapes.block()),
                    "A handled destination consultation permitted placement");
        } finally {
            PLACEMENT_PROBES.remove(key);
        }

        check(probe.invoked().get(), "Fabric did not consult the placement destination");
        check(probe.sawAir().get(), "Fabric consulted protection only after placement");
        check(!probe.syntheticClick().get(), "Placement fabricated a block-use callback");
        helper.assertBlockNotPresent(Blocks.STONE, ORIGIN);
        helper.succeed();
    }

    /**
     * See {@link ProtectionChecks#playerExtractionUsesPlayerForCleanup}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void playerExtractionUsesPlayerForCleanup(GameTestHelper helper) {
        ProtectionChecks.playerExtractionUsesPlayerForCleanup(
                helper,
                FabricGameTestSupport.playerFactory(helper),
                ProtectionGameTests::observeRemoval);
    }

    /**
     * See {@link ProtectionChecks#playerStorageSettlementUsesPlayerForCleanup}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void playerStorageSettlementUsesPlayerForCleanup(GameTestHelper helper) {
        ProtectionChecks.playerStorageSettlementUsesPlayerForCleanup(
                helper,
                FabricGameTestSupport.playerFactory(helper),
                ProtectionGameTests::observeRemoval);
    }

    /**
     * See {@link ProtectionChecks#settleKeepsAnEmptyTopBlockWhoseRemovalIsRefused}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void settleKeepsAnEmptyTopBlockWhoseRemovalIsRefused(GameTestHelper helper) {
        ProtectionChecks.settleKeepsAnEmptyTopBlockWhoseRemovalIsRefused(
                helper, ProtectionGameTests::observeRemoval);
    }

    /**
     * See {@link ProtectionChecks#refusedRemovalStillLetsTheBarsAboveComeDown}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void refusedRemovalStillLetsTheBarsAboveComeDown(GameTestHelper helper) {
        ProtectionChecks.refusedRemovalStillLetsTheBarsAboveComeDown(
                helper,
                FabricGameTestSupport.playerFactory(helper),
                ProtectionGameTests::observeRemoval);
    }

    /**
     * See {@link ProtectionChecks#checkedPlacementPlacesInBoundsAndRejectsOutsideBuildHeight}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void checkedPlacementPlacesInBoundsAndRejectsOutsideBuildHeight(GameTestHelper helper) {
        ProtectionChecks.checkedPlacementPlacesInBoundsAndRejectsOutsideBuildHeight(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ProtectionChecks#checkedPlacementRejectsAnObstructingEntity}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void checkedPlacementRejectsAnObstructingEntity(GameTestHelper helper) {
        ProtectionChecks.checkedPlacementRejectsAnObstructingEntity(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ProtectionChecks#creativeDepositFillsTheStackWithoutSpendingTheHand}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void creativeDepositFillsTheStackWithoutSpendingTheHand(GameTestHelper helper) {
        ProtectionChecks.creativeDepositFillsTheStackWithoutSpendingTheHand(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ProtectionChecks#playerPlacementAndGrowthAwardPlacedBlock}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void playerPlacementAndGrowthAwardPlacedBlock(GameTestHelper helper) {
        ProtectionChecks.playerPlacementAndGrowthAwardPlacedBlock(
                helper, FabricGameTestSupport.advancementPlayerFactory(helper));
    }

    /**
     * See {@link ProtectionChecks#placementIntoWaterKeepsTheWater}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void placementIntoWaterKeepsTheWater(GameTestHelper helper) {
        ProtectionChecks.placementIntoWaterKeepsTheWater(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ProtectionChecks#adjacentDepositsFillGroundedCells}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void adjacentDepositsFillGroundedCells(GameTestHelper helper) {
        ProtectionChecks.adjacentDepositsFillGroundedCells(
                helper, FabricGameTestSupport.playerFactory(helper));
        helper.succeed();
    }

    /**
     * Destination protection queries can refuse neighboring deposits. To reproduce in-game: deny
     * block use at a stack with a Common Protection API claim, then modifier-click its support
     * through an empty cell. No item moves.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void adjacentDepositsHonorProtectionQueries(GameTestHelper helper) {
        TestTarget key = new TestTarget(helper.getLevel(), helper.absolutePos(ORIGIN));
        PlacementProbe probe =
                new PlacementProbe(
                        InteractionResult.FAIL,
                        new AtomicBoolean(),
                        new AtomicBoolean(),
                        new AtomicReference<>(),
                        new AtomicBoolean());
        PLACEMENT_PROBES.put(key, probe);
        try {
            ProtectionChecks.checkAdjacentAndDirectDeposits(
                    helper, FabricGameTestSupport.playerFactory(helper), false);
            check(probe.invoked().get(), "Fabric did not consult the neighbor deposit destination");
            check(!WorldEdits.isConsultingAdjacent(), "Destination consultation guard leaked");
            check(
                    !probe.syntheticClick().get(),
                    "Neighbor deposit fabricated a block-use callback");
        } finally {
            PLACEMENT_PROBES.remove(key);
        }
        helper.succeed();
    }

    /**
     * Identifies one probed position in one level.
     *
     * @param level the level holding the position
     * @param pos the absolute block position
     */
    record TestTarget(Level level, BlockPos pos) {}

    /**
     * A test's answer to protection consultations at one position, with what the consultation and
     * block-use callback observed there.
     *
     * @param result the result the probe answers with; {@code PASS} allows the action and anything
     *     else denies it
     * @param invoked set once a protection consultation reaches the probe
     * @param sawAir set to whether the position was air when the consultation ran
     * @param actor set to the player the last consultation was for, or null when none was known
     * @param syntheticClick set once a block-use callback fires at the position
     */
    record PlacementProbe(
            InteractionResult result,
            AtomicBoolean invoked,
            AtomicBoolean sawAir,
            AtomicReference<Player> actor,
            AtomicBoolean syntheticClick) {}

    private record RemovalProbe(Predicate<Player> allowed, Consumer<Player> actor) {}

    /**
     * See {@link ProtectionChecks#playerBarExtractionUsesPlayerForCleanup}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void playerBarExtractionUsesPlayerForCleanup(GameTestHelper helper) {
        ProtectionChecks.playerBarExtractionUsesPlayerForCleanup(
                helper,
                FabricGameTestSupport.playerFactory(helper),
                ProtectionGameTests::observeRemoval);
    }

    /**
     * See {@link ProtectionChecks#mixedStorageSettlementUsesAutomationForCleanup}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void mixedStorageSettlementUsesAutomationForCleanup(GameTestHelper helper) {
        ProtectionChecks.mixedStorageSettlementUsesAutomationForCleanup(
                helper,
                FabricGameTestSupport.playerFactory(helper),
                FabricGameTestSupport::automation,
                ProtectionGameTests::observeRemoval);
    }

    /**
     * See {@link ProtectionChecks#breakingAStackChargesItsCleanupToTheBreaker}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void breakingAStackChargesItsCleanupToTheBreaker(GameTestHelper helper) {
        ProtectionChecks.breakingAStackChargesItsCleanupToTheBreaker(
                helper,
                FabricGameTestSupport.playerFactory(helper),
                ProtectionGameTests::observeRemoval);
    }

    /**
     * Placement and neighboring deposits are allowed when no protection provider objects.
     *
     * <p>To reproduce in-game outside any claim: place a stack against an ordinary block, then
     * modifier-click through empty grounded cells at their support. Both placement and neighboring
     * deposits work when no protection provider objects.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void placementAndAdjacentDepositsWorkWithoutClaims(GameTestHelper helper) {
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
                helper, FabricGameTestSupport.playerFactory(helper), true);
        helper.succeed();
    }

    /**
     * See {@link ProtectionChecks#playerPlacementAndGrowthAnswerToLoaderVeto}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void playerPlacementAndGrowthAnswerToLoaderVeto(GameTestHelper helper) {
        ProtectionChecks.playerPlacementAndGrowthAnswerToLoaderVeto(
                helper,
                FabricGameTestSupport.playerFactory(helper),
                ProtectionGameTests::vetoPlacement);
    }

    /**
     * Refuses Common Protection API placement queries at {@code pos} through this holder's
     * provider, as a claim mod does.
     */
    private static Runnable vetoPlacement(ServerLevel level, BlockPos pos) {
        TestTarget key = new TestTarget(level, pos);
        PLACEMENT_PROBES.put(
                key,
                new PlacementProbe(
                        InteractionResult.FAIL,
                        new AtomicBoolean(),
                        new AtomicBoolean(),
                        new AtomicReference<>(),
                        new AtomicBoolean()));
        return () -> PLACEMENT_PROBES.remove(key);
    }

    /**
     * Denies block use at {@code pos} by failing the default-phase {@code UseBlockCallback}, which
     * runs before the mod's gesture phase, as a claim mod does.
     */
    private static Runnable denyBlockUse(ServerLevel level, BlockPos pos) {
        TestTarget key = new TestTarget(level, pos);
        BLOCK_USE_DENIALS.add(key);
        return () -> BLOCK_USE_DENIALS.remove(key);
    }

    private static Runnable observeRemoval(
            ServerLevel level, BlockPos pos, Consumer<Player> observed, Predicate<Player> allowed) {
        TestTarget key = new TestTarget(level, pos);
        REMOVAL_PROBES.put(key, new RemovalProbe(allowed, observed));
        return () -> REMOVAL_PROBES.remove(key);
    }

    // Growth under protection
    //
    // A storage insertion aimed at a slot past what the run holds is the one that grows it, and it
    // checks the position above the run before promising the caller anything, so a simulation and
    // the commit that follows agree about a position growth cannot have. The three tests below
    // stage that with the world border. Spawn protection, the other half of the same predicate,
    // cannot be staged here: it is implemented on DedicatedServer, and the server running these
    // tests is not one.

    /**
     * See {@link ProtectionChecks#storageGrowthAnswersToProtectionInSimulationAndCommit}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void storageGrowthAnswersToProtectionInSimulationAndCommit(GameTestHelper helper) {
        ProtectionChecks.storageGrowthAnswersToProtectionInSimulationAndCommit(
                helper, FabricGameTestSupport::automation);
    }

    /**
     * See {@link ProtectionChecks#singlesGrowthAnswersToProtectionInSimulationAndCommit}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void singlesGrowthAnswersToProtectionInSimulationAndCommit(GameTestHelper helper) {
        ProtectionChecks.singlesGrowthAnswersToProtectionInSimulationAndCommit(
                helper, FabricGameTestSupport::automation);
    }

    /**
     * See {@link ProtectionChecks#barGrowthAnswersToProtectionInSimulationAndCommit}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void barGrowthAnswersToProtectionInSimulationAndCommit(GameTestHelper helper) {
        ProtectionChecks.barGrowthAnswersToProtectionInSimulationAndCommit(
                helper, FabricGameTestSupport::automation);
    }

    // Growth through entities

    /**
     * See {@link ProtectionChecks#storageGrowthRejectsAnObstructingEntityInSimulationAndCommit}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void storageGrowthRejectsAnObstructingEntityInSimulationAndCommit(
            GameTestHelper helper) {
        ProtectionChecks.storageGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                helper, FabricGameTestSupport::automation);
    }

    /**
     * See {@link ProtectionChecks#singlesGrowthRejectsAnObstructingEntityInSimulationAndCommit}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void singlesGrowthRejectsAnObstructingEntityInSimulationAndCommit(
            GameTestHelper helper) {
        ProtectionChecks.singlesGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                helper, FabricGameTestSupport::automation);
    }

    /**
     * See {@link ProtectionChecks#barGrowthRejectsAnObstructingEntityInSimulationAndCommit}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void barGrowthRejectsAnObstructingEntityInSimulationAndCommit(GameTestHelper helper) {
        ProtectionChecks.barGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                helper, FabricGameTestSupport::automation);
    }

    /**
     * See {@link InteractionChecks#deniedCleanupEmitsOnlyBlockChange}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void deniedCleanupEmitsOnlyBlockChange(GameTestHelper helper) {
        InteractionChecks.deniedCleanupEmitsOnlyBlockChange(
                helper,
                FabricGameTestSupport.playerFactory(helper),
                ProtectionGameTests::observeRemoval);
    }

    /**
     * A neighboring deposit that the Common Protection API allows goes through.
     *
     * <p>To reproduce in-game: hold the modifier and click a neighboring face toward a Singles
     * Stack allowed by Common Protection API. One item is deposited.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void allowedAdjacentDepositUsesProtectionQuery(GameTestHelper helper) {
        TestTarget key = new TestTarget(helper.getLevel(), helper.absolutePos(ORIGIN));
        PlacementProbe probe =
                new PlacementProbe(
                        InteractionResult.PASS,
                        new AtomicBoolean(),
                        new AtomicBoolean(),
                        new AtomicReference<>(),
                        new AtomicBoolean());
        PLACEMENT_PROBES.put(key, probe);
        try {
            ProtectionChecks.checkAdjacentAndDirectDeposits(
                    helper, FabricGameTestSupport.playerFactory(helper), true);
            check(probe.invoked().get(), "Neighbor deposit skipped protection");
            check(
                    !probe.syntheticClick().get(),
                    "Neighbor deposit fabricated a block-use callback");
        } finally {
            PLACEMENT_PROBES.remove(key);
        }
        helper.succeed();
    }

    /**
     * See {@link InteractionChecks#blockUseDenialFreezesStackGestures}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void blockUseDenialFreezesStackGestures(GameTestHelper helper) {
        InteractionChecks.blockUseDenialFreezesStackGestures(
                helper,
                FabricGameTestSupport.playerFactory(helper),
                ProtectionGameTests::denyBlockUse);
    }
}
