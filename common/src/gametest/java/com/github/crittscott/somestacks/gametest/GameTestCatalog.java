package com.github.crittscott.somestacks.gametest;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Every GameTest whose scenario is common code reached through a loader's {@link LoaderHooks},
 * listed once with its name and the loaders it runs on. Each loader's {@code SomeStacksGameTests}
 * registers this list's functions for its loader in the {@code minecraft:test_function} registry
 * through {@link #testFunctions}. Each function's test instance, which sets its timeout and
 * environment, is the datapack file {@code data/somestacks_gametest/test_instance/<id>.json} in the
 * common GameTest resources, or the loader's own for a test listed on one loader: in this Minecraft
 * version test instances are data, and Fabric API registers them in code only for its own
 * {@code @GameTest} methods. A test whose scenario needs more of a loader than these hooks stays in
 * that loader's own GameTest classes.
 */
public final class GameTestCatalog {
    /** The namespace of every catalog test, which is the GameTest mod's id on each loader. */
    public static final String NAMESPACE = "somestacks_gametest";

    /**
     * The empty structure every GameTest runs in, as {@code data/somestacks/structure} holds it.
     */
    public static final String TEMPLATE = "somestacks:somestacks_empty";

    private static final List<Entry> ENTRIES =
            List.of(
                    test(
                            "adjacentDepositsFillGroundedCells",
                            (helper, hooks) -> {
                                ProtectionChecks.adjacentDepositsFillGroundedCells(
                                        helper, hooks.playerFactory(helper));
                                helper.succeed();
                            }),
                    test(
                            "adventureExtractionKeepsEmptyBlock",
                            (helper, hooks) ->
                                    ProtectionChecks.adventureExtractionKeepsEmptyBlock(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "adventureModeRefusesRotationAndPermanenceButNotDepositOrExtraction",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .adventureModeRefusesRotationAndPermanenceButNotDepositOrExtraction(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "adventurePlacementAndGrowthShareTheBuildCheck",
                            (helper, hooks) ->
                                    InteractionChecks.adventurePlacementAndGrowthShareTheBuildCheck(
                                            helper)),
                    test(
                            "airRulesAndDisabledModeCycling",
                            (helper, hooks) ->
                                    ClientGestureChecks.airRulesAndDisabledModeCycling(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "automationBackfillsWithoutDropping",
                            (helper, hooks) ->
                                    AutomationChecks.barAutomationBackfillsWithoutDropping(
                                            helper, hooks.automation())),
                    test(
                            "automationUsesSharedIdentity",
                            (helper, hooks) ->
                                    ProtectionChecks.automationUsesSharedIdentity(helper)),
                    test(
                            "backfillKeepsABarItWouldNoLongerAccept",
                            (helper, hooks) ->
                                    AutomationChecks.barBackfillKeepsAStoredItemNoLongerAccepted(
                                            helper, hooks.automation())),
                    test(
                            "barDiskSaveRoundTripsItems",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks.barDiskSaveRoundTripsItems(
                                            helper)),
                    test(
                            "barGestureDepositRefusesNonIngots",
                            (helper, hooks) ->
                                    InteractionChecks.barGestureDepositRefusesNonIngots(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "barGrowthAnswersToProtectionInSimulationAndCommit",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .barGrowthAnswersToProtectionInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    test(
                            "barGrowthRejectsAnObstructingEntityInSimulationAndCommit",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .barGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    test(
                            "barInsertionAnswersForThePositionItIsGiven",
                            (helper, hooks) ->
                                    AutomationChecks.barInsertionAnswersForThePositionItIsGiven(
                                            helper, hooks.automation())),
                    test(
                            "barMappingFilesParseTintsAndKeepGoodEntries",
                            (helper, hooks) ->
                                    RenderDataChecks.barMappingFilesParseTintsAndKeepGoodEntries(
                                            helper)),
                    test(
                            "barSimulationDoesNotMutateExtraction",
                            (helper, hooks) ->
                                    AutomationChecks.barSimulationDoesNotMutateExtraction(
                                            helper, hooks.automation())),
                    test(
                            "blockRulesRespectPrecedenceAndHands",
                            (helper, hooks) ->
                                    ClientGestureChecks.blockRulesRespectPrecedenceAndHands(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "blockUseDenialFreezesStackGestures",
                            (helper, hooks) ->
                                    InteractionChecks.blockUseDenialFreezesStackGestures(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.denyBlockUse())),
                    test(
                            "breakingAStackChargesItsCleanupToTheBreaker",
                            (helper, hooks) ->
                                    ProtectionChecks.breakingAStackChargesItsCleanupToTheBreaker(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.observeRemoval())),
                    test(
                            "breakingFullColumnConsolidatesDrops",
                            (helper, hooks) ->
                                    BarColumnChecks.breakingFullColumnConsolidatesDrops(helper)),
                    test(
                            "breakingLowerBlockCollapsesDependentUpperBlock",
                            (helper, hooks) ->
                                    BarColumnChecks.breakingLowerBlockCollapsesDependentUpperBlock(
                                            helper)),
                    test(
                            "breakingMiddleBlockDropsItsContentsAndSplitsThePile",
                            (helper, hooks) ->
                                    StoragePileChecks
                                            .breakingMiddleBlockDropsItsContentsAndSplitsThePile(
                                                    helper)),
                    test(
                            "breakingMiddleBlockDropsItsContentsWithoutClosingTheGap",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .breakingMiddleBlockDropsItsContentsWithoutClosingTheGap(
                                                    helper)),
                    test(
                            "bricksAreBarItemsButBrickBlocksAreNot",
                            (helper, hooks) ->
                                    BarColumnChecks.bricksAreBarItemsButBrickBlocksAreNot(helper)),
                    test(
                            "cachedShapesInvalidateWhenContentsChange",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .cachedShapesInvalidateWhenContentsChange(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "checkedPlacementPlacesInBoundsAndRejectsOutsideBuildHeight",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .checkedPlacementPlacesInBoundsAndRejectsOutsideBuildHeight(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "checkedPlacementRejectsAnObstructingEntity",
                            (helper, hooks) ->
                                    ProtectionChecks.checkedPlacementRejectsAnObstructingEntity(
                                            helper, hooks.playerFactory(helper))),
                    // NeoForge only: its client still sends the server the item use its click
                    // listener canceled, which the claim must stop; Fabric's client sends none.
                    test(
                                    "claimedAirCycleSpendsNoHeldItem",
                                    (helper, hooks) ->
                                            InteractionChecks.claimedAirCycleSpendsNoHeldItem(
                                                    helper, hooks.playerFactory(helper)))
                            .onlyOn(Loader.NEOFORGE),
                    test(
                            "clientInventoryUpdatesRejectMalformedDataAtomically",
                            (helper, hooks) ->
                                    SynchronizationChecks
                                            .clientInventoryUpdatesRejectMalformedDataAtomically(
                                                    helper)),
                    test(
                            "clientSinglesUpdatesValidateRotationBeforeInventory",
                            (helper, hooks) ->
                                    SynchronizationChecks
                                            .clientSinglesUpdatesValidateRotationBeforeInventory(
                                                    helper)),
                    test(
                            "collapseDoesNotMergeDifferentComponents",
                            (helper, hooks) ->
                                    BarColumnChecks.collapseDoesNotMergeDifferentComponents(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "commandHelpAndNamespaceLimits",
                            (helper, hooks) ->
                                    PolicyParityChecks.commandHelpAndNamespaceLimits(helper)),
                    test(
                            "comparatorContributionLoadsAndTracksMutations",
                            (helper, hooks) ->
                                    StoragePileChecks.comparatorContributionLoadsAndTracksMutations(
                                            helper)),
                    test(
                            "comparatorFollowsAColumnLosingABlock",
                            (helper, hooks) ->
                                    SinglesColumnChecks.comparatorFollowsAColumnLosingABlock(
                                            helper)),
                    test(
                            "comparatorFollowsAContentChange",
                            (helper, hooks) ->
                                    StoragePileChecks.comparatorFollowsAContentChange(helper)),
                    test(
                            "comparatorFollowsJoinedColumns",
                            (helper, hooks) ->
                                    SinglesColumnChecks.comparatorFollowsJoinedColumns(helper)),
                    test(
                            "comparatorReadsTheWholeColumnFromEveryBlock",
                            (helper, hooks) ->
                                    SinglesColumnChecks.comparatorReadsTheWholeColumnFromEveryBlock(
                                            helper)),
                    test(
                            "comparatorReadsTheWholePileFromEveryBlock",
                            (helper, hooks) ->
                                    StoragePileChecks.comparatorReadsTheWholePileFromEveryBlock(
                                            helper)),
                    test(
                            "comparatorReservesZeroForAnEmptyColumn",
                            (helper, hooks) ->
                                    SinglesColumnChecks.comparatorReservesZeroForAnEmptyColumn(
                                            helper)),
                    test(
                            "comparatorReservesZeroForAnEmptyPile",
                            (helper, hooks) ->
                                    StoragePileChecks.comparatorReservesZeroForAnEmptyPile(helper)),
                    test(
                            "configDecoderRejectsMalformedCountsAndNamespaces",
                            (helper, hooks) ->
                                    SynchronizationChecks
                                            .configDecoderRejectsMalformedCountsAndNamespaces(
                                                    helper)),
                    test(
                            "configSnapshotsRoundTripAndPublishAtomically",
                            (helper, hooks) ->
                                    SynchronizationChecks
                                            .configSnapshotsRoundTripAndPublishAtomically(helper)),
                    test(
                            "contentsDropWithBlockDropsDisabled",
                            (helper, hooks) ->
                                    BarColumnChecks.contentsDropWithBlockDropsDisabled(helper)),
                    test(
                            "creativeDepositFillsTheStackWithoutSpendingTheHand",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .creativeDepositFillsTheStackWithoutSpendingTheHand(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "deniedCleanupEmitsOnlyBlockChange",
                            (helper, hooks) ->
                                    InteractionChecks.deniedCleanupEmitsOnlyBlockChange(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.observeRemoval())),
                    test(
                            "deniedItemsRefuseDepositsAndOnlyModDenialStopsAutomation",
                            (helper, hooks) ->
                                    InteractionChecks
                                            .deniedItemsRefuseDepositsAndOnlyModDenialStopsAutomation(
                                                    helper, hooks.automation())),
                    test(
                            "depositDownThroughAnUpperBlockFillsItsBottomCell",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .depositDownThroughAnUpperBlockFillsItsBottomCell(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "depositFillsCompatiblePartialBeforeEmptySlot",
                            (helper, hooks) ->
                                    StoragePileChecks.depositFillsCompatiblePartialBeforeEmptySlot(
                                            helper)),
                    test(
                            "depositTraceStopsAtLastEmptyBeforeOccupiedBar",
                            (helper, hooks) ->
                                    BarColumnChecks.depositTraceStopsAtLastEmptyBeforeOccupiedBar(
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
                            (helper, hooks) ->
                                    InteractionChecks
                                            .disabledTypesRefuseNewBlocksButKeepExistingOnes(
                                                    helper, hooks.automation())),
                    test(
                            "drawDownKeepsAnItemItWouldNoLongerAccept",
                            (helper, hooks) ->
                                    SinglesColumnChecks.drawDownKeepsAnItemItWouldNoLongerAccept(
                                            helper, hooks.playerFactory(helper))),
                    // Fabric only: the predicate it checks is consulted only by Fabric's
                    // MinecraftMixin; NeoForge reaches the same gesture through its RightClickEmpty
                    // event.
                    test(
                                    "emptyMainHandAirClickIgnoresOccupiedOffhand",
                                    (helper, hooks) ->
                                            InteractionChecks
                                                    .emptyMainHandAirClickIgnoresOccupiedOffhand(
                                                            helper, hooks.playerFactory(helper)))
                            .onlyOn(Loader.FABRIC),
                    test(
                            "emptyTemporaryPileDisappearsButPermanentPileRemains",
                            (helper, hooks) ->
                                    StoragePileChecks
                                            .emptyTemporaryPileDisappearsButPermanentPileRemains(
                                                    helper)),
                    test(
                            "everyCatalogTestHasATestInstance",
                            GameTestCatalog::checkEveryTestHasAnInstance),
                    test(
                            "everyStackTypeBlocksPistons",
                            (helper, hooks) ->
                                    InteractionChecks.everyStackTypeBlocksPistons(helper)),
                    test(
                            "extractionDrawsAcrossDifferentlyRotatedBlockBoundary",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .extractionDrawsAcrossDifferentlyRotatedBlockBoundary(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "extractionEventsFollowBlockSurvival",
                            (helper, hooks) ->
                                    InteractionChecks.extractionEventsFollowBlockSurvival(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "extractionPreservesAnExistingGap",
                            (helper, hooks) ->
                                    SinglesColumnChecks.extractionPreservesAnExistingGap(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "extractionRefusesIncompatibleOrFullHands",
                            (helper, hooks) ->
                                    InteractionChecks.extractionRefusesIncompatibleOrFullHands(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "extractionSettlesOnScheduledBlockTick",
                            (helper, hooks) ->
                                    StoragePileChecks.extractionSettlesOnScheduledBlockTick(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "extractionShiftsOneColumnAndCarriesItemRotation",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .extractionShiftsOneColumnAndCarriesItemRotation(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "fullPileGrowsByOneBlock",
                            (helper, hooks) ->
                                    StoragePileChecks.fullPileGrowsByOneBlock(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "fullTopFacePlacesTheSelectedStackType",
                            (helper, hooks) ->
                                    InteractionChecks.fullTopFacePlacesTheSelectedStackType(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "galleryMessagesExistInLanguageFile",
                            (helper, hooks) ->
                                    RenderGalleryChecks.galleryMessagesExistInLanguageFile(helper)),
                    test(
                            "gestureStateTracksModeAndModifier",
                            (helper, hooks) ->
                                    InteractionChecks.gestureStateTracksModeAndModifier(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "gestureSyncSendsChangesAndResets",
                            (helper, hooks) ->
                                    ClientGestureChecks.gestureSyncSendsChangesAndResets(helper)),
                    test(
                            "ingotTagControlsBarAndSinglesAdmission",
                            (helper, hooks) ->
                                    ConfigurationChecks.ingotTagControlsBarAndSinglesAdmission(
                                            helper)),
                    test(
                            "interactionReadsOnlyTheMainHand",
                            (helper, hooks) ->
                                    InteractionChecks.interactionReadsOnlyTheMainHand(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "itemRotationTargetsOnlyAnOccupiedCell",
                            (helper, hooks) ->
                                    InteractionChecks.itemRotationTargetsOnlyAnOccupiedCell(
                                            helper, hooks.playerFactory(helper))),
                    savingServerConfig(
                            "listCommandRepliesExistInLanguageFile",
                            (helper, hooks) ->
                                    ConfigurationChecks.listCommandRepliesExistInLanguageFile(
                                            helper)),
                    test(
                            "logoutResetsGestureStateAndSoundPacing",
                            (helper, hooks) ->
                                    InteractionChecks.logoutResetsGestureStateAndSoundPacing(
                                            helper, hooks.playerFactory(helper), hooks.logout())),
                    test(
                            "malformedGestureStateFailsDuringDecoding",
                            (helper, hooks) ->
                                    InteractionChecks.malformedGestureStateFailsDuringDecoding(
                                            helper)),
                    test(
                            "maximumHeightRefusesGrowthAndHidesHeadroom",
                            (helper, hooks) ->
                                    InteractionChecks.maximumHeightRefusesGrowthAndHidesHeadroom(
                                            helper, hooks.automation())),
                    test(
                            "mixedStorageSettlementUsesAutomationForCleanup",
                            (helper, hooks) ->
                                    ProtectionChecks.mixedStorageSettlementUsesAutomationForCleanup(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.automation(),
                                            hooks.observeRemoval())),
                    test(
                            "namespaceSelectionIgnoresCaseAndReportsSkips",
                            (helper, hooks) ->
                                    RenderGalleryChecks
                                            .namespaceSelectionIgnoresCaseAndReportsSkips(helper)),
                    test(
                            "obstructionPreventsGrowthAndSimulationReportsNoRoom",
                            (helper, hooks) ->
                                    AutomationChecks
                                            .storageObstructionPreventsGrowthAndSimulationReportsNoRoom(
                                                    helper, hooks.automation())),
                    test(
                            "ordinaryPlacementBelowPermanentPileRepairsDerivedState",
                            (helper, hooks) ->
                                    StoragePileChecks
                                            .ordinaryPlacementBelowPermanentPileRepairsDerivedState(
                                                    helper)),
                    test(
                            "overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes",
                            (helper, hooks) ->
                                    ConfigurationChecks
                                            .overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes(
                                                    helper)),
                    test(
                            "overrideJsonUsesInclusiveBounds",
                            (helper, hooks) ->
                                    ConfigurationChecks.overrideJsonUsesInclusiveBounds(helper)),
                    test(
                            "permanenceRequiresAnEmptyHand",
                            (helper, hooks) ->
                                    InteractionChecks.permanenceRequiresAnEmptyHand(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "placementIntoWaterKeepsTheWater",
                            (helper, hooks) ->
                                    ProtectionChecks.placementIntoWaterKeepsTheWater(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "placementPublicationAnswersToVeto",
                            (helper, hooks) ->
                                    ProtectionChecks.placementPublicationAnswersToVeto(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.vetoPlacement())),
                    test(
                            "placementReplacesClickedVegetation",
                            (helper, hooks) ->
                                    ProtectionChecks.placementReplacesClickedVegetation(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "playerBarExtractionUsesPlayerForCleanup",
                            (helper, hooks) ->
                                    ProtectionChecks.playerBarExtractionUsesPlayerForCleanup(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.observeRemoval())),
                    test(
                            "playerCascadeConsolidatesAcrossBlocks",
                            (helper, hooks) ->
                                    BarColumnChecks.playerCascadeConsolidatesAcrossBlocks(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "playerExtractionDropsUnsupportedBars",
                            (helper, hooks) ->
                                    BarColumnChecks.playerExtractionDropsUnsupportedBars(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "playerExtractionUsesPlayerForCleanup",
                            (helper, hooks) ->
                                    ProtectionChecks.playerExtractionUsesPlayerForCleanup(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.observeRemoval())),
                    test(
                            "playerMutationEmitsBlockChange",
                            (helper, hooks) ->
                                    InteractionChecks.playerMutationEmitsBlockChange(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "playerPlacementAndGrowthAnswerToLoaderVeto",
                            (helper, hooks) ->
                                    ProtectionChecks.playerPlacementAndGrowthAnswerToLoaderVeto(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.vetoPlacement())),
                    test(
                            "playerPlacementAwardsCriterionAfterDeposit",
                            (helper, hooks) ->
                                    InteractionChecks.playerPlacementAwardsCriterionAfterDeposit(
                                            helper)),
                    test(
                            "playerStorageSettlementUsesPlayerForCleanup",
                            (helper, hooks) ->
                                    ProtectionChecks.playerStorageSettlementUsesPlayerForCleanup(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.observeRemoval())),
                    test(
                            "previousReleaseSaveUpgradesOnLoad",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .previousReleaseSaveUpgradesOnLoad(helper)),
                    test(
                            "queuedBarGalleryBuildsRowsAndFillsBars",
                            (helper, hooks) -> {
                                ServerPlayer player = hooks.fakePlayer(helper.getLevel());
                                RenderGalleryChecks.queuedBarGalleryBuildsRowsAndFillsBars(
                                        helper, player);
                            }),
                    test(
                            "queuedStorageGalleryBuildsFloorRowsAndCompletionTotals",
                            (helper, hooks) -> {
                                ServerPlayer player = hooks.fakePlayer(helper.getLevel());
                                RenderGalleryChecks
                                        .queuedStorageGalleryBuildsFloorRowsAndCompletionTotals(
                                                helper, player);
                            }),
                    test(
                            "queuedStorageGallerySpreadsWorkAcrossTicks",
                            (helper, hooks) -> {
                                ServerPlayer player = hooks.fakePlayer(helper.getLevel());
                                RenderGalleryChecks.queuedStorageGallerySpreadsWorkAcrossTicks(
                                        helper, player);
                            }),
                    test(
                            "reentrantStructuralEditIsRefused",
                            (helper, hooks) ->
                                    AutomationChecks.reentrantStructuralEditIsRefused(
                                            helper, hooks.automation())),
                    test(
                            "refusedRemovalStillLetsTheBarsAboveComeDown",
                            (helper, hooks) ->
                                    ProtectionChecks.refusedRemovalStillLetsTheBarsAboveComeDown(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.observeRemoval())),
                    test(
                            "releasedBarFormatLoads",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks.releasedBarFormatLoads(helper)),
                    test(
                            "releasedSinglesFormatLoads",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks.releasedSinglesFormatLoads(
                                            helper)),
                    test(
                            "rotationValidatesHeldItemAndBlockType",
                            (helper, hooks) ->
                                    InteractionChecks.rotationValidatesHeldItemAndBlockType(
                                            helper, hooks.playerFactory(helper))),
                    savingServerConfig(
                            "serverCommandsEnforcePermissionsAndPersistEdits",
                            (helper, hooks) ->
                                    ConfigurationChecks
                                            .serverCommandsEnforcePermissionsAndPersistEdits(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "setAsideItemsRecoverIntoFreeSlots",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .setAsideItemsRecoverIntoFreeSlots(helper)),
                    test(
                            "settleConsolidatesExactIdentityAndPacksDown",
                            (helper, hooks) ->
                                    StoragePileChecks.settleConsolidatesExactIdentityAndPacksDown(
                                            helper)),
                    test(
                            "settleKeepsAnEmptyTopBlockWhoseRemovalIsRefused",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .settleKeepsAnEmptyTopBlockWhoseRemovalIsRefused(
                                                    helper, hooks.observeRemoval())),
                    test(
                            "settleWritesOnlyChangedCellsWithFreshStacks",
                            (helper, hooks) ->
                                    StoragePileChecks.settleWritesOnlyChangedCellsWithFreshStacks(
                                            helper)),
                    test(
                            "shiftKeepsAnItemItWouldNoLongerAccept",
                            (helper, hooks) ->
                                    SinglesColumnChecks.shiftKeepsAnItemItWouldNoLongerAccept(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "singlesDiskSaveRoundTripsItemsAndBothRotations",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .singlesDiskSaveRoundTripsItemsAndBothRotations(
                                                    helper)),
                    test(
                            "singlesExtractionUsesThePlayerGravityPath",
                            (helper, hooks) ->
                                    AutomationChecks.singlesExtractionUsesThePlayerGravityPath(
                                            helper, hooks.automation())),
                    test(
                            "singlesGrowthAnswersToProtectionInSimulationAndCommit",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .singlesGrowthAnswersToProtectionInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    test(
                            "singlesGrowthRejectsAnObstructingEntityInSimulationAndCommit",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .singlesGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    test(
                            "singlesInsertionAnswersForTheCellItIsGiven",
                            (helper, hooks) ->
                                    AutomationChecks.singlesInsertionAnswersForTheCellItIsGiven(
                                            helper, hooks.automation())),
                    test(
                            "singlesWalkFillsFromTheBottom",
                            (helper, hooks) ->
                                    AutomationChecks.singlesWalkFillsFromTheBottom(
                                            helper, hooks.automation())),
                    test(
                            "sneakingPermanenceToggleIgnoresTheOffHand",
                            (helper, hooks) ->
                                    InteractionChecks.sneakingPermanenceToggleIgnoresTheOffHand(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "stackActionsPlayTheirTypesSounds",
                            (helper, hooks) ->
                                    InteractionChecks.stackActionsPlayTheirTypesSounds(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "standaloneBottomIsGroundedAndFloatingCellIsRejected",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .standaloneBottomIsGroundedAndFloatingCellIsRejected(
                                                    helper)),
                    test(
                            "storageCapAppliesToPlayersAutomationAndSettlement",
                            (helper, hooks) ->
                                    StoragePileChecks
                                            .storageCapAppliesToPlayersAutomationAndSettlement(
                                                    helper, hooks.automation())),
                    test(
                            "storageDiskMigrationPreservesOverCapContents",
                            (helper, hooks) ->
                                    StoragePileChecks.storageDiskMigrationPreservesOverCapContents(
                                            helper)),
                    test(
                            "storageDiskSaveRoundTripsItemsRotationAndPermanence",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .storageDiskSaveRoundTripsItemsRotationAndPermanence(
                                                    helper)),
                    test(
                            "storageFromEveryBlockAddressesTheSamePile",
                            (helper, hooks) ->
                                    AutomationChecks.storageFromEveryBlockAddressesTheSamePile(
                                            helper, hooks.automation())),
                    test(
                            "storageGrowthAnswersToProtectionInSimulationAndCommit",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .storageGrowthAnswersToProtectionInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    test(
                            "storageGrowthRejectsAnObstructingEntityInSimulationAndCommit",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .storageGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    test(
                            "storageInsertionAnswersForTheSlotItIsGiven",
                            (helper, hooks) ->
                                    AutomationChecks.storageInsertionAnswersForTheSlotItIsGiven(
                                            helper, hooks.automation())),
                    test(
                            "storedLightIsPerOccupiedSlotAndCapped",
                            (helper, hooks) ->
                                    StoragePileChecks.storedLightIsPerOccupiedSlotAndCapped(
                                            helper)),
                    test(
                            "structureRotationTransformsRotatableStackFacing",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .structureRotationTransformsRotatableStackFacing(
                                                    helper)),
                    test(
                            "supportedNeighborSurvivesPlayerExtraction",
                            (helper, hooks) ->
                                    BarColumnChecks.supportedNeighborSurvivesPlayerExtraction(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "tomlPolicyParsesRoundTripsAndMigrates",
                            (helper, hooks) ->
                                    TomlPolicyChecks.tomlPolicyParsesRoundTripsAndMigrates(helper)),
                    test(
                            "topFaceModifiedClicksAreConsumed",
                            (helper, hooks) ->
                                    ClientGestureChecks.topFaceModifiedClicksAreConsumed(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "unreadablePolicyReloadKeepsActivePolicy",
                            (helper, hooks) ->
                                    PolicyParityChecks.unreadablePolicyReloadKeepsActivePolicy(
                                            helper)),
                    test(
                            "unreadableSavedItemsAreKeptAsideOnDisk",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .unreadableSavedItemsAreKeptAsideOnDisk(helper)),
                    test(
                            "updateTagOmitsContainerContentsAndBookPages",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .updateTagOmitsContainerContentsAndBookPages(helper)),
                    test(
                            "updateTagsCarryRenderStateAndOmitServerOnlyData",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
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
                            "userOverrideBeatsPackOverrideUntilReset",
                            (helper, hooks) ->
                                    RenderDataChecks.userOverrideBeatsPackOverrideUntilReset(
                                            helper)),
                    test(
                            "validityAndBottomGroundingAreEnforced",
                            (helper, hooks) ->
                                    BarColumnChecks.validityAndBottomGroundingAreEnforced(helper)),
                    test(
                            "vanillaInteractionReachesDepositExtractAndPlacement",
                            (helper, hooks) ->
                                    InteractionChecks
                                            .vanillaInteractionReachesDepositExtractAndPlacement(
                                                    helper, hooks.playerFactory(helper))));

    private GameTestCatalog() {}

    /** The loaders a catalog test can run on. */
    public enum Loader {
        /** The Fabric loader. */
        FABRIC,
        /** The NeoForge loader. */
        NEOFORGE
    }

    /**
     * One catalog test.
     *
     * @param name the test's name; its test id is this name in snake case
     * @param loaders the loaders it runs on
     * @param body the test itself, given the running loader's hooks
     */
    private record Entry(
            String name, Set<Loader> loaders, BiConsumer<GameTestHelper, LoaderHooks> body) {
        /** This test, run only on {@code loader}. */
        Entry onlyOn(Loader loader) {
            return new Entry(name, EnumSet.of(loader), body);
        }
    }

    /**
     * What a catalog test reaches through the loader it runs on.
     *
     * @param loader the loader these hooks belong to
     * @param afterConfigSettles runs a check that saves the server config once that loader can no
     *     longer report an earlier save over it
     * @param automation the automation view of a block entity's item access on that loader
     * @param fakePlayers the level's fake player on that loader
     * @param logout posts that loader's player-leave event
     * @param denyBlockUse refuses block use at a position through that loader's click hook
     * @param observeRemoval observes block removal at a position through that loader's break hook
     * @param vetoPlacement refuses placement at a position through that loader's placement hook
     */
    public record LoaderHooks(
            Loader loader,
            BiConsumer<GameTestHelper, Runnable> afterConfigSettles,
            Function<BlockEntity, GameTestScaffold.Automation> automation,
            Function<ServerLevel, ServerPlayer> fakePlayers,
            Consumer<ServerPlayer> logout,
            InteractionChecks.BlockUseDenial denyBlockUse,
            ProtectionChecks.RemovalObserver observeRemoval,
            ProtectionChecks.PlacementVeto vetoPlacement) {
        /**
         * The level's fake player on this loader.
         *
         * @param level the level the player belongs to
         * @return that loader's fake player for {@code level}
         */
        public ServerPlayer fakePlayer(ServerLevel level) {
            return fakePlayers.apply(level);
        }

        /**
         * A fake-player factory that puts the player in Survival and resets the main hand for each
         * shared check.
         *
         * @param helper the GameTest helper whose level the player belongs to
         * @return a function that puts its argument in the level's fake player's main hand, in
         *     Survival, and returns that player
         */
        public Function<ItemStack, ServerPlayer> playerFactory(GameTestHelper helper) {
            ServerLevel level = helper.getLevel();
            return mainHand -> {
                ServerPlayer player = fakePlayers.apply(level);
                // Checks expect Survival spending; the shared fake player keeps whatever mode it
                // last had.
                player.setGameMode(GameType.SURVIVAL);
                player.setItemInHand(InteractionHand.MAIN_HAND, mainHand);
                return player;
            };
        }
    }

    /**
     * The catalog tests that run on {@code hooks}' loader, each bound to those hooks.
     *
     * @param hooks the running loader's hooks
     * @return each such test's function by its path in {@link #NAMESPACE}, in catalog order
     */
    public static Map<String, Consumer<GameTestHelper>> testFunctions(LoaderHooks hooks) {
        Map<String, Consumer<GameTestHelper>> functions = new LinkedHashMap<>();
        for (Entry entry : ENTRIES) {
            if (entry.loaders().contains(hooks.loader())) {
                functions.put(testId(entry.name()), helper -> entry.body().accept(helper, hooks));
            }
        }
        return functions;
    }

    /**
     * Every catalog test for the running loader has its test instance file. A function registered
     * without one is never run, and nothing else reports it. To reproduce: add a catalog entry
     * without its {@code test_instance} file and run the GameTests; this test fails naming it.
     */
    private static void checkEveryTestHasAnInstance(GameTestHelper helper, LoaderHooks hooks) {
        var instances = helper.getLevel().registryAccess().lookupOrThrow(Registries.TEST_INSTANCE);
        List<String> missing =
                testFunctions(hooks).keySet().stream()
                        .filter(path ->
                                !instances.containsKey(
                                        Identifier.fromNamespaceAndPath(NAMESPACE, path)))
                        .toList();
        GameTestScaffold.check(
                missing.isEmpty(), "Catalog tests without a test instance: " + missing);
        helper.succeed();
    }

    /**
     * A test whose check saves the server config. Its test instance gives it an environment of its
     * own, and it runs only once {@link LoaderHooks#afterConfigSettles} says the loader can no
     * longer report an earlier save over it; NeoForge's config file watcher rereads a saved file
     * later, off the server thread.
     */
    private static Entry savingServerConfig(
            String name, BiConsumer<GameTestHelper, LoaderHooks> check) {
        return test(
                name,
                (helper, hooks) ->
                        hooks.afterConfigSettles()
                                .accept(helper, () -> check.accept(helper, hooks)));
    }

    private static Entry test(String name, BiConsumer<GameTestHelper, LoaderHooks> body) {
        return new Entry(name, EnumSet.allOf(Loader.class), body);
    }

    /** The test id path of the test named {@code name}: that name in snake case. */
    private static String testId(String name) {
        return name.replaceAll("([A-Z])", "_$1").toLowerCase(Locale.ROOT);
    }
}
