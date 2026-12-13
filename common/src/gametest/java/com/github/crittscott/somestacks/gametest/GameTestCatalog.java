package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

import javax.annotation.Nullable;

/**
 * Every GameTest whose scenario is the same on each loader, listed once with its name, timeout, and
 * batch. Each loader's {@code SomeStacksGameTests} generates that loader's tests from this list
 * through {@link #testFunctions}, supplying the {@link LoaderHooks} that reach its own events, fake
 * players, and automation API. A test whose scenario needs more of a loader than those hooks stays
 * in that loader's own GameTest classes.
 */
public final class GameTestCatalog {
    /**
     * Batch of the command permission and gallery ordering checks. Both replace the server's
     * published policy, and the command check expects no gallery work queued by another test, so
     * they run apart from the gallery tests in {@link #DEFAULT_BATCH}.
     */
    private static final String COMMANDS_BATCH = SomeStacksCommon.MODID + ".commands";

    /**
     * Batch of the catalog's tests that need no batch of their own. Every other catalog batch is
     * this name, a dot, and a suffix.
     */
    private static final String DEFAULT_BATCH = SomeStacksCommon.MODID;

    /** Ticks a test may run before it fails, as vanilla's {@code @GameTest} defaults it. */
    private static final int DEFAULT_TIMEOUT_TICKS = 100;

    /**
     * Batch of the gallery budget check, which lowers the server-wide per-tick placement budget and
     * so runs apart from the other gallery checks.
     */
    private static final String GALLERY_BUDGET_BATCH = SomeStacksCommon.MODID + ".gallery_budget";

    /** Profile of the fake player that records the messages the mod shows it. */
    static final GameProfile MESSAGE_PROFILE =
            new GameProfile(
                    UUID.fromString("5c0e5f2a-6b1d-4c39-9a57-2f7d1e0b8c41"),
                    "[SomeStacksMessages]");

    /**
     * Ticks allowed to the checks that wait two ticks for a scheduled block tick, so a tick that
     * never comes fails the test well before the default timeout.
     */
    private static final int SCHEDULED_TICK_TIMEOUT_TICKS = 20;

    /**
     * The empty structure every catalog test runs in, {@code
     * data/somestacks/structures/somestacks_empty.nbt}.
     */
    static final String TEMPLATE = SomeStacksCommon.MODID + ":somestacks_empty";

