package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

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
     * Loader entry point for {@link BarColumnChecks#validityAndBottomGroundingAreEnforced}; see
     * that method for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void validityAndBottomGroundingAreEnforced(GameTestHelper helper) {
        BarColumnChecks.validityAndBottomGroundingAreEnforced(helper);
    }

    /**
     * See {@link BarColumnChecks#barAdmissionFollowsTheIngotTag}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void barAdmissionFollowsTheIngotTag(GameTestHelper helper) {
        BarColumnChecks.barAdmissionFollowsTheIngotTag(helper);
    }

    /**
     * Loader entry point for {@link BarColumnChecks#upperBarRequiresOverlappingSupport}; see that
     * method for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void upperBarRequiresOverlappingSupport(GameTestHelper helper) {
        BarColumnChecks.upperBarRequiresOverlappingSupport(helper);
    }

    /**
     * Loader entry point for {@link BarColumnChecks#playerExtractionDropsUnsupportedBars}; see that
     * method for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void playerExtractionDropsUnsupportedBars(GameTestHelper helper) {
        BarColumnChecks.playerExtractionDropsUnsupportedBars(
                helper, ForgeGameTestSupport.players(helper), ForgeGameTestSupport::click);
    }

    /**
     * Loader entry point for {@link BarColumnChecks#supportedNeighborSurvivesPlayerExtraction}; see
     * that method for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void supportedNeighborSurvivesPlayerExtraction(GameTestHelper helper) {
        BarColumnChecks.supportedNeighborSurvivesPlayerExtraction(
                helper, ForgeGameTestSupport.players(helper), ForgeGameTestSupport::click);
    }

    /**
     * Loader entry point for {@link BarColumnChecks#differentlyOrientedSeamUsesFootprintOverlap};
     * see that method for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void differentlyOrientedSeamUsesFootprintOverlap(GameTestHelper helper) {
        BarColumnChecks.differentlyOrientedSeamUsesFootprintOverlap(helper);
    }

    /**
     * Loader entry point for {@link BarColumnChecks#automationBackfillsWithoutDropping}; see that
     * method for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void automationBackfillsWithoutDropping(GameTestHelper helper) {
        BarColumnChecks.automationBackfillsWithoutDropping(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * Loader entry point for {@link
     * BarColumnChecks#capabilityInsertionAnswersForThePositionItIsGiven}; see that method for the
     * scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void capabilityInsertionAnswersForThePositionItIsGiven(GameTestHelper helper) {
        BarColumnChecks.capabilityInsertionAnswersForThePositionItIsGiven(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * Loader entry point for {@link BarColumnChecks#backfillKeepsABarItWouldNoLongerAccept}; see
     * that method for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void backfillKeepsABarItWouldNoLongerAccept(GameTestHelper helper) {
        BarColumnChecks.backfillKeepsABarItWouldNoLongerAccept(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * Loader entry point for {@link BarColumnChecks#capabilitySimulationDoesNotMutateExtraction};
     * see that method for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void capabilitySimulationDoesNotMutateExtraction(GameTestHelper helper) {
        BarColumnChecks.capabilitySimulationDoesNotMutateExtraction(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * Loader entry point for {@link
     * BarColumnChecks#breakingLowerBlockCollapsesDependentUpperBlock}; see that method for the
     * scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void breakingLowerBlockCollapsesDependentUpperBlock(GameTestHelper helper) {
        BarColumnChecks.breakingLowerBlockCollapsesDependentUpperBlock(helper);
    }

    /**
     * Loader entry point for {@link BarColumnChecks#breakingFullColumnConsolidatesDrops}; see that
     * method for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void breakingFullColumnConsolidatesDrops(GameTestHelper helper) {
        BarColumnChecks.breakingFullColumnConsolidatesDrops(helper);
    }

    /**
     * Loader entry point for {@link BarColumnChecks#breakingFullColumnDropsWithBlockDropsDisabled};
     * see that method for the scenario and manual check.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void breakingFullColumnDropsWithBlockDropsDisabled(GameTestHelper helper) {
        BarColumnChecks.breakingFullColumnDropsWithBlockDropsDisabled(helper);
    }

    /**
     * Loader entry point for {@link BarColumnChecks#playerCascadeDropsWithBlockDropsDisabled}; see
     * that method for the scenario and manual check.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void playerCascadeDropsWithBlockDropsDisabled(GameTestHelper helper) {
        BarColumnChecks.playerCascadeDropsWithBlockDropsDisabled(
                helper, ForgeGameTestSupport.players(helper), ForgeGameTestSupport::click);
    }

    /**
     * Loader entry point for {@link BarColumnChecks#playerCascadeConsolidatesAcrossBlocks}; see
     * that method for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void playerCascadeConsolidatesAcrossBlocks(GameTestHelper helper) {
        BarColumnChecks.playerCascadeConsolidatesAcrossBlocks(
                helper, ForgeGameTestSupport.players(helper), ForgeGameTestSupport::click);
    }

    /**
     * Loader entry point for {@link BarColumnChecks#collapseDoesNotMergeDifferentTags}; see that
     * method for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void collapseDoesNotMergeDifferentTags(GameTestHelper helper) {
        BarColumnChecks.collapseDoesNotMergeDifferentTags(
                helper, ForgeGameTestSupport.players(helper), ForgeGameTestSupport::click);
    }

    /**
     * Loader entry point for {@link BarColumnChecks#comparatorReadsTheWholeColumnFromEveryBlock};
     * see that method for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void comparatorReadsTheWholeColumnFromEveryBlock(GameTestHelper helper) {
        BarColumnChecks.comparatorReadsTheWholeColumnFromEveryBlock(helper);
    }

    /**
     * Loader entry point for {@link BarColumnChecks#comparatorFollowsAColumnLosingABlock}; see that
     * method for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void comparatorFollowsAColumnLosingABlock(GameTestHelper helper) {
        BarColumnChecks.comparatorFollowsAColumnLosingABlock(helper);
    }
}
