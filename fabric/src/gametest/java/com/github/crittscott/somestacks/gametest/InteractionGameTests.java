package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.client.ClientGestures;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Fabric delegates for loader-neutral interaction and validation checks. */
public final class InteractionGameTests implements FabricGameTest {
    private static final String TEMPLATE = FabricGameTestSupport.TEMPLATE;

    /** Creates the holder Fabric instantiates from the {@code fabric-gametest} entrypoint. */
    public InteractionGameTests() {}

    /**
     * See {@link InteractionChecks#playerPlacementAwardsCriterionAfterDeposit}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = TEMPLATE)
    public void playerPlacementAwardsCriterionAfterDeposit(GameTestHelper helper) {
        InteractionChecks.playerPlacementAwardsCriterionAfterDeposit(helper);
    }

    /**
     * See {@link InteractionChecks#fullMaxHeightDepositExplainsRefusal}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = TEMPLATE)
    public void fullMaxHeightDepositExplainsRefusal(GameTestHelper helper) {
        InteractionChecks.fullMaxHeightDepositExplainsRefusal(helper);
    }

    /**
     * See {@link InteractionChecks#adventurePlacementAndGrowthShareTheBuildCheck}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = TEMPLATE)
    public void adventurePlacementAndGrowthShareTheBuildCheck(GameTestHelper helper) {
        InteractionChecks.adventurePlacementAndGrowthShareTheBuildCheck(helper);
    }

    /**
     * See {@link InteractionChecks#barGestureDepositRefusesNonIngots}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = TEMPLATE)
    public void barGestureDepositRefusesNonIngots(GameTestHelper helper) {
        InteractionChecks.barGestureDepositRefusesNonIngots(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#malformedGestureStateFailsDuringDecoding}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = TEMPLATE)
    public void malformedGestureStateFailsDuringDecoding(GameTestHelper helper) {
        InteractionChecks.malformedGestureStateFailsDuringDecoding(helper);
    }

    /**
     * See {@link InteractionChecks#gestureStateTracksModeAndModifier}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = TEMPLATE)
    public void gestureStateTracksModeAndModifier(GameTestHelper helper) {
        InteractionChecks.gestureStateTracksModeAndModifier(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#interactionReadsOnlyTheMainHand}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = TEMPLATE)
    public void interactionReadsOnlyTheMainHand(GameTestHelper helper) {
        InteractionChecks.interactionReadsOnlyTheMainHand(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * To reproduce in-game: leave the main hand empty, hold an item in the offhand, and use the
     * empty-hand air gesture; the SomeStacks interaction mode still changes.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = TEMPLATE)
    public void emptyMainHandAirClickIgnoresOccupiedOffhand(GameTestHelper helper) {
        ServerPlayer player = FakePlayer.get(helper.getLevel());
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        BlockHitResult miss = BlockHitResult.miss(Vec3.ZERO, Direction.NORTH, BlockPos.ZERO);

        GameTestScaffold.check(
                ClientGestures.isEmptyMainHandAirClick(player, miss),
                "Occupied offhand blocked empty-main-hand mode cycling");
        helper.succeed();
    }

    /**
     * See {@link InteractionChecks#rotationValidatesHeldItemAndBlockType}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = TEMPLATE)
    public void rotationValidatesHeldItemAndBlockType(GameTestHelper helper) {
        InteractionChecks.rotationValidatesHeldItemAndBlockType(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#vanillaInteractionReachesDepositExtractAndPlacement}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = TEMPLATE)
    public void vanillaInteractionReachesDepositExtractAndPlacement(GameTestHelper helper) {
        InteractionChecks.vanillaInteractionReachesDepositExtractAndPlacement(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#itemRotationTargetsOnlyAnOccupiedCell}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = TEMPLATE)
    public void itemRotationTargetsOnlyAnOccupiedCell(GameTestHelper helper) {
        InteractionChecks.itemRotationTargetsOnlyAnOccupiedCell(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#permanenceRequiresEmptyHandAndHonorsProtection}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = TEMPLATE)
    public void permanenceRequiresEmptyHandAndHonorsProtection(GameTestHelper helper) {
        InteractionChecks.permanenceRequiresEmptyHandAndHonorsProtection(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#rotationSoundThrottleSuppressesSameTickAndClears}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = TEMPLATE, timeoutTicks = 20)
    public void rotationSoundThrottleSuppressesSameTickAndClears(GameTestHelper helper) {
        InteractionChecks.rotationSoundThrottleSuppressesSameTickAndClears(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#playerMutationEmitsBlockChange}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = TEMPLATE, timeoutTicks = 20)
    public void playerMutationEmitsBlockChange(GameTestHelper helper) {
        InteractionChecks.playerMutationEmitsBlockChange(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#extractionRefusesIncompatibleOrFullHands}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = TEMPLATE)
    public void extractionRefusesIncompatibleOrFullHands(GameTestHelper helper) {
        InteractionChecks.extractionRefusesIncompatibleOrFullHands(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#fullTopFacePlacesTheSelectedStackType}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = TEMPLATE)
    public void fullTopFacePlacesTheSelectedStackType(GameTestHelper helper) {
        InteractionChecks.fullTopFacePlacesTheSelectedStackType(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link InteractionChecks#everyStackTypeBlocksPistons}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = TEMPLATE)
    public void everyStackTypeBlocksPistons(GameTestHelper helper) {
        InteractionChecks.everyStackTypeBlocksPistons(helper);
    }

    /**
     * See {@link InteractionChecks#extractionEventsFollowBlockSurvival}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void extractionEventsFollowBlockSurvival(GameTestHelper helper) {
        InteractionChecks.extractionEventsFollowBlockSurvival(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link SynchronizationChecks#configDecoderEnforcesPacketBudget}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void configDecoderEnforcesPacketBudget(GameTestHelper helper) {
        SynchronizationChecks.configDecoderEnforcesPacketBudget(helper);
    }

    /**
     * See {@link SynchronizationChecks#configStagingRejectsAndClearsInvalidGenerations}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void configStagingRejectsAndClearsInvalidGenerations(GameTestHelper helper) {
        SynchronizationChecks.configStagingRejectsAndClearsInvalidGenerations(helper);
    }

    /**
     * See {@link SynchronizationChecks#configSnapshotsRoundTripAndPublishAtomically}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void configSnapshotsRoundTripAndPublishAtomically(GameTestHelper helper) {
        SynchronizationChecks.configSnapshotsRoundTripAndPublishAtomically(helper);
    }

    /**
     * See {@link SynchronizationChecks#configStagingChecksSequencesAndTotals}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void configStagingChecksSequencesAndTotals(GameTestHelper helper) {
        SynchronizationChecks.configStagingChecksSequencesAndTotals(helper);
    }

    /**
     * See {@link SynchronizationChecks#configDecoderRejectsMalformedCountsAndNamespaces}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void configDecoderRejectsMalformedCountsAndNamespaces(GameTestHelper helper) {
        SynchronizationChecks.configDecoderRejectsMalformedCountsAndNamespaces(helper);
    }

    /**
     * See {@link ClientGestureChecks#blockRulesRespectPrecedenceAndHands}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void blockRulesRespectPrecedenceAndHands(GameTestHelper helper) {
        ClientGestureChecks.blockRulesRespectPrecedenceAndHands(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ClientGestureChecks#topFaceModifiedClicksAreConsumed}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void topFaceModifiedClicksAreConsumed(GameTestHelper helper) {
        ClientGestureChecks.topFaceModifiedClicksAreConsumed(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ClientGestureChecks#airRulesAndDisabledModeCycling}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void airRulesAndDisabledModeCycling(GameTestHelper helper) {
        ClientGestureChecks.airRulesAndDisabledModeCycling(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ClientGestureChecks#gestureSyncSendsChangesAndResets}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void gestureSyncSendsChangesAndResets(GameTestHelper helper) {
        ClientGestureChecks.gestureSyncSendsChangesAndResets(helper);
    }

    /**
     * See {@link InteractionChecks#disabledTypesRefuseNewBlocksButKeepExistingOnes}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void disabledTypesRefuseNewBlocksButKeepExistingOnes(GameTestHelper helper) {
        InteractionChecks.disabledTypesRefuseNewBlocksButKeepExistingOnes(
                helper, FabricGameTestSupport::automation);
    }

    /**
     * See {@link InteractionChecks#maximumHeightRefusesGrowthAndHidesHeadroom}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void maximumHeightRefusesGrowthAndHidesHeadroom(GameTestHelper helper) {
        InteractionChecks.maximumHeightRefusesGrowthAndHidesHeadroom(
                helper, FabricGameTestSupport::automation);
    }

    /**
     * See {@link InteractionChecks#deniedItemsRefuseDepositsAndOnlyModDenialStopsAutomation}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void deniedItemsRefuseDepositsAndOnlyModDenialStopsAutomation(GameTestHelper helper) {
        InteractionChecks.deniedItemsRefuseDepositsAndOnlyModDenialStopsAutomation(
                helper, FabricGameTestSupport::automation);
    }
}
