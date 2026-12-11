package com.github.crittscott.somestacks.gametest;

import net.minecraft.gametest.framework.GameTestHelper;

/**
 * Bar support and collapse in a live level: item validity, grounding at the bottom of a column,
 * footprint overlap deciding support across the alternating layer orientations, and the difference
 * between player extraction, which drops what it unsupports, and automated extraction, which
 * backfills from the top instead.
 */
public final class BarColumnGameTests {
    /** Creates a holder instance; the tests themselves are static methods. */
    public BarColumnGameTests() {}

    /**
     * See {@link BarColumnChecks#validityAndBottomGroundingAreEnforced}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void validityAndBottomGroundingAreEnforced(GameTestHelper helper) {
        BarColumnChecks.validityAndBottomGroundingAreEnforced(helper);
    }

    /**
     * See {@link BarColumnChecks#bricksAreBarItemsButBrickBlocksAreNot}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void bricksAreBarItemsButBrickBlocksAreNot(GameTestHelper helper) {
        BarColumnChecks.bricksAreBarItemsButBrickBlocksAreNot(helper);
    }

    /**
     * See {@link BarColumnChecks#upperBarRequiresOverlappingSupport}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void upperBarRequiresOverlappingSupport(GameTestHelper helper) {
        BarColumnChecks.upperBarRequiresOverlappingSupport(helper);
    }

    /**
     * See {@link BarColumnChecks#playerExtractionDropsUnsupportedBars}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void playerExtractionDropsUnsupportedBars(GameTestHelper helper) {
        BarColumnChecks.playerExtractionDropsUnsupportedBars(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link BarColumnChecks#supportedNeighborSurvivesPlayerExtraction}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void supportedNeighborSurvivesPlayerExtraction(GameTestHelper helper) {
        BarColumnChecks.supportedNeighborSurvivesPlayerExtraction(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link BarColumnChecks#differentlyOrientedSeamUsesFootprintOverlap}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void differentlyOrientedSeamUsesFootprintOverlap(GameTestHelper helper) {
        BarColumnChecks.differentlyOrientedSeamUsesFootprintOverlap(helper);
    }

    /**
     * See {@link BarColumnChecks#depositTraceStopsAtLastEmptyBeforeOccupiedBar}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void depositTraceStopsAtLastEmptyBeforeOccupiedBar(GameTestHelper helper) {
        BarColumnChecks.depositTraceStopsAtLastEmptyBeforeOccupiedBar(helper);
    }

    /**
     * See {@link AutomationChecks#barAutomationBackfillsWithoutDropping}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void automationBackfillsWithoutDropping(GameTestHelper helper) {
        AutomationChecks.barAutomationBackfillsWithoutDropping(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * See {@link AutomationChecks#barInsertionAnswersForThePositionItIsGiven}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void capabilityInsertionAnswersForThePositionItIsGiven(GameTestHelper helper) {
        AutomationChecks.barInsertionAnswersForThePositionItIsGiven(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * See {@link AutomationChecks#barBackfillKeepsAStoredItemNoLongerAccepted}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void backfillKeepsABarItWouldNoLongerAccept(GameTestHelper helper) {
        AutomationChecks.barBackfillKeepsAStoredItemNoLongerAccepted(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * See {@link AutomationChecks#barSimulationDoesNotMutateExtraction}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void capabilitySimulationDoesNotMutateExtraction(GameTestHelper helper) {
        AutomationChecks.barSimulationDoesNotMutateExtraction(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * See {@link BarColumnChecks#breakingLowerBlockCollapsesDependentUpperBlock}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void breakingLowerBlockCollapsesDependentUpperBlock(GameTestHelper helper) {
        BarColumnChecks.breakingLowerBlockCollapsesDependentUpperBlock(helper);
    }

    /**
     * See {@link BarColumnChecks#breakingFullColumnConsolidatesDrops}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void breakingFullColumnConsolidatesDrops(GameTestHelper helper) {
        BarColumnChecks.breakingFullColumnConsolidatesDrops(helper);
    }

    /**
     * See {@link BarColumnChecks#playerCascadeConsolidatesAcrossBlocks}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void playerCascadeConsolidatesAcrossBlocks(GameTestHelper helper) {
        BarColumnChecks.playerCascadeConsolidatesAcrossBlocks(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link BarColumnChecks#collapseDoesNotMergeDifferentComponents}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void collapseDoesNotMergeDifferentComponents(GameTestHelper helper) {
        BarColumnChecks.collapseDoesNotMergeDifferentComponents(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link BarColumnChecks#contentsDropWithBlockDropsDisabled}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void contentsDropWithBlockDropsDisabled(GameTestHelper helper) {
        BarColumnChecks.contentsDropWithBlockDropsDisabled(helper);
    }
}
