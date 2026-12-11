package com.github.crittscott.somestacks.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/**
 * Singles support and gravity in a live level: grounding at the bottom of a column, a cell resting
 * on the one below it, visual columns lining up across differently rotated blocks, and extraction
 * shifting a column down while carrying each item's rotation with it.
 */
public final class SinglesColumnGameTests {
    /**
     * Creates the GameTest holder that Fabric's GameTest API instantiates from the {@code
     * fabric-gametest} entrypoint.
     */
    public SinglesColumnGameTests() {}

    /**
     * See {@link SinglesColumnChecks#standaloneBottomIsGroundedAndFloatingCellIsRejected}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void standaloneBottomIsGroundedAndFloatingCellIsRejected(GameTestHelper helper) {
        SinglesColumnChecks.standaloneBottomIsGroundedAndFloatingCellIsRejected(helper);
    }

    /**
     * See {@link SinglesColumnChecks#upperCellUsesTheCellImmediatelyBelow}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void upperCellUsesTheCellImmediatelyBelow(GameTestHelper helper) {
        SinglesColumnChecks.upperCellUsesTheCellImmediatelyBelow(helper);
    }

    /**
     * See {@link SinglesColumnChecks#differentlyRotatedBlocksShareVisualSeamColumns}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void differentlyRotatedBlocksShareVisualSeamColumns(GameTestHelper helper) {
        SinglesColumnChecks.differentlyRotatedBlocksShareVisualSeamColumns(helper);
    }

    /**
     * See {@link SinglesColumnChecks#extractionShiftsOneColumnAndCarriesItemRotation}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void extractionShiftsOneColumnAndCarriesItemRotation(GameTestHelper helper) {
        SinglesColumnChecks.extractionShiftsOneColumnAndCarriesItemRotation(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link SinglesColumnChecks#shiftKeepsAnItemItWouldNoLongerAccept}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void shiftKeepsAnItemItWouldNoLongerAccept(GameTestHelper helper) {
        SinglesColumnChecks.shiftKeepsAnItemItWouldNoLongerAccept(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link SinglesColumnChecks#drawDownKeepsAnItemItWouldNoLongerAccept}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void drawDownKeepsAnItemItWouldNoLongerAccept(GameTestHelper helper) {
        SinglesColumnChecks.drawDownKeepsAnItemItWouldNoLongerAccept(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link SinglesColumnChecks#extractionPreservesAnExistingGap}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void extractionPreservesAnExistingGap(GameTestHelper helper) {
        SinglesColumnChecks.extractionPreservesAnExistingGap(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link SinglesColumnChecks#extractionDrawsAcrossDifferentlyRotatedBlockBoundary}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void extractionDrawsAcrossDifferentlyRotatedBlockBoundary(GameTestHelper helper) {
        SinglesColumnChecks.extractionDrawsAcrossDifferentlyRotatedBlockBoundary(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link SinglesColumnChecks#depositDownThroughAnUpperBlockFillsItsBottomCell}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void depositDownThroughAnUpperBlockFillsItsBottomCell(GameTestHelper helper) {
        SinglesColumnChecks.depositDownThroughAnUpperBlockFillsItsBottomCell(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link AutomationChecks#singlesInsertionAnswersForTheCellItIsGiven}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void storageInsertionAnswersForTheCellItIsGiven(GameTestHelper helper) {
        AutomationChecks.singlesInsertionAnswersForTheCellItIsGiven(
                helper, FabricGameTestSupport::automation);
    }

    /**
     * See {@link AutomationChecks#singlesWalkFillsFromTheBottom}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void storageWalkFillsTheColumnFromTheBottom(GameTestHelper helper) {
        AutomationChecks.singlesWalkFillsFromTheBottom(helper, FabricGameTestSupport::automation);
    }

    /**
     * See {@link AutomationChecks#singlesExtractionUsesThePlayerGravityPath}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void storageExtractionUsesThePlayerGravityPath(GameTestHelper helper) {
        AutomationChecks.singlesExtractionUsesThePlayerGravityPath(
                helper, FabricGameTestSupport::automation);
    }

    /**
     * See {@link SinglesColumnChecks#depositTraceStopsAtLastEmptyBeforeOccupiedCell}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void depositTraceStopsAtLastEmptyBeforeOccupiedCell(GameTestHelper helper) {
        SinglesColumnChecks.depositTraceStopsAtLastEmptyBeforeOccupiedCell(helper);
    }

    /**
     * See {@link SinglesColumnChecks#depositTraceUsesFarthestCellWhenNothingIsOccupied}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void depositTraceUsesFarthestCellWhenNothingIsOccupied(GameTestHelper helper) {
        SinglesColumnChecks.depositTraceUsesFarthestCellWhenNothingIsOccupied(helper);
    }

    /**
     * See {@link SinglesColumnChecks#breakingMiddleBlockDropsItsContentsWithoutClosingTheGap}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void breakingMiddleBlockDropsItsContentsWithoutClosingTheGap(GameTestHelper helper) {
        SinglesColumnChecks.breakingMiddleBlockDropsItsContentsWithoutClosingTheGap(helper);
    }

    /**
     * See {@link SinglesColumnChecks#comparatorReservesZeroForAnEmptyColumn}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void comparatorReservesZeroForAnEmptyColumn(GameTestHelper helper) {
        SinglesColumnChecks.comparatorReservesZeroForAnEmptyColumn(helper);
    }

    /**
     * See {@link SinglesColumnChecks#comparatorReadsTheWholeColumnFromEveryBlock}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void comparatorReadsTheWholeColumnFromEveryBlock(GameTestHelper helper) {
        SinglesColumnChecks.comparatorReadsTheWholeColumnFromEveryBlock(helper);
    }

    /**
     * See {@link SinglesColumnChecks#comparatorFollowsAColumnLosingABlock}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void comparatorFollowsAColumnLosingABlock(GameTestHelper helper) {
        SinglesColumnChecks.comparatorFollowsAColumnLosingABlock(helper);
    }

    /**
     * See {@link SinglesColumnChecks#comparatorFollowsJoinedColumns}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void comparatorFollowsJoinedColumns(GameTestHelper helper) {
        SinglesColumnChecks.comparatorFollowsJoinedColumns(helper);
    }
}
