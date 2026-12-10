package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;

/** Forge delegates for loader-neutral interaction and validation checks. */
@GameTestHolder(SomeStacksCommon.MODID)
public final class InteractionGameTests {
    private InteractionGameTests() {}

    /**
     * See {@link InteractionChecks#playerPlacementAwardsCriterionAfterDeposit}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void playerPlacementAwardsCriterionAfterDeposit(GameTestHelper helper) {
        InteractionChecks.playerPlacementAwardsCriterionAfterDeposit(helper);
    }

    /**
     * See {@link InteractionChecks#adventurePlacementAndGrowthShareTheBuildCheck}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void adventurePlacementAndGrowthShareTheBuildCheck(GameTestHelper helper) {
        InteractionChecks.adventurePlacementAndGrowthShareTheBuildCheck(helper);
    }

    /**
     * See {@link InteractionChecks#barGestureDepositRefusesNonIngots}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void barGestureDepositRefusesNonIngots(GameTestHelper helper) {
        InteractionChecks.barGestureDepositRefusesNonIngots(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#malformedGestureStateFailsDuringDecoding}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void malformedGestureStateFailsDuringDecoding(GameTestHelper helper) {
        InteractionChecks.malformedGestureStateFailsDuringDecoding(helper);
    }

    /**
     * See {@link InteractionChecks#gestureStateTracksModeAndModifier}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void gestureStateTracksModeAndModifier(GameTestHelper helper) {
        InteractionChecks.gestureStateTracksModeAndModifier(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#interactionReadsOnlyTheMainHand}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void interactionReadsOnlyTheMainHand(GameTestHelper helper) {
        InteractionChecks.interactionReadsOnlyTheMainHand(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#rotationValidatesHeldItemAndBlockType}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void rotationValidatesHeldItemAndBlockType(GameTestHelper helper) {
        InteractionChecks.rotationValidatesHeldItemAndBlockType(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#vanillaInteractionReachesDepositExtractAndPlacement}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void vanillaInteractionReachesDepositExtractAndPlacement(GameTestHelper helper) {
        InteractionChecks.vanillaInteractionReachesDepositExtractAndPlacement(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#itemRotationTargetsOnlyAnOccupiedCell}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void itemRotationTargetsOnlyAnOccupiedCell(GameTestHelper helper) {
        InteractionChecks.itemRotationTargetsOnlyAnOccupiedCell(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#permanenceRequiresAnEmptyHand}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void permanenceRequiresAnEmptyHand(GameTestHelper helper) {
        InteractionChecks.permanenceRequiresAnEmptyHand(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#logoutResetsGestureStateAndSoundPacing}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE, timeoutTicks = 20)
    public static void logoutResetsGestureStateAndSoundPacing(GameTestHelper helper) {
        InteractionChecks.logoutResetsGestureStateAndSoundPacing(
                helper, ForgeGameTestSupport.playerFactory(helper), ForgeGameTestSupport::logout);
    }

    /**
     * See {@link InteractionChecks#stackActionsPlayTheirTypesSounds}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void stackActionsPlayTheirTypesSounds(GameTestHelper helper) {
        InteractionChecks.stackActionsPlayTheirTypesSounds(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#claimedAirCycleSpendsNoHeldItem}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void claimedAirCycleSpendsNoHeldItem(GameTestHelper helper) {
        InteractionChecks.claimedAirCycleSpendsNoHeldItem(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#sneakingPermanenceToggleIgnoresTheOffHand}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void sneakingPermanenceToggleIgnoresTheOffHand(GameTestHelper helper) {
        InteractionChecks.sneakingPermanenceToggleIgnoresTheOffHand(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#playerMutationEmitsBlockChange}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE, timeoutTicks = 20)
    public static void playerMutationEmitsBlockChange(GameTestHelper helper) {
        InteractionChecks.playerMutationEmitsBlockChange(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#extractionRefusesIncompatibleOrFullHands}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void extractionRefusesIncompatibleOrFullHands(GameTestHelper helper) {
        InteractionChecks.extractionRefusesIncompatibleOrFullHands(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#fullTopFacePlacesTheSelectedStackType}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void fullTopFacePlacesTheSelectedStackType(GameTestHelper helper) {
        InteractionChecks.fullTopFacePlacesTheSelectedStackType(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#everyStackTypeBlocksPistons}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void everyStackTypeBlocksPistons(GameTestHelper helper) {
        InteractionChecks.everyStackTypeBlocksPistons(helper);
    }

    /**
     * See {@link InteractionChecks#extractionEventsFollowBlockSurvival}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void extractionEventsFollowBlockSurvival(GameTestHelper helper) {
        InteractionChecks.extractionEventsFollowBlockSurvival(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link SynchronizationChecks#configSnapshotsRoundTripAndPublishAtomically}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void configSnapshotsRoundTripAndPublishAtomically(GameTestHelper helper) {
        SynchronizationChecks.configSnapshotsRoundTripAndPublishAtomically(helper);
    }

    /**
     * See {@link SynchronizationChecks#configDecoderRejectsMalformedCountsAndNamespaces}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void configDecoderRejectsMalformedCountsAndNamespaces(GameTestHelper helper) {
        SynchronizationChecks.configDecoderRejectsMalformedCountsAndNamespaces(helper);
    }

    /**
     * See {@link ClientGestureChecks#blockRulesRespectPrecedenceAndHands}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void blockRulesRespectPrecedenceAndHands(GameTestHelper helper) {
        ClientGestureChecks.blockRulesRespectPrecedenceAndHands(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ClientGestureChecks#topFaceModifiedClicksAreConsumed}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void topFaceModifiedClicksAreConsumed(GameTestHelper helper) {
        ClientGestureChecks.topFaceModifiedClicksAreConsumed(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ClientGestureChecks#airRulesAndDisabledModeCycling}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void airRulesAndDisabledModeCycling(GameTestHelper helper) {
        ClientGestureChecks.airRulesAndDisabledModeCycling(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ClientGestureChecks#gestureSyncSendsChangesAndResets}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void gestureSyncSendsChangesAndResets(GameTestHelper helper) {
        ClientGestureChecks.gestureSyncSendsChangesAndResets(helper);
    }

    /**
     * See {@link InteractionChecks#disabledTypesRefuseNewBlocksButKeepExistingOnes}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void disabledTypesRefuseNewBlocksButKeepExistingOnes(GameTestHelper helper) {
        InteractionChecks.disabledTypesRefuseNewBlocksButKeepExistingOnes(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * See {@link InteractionChecks#maximumHeightRefusesGrowthAndHidesHeadroom}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void maximumHeightRefusesGrowthAndHidesHeadroom(GameTestHelper helper) {
        InteractionChecks.maximumHeightRefusesGrowthAndHidesHeadroom(
                helper, ForgeGameTestSupport::automation);
    }

    /**
     * See {@link InteractionChecks#deniedItemsRefuseDepositsAndOnlyModDenialStopsAutomation}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void deniedItemsRefuseDepositsAndOnlyModDenialStopsAutomation(
            GameTestHelper helper) {
        InteractionChecks.deniedItemsRefuseDepositsAndOnlyModDenialStopsAutomation(
                helper, ForgeGameTestSupport::automation);
    }
}
