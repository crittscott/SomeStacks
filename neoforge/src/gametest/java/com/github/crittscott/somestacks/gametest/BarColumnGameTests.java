package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Bar support and collapse in a live level: item validity, grounding at the bottom of a column,
 * footprint overlap deciding support across the alternating layer orientations, and the difference
 * between player extraction, which drops what it unsupports, and automated extraction, which
 * backfills from the top instead.
 */
@GameTestHolder(SomeStacksCommon.MODID)
@PrefixGameTestTemplate(false)
public final class BarColumnGameTests {
    private BarColumnGameTests() {}

    /**
     * See {@link BarColumnChecks#validityAndBottomGroundingAreEnforced}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void validityAndBottomGroundingAreEnforced(GameTestHelper helper) {
        BarColumnChecks.validityAndBottomGroundingAreEnforced(helper);
    }

    /**
     * See {@link BarColumnChecks#bricksAreBarItemsButBrickBlocksAreNot}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void bricksAreBarItemsButBrickBlocksAreNot(GameTestHelper helper) {
        BarColumnChecks.bricksAreBarItemsButBrickBlocksAreNot(helper);
    }

    /**
     * See {@link BarColumnChecks#upperBarRequiresOverlappingSupport}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void upperBarRequiresOverlappingSupport(GameTestHelper helper) {
        BarColumnChecks.upperBarRequiresOverlappingSupport(helper);
    }

    /**
     * See {@link BarColumnChecks#playerExtractionDropsUnsupportedBars}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void playerExtractionDropsUnsupportedBars(GameTestHelper helper) {
        BarColumnChecks.playerExtractionDropsUnsupportedBars(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link BarColumnChecks#supportedNeighborSurvivesPlayerExtraction}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void supportedNeighborSurvivesPlayerExtraction(GameTestHelper helper) {
        BarColumnChecks.supportedNeighborSurvivesPlayerExtraction(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link BarColumnChecks#differentlyOrientedSeamUsesFootprintOverlap}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void differentlyOrientedSeamUsesFootprintOverlap(GameTestHelper helper) {
        BarColumnChecks.differentlyOrientedSeamUsesFootprintOverlap(helper);
    }

    /**
     * See {@link BarColumnChecks#depositTraceStopsAtLastEmptyBeforeOccupiedBar}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void depositTraceStopsAtLastEmptyBeforeOccupiedBar(GameTestHelper helper) {
        BarColumnChecks.depositTraceStopsAtLastEmptyBeforeOccupiedBar(helper);
    }

    /**
     * See {@link AutomationChecks#barAutomationBackfillsWithoutDropping}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void automationBackfillsWithoutDropping(GameTestHelper helper) {
        AutomationChecks.barAutomationBackfillsWithoutDropping(
                helper, NeoForgeGameTestSupport::automation);
    }

    /**
     * See {@link AutomationChecks#barInsertionAnswersForThePositionItIsGiven}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void capabilityInsertionAnswersForThePositionItIsGiven(GameTestHelper helper) {
        AutomationChecks.barInsertionAnswersForThePositionItIsGiven(
                helper, NeoForgeGameTestSupport::automation);
    }

    /**
     * See {@link AutomationChecks#barBackfillKeepsAStoredItemNoLongerAccepted}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void backfillKeepsABarItWouldNoLongerAccept(GameTestHelper helper) {
        AutomationChecks.barBackfillKeepsAStoredItemNoLongerAccepted(
                helper, NeoForgeGameTestSupport::automation);
    }

    /**
     * See {@link AutomationChecks#barSimulationDoesNotMutateExtraction}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void capabilitySimulationDoesNotMutateExtraction(GameTestHelper helper) {
        AutomationChecks.barSimulationDoesNotMutateExtraction(
                helper, NeoForgeGameTestSupport::automation);
    }

    /**
     * See {@link BarColumnChecks#breakingLowerBlockCollapsesDependentUpperBlock}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void breakingLowerBlockCollapsesDependentUpperBlock(GameTestHelper helper) {
        BarColumnChecks.breakingLowerBlockCollapsesDependentUpperBlock(helper);
    }

    /**
     * See {@link BarColumnChecks#breakingFullColumnConsolidatesDrops}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void breakingFullColumnConsolidatesDrops(GameTestHelper helper) {
        BarColumnChecks.breakingFullColumnConsolidatesDrops(helper);
    }

    /**
     * See {@link BarColumnChecks#playerCascadeConsolidatesAcrossBlocks}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void playerCascadeConsolidatesAcrossBlocks(GameTestHelper helper) {
        BarColumnChecks.playerCascadeConsolidatesAcrossBlocks(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link BarColumnChecks#collapseDoesNotMergeDifferentComponents}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void collapseDoesNotMergeDifferentComponents(GameTestHelper helper) {
        BarColumnChecks.collapseDoesNotMergeDifferentComponents(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link BarColumnChecks#comparatorReservesZeroForAnEmptyColumn}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void comparatorReservesZeroForAnEmptyColumn(GameTestHelper helper) {
        BarColumnChecks.comparatorReservesZeroForAnEmptyColumn(helper);
    }

    /**
     * See {@link BarColumnChecks#comparatorReadsTheWholeColumnFromEveryBlock}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void comparatorReadsTheWholeColumnFromEveryBlock(GameTestHelper helper) {
        BarColumnChecks.comparatorReadsTheWholeColumnFromEveryBlock(helper);
    }

    /**
     * See {@link BarColumnChecks#comparatorFollowsAColumnLosingABlock}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void comparatorFollowsAColumnLosingABlock(GameTestHelper helper) {
        BarColumnChecks.comparatorFollowsAColumnLosingABlock(helper);
    }

    /**
     * See {@link BarColumnChecks#contentsDropWithBlockDropsDisabled}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void contentsDropWithBlockDropsDisabled(GameTestHelper helper) {
        BarColumnChecks.contentsDropWithBlockDropsDisabled(helper);
    }
}