    // Declared after the constants its entries read.
    private static final List<Entry> ENTRIES =
            List.of(
                    test(
                            "admissionSeparatesPlayersAutomationAndTypes",
                            (helper, hooks) ->
                                    NetworkPolicyChecks.admissionSeparatesPlayersAutomationAndTypes(
                                            helper, hooks.fakePlayer(helper))),
                    test(
                            "adventureExtractionLeavesTheEmptiedBlockStanding",
                            (helper, hooks) ->
                                    InteractionChecks
                                            .adventureExtractionLeavesTheEmptiedBlockStanding(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "adventureModeRefusesRotationAndPermanenceButNotDepositOrExtraction",
                            (helper, hooks) ->
                                    InteractionChecks
                                            .adventureModeRefusesRotationAndPermanenceButNotDepositOrExtraction(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "adventurePlacementAndGrowthShareTheBuildCheck",
                            (helper, hooks) ->
                                    InteractionChecks.adventurePlacementAndGrowthShareTheBuildCheck(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "automationBackfillsWithoutDropping",
                            (helper, hooks) ->
                                    BarColumnChecks.automationBackfillsWithoutDropping(
                                            helper, hooks.automation())),
                    test(
                            "automationUsesSharedIdentity",
                            (helper, hooks) ->
                                    WorldEditChecks.automationUsesSharedIdentity(helper)),
                    test(
                            "backfillKeepsABarItWouldNoLongerAccept",
                            (helper, hooks) ->
                                    BarColumnChecks.backfillKeepsABarItWouldNoLongerAccept(
                                            helper, hooks.automation())),
                    test(
                            "barAdmissionFollowsTheIngotTag",
                            (helper, hooks) ->
                                    BarColumnChecks.barAdmissionFollowsTheIngotTag(helper)),
                    test(
                            "barComparatorFollowsAColumnLosingABlock",
                            (helper, hooks) ->
                                    BarColumnChecks.comparatorFollowsAColumnLosingABlock(helper)),
                    test(
                            "barComparatorReadsTheWholeColumnFromEveryBlock",
                            (helper, hooks) ->
                                    BarColumnChecks.comparatorReadsTheWholeColumnFromEveryBlock(
                                            helper)),
                    test(
                            "barDiskSaveRoundTripsItems",
                            (helper, hooks) ->
                                    CapabilityAndPersistenceChecks.barDiskSaveRoundTripsItems(
                                            helper)),
                    test(
                            "barGestureDepositRefusesNonIngots",
                            (helper, hooks) ->
                                    InteractionChecks.barGestureDepositRefusesNonIngots(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "barGrowthAnswersToProtectionInSimulationAndCommit",
                            (helper, hooks) ->
                                    WorldEditChecks
                                            .barGrowthAnswersToProtectionInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    test(
                            "barGrowthRejectsAnObstructingEntityInSimulationAndCommit",
                            (helper, hooks) ->
                                    WorldEditChecks
                                            .barGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    test(
                            "barInsertionAnswersForThePositionItIsGiven",
                            (helper, hooks) ->
                                    BarColumnChecks.barInsertionAnswersForThePositionItIsGiven(
                                            helper, hooks.automation())),
                    test(
                            "barMappingFilesParseTintsAndKeepGoodEntries",
                            (helper, hooks) ->
                                    RenderOverrideChecks
                                            .barMappingFilesParseTintsAndKeepGoodEntries(helper)),
                    test(
                            "barSimulationDoesNotMutateExtraction",
                            (helper, hooks) ->
                                    BarColumnChecks.barSimulationDoesNotMutateExtraction(
                                            helper, hooks.automation())),
                    test(
                            "blockedTopAdvertisesNoHeadroom",
                            (helper, hooks) ->
                                    InteractionChecks.blockedTopAdvertisesNoHeadroom(
                                            helper, hooks.automation())),
                    test(
                            "blockUseDenialFreezesStackGestures",
                            (helper, hooks) ->
                                    hooks.blockUseVeto()
                                            .during((deny, allow) ->
                                                    InteractionChecks
                                                            .blockUseDenialFreezesStackGestures(
                                                                    helper,
                                                                    hooks.playerFactory(helper),
                                                                    deny,
                                                                    allow))),
                    test(
                            "breakingAStackChargesItsCleanupToTheBreaker",
                            (helper, hooks) ->
                                    WorldEditChecks.breakingAStackChargesItsCleanupToTheBreaker(
                                            helper, hooks.fakePlayer(helper))),
                    test(
                            "breakingFullColumnConsolidatesDrops",
                            (helper, hooks) ->
                                    BarColumnChecks.breakingFullColumnConsolidatesDrops(helper)),
                    test(
                            "breakingFullColumnDropsWithBlockDropsDisabled",
                            (helper, hooks) ->
                                    BarColumnChecks.breakingFullColumnDropsWithBlockDropsDisabled(
                                            helper)),
                    test(
                            "breakingLowerBlockCollapsesDependentUpperBlock",
                            (helper, hooks) ->
                                    BarColumnChecks.breakingLowerBlockCollapsesDependentUpperBlock(
                                            helper)),
                    test(
                            "cachedGeometryPreservesOccupiedUnions",
                            (helper, hooks) ->
                                    StackFoundationChecks.cachedGeometryPreservesOccupiedUnions(
                                            helper)),
                    test(
                            "cachedShapesInvalidateWhenContentsChange",
                            (helper, hooks) ->
                                    CapabilityAndPersistenceChecks
                                            .cachedShapesInvalidateWhenContentsChange(helper)),
                    test(
                            "checkedPlacementPlacesInBoundsAndRejectsOutsideBuildHeight",
                            (helper, hooks) ->
                                    WorldEditChecks
                                            .checkedPlacementPlacesInBoundsAndRejectsOutsideBuildHeight(
                                                    helper,
                                                    hooks.playerFactory(helper)
                                                            .apply(ItemStack.EMPTY))),
                    test(
                            "checkedPlacementRejectsAnObstructingEntity",
                            (helper, hooks) ->
                                    WorldEditChecks.checkedPlacementRejectsAnObstructingEntity(
                                            helper,
                                            hooks.playerFactory(helper).apply(ItemStack.EMPTY))),
                    test(
                            "cleanupOfWaterloggedStackKeepsTheWater",
                            (helper, hooks) ->
                                    WorldEditChecks.cleanupOfWaterloggedStackKeepsTheWater(helper)),
                    test(
                            "clientBlockRulesRespectPrecedenceAndHands",
                            (helper, hooks) ->
                                    ClientGestureChecks.blockRulesRespectPrecedenceAndHands(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "clientFullTopFacesFallThroughToPlacement",
                            (helper, hooks) ->
                                    ClientGestureChecks.fullTopFacesFallThroughToPlacement(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "clientGestureSyncSendsChangesAndResets",
                            (helper, hooks) ->
                                    ClientGestureChecks.gestureSyncSendsChangesAndResets(helper)),
                    test(
                            "clientModeCycleFollowsOrderAndPolicy",
                            (helper, hooks) ->
                                    ClientGestureChecks.modeCycleFollowsOrderAndPolicy(helper)),
                    test(
                            "clientModifierItemUseIsClaimedOnBlocks",
                            (helper, hooks) ->
                                    ClientGestureChecks.modifierItemUseIsClaimedOnBlocks(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "clientSinglesUpdatesValidateRotationBeforeInventory",
                            (helper, hooks) ->
                                    CapabilityAndPersistenceChecks
                                            .clientSinglesUpdatesValidateRotationBeforeInventory(
                                                    helper)),
                    test(
                            "clientUpdatesRejectMalformedDataAtomically",
                            (helper, hooks) ->
                                    CapabilityAndPersistenceChecks
                                            .clientUpdatesRejectMalformedDataAtomically(helper)),
                    test(
                            "collapseDoesNotMergeDifferentTags",
                            (helper, hooks) ->
                                    BarColumnChecks.collapseDoesNotMergeDifferentTags(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "commandHelpAnswersEveryTopic",
                            (helper, hooks) ->
                                    ServiceAndConfigChecks.commandHelpAnswersEveryTopic(helper)),
                    test(
                                    "commandsEnforcePolicyAndGalleryPermissions",
                                    (helper, hooks) ->
                                            RenderGalleryChecks
                                                    .commandsEnforcePolicyAndGalleryPermissions(
                                                            helper, hooks.fakePlayer(helper)))
                            .inBatch(COMMANDS_BATCH),
                    test(
                            "comparatorReadsTheWholePileFromEveryBlock",
                            (helper, hooks) ->
                                    StoragePileChecks.comparatorReadsTheWholePileFromEveryBlock(
                                            helper)),
                    test(
                            "completedShapesDistinguishOccupiedCellsFromEmptySpace",
                            (helper, hooks) ->
                                    WorldEditChecks
                                            .completedShapesDistinguishOccupiedCellsFromEmptySpace(
                                                    helper)),
                    test(
                            "contentChangeReachesTheComparator",
                            (helper, hooks) ->
                                    StackFoundationChecks.contentChangeReachesTheComparator(
                                            helper)),
                    test(
                            "creativeDepositFillsTheStackWithoutSpendingTheHand",
                            (helper, hooks) ->
                                    WorldEditChecks
                                            .creativeDepositFillsTheStackWithoutSpendingTheHand(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "deniedItemsRefuseDepositsAndOnlyModDenialStopsAutomation",
                            (helper, hooks) -> {
                                List<Component> messages = new ArrayList<>();
                                InteractionChecks
                                        .deniedItemsRefuseDepositsAndOnlyModDenialStopsAutomation(
                                                helper,
                                                hooks.messagePlayer(helper, messages),
                                                messages,
                                                hooks.automation());
                            }),
                    test(
                            "depositExtractAndPlacement",
                            (helper, hooks) ->
                                    InteractionChecks.depositExtractAndPlacement(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "depositFillsCompatiblePartialBeforeEmptySlot",
                            (helper, hooks) ->
                                    StoragePileChecks.depositFillsCompatiblePartialBeforeEmptySlot(
                                            helper)),
                    test(
                            "depositTraceStopsAtLastEmptyBeforeOccupiedCell",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .depositTraceStopsAtLastEmptyBeforeOccupiedCell(
                                                    helper)),
                    test(
                            "depositTraceUsesFarthestCellWhenNothingIsOccupied",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .depositTraceUsesFarthestCellWhenNothingIsOccupied(
                                                    helper)),
                    test(
                            "differentlyOrientedSeamUsesFootprintOverlap",
                            (helper, hooks) ->
                                    BarColumnChecks.differentlyOrientedSeamUsesFootprintOverlap(
                                            helper)),
                    test(
                            "differentlyRotatedBlocksShareVisualSeamColumns",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .differentlyRotatedBlocksShareVisualSeamColumns(
                                                    helper)),
                    test(
                            "disabledTypesRefuseNewBlocksButKeepExistingOnes",
                            (helper, hooks) -> {
                                List<Component> messages = new ArrayList<>();
                                InteractionChecks.disabledTypesRefuseNewBlocksButKeepExistingOnes(
                                        helper,
                                        hooks.messagePlayer(helper, messages),
                                        messages,
                                        hooks.automation());
                            }),
                    test(
                            "drawDownKeepsAnItemItWouldNoLongerAccept",
                            (helper, hooks) ->
                                    SinglesColumnChecks.drawDownKeepsAnItemItWouldNoLongerAccept(
                                            helper, hooks.playerFactory(helper))),
                    test(
                                    "disorderingChangesStillSettleAPile",
                                    (helper, hooks) ->
                                            StoragePileChecks.disorderingChangesStillSettleAPile(
                                                    helper, hooks.automation()))
                            .timeout(SCHEDULED_TICK_TIMEOUT_TICKS),
                    test(
                            "emptyTemporaryPileDisappearsButPermanentPileRemains",
                            (helper, hooks) ->
                                    StoragePileChecks
                                            .emptyTemporaryPileDisappearsButPermanentPileRemains(
                                                    helper)),
                    test(
                            "entityAbovePreventsGrowthAndSimulationReportsNoRoom",
                            (helper, hooks) ->
                                    StoragePileChecks
                                            .entityAbovePreventsGrowthAndSimulationReportsNoRoom(
                                                    helper, hooks.automation())),
                    test(
                            "extractionDrawsAcrossDifferentlyRotatedBlockBoundary",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .extractionDrawsAcrossDifferentlyRotatedBlockBoundary(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "extractionFollowsHitPoint",
                            (helper, hooks) ->
                                    InteractionChecks.extractionFollowsHitPoint(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "extractionMissConsumesWithoutMutation",
                            (helper, hooks) ->
                                    InteractionChecks.extractionMissConsumesWithoutMutation(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "extractionPreservesAnExistingGap",
                            (helper, hooks) ->
                                    SinglesColumnChecks.extractionPreservesAnExistingGap(
                                            helper, hooks.playerFactory(helper))),
                    test(
                                    "extractionSettlesOnScheduledBlockTick",
                                    (helper, hooks) ->
                                            StoragePileChecks.extractionSettlesOnScheduledBlockTick(
                                                    helper, hooks.playerFactory(helper)))
                            .timeout(SCHEDULED_TICK_TIMEOUT_TICKS),
                    test(
                            "extractionShiftsOneColumnAndCarriesItemRotation",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .extractionShiftsOneColumnAndCarriesItemRotation(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "firstDepositFailureLeavesNoBlock",
                            (helper, hooks) ->
                                    InteractionChecks.firstDepositFailureLeavesNoBlock(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "fullMaxHeightDepositExplainsRefusal",
                            (helper, hooks) -> {
                                List<Component> messages = new ArrayList<>();
                                InteractionChecks.fullMaxHeightDepositExplainsRefusal(
                                        helper, hooks.messagePlayer(helper, messages), messages);
                            }),
                    test(
                            "fullPileGrowsByOneBlock",
                            (helper, hooks) ->
                                    StoragePileChecks.fullPileGrowsByOneBlock(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "fullTopFaceUsesSelectedType",
                            (helper, hooks) ->
                                    InteractionChecks.fullTopFaceUsesSelectedType(
                                            helper, hooks.playerFactory(helper))),
                    test(
                                    "galleryFloorFollowsEachColumn",
                                    (helper, hooks) ->
                                            RenderGalleryChecks.galleryFloorFollowsEachColumn(
                                                    helper, hooks.fakePlayer(helper)))
                            .inBatch(GALLERY_BUDGET_BATCH),
                    test(
                                    "galleryItemsAreInIdOrderWithoutDeniedItems",
                                    (helper, hooks) ->
                                            RenderGalleryChecks
                                                    .galleryItemsAreInIdOrderWithoutDeniedItems(
                                                            helper))
                            .inBatch(COMMANDS_BATCH),
                    test(
                            "gestureStatePacketValidatesOnDecode",
                            (helper, hooks) ->
                                    NetworkPolicyChecks.gestureStatePacketValidatesOnDecode(
                                            helper)),
                    test(
                            "grownBlockTakesTheBaseFacing",
                            (helper, hooks) ->
                                    StoragePileChecks.grownBlockTakesTheBaseFacing(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.placements())),
                    test(
                            "growthRequiresBuildPermission",
                            (helper, hooks) ->
                                    StoragePileChecks.growthRequiresBuildPermission(
                                            helper, hooks.fakePlayer(helper))),
                    test(
                                    "growthRefusalHoldsForTheTick",
                                    (helper, hooks) ->
                                            StoragePileChecks.growthRefusalHoldsForTheTick(
                                                    helper, hooks.automation()))
                            .timeout(SCHEDULED_TICK_TIMEOUT_TICKS),
                    test(
                            "handsSneakingAndRotationPrecedence",
                            (helper, hooks) ->
                                    InteractionChecks.handsSneakingAndRotationPrecedence(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "incompatibleAndFullHandsLeaveAllTypesUntouched",
                            (helper, hooks) ->
                                    InteractionChecks
                                            .incompatibleAndFullHandsLeaveAllTypesUntouched(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "installedServicesAndLogoutResetPacing",
                            (helper, hooks) ->
                                    ServiceAndConfigChecks.installedServicesAndLogoutResetPacing(
                                            helper, hooks.fakePlayer(helper), hooks.logout())),
                    test(
                            "itemAccessIsAvailableFromEverySide",
                            (helper, hooks) ->
                                    CapabilityAndPersistenceChecks
                                            .itemAccessIsAvailableFromEverySide(
                                                    helper, hooks.itemAccess())),
                    test(
                            "lightChangeLeavesNeighborsUnnotified",
                            (helper, hooks) ->
                                    StackFoundationChecks.lightChangeLeavesNeighborsUnnotified(
                                            helper)),
                    test(
                            "listEditsPublishImmutablePolicy",
                            (helper, hooks) ->
                                    ServiceAndConfigChecks.listEditsPublishImmutablePolicy(helper)),
                    test(
                            "loadedContentsRefreshComparatorFillAndShapes",
                            (helper, hooks) ->
                                    StackFoundationChecks
                                            .loadedContentsRefreshComparatorFillAndShapes(helper)),
                    test(
                            "malformedFieldsKeepTheEntrysValidFields",
                            (helper, hooks) ->
                                    RenderOverrideChecks.malformedFieldsKeepTheEntrysValidFields(
                                            helper)),
                    test(
                            "maximumHeightRefusesGrowthAndHidesHeadroom",
                            (helper, hooks) ->
                                    InteractionChecks.maximumHeightRefusesGrowthAndHidesHeadroom(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.automation())),
                    test(
                            "middleRemovalPreservesAndPublishesBothSurvivingColumns",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .middleRemovalPreservesAndPublishesBothSurvivingColumns(
                                                    helper)),
                    test(
                            "middleRemovalSettlesAndPublishesBothSurvivingPiles",
                            (helper, hooks) ->
                                    StoragePileChecks
                                            .middleRemovalSettlesAndPublishesBothSurvivingPiles(
                                                    helper)),
                    test(
                            "modifierAirUseLeavesItemUnused",
                            (helper, hooks) ->
                                    InteractionChecks.modifierAirUseLeavesItemUnused(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "namespacePolicyIsPreparedAndBounded",
                            (helper, hooks) ->
                                    NetworkPolicyChecks.namespacePolicyIsPreparedAndBounded(
                                            helper)),
                    test(
                            "nestedBatchesPublishOnlyAfterTheOuterBatch",
                            (helper, hooks) ->
                                    StackFoundationChecks
                                            .nestedBatchesPublishOnlyAfterTheOuterBatch(helper)),
                    test(
                            "numericPolicyRangesAreShared",
                            (helper, hooks) ->
                                    ServiceAndConfigChecks.numericPolicyRangesAreShared(helper)),
                    test(
                                    "ordinaryPlacementBelowPermanentPileRepairsDerivedState",
                                    (helper, hooks) ->
                                            StoragePileChecks
                                                    .ordinaryPlacementBelowPermanentPileRepairsDerivedState(
                                                            helper))
                            .timeout(SCHEDULED_TICK_TIMEOUT_TICKS),
                    test(
                            "permanenceTogglesWhileSneaking",
                            (helper, hooks) ->
                                    InteractionChecks.permanenceTogglesWhileSneaking(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "placementChoosesFacingBeforeJoining",
                            (helper, hooks) ->
                                    StoragePileChecks.placementChoosesFacingBeforeJoining(helper)),
                    test(
                            "placementGrowthAndCleanupNotify",
                            (helper, hooks) ->
                                    WorldEditChecks.placementGrowthAndCleanupNotify(
                                            helper, hooks.fakePlayer(helper))),
                    test(
                            "placementIntoWaterKeepsTheWater",
                            (helper, hooks) ->
                                    WorldEditChecks.placementIntoWaterKeepsTheWater(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "placementReplacesClickedVegetation",
                            (helper, hooks) ->
                                    InteractionChecks.placementReplacesClickedVegetation(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "playerCascadeConsolidatesAcrossBlocks",
                            (helper, hooks) ->
                                    BarColumnChecks.playerCascadeConsolidatesAcrossBlocks(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "playerCascadeDropsWithBlockDropsDisabled",
                            (helper, hooks) ->
                                    BarColumnChecks.playerCascadeDropsWithBlockDropsDisabled(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "playerCausedCleanupCarriesThePlayer",
                            (helper, hooks) ->
                                    WorldEditChecks.playerCausedCleanupCarriesThePlayer(
                                            helper, hooks.fakePlayer(helper))),
                    test(
                            "playerExtractionDropsUnsupportedBars",
                            (helper, hooks) ->
                                    BarColumnChecks.playerExtractionDropsUnsupportedBars(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "playerPlacementAwardsCriterionAfterDeposit",
                            (helper, hooks) ->
                                    InteractionChecks.playerPlacementAwardsCriterionAfterDeposit(
                                            helper)),
                    test(
                            "policyPacketsValidateBeforePublication",
                            (helper, hooks) ->
                                    NetworkPolicyChecks.policyPacketsValidateBeforePublication(
                                            helper)),
                    test(
                            "publicationSyncsOnlyChangedClientPolicy",
                            (helper, hooks) ->
                                    NetworkPolicyChecks.publicationSyncsOnlyChangedClientPolicy(
                                            helper)),
                    test(
                            "queuedStorageGalleryBuildsFloorRowsAndCompletionTotals",
                            (helper, hooks) ->
                                    RenderGalleryChecks
                                            .queuedStorageGalleryBuildsFloorRowsAndCompletionTotals(
                                                    helper, hooks.fakePlayer(helper))),
                    test(
                                    "queuedStorageGallerySpreadsWorkAcrossTicks",
                                    (helper, hooks) ->
                                            RenderGalleryChecks
                                                    .queuedStorageGallerySpreadsWorkAcrossTicks(
                                                            helper, hooks.fakePlayer(helper)))
                            .inBatch(GALLERY_BUDGET_BATCH),
                    test(
                            "refusedRemovalStillLetsTheBarsAboveComeDown",
                            (helper, hooks) ->
                                    hooks.removalVeto()
                                            .during((deny, allow) ->
                                                    InteractionChecks
                                                            .refusedRemovalStillLetsTheBarsAboveComeDown(
                                                                    helper,
                                                                    hooks.playerFactory(helper),
                                                                    deny,
                                                                    allow))),
                    test(
                            "releasedBarFormatLoads",
                            (helper, hooks) ->
                                    CapabilityAndPersistenceChecks.releasedBarFormatLoads(helper)),
                    test(
                            "releasedSinglesFormatLoads",
                            (helper, hooks) ->
                                    CapabilityAndPersistenceChecks.releasedSinglesFormatLoads(
                                            helper)),
                    test(
                            "releasedStorageFormatLoads",
                            (helper, hooks) ->
                                    CapabilityAndPersistenceChecks.releasedStorageFormatLoads(
                                            helper)),
                    test(
                            "releasedStorageOverCapEntriesSplitOnLoad",
                            (helper, hooks) ->
                                    CapabilityAndPersistenceChecks
                                            .releasedStorageOverCapEntriesSplitOnLoad(helper)),
                    test(
                            "reloadCommandPublishesStoredPolicy",
                            (helper, hooks) ->
                                    ServiceAndConfigChecks.reloadCommandPublishesStoredPolicy(
                                            helper)),
                    test(
                            "rotationTargetsAimedItemAndConsumesMiss",
                            (helper, hooks) ->
                                    InteractionChecks.rotationTargetsAimedItemAndConsumesMiss(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "runContractPreservesTypeSpecificMutations",
                            (helper, hooks) ->
                                    StackFoundationChecks.runContractPreservesTypeSpecificMutations(
                                            helper)),
                    test(
                            "setAsideItemsRecoverIntoFreeSlots",
                            (helper, hooks) ->
                                    CapabilityAndPersistenceChecks
                                            .setAsideItemsRecoverIntoFreeSlots(helper)),
                    test(
                            "settleConsolidatesExactIdentityAndPacksDown",
                            (helper, hooks) ->
                                    StoragePileChecks.settleConsolidatesExactIdentityAndPacksDown(
                                            helper)),
                    test(
                            "settleKeepsAnEmptyTopBlockWhoseRemovalIsRefused",
                            (helper, hooks) ->
                                    hooks.removalVeto()
                                            .during((deny, allow) ->
                                                    InteractionChecks
                                                            .settleKeepsAnEmptyTopBlockWhoseRemovalIsRefused(
                                                                    helper, deny, allow))),
                    test(
                            "settleMergesOnlyIdenticalNames",
                            (helper, hooks) ->
                                    StoragePileChecks.settleMergesOnlyIdenticalNames(helper)),
                    test(
                            "shiftKeepsAnItemItWouldNoLongerAccept",
                            (helper, hooks) ->
                                    SinglesColumnChecks.shiftKeepsAnItemItWouldNoLongerAccept(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "solidBlockAboveRemovesHeadroom",
                            (helper, hooks) ->
                                    StoragePileChecks.solidBlockAboveRemovesHeadroom(
                                            helper, hooks.automation())),
                    test(
                            "singlesComparatorFollowsAColumnLosingABlock",
                            (helper, hooks) ->
                                    SinglesColumnChecks.comparatorFollowsAColumnLosingABlock(
                                            helper)),
                    test(
                            "singlesComparatorReadsTheWholeColumnFromEveryBlock",
                            (helper, hooks) ->
                                    SinglesColumnChecks.comparatorReadsTheWholeColumnFromEveryBlock(
                                            helper)),
                    test(
                            "singlesDiskSaveRoundTripsItemsAndBothRotations",
                            (helper, hooks) ->
                                    CapabilityAndPersistenceChecks
                                            .singlesDiskSaveRoundTripsItemsAndBothRotations(
                                                    helper)),
                    test(
                            "singlesExtractionUsesThePlayerGravityPath",
                            (helper, hooks) ->
                                    SinglesColumnChecks.singlesExtractionUsesThePlayerGravityPath(
                                            helper, hooks.automation())),
                    test(
                            "singlesGrowthAnswersToProtectionInSimulationAndCommit",
                            (helper, hooks) ->
                                    WorldEditChecks
                                            .singlesGrowthAnswersToProtectionInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    test(
                            "singlesGrowthRejectsAnObstructingEntityInSimulationAndCommit",
                            (helper, hooks) ->
                                    WorldEditChecks
                                            .singlesGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    test(
                            "singlesInsertionAnswersForTheCellItIsGiven",
                            (helper, hooks) ->
                                    SinglesColumnChecks.singlesInsertionAnswersForTheCellItIsGiven(
                                            helper, hooks.automation())),
                    test(
                            "singlesWalkFillsTheColumnFromTheBottom",
                            (helper, hooks) ->
                                    SinglesColumnChecks.singlesWalkFillsTheColumnFromTheBottom(
                                            helper, hooks.automation())),
                    test(
                            "stacksRefusePistonsAndPathfinding",
                            (helper, hooks) ->
                                    StackFoundationChecks.stacksRefusePistonsAndPathfinding(
                                            helper)),
                    test(
                            "standaloneBottomIsGroundedAndFloatingCellIsRejected",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .standaloneBottomIsGroundedAndFloatingCellIsRejected(
                                                    helper)),
                    test(
                            "stateAndLogout",
                            (helper, hooks) ->
                                    InteractionChecks.stateAndLogout(
                                            helper, hooks.playerFactory(helper), hooks.logout())),
                    test(
                            "storageDiskSaveRoundTripsItemsRotationAndPermanence",
                            (helper, hooks) ->
                                    CapabilityAndPersistenceChecks
                                            .storageDiskSaveRoundTripsItemsRotationAndPermanence(
                                                    helper)),
                    test(
                            "storageFromEveryBlockAddressesTheSamePile",
                            (helper, hooks) ->
                                    StoragePileChecks.storageFromEveryBlockAddressesTheSamePile(
                                            helper, hooks.automation())),
                    test(
                            "storageGrowthAnswersToProtectionInSimulationAndCommit",
                            (helper, hooks) ->
                                    WorldEditChecks
                                            .storageGrowthAnswersToProtectionInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    test(
                            "storageGrowthRejectsAnObstructingEntityInSimulationAndCommit",
                            (helper, hooks) ->
                                    WorldEditChecks
                                            .storageGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    test(
                            "storageInsertionAnswersForTheSlotItIsGiven",
                            (helper, hooks) ->
                                    StoragePileChecks.storageInsertionAnswersForTheSlotItIsGiven(
                                            helper, hooks.automation())),
                    test(
                            "storedLightIsPerOccupiedSlotAndCapped",
                            (helper, hooks) ->
                                    StackFoundationChecks.storedLightIsPerOccupiedSlotAndCapped(
                                            helper)),
                    test(
                            "structuralEditsInvalidateRunBoundsWithinTheTick",
                            (helper, hooks) ->
                                    StackFoundationChecks
                                            .structuralEditsInvalidateRunBoundsWithinTheTick(
                                                    helper)),
                    test(
                            "structureRotationTransformsRotatableStackFacing",
                            (helper, hooks) ->
                                    CapabilityAndPersistenceChecks
                                            .structureRotationTransformsRotatableStackFacing(
                                                    helper)),
                    test(
                            "successfulUseEmitsBlockChange",
                            (helper, hooks) ->
                                    InteractionChecks.successfulUseEmitsBlockChange(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "supportedNeighborSurvivesPlayerExtraction",
                            (helper, hooks) ->
                                    BarColumnChecks.supportedNeighborSurvivesPlayerExtraction(
                                            helper, hooks.playerFactory(helper))),
                    test(
                                    "topUpDoesNotResortThePile",
                                    (helper, hooks) ->
                                            StoragePileChecks.topUpDoesNotResortThePile(
                                                    helper, hooks.automation()))
                            .timeout(SCHEDULED_TICK_TIMEOUT_TICKS),
                    test(
                                    "trimmingSettleSchedulesNoSecondSettle",
                                    (helper, hooks) ->
                                            StoragePileChecks.trimmingSettleSchedulesNoSecondSettle(
                                                    helper, hooks.automation()))
                            .timeout(SCHEDULED_TICK_TIMEOUT_TICKS),
                    test(
                            "unreadableSavedItemsAreKeptAsideOnDisk",
                            (helper, hooks) ->
                                    CapabilityAndPersistenceChecks
                                            .unreadableSavedItemsAreKeptAsideOnDisk(helper)),
                    test(
                            "updateTagOmitsContainerContentsAndBookPages",
                            (helper, hooks) ->
                                    ClientUpdateChecks.updateTagOmitsContainerContentsAndBookPages(
                                            helper)),
                    test(
                            "updateTagsCarryRenderStateAndOmitServerOnlyData",
                            (helper, hooks) ->
                                    CapabilityAndPersistenceChecks
                                            .updateTagsCarryRenderStateAndOmitServerOnlyData(
                                                    helper)),
                    test(
                            "upperBarRequiresOverlappingSupport",
                            (helper, hooks) ->
                                    BarColumnChecks.upperBarRequiresOverlappingSupport(helper)),
                    test(
                            "upperCellUsesTheCellImmediatelyBelow",
                            (helper, hooks) ->
                                    SinglesColumnChecks.upperCellUsesTheCellImmediatelyBelow(
                                            helper)),
                    test(
                            "userFileIsNeverOverwrittenWhenUnreadableAndKeepsMalformedEntries",
                            (helper, hooks) ->
                                    RenderOverrideChecks
                                            .userFileIsNeverOverwrittenWhenUnreadableAndKeepsMalformedEntries(
                                                    helper)),
                    test(
                            "userOverrideBeatsPackOverrideUntilReset",
                            (helper, hooks) ->
                                    RenderOverrideChecks.userOverrideBeatsPackOverrideUntilReset(
                                            helper)),
                    test(
                            "validityAndBottomGroundingAreEnforced",
                            (helper, hooks) ->
                                    BarColumnChecks.validityAndBottomGroundingAreEnforced(helper)));

    private GameTestCatalog() {}

    /**
     * One catalog test.
     *
     * @param name the test's name, unique across the catalog and each loader's own tests
     * @param timeoutTicks ticks it may run before it fails
     * @param batch the batch it runs in
     * @param body the test itself, given the running loader's hooks
     */
    private record Entry(
            String name,
            int timeoutTicks,
            String batch,
            BiConsumer<GameTestHelper, LoaderHooks> body) {
        /** This test, run in {@code otherBatch} instead. */
        Entry inBatch(String otherBatch) {
            return new Entry(name, timeoutTicks, otherBatch, body);
        }

        /** This test, failing after {@code ticks} ticks instead. */
        Entry timeout(int ticks) {
            return new Entry(name, ticks, batch, body);
        }
    }

    /**
     * What a catalog test reaches through the loader it runs on.
     *
     * @param automation the automation view of a block entity's item access on that loader
     * @param itemAccess whether that loader's automation lookup finds item access at a block from a
     *     side
     * @param fakePlayers the level's fake player on that loader
     * @param messagePlayers a fake player on that loader, in the given level, that adds each
     *     message the mod shows it to the given list
     * @param logout posts that loader's player-leave event
     * @param blockUseVeto refuses block use through that loader's click hook, as a claim mod does
     * @param removalVeto refuses block removal through that loader's break hook, as a claim mod
     *     does
     * @param placements that loader's place event; {@code null} on Fabric, which has none
     */
    public record LoaderHooks(
            Function<BlockEntity, GameTestScaffold.Automation> automation,
            CapabilityAndPersistenceChecks.SidedItemAccess itemAccess,
            Function<ServerLevel, ServerPlayer> fakePlayers,
            BiFunction<ServerLevel, List<Component>, ServerPlayer> messagePlayers,
            Consumer<ServerPlayer> logout,
            Veto<ServerPlayer> blockUseVeto,
            Veto<ServerLevel> removalVeto,
            @Nullable StoragePileChecks.PlacementObserver placements) {
        /**
         * The level's fake player on this loader.
         *
         * @param helper the GameTest helper whose level the player belongs to
         * @return that loader's fake player for the level
         */
        public ServerPlayer fakePlayer(GameTestHelper helper) {
            return fakePlayers.apply(helper.getLevel());
        }

        /**
         * A fake player that adds each message the mod shows it to {@code messages}.
         *
         * @param helper the GameTest helper whose level the player belongs to
         * @param messages the list each hotbar and chat message is added to
         * @return a new player on this loader
         */
        public ServerPlayer messagePlayer(GameTestHelper helper, List<Component> messages) {
            return messagePlayers.apply(helper.getLevel(), messages);
        }

        /**
         * A fake-player factory that resets the main hand for each shared check.
         *
         * @param helper the GameTest helper whose level the player belongs to
         * @return a function that puts its argument in the level's fake player's main hand and
         *     returns that player
         */
        public Function<ItemStack, ServerPlayer> playerFactory(GameTestHelper helper) {
            ServerLevel level = helper.getLevel();
            return mainHand -> {
                ServerPlayer player = fakePlayers.apply(level);
                player.setItemInHand(InteractionHand.MAIN_HAND, mainHand);
                return player;
            };
        }
    }

    /**
     * A loader hook through which a check refuses an action at a position, as a claim mod does.
     *
     * @param <T> what the refusal is keyed on besides the position: the acting player or the level
     */
    @FunctionalInterface
    public interface Veto<T> {
        /**
         * Runs {@code scenario} with the loader's refusal installed. The scenario arms it with the
         * deny adapter it is given, naming what to refuse at which position, and disarms it with
         * the allow adapter; the refusal is removed once the scenario returns or throws.
         *
         * @param scenario the check, given the deny and allow adapters
         */
        void during(BiConsumer<BiConsumer<T, BlockPos>, Runnable> scenario);
    }

    /**
     * The catalog tests, each bound to {@code hooks}.
     *
     * @param hooks the running loader's hooks
     * @return one test function per catalog test
     */
    public static Collection<TestFunction> testFunctions(LoaderHooks hooks) {
        List<TestFunction> functions = new ArrayList<>();
        for (Entry entry : ENTRIES) {
            functions.add(
                    new TestFunction(
                            entry.batch(),
                            entry.name(),
                            TEMPLATE,
                            entry.timeoutTicks(),
                            0L,
                            true,
                            helper -> entry.body().accept(helper, hooks)));
        }
        return functions;
    }

    private static Entry test(String name, BiConsumer<GameTestHelper, LoaderHooks> body) {
        return new Entry(name, DEFAULT_TIMEOUT_TICKS, DEFAULT_BATCH, body);
    }
}
