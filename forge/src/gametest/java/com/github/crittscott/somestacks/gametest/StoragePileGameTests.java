package com.github.crittscott.somestacks.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.listener.EventListener;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

/**
 * Storage pile behavior in a live level: deposits filling partial stacks before empty ones, growth
 * when a pile fills, capability insertion addressing the specified slot, obstruction refusing
 * growth, and settling consolidating, packing, and sorting.
 */
public final class StoragePileGameTests {
    /** Creates a holder instance; the tests themselves are static methods. */
    public StoragePileGameTests() {}

    /**
     * See {@link StoragePileChecks#depositFillsCompatiblePartialBeforeEmptySlot}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void depositFillsCompatiblePartialBeforeEmptySlot(GameTestHelper helper) {
        StoragePileChecks.depositFillsCompatiblePartialBeforeEmptySlot(helper);
    }

    /**
     * See {@link StoragePileChecks#fullPileGrowsByOneBlock}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void fullPileGrowsByOneBlock(GameTestHelper helper) {
        StoragePileChecks.fullPileGrowsByOneBlock(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link AutomationChecks#storageInsertionAnswersForTheSlotItIsGiven}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void capabilityInsertionAnswersForTheSlotItIsGiven(GameTestHelper helper) {
        AutomationChecks.storageInsertionAnswersForTheSlotItIsGiven(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * See {@link AutomationChecks#storageObstructionPreventsGrowthAndSimulationReportsNoRoom}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void obstructionPreventsGrowthAndSimulationReportsNoRoom(GameTestHelper helper) {
        AutomationChecks.storageObstructionPreventsGrowthAndSimulationReportsNoRoom(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * See {@link StoragePileChecks#settleConsolidatesExactIdentityAndPacksDown}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void settleConsolidatesExactIdentityAndPacksDown(GameTestHelper helper) {
        StoragePileChecks.settleConsolidatesExactIdentityAndPacksDown(helper);
    }

    /**
     * See {@link StoragePileChecks#settleWritesOnlyChangedCellsWithFreshStacks}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void settleWritesOnlyChangedCellsWithFreshStacks(GameTestHelper helper) {
        StoragePileChecks.settleWritesOnlyChangedCellsWithFreshStacks(helper);
    }

    /**
     * See {@link StoragePileChecks#storedLightIsPerOccupiedSlotAndCapped}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void storedLightIsPerOccupiedSlotAndCapped(GameTestHelper helper) {
        StoragePileChecks.storedLightIsPerOccupiedSlotAndCapped(helper);
    }

    /**
     * See {@link StoragePileChecks#extractionSettlesOnScheduledBlockTick}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void extractionSettlesOnScheduledBlockTick(GameTestHelper helper) {
        StoragePileChecks.extractionSettlesOnScheduledBlockTick(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link StoragePileChecks#emptyTemporaryPileDisappearsButPermanentPileRemains}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void emptyTemporaryPileDisappearsButPermanentPileRemains(GameTestHelper helper) {
        StoragePileChecks.emptyTemporaryPileDisappearsButPermanentPileRemains(helper);
    }

    /**
     * See {@link AutomationChecks#storageFromEveryBlockAddressesTheSamePile}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void capabilityFromEveryBlockAddressesTheSamePile(GameTestHelper helper) {
        AutomationChecks.storageFromEveryBlockAddressesTheSamePile(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * See {@link StoragePileChecks#comparatorReadsTheWholePileFromEveryBlock}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void comparatorReadsTheWholePileFromEveryBlock(GameTestHelper helper) {
        StoragePileChecks.comparatorReadsTheWholePileFromEveryBlock(helper);
    }

    /**
     * See {@link StoragePileChecks#ordinaryPlacementBelowPermanentPileRepairsDerivedState}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void ordinaryPlacementBelowPermanentPileRepairsDerivedState(
            GameTestHelper helper) {
        StoragePileChecks.ordinaryPlacementBelowPermanentPileRepairsDerivedState(helper);
    }

    /**
     * See {@link StoragePileChecks#breakingMiddleBlockDropsItsContentsAndSplitsThePile}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void breakingMiddleBlockDropsItsContentsAndSplitsThePile(GameTestHelper helper) {
        StoragePileChecks.breakingMiddleBlockDropsItsContentsAndSplitsThePile(helper);
    }

    /**
     * See {@link StoragePileChecks#comparatorReservesZeroForAnEmptyPile}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void comparatorReservesZeroForAnEmptyPile(GameTestHelper helper) {
        StoragePileChecks.comparatorReservesZeroForAnEmptyPile(helper);
    }

    /**
     * See {@link StoragePileChecks#comparatorContributionLoadsAndTracksMutations}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void comparatorContributionLoadsAndTracksMutations(GameTestHelper helper) {
        StoragePileChecks.comparatorContributionLoadsAndTracksMutations(helper);
    }

    /**
     * See {@link StoragePileChecks#storageCapAppliesToPlayersAutomationAndSettlement}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void storageCapAppliesToPlayersAutomationAndSettlement(GameTestHelper helper) {
        StoragePileChecks.storageCapAppliesToPlayersAutomationAndSettlement(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * See {@link StoragePileChecks#storageDiskMigrationPreservesOverCapContents}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void storageDiskMigrationPreservesOverCapContents(GameTestHelper helper) {
        StoragePileChecks.storageDiskMigrationPreservesOverCapContents(helper);
    }

    /**
     * See {@link StoragePileChecks#comparatorFollowsAContentChange}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void comparatorFollowsAContentChange(GameTestHelper helper) {
        StoragePileChecks.comparatorFollowsAContentChange(helper);
    }

    /**
     * See {@link AutomationChecks#vetoedAutomationGrowthIsRememberedForTheTick}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void vetoedAutomationGrowthIsRememberedForTheTick(GameTestHelper helper) {
        BlockPos above = helper.absolutePos(GameTestScaffold.ORIGIN.above());
        AtomicInteger refused = new AtomicInteger();
        Predicate<BlockEvent.EntityPlaceEvent> deny =
                event -> {
                    if (!event.getPos().equals(above)) return false;
                    refused.incrementAndGet();
                    return true;
                };
        AtomicReference<EventListener> listener = new AtomicReference<>();
        // A simulated insertion places nothing, so only the commit fires the event.
        AutomationChecks.vetoedAutomationGrowthIsRememberedForTheTick(
                helper,
                ForgeGameTestSupport::automation,
                false,
                () -> listener.set(BlockEvent.EntityPlaceEvent.BUS.addListener(deny)),
                () ->
                        BlockEvent.EntityPlaceEvent.BUS.removeListener(
                                Objects.requireNonNull(
                                        listener.get(), "Placement veto listener was not added")),
                refused::get);
    }
}
