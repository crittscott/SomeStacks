package com.github.crittscott.somestacks.gametest;

import net.minecraft.gametest.framework.GameTestHelper;

/** NeoForge delegates for loader-neutral interaction and validation checks. */
public final class InteractionGameTests {
    private InteractionGameTests() {}

    /**
     * See {@link InteractionChecks#adventurePlacementAndGrowthShareTheBuildCheck}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void adventurePlacementAndGrowthShareTheBuildCheck(GameTestHelper helper) {
        InteractionChecks.adventurePlacementAndGrowthShareTheBuildCheck(helper);
    }

    /**
     * See {@link InteractionChecks#barGestureDepositRefusesNonIngots}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void barGestureDepositRefusesNonIngots(GameTestHelper helper) {
        InteractionChecks.barGestureDepositRefusesNonIngots(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#playerPlacementAwardsCriterionAfterDeposit}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void playerPlacementAwardsCriterionAfterDeposit(GameTestHelper helper) {
        InteractionChecks.playerPlacementAwardsCriterionAfterDeposit(helper);
    }

    /**
     * See {@link InteractionChecks#malformedGestureStateFailsDuringDecoding}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void malformedGestureStateFailsDuringDecoding(GameTestHelper helper) {
        InteractionChecks.malformedGestureStateFailsDuringDecoding(helper);
    }

    /**
     * See {@link InteractionChecks#gestureStateTracksModeAndModifier}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void gestureStateTracksModeAndModifier(GameTestHelper helper) {
        InteractionChecks.gestureStateTracksModeAndModifier(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#interactionReadsOnlyTheMainHand}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void interactionReadsOnlyTheMainHand(GameTestHelper helper) {
        InteractionChecks.interactionReadsOnlyTheMainHand(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#rotationValidatesHeldItemAndBlockType}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void rotationValidatesHeldItemAndBlockType(GameTestHelper helper) {
        InteractionChecks.rotationValidatesHeldItemAndBlockType(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#vanillaInteractionReachesDepositExtractAndPlacement}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void vanillaInteractionReachesDepositExtractAndPlacement(GameTestHelper helper) {
        InteractionChecks.vanillaInteractionReachesDepositExtractAndPlacement(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#itemRotationTargetsOnlyAnOccupiedCell}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void itemRotationTargetsOnlyAnOccupiedCell(GameTestHelper helper) {
        InteractionChecks.itemRotationTargetsOnlyAnOccupiedCell(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#permanenceRequiresAnEmptyHand}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void permanenceRequiresAnEmptyHand(GameTestHelper helper) {
        InteractionChecks.permanenceRequiresAnEmptyHand(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#logoutResetsGestureStateAndSoundPacing}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void logoutResetsGestureStateAndSoundPacing(GameTestHelper helper) {
        InteractionChecks.logoutResetsGestureStateAndSoundPacing(
                helper,
                NeoForgeGameTestSupport.playerFactory(helper),
                NeoForgeGameTestSupport::logout);
    }

    /**
     * See {@link InteractionChecks#stackActionsPlayTheirTypesSounds}.
     *
     * @param helper the GameTest helper running this test
     */
    public static void stackActionsPlayTheirTypesSounds(GameTestHelper helper) {
        InteractionChecks.stackActionsPlayTheirTypesSounds(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#claimedAirCycleSpendsNoHeldItem}.
     *
     * @param helper the GameTest helper running this test
     */
    public static void claimedAirCycleSpendsNoHeldItem(GameTestHelper helper) {
        InteractionChecks.claimedAirCycleSpendsNoHeldItem(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#sneakingPermanenceToggleIgnoresTheOffHand}.
     *
     * @param helper the GameTest helper running this test
     */
    public static void sneakingPermanenceToggleIgnoresTheOffHand(GameTestHelper helper) {
        InteractionChecks.sneakingPermanenceToggleIgnoresTheOffHand(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#playerMutationEmitsBlockChange}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void playerMutationEmitsBlockChange(GameTestHelper helper) {
        InteractionChecks.playerMutationEmitsBlockChange(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#extractionRefusesIncompatibleOrFullHands}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void extractionRefusesIncompatibleOrFullHands(GameTestHelper helper) {
        InteractionChecks.extractionRefusesIncompatibleOrFullHands(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#fullTopFacePlacesTheSelectedStackType}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void fullTopFacePlacesTheSelectedStackType(GameTestHelper helper) {
        InteractionChecks.fullTopFacePlacesTheSelectedStackType(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#everyStackTypeBlocksPistons}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void everyStackTypeBlocksPistons(GameTestHelper helper) {
        InteractionChecks.everyStackTypeBlocksPistons(helper);
    }

    /**
     * See {@link InteractionChecks#extractionEventsFollowBlockSurvival}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void extractionEventsFollowBlockSurvival(GameTestHelper helper) {
        InteractionChecks.extractionEventsFollowBlockSurvival(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link SynchronizationChecks#configSnapshotsRoundTripAndPublishAtomically}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void configSnapshotsRoundTripAndPublishAtomically(GameTestHelper helper) {
        SynchronizationChecks.configSnapshotsRoundTripAndPublishAtomically(helper);
    }

    /**
     * See {@link SynchronizationChecks#configDecoderRejectsMalformedCountsAndNamespaces}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void configDecoderRejectsMalformedCountsAndNamespaces(GameTestHelper helper) {
        SynchronizationChecks.configDecoderRejectsMalformedCountsAndNamespaces(helper);
    }

    /**
     * See {@link ClientGestureChecks#blockRulesRespectPrecedenceAndHands}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void blockRulesRespectPrecedenceAndHands(GameTestHelper helper) {
        ClientGestureChecks.blockRulesRespectPrecedenceAndHands(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ClientGestureChecks#topFaceModifiedClicksAreConsumed}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void topFaceModifiedClicksAreConsumed(GameTestHelper helper) {
        ClientGestureChecks.topFaceModifiedClicksAreConsumed(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ClientGestureChecks#airRulesAndDisabledModeCycling}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void airRulesAndDisabledModeCycling(GameTestHelper helper) {
        ClientGestureChecks.airRulesAndDisabledModeCycling(
                helper, NeoForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ClientGestureChecks#gestureSyncSendsChangesAndResets}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void gestureSyncSendsChangesAndResets(GameTestHelper helper) {
        ClientGestureChecks.gestureSyncSendsChangesAndResets(helper);
    }

    /**
     * See {@link InteractionChecks#disabledTypesRefuseNewBlocksButKeepExistingOnes}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void disabledTypesRefuseNewBlocksButKeepExistingOnes(GameTestHelper helper) {
        InteractionChecks.disabledTypesRefuseNewBlocksButKeepExistingOnes(
                helper, NeoForgeGameTestSupport::automation);
    }

    /**
     * See {@link InteractionChecks#maximumHeightRefusesGrowthAndHidesHeadroom}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void maximumHeightRefusesGrowthAndHidesHeadroom(GameTestHelper helper) {
        InteractionChecks.maximumHeightRefusesGrowthAndHidesHeadroom(
                helper, NeoForgeGameTestSupport::automation);
    }

    /**
     * See {@link InteractionChecks#deniedItemsRefuseDepositsAndOnlyModDenialStopsAutomation}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void deniedItemsRefuseDepositsAndOnlyModDenialStopsAutomation(
            GameTestHelper helper) {
        InteractionChecks.deniedItemsRefuseDepositsAndOnlyModDenialStopsAutomation(
                helper, NeoForgeGameTestSupport::automation);
    }
}
