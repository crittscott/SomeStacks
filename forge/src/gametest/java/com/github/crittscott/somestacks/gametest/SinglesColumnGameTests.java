package com.github.crittscott.somestacks.gametest;

import net.minecraft.gametest.framework.GameTestHelper;

/**
 * Singles support and gravity in a live level: grounding at the bottom of a column, a cell resting
 * on the one below it, visual columns lining up across differently rotated blocks, and extraction
 * shifting a column down while carrying each item's rotation with it.
 */
public final class SinglesColumnGameTests {
    /** Creates a holder instance; the tests themselves are static methods. */
    public SinglesColumnGameTests() {}

    /**
     * See {@link SinglesColumnChecks#standaloneBottomIsGroundedAndFloatingCellIsRejected}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void standaloneBottomIsGroundedAndFloatingCellIsRejected(GameTestHelper helper) {
        SinglesColumnChecks.standaloneBottomIsGroundedAndFloatingCellIsRejected(helper);
    }

    /**
     * See {@link SinglesColumnChecks#upperCellUsesTheCellImmediatelyBelow}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void upperCellUsesTheCellImmediatelyBelow(GameTestHelper helper) {
        SinglesColumnChecks.upperCellUsesTheCellImmediatelyBelow(helper);
    }

    /**
     * See {@link SinglesColumnChecks#differentlyRotatedBlocksShareVisualSeamColumns}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void differentlyRotatedBlocksShareVisualSeamColumns(GameTestHelper helper) {
        SinglesColumnChecks.differentlyRotatedBlocksShareVisualSeamColumns(helper);
    }

    /**
     * See {@link SinglesColumnChecks#extractionShiftsOneColumnAndCarriesItemRotation}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void extractionShiftsOneColumnAndCarriesItemRotation(GameTestHelper helper) {
        SinglesColumnChecks.extractionShiftsOneColumnAndCarriesItemRotation(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link SinglesColumnChecks#shiftKeepsAnItemItWouldNoLongerAccept}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void shiftKeepsAnItemItWouldNoLongerAccept(GameTestHelper helper) {
        SinglesColumnChecks.shiftKeepsAnItemItWouldNoLongerAccept(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link SinglesColumnChecks#drawDownKeepsAnItemItWouldNoLongerAccept}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void drawDownKeepsAnItemItWouldNoLongerAccept(GameTestHelper helper) {
        SinglesColumnChecks.drawDownKeepsAnItemItWouldNoLongerAccept(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link SinglesColumnChecks#extractionPreservesAnExistingGap}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void extractionPreservesAnExistingGap(GameTestHelper helper) {
        SinglesColumnChecks.extractionPreservesAnExistingGap(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link SinglesColumnChecks#extractionDrawsAcrossDifferentlyRotatedBlockBoundary}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void extractionDrawsAcrossDifferentlyRotatedBlockBoundary(GameTestHelper helper) {
        SinglesColumnChecks.extractionDrawsAcrossDifferentlyRotatedBlockBoundary(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link SinglesColumnChecks#depositDownThroughAnUpperBlockFillsItsBottomCell}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void depositDownThroughAnUpperBlockFillsItsBottomCell(GameTestHelper helper) {
        SinglesColumnChecks.depositDownThroughAnUpperBlockFillsItsBottomCell(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link AutomationChecks#singlesInsertionAnswersForTheCellItIsGiven}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void capabilityInsertionAnswersForTheCellItIsGiven(GameTestHelper helper) {
        AutomationChecks.singlesInsertionAnswersForTheCellItIsGiven(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * See {@link AutomationChecks#singlesWalkFillsFromTheBottom}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void capabilityWalkFillsTheColumnFromTheBottom(GameTestHelper helper) {
        AutomationChecks.singlesWalkFillsFromTheBottom(helper, ForgeGameTestSupport::automation);
    }

    /**
     * See {@link AutomationChecks#singlesExtractionUsesThePlayerGravityPath}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void capabilityExtractionUsesThePlayerGravityPath(GameTestHelper helper) {
        AutomationChecks.singlesExtractionUsesThePlayerGravityPath(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * See {@link SinglesColumnChecks#depositTraceStopsAtLastEmptyBeforeOccupiedCell}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void depositTraceStopsAtLastEmptyBeforeOccupiedCell(GameTestHelper helper) {
        SinglesColumnChecks.depositTraceStopsAtLastEmptyBeforeOccupiedCell(helper);
    }

    /**
     * See {@link SinglesColumnChecks#depositTraceUsesFarthestCellWhenNothingIsOccupied}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void depositTraceUsesFarthestCellWhenNothingIsOccupied(GameTestHelper helper) {
        SinglesColumnChecks.depositTraceUsesFarthestCellWhenNothingIsOccupied(helper);
    }

    /**
     * See {@link SinglesColumnChecks#breakingMiddleBlockDropsItsContentsWithoutClosingTheGap}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void breakingMiddleBlockDropsItsContentsWithoutClosingTheGap(
            GameTestHelper helper) {
        SinglesColumnChecks.breakingMiddleBlockDropsItsContentsWithoutClosingTheGap(helper);
    }

    /**
     * See {@link SinglesColumnChecks#comparatorReservesZeroForAnEmptyColumn}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void comparatorReservesZeroForAnEmptyColumn(GameTestHelper helper) {
        SinglesColumnChecks.comparatorReservesZeroForAnEmptyColumn(helper);
    }

    /**
     * See {@link SinglesColumnChecks#comparatorReadsTheWholeColumnFromEveryBlock}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void comparatorReadsTheWholeColumnFromEveryBlock(GameTestHelper helper) {
        SinglesColumnChecks.comparatorReadsTheWholeColumnFromEveryBlock(helper);
    }

    /**
     * See {@link SinglesColumnChecks#comparatorFollowsAColumnLosingABlock}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void comparatorFollowsAColumnLosingABlock(GameTestHelper helper) {
        SinglesColumnChecks.comparatorFollowsAColumnLosingABlock(helper);
    }

    /**
     * See {@link SinglesColumnChecks#comparatorFollowsJoinedColumns}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void comparatorFollowsJoinedColumns(GameTestHelper helper) {
        SinglesColumnChecks.comparatorFollowsJoinedColumns(helper);
    }
}
