package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.function.Consumer;

/**
 * Storage pile behavior in a live level: deposits filling partial stacks before empty ones, growth
 * when a pile fills, capability insertion addressing the specified slot, obstruction refusing
 * growth, and settling consolidating, packing, and sorting.
 */
@GameTestHolder(SomeStacksCommon.MODID)
@PrefixGameTestTemplate(false)
public final class StoragePileGameTests {
    private StoragePileGameTests() {}

    /**
     * See {@link StoragePileChecks#depositFillsCompatiblePartialBeforeEmptySlot}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void depositFillsCompatiblePartialBeforeEmptySlot(GameTestHelper helper) {
        StoragePileChecks.depositFillsCompatiblePartialBeforeEmptySlot(helper);
    }

    /**
     * See {@link StoragePileChecks#fullPileGrowsByOneBlock}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void fullPileGrowsByOneBlock(GameTestHelper helper) {
        StoragePileChecks.fullPileGrowsByOneBlock(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link AutomationChecks#storageInsertionAnswersForTheSlotItIsGiven}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE, timeoutTicks = 20)
    public static void capabilityInsertionAnswersForTheSlotItIsGiven(GameTestHelper helper) {
        AutomationChecks.storageInsertionAnswersForTheSlotItIsGiven(
                helper, NeoForgeGameTestSupport::automation);
    }

    /**
     * See {@link AutomationChecks#storageObstructionPreventsGrowthAndSimulationReportsNoRoom}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void obstructionPreventsGrowthAndSimulationReportsNoRoom(GameTestHelper helper) {
        AutomationChecks.storageObstructionPreventsGrowthAndSimulationReportsNoRoom(
                helper, NeoForgeGameTestSupport::automation);
    }

    /**
     * See {@link StoragePileChecks#settleConsolidatesExactIdentityAndPacksDown}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void settleConsolidatesExactIdentityAndPacksDown(GameTestHelper helper) {
        StoragePileChecks.settleConsolidatesExactIdentityAndPacksDown(helper);
    }

    /**
     * See {@link StoragePileChecks#settleWritesOnlyChangedCellsWithFreshStacks}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void settleWritesOnlyChangedCellsWithFreshStacks(GameTestHelper helper) {
        StoragePileChecks.settleWritesOnlyChangedCellsWithFreshStacks(helper);
    }

    /**
     * See {@link StoragePileChecks#storedLightIsPerOccupiedSlotAndCapped}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE, timeoutTicks = 20)
    public static void storedLightIsPerOccupiedSlotAndCapped(GameTestHelper helper) {
        StoragePileChecks.storedLightIsPerOccupiedSlotAndCapped(helper);
    }

    /**
     * See {@link StoragePileChecks#extractionSettlesOnScheduledBlockTick}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE, timeoutTicks = 20)
    public static void extractionSettlesOnScheduledBlockTick(GameTestHelper helper) {
        StoragePileChecks.extractionSettlesOnScheduledBlockTick(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link StoragePileChecks#emptyTemporaryPileDisappearsButPermanentPileRemains}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void emptyTemporaryPileDisappearsButPermanentPileRemains(GameTestHelper helper) {
        StoragePileChecks.emptyTemporaryPileDisappearsButPermanentPileRemains(helper);
    }

    /**
     * See {@link AutomationChecks#storageFromEveryBlockAddressesTheSamePile}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void capabilityFromEveryBlockAddressesTheSamePile(GameTestHelper helper) {
        AutomationChecks.storageFromEveryBlockAddressesTheSamePile(
                helper, NeoForgeGameTestSupport::automation);
    }

    /**
     * See {@link StoragePileChecks#comparatorReadsTheWholePileFromEveryBlock}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void comparatorReadsTheWholePileFromEveryBlock(GameTestHelper helper) {
        StoragePileChecks.comparatorReadsTheWholePileFromEveryBlock(helper);
    }

    /**
     * See {@link StoragePileChecks#ordinaryPlacementBelowPermanentPileRepairsDerivedState}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE, timeoutTicks = 20)
    public static void ordinaryPlacementBelowPermanentPileRepairsDerivedState(
            GameTestHelper helper) {
        StoragePileChecks.ordinaryPlacementBelowPermanentPileRepairsDerivedState(helper);
    }

    /**
     * See {@link StoragePileChecks#breakingMiddleBlockDropsItsContentsAndSplitsThePile}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE, timeoutTicks = 20)
    public static void breakingMiddleBlockDropsItsContentsAndSplitsThePile(GameTestHelper helper) {
        StoragePileChecks.breakingMiddleBlockDropsItsContentsAndSplitsThePile(helper);
    }

    /**
     * See {@link StoragePileChecks#comparatorReservesZeroForAnEmptyPile}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void comparatorReservesZeroForAnEmptyPile(GameTestHelper helper) {
        StoragePileChecks.comparatorReservesZeroForAnEmptyPile(helper);
    }

    /**
     * See {@link StoragePileChecks#comparatorContributionLoadsAndTracksMutations}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void comparatorContributionLoadsAndTracksMutations(GameTestHelper helper) {
        StoragePileChecks.comparatorContributionLoadsAndTracksMutations(helper);
    }

    /**
     * See {@link StoragePileChecks#storageCapAppliesToPlayersAutomationAndSettlement}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void storageCapAppliesToPlayersAutomationAndSettlement(GameTestHelper helper) {
        StoragePileChecks.storageCapAppliesToPlayersAutomationAndSettlement(
                helper, NeoForgeGameTestSupport::automation);
    }

    /**
     * See {@link StoragePileChecks#storageDiskMigrationPreservesOverCapContents}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void storageDiskMigrationPreservesOverCapContents(GameTestHelper helper) {
        StoragePileChecks.storageDiskMigrationPreservesOverCapContents(helper);
    }

    /**
     * See {@link StoragePileChecks#comparatorFollowsAContentChange}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE, timeoutTicks = 20)
    public static void comparatorFollowsAContentChange(GameTestHelper helper) {
        StoragePileChecks.comparatorFollowsAContentChange(helper);
    }

    /**
     * See {@link AutomationChecks#vetoedAutomationGrowthIsRememberedForTheTick}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE, timeoutTicks = 20)
    public static void vetoedAutomationGrowthIsRememberedForTheTick(GameTestHelper helper) {
        BlockPos above = helper.absolutePos(GameTestScaffold.ORIGIN.above());
        Consumer<BlockEvent.EntityPlaceEvent> deny =
                event -> {
                    if (event.getPos().equals(above)) event.setCanceled(true);
                };
        AutomationChecks.vetoedAutomationGrowthIsRememberedForTheTick(
                helper,
                NeoForgeGameTestSupport::automation,
                () -> NeoForge.EVENT_BUS.addListener(deny),
                () -> NeoForge.EVENT_BUS.unregister(deny));
    }
}
