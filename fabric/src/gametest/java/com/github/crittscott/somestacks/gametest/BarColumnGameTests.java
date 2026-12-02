package com.github.crittscott.somestacks.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/**
 * Bar support and collapse in a live level: item validity, grounding at the bottom of a column,
 * footprint overlap deciding support across the alternating layer orientations, and the difference
 * between player extraction, which drops what it unsupports, and automated extraction, which
 * backfills from the top instead.
 */
public final class BarColumnGameTests {
    /**
     * Creates the GameTest holder that Fabric's GameTest API instantiates from the {@code
     * fabric-gametest} entrypoint.
     */
    public BarColumnGameTests() {}

    /**
     * See {@link BarColumnChecks#validityAndBottomGroundingAreEnforced}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void validityAndBottomGroundingAreEnforced(GameTestHelper helper) {
        BarColumnChecks.validityAndBottomGroundingAreEnforced(helper);
    }

    /**
     * See {@link BarColumnChecks#bricksAreBarItemsButBrickBlocksAreNot}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void bricksAreBarItemsButBrickBlocksAreNot(GameTestHelper helper) {
        BarColumnChecks.bricksAreBarItemsButBrickBlocksAreNot(helper);
    }

    /**
     * See {@link BarColumnChecks#upperBarRequiresOverlappingSupport}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void upperBarRequiresOverlappingSupport(GameTestHelper helper) {
        BarColumnChecks.upperBarRequiresOverlappingSupport(helper);
    }

    /**
     * See {@link BarColumnChecks#playerExtractionDropsUnsupportedBars}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void playerExtractionDropsUnsupportedBars(GameTestHelper helper) {
        BarColumnChecks.playerExtractionDropsUnsupportedBars(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link BarColumnChecks#supportedNeighborSurvivesPlayerExtraction}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void supportedNeighborSurvivesPlayerExtraction(GameTestHelper helper) {
        BarColumnChecks.supportedNeighborSurvivesPlayerExtraction(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link BarColumnChecks#differentlyOrientedSeamUsesFootprintOverlap}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void differentlyOrientedSeamUsesFootprintOverlap(GameTestHelper helper) {
        BarColumnChecks.differentlyOrientedSeamUsesFootprintOverlap(helper);
    }

    /**
     * See {@link BarColumnChecks#depositTraceStopsAtLastEmptyBeforeOccupiedBar}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void depositTraceStopsAtLastEmptyBeforeOccupiedBar(GameTestHelper helper) {
        BarColumnChecks.depositTraceStopsAtLastEmptyBeforeOccupiedBar(helper);
    }

    /**
     * See {@link AutomationChecks#barAutomationBackfillsWithoutDropping}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void automationBackfillsWithoutDropping(GameTestHelper helper) {
        AutomationChecks.barAutomationBackfillsWithoutDropping(
                helper, FabricGameTestSupport::automation);
    }

    /**
     * See {@link AutomationChecks#barInsertionAnswersForThePositionItIsGiven}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void storageInsertionAnswersForThePositionItIsGiven(GameTestHelper helper) {
        AutomationChecks.barInsertionAnswersForThePositionItIsGiven(
                helper, FabricGameTestSupport::automation);
    }

    /**
     * See {@link AutomationChecks#barBackfillKeepsAStoredItemNoLongerAccepted}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void backfillKeepsABarItWouldNoLongerAccept(GameTestHelper helper) {
        AutomationChecks.barBackfillKeepsAStoredItemNoLongerAccepted(
                helper, FabricGameTestSupport::automation);
    }

    /**
     * See {@link AutomationChecks#barSimulationDoesNotMutateExtraction}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void storageSimulationDoesNotMutateExtraction(GameTestHelper helper) {
        AutomationChecks.barSimulationDoesNotMutateExtraction(
                helper, FabricGameTestSupport::automation);
    }

    /**
     * See {@link BarColumnChecks#breakingLowerBlockCollapsesDependentUpperBlock}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void breakingLowerBlockCollapsesDependentUpperBlock(GameTestHelper helper) {
        BarColumnChecks.breakingLowerBlockCollapsesDependentUpperBlock(helper);
    }

    /**
     * See {@link BarColumnChecks#breakingFullColumnConsolidatesDrops}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void breakingFullColumnConsolidatesDrops(GameTestHelper helper) {
        BarColumnChecks.breakingFullColumnConsolidatesDrops(helper);
    }

    /**
     * See {@link BarColumnChecks#playerCascadeConsolidatesAcrossBlocks}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void playerCascadeConsolidatesAcrossBlocks(GameTestHelper helper) {
        BarColumnChecks.playerCascadeConsolidatesAcrossBlocks(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link BarColumnChecks#collapseDoesNotMergeDifferentComponents}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void collapseDoesNotMergeDifferentComponents(GameTestHelper helper) {
        BarColumnChecks.collapseDoesNotMergeDifferentComponents(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link BarColumnChecks#comparatorReservesZeroForAnEmptyColumn}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void comparatorReservesZeroForAnEmptyColumn(GameTestHelper helper) {
        BarColumnChecks.comparatorReservesZeroForAnEmptyColumn(helper);
    }

    /**
     * See {@link BarColumnChecks#comparatorReadsTheWholeColumnFromEveryBlock}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void comparatorReadsTheWholeColumnFromEveryBlock(GameTestHelper helper) {
        BarColumnChecks.comparatorReadsTheWholeColumnFromEveryBlock(helper);
    }

    /**
     * See {@link BarColumnChecks#comparatorFollowsAColumnLosingABlock}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void comparatorFollowsAColumnLosingABlock(GameTestHelper helper) {
        BarColumnChecks.comparatorFollowsAColumnLosingABlock(helper);
    }

    /**
     * See {@link BarColumnChecks#contentsDropWithBlockDropsDisabled}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void contentsDropWithBlockDropsDisabled(GameTestHelper helper) {
        BarColumnChecks.contentsDropWithBlockDropsDisabled(helper);
    }
}
