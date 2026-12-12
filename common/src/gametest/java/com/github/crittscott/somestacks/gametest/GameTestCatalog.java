package com.github.crittscott.somestacks.gametest;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInstance;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

import javax.annotation.Nullable;

/**
 * Every GameTest whose scenario is the same on each loader it runs on, listed once with its name,
 * loaders, timeout and environment. Each loader's {@code SomeStacksGameTests} registers that
 * loader's tests from {@link #tests}, supplying the {@link LoaderHooks} that reach its own events,
 * fake player and automation API, and adds the tests whose bodies use that loader's own API, which
 * its own GameTest classes list as {@link Test}s. Both kinds become test functions, and then
 * environments and test instances through {@link #registerInstances}.
 */
public final class GameTestCatalog {
    /** Ticks a test may run before it fails, unless its entry sets another timeout. */
    private static final int DEFAULT_TIMEOUT_TICKS = 100;

    /** Namespace of every test function, environment and test instance the catalog names. */
    private static final String NAMESPACE = "somestacks_gametest";

    /**
     * The empty structure every test runs in, which each loader's build generates into its GameTest
     * resources.
     */
    private static final Identifier STRUCTURE =
            Identifier.fromNamespaceAndPath("somestacks", "somestacks_empty");

    // Declared after the constants its entries read.
    private static final List<Entry> ENTRIES =
            List.of(
                    test(
                            "adjacentDepositsFillGroundedCells",
                            (helper, hooks) ->
                                    ProtectionChecks.adjacentDepositsFillGroundedCells(
                                            helper, hooks.playerFactory(helper))),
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
                            "automationIsAvailableFromEverySide",
                            (helper, hooks) ->
                                    AutomationChecks.automationIsAvailableFromEverySide(
                                            helper, hooks.automationPresent())),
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
                                            hooks.protection().denyBlockUse())),
                    test(
                            "breakingAStackChargesItsCleanupToTheBreaker",
                            (helper, hooks) ->
                                    ProtectionChecks.breakingAStackChargesItsCleanupToTheBreaker(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.protection().observeRemoval())),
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
                                                            helper))
                            .timeout(20),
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
                                            StoragePileChecks.comparatorFollowsAContentChange(
                                                    helper))
                            .timeout(20),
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
                                            hooks.protection().observeRemoval())),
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
                    test(
                            "emptyTemporaryPileDisappearsButPermanentPileRemains",
                            (helper, hooks) ->
                                    StoragePileChecks
                                            .emptyTemporaryPileDisappearsButPermanentPileRemains(
                                                    helper)),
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
                                                    helper, hooks.playerFactory(helper)))
                            .timeout(20),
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
                    savingNativeConfig(
                            "listCommandRepliesExistInLanguageFile",
                            Environment.CONFIG_LIST_REPLIES,
                            (helper, hooks) ->
                                    ConfigurationChecks.listCommandRepliesExistInLanguageFile(
                                            helper)),
                    test(
                                    "logoutResetsGestureStateAndSoundPacing",
                                    (helper, hooks) ->
                                            InteractionChecks
                                                    .logoutResetsGestureStateAndSoundPacing(
                                                            helper,
                                                            hooks.playerFactory(helper),
                                                            hooks.logout()))
                            .timeout(20),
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
                                            hooks.protection().observeRemoval())),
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
                                                            helper))
                            .timeout(20),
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
                                                    hooks.protection().vetoPlacement()))
                            .timeout(30),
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
                                            hooks.protection().observeRemoval())),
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
                                            hooks.protection().observeRemoval())),
                    test(
                                    "playerMutationEmitsBlockChange",
                                    (helper, hooks) ->
                                            InteractionChecks.playerMutationEmitsBlockChange(
                                                    helper, hooks.playerFactory(helper)))
                            .timeout(20),
                    test(
                            "playerPlacementAndGrowthAnswerToLoaderVeto",
                            (helper, hooks) ->
                                    ProtectionChecks.playerPlacementAndGrowthAnswerToLoaderVeto(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.protection().vetoPlacement())),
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
                                            hooks.protection().observeRemoval())),
                    test(
                                    "policyReachesConnectedPlayersOnlyWhenItChanges",
                                    (helper, hooks) ->
                                            ConfigurationChecks
                                                    .policyReachesConnectedPlayersOnlyWhenItChanges(
                                                            helper, hooks.requireJoin()))
                            .onlyOn(Loader.FABRIC),
                    test(
                            "previousReleaseSaveUpgradesOnLoad",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .previousReleaseSaveUpgradesOnLoad(helper)),
                    test(
                            "queuedBarGalleryBuildsRowsAndFillsBars",
                            (helper, hooks) ->
                                    RenderGalleryChecks.queuedBarGalleryBuildsRowsAndFillsBars(
                                            helper, hooks.fakePlayer(helper))),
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
                            .inEnvironment(Environment.GALLERY_BUDGET),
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
                                            hooks.protection().observeRemoval())),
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
                    savingNativeConfig(
                            "serverCommandsEnforcePermissionsAndPersistEdits",
                            Environment.CONFIG_COMMAND_EDITS,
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
                                                    helper, hooks.protection().observeRemoval())),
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
                                                    helper))
                            .timeout(20),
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
     * The test environments the tests run in. Tests in one environment run together as a batch, so
     * a test that changes server-wide state the others read has an environment of its own. Each is
     * an empty set of environment definitions: it adds no setup of its own.
     */
    public enum Environment {
        /** Where every test runs unless its entry names another environment. */
        DEFAULT,
        /**
         * The command permission and persistence check, which saves the native config; see {@link
         * #savingNativeConfig}.
         */
        CONFIG_COMMAND_EDITS,
        /** NeoForge's config file reload check, which tells the mod its config file changed. */
        CONFIG_FILE_RELOAD,
        /**
         * The list command reply check, which saves the native config; see {@link
         * #savingNativeConfig}.
         */
        CONFIG_LIST_REPLIES,
        /** NeoForge's native config persistence check, which saves the native config. */
        CONFIG_NATIVE_SAVE,
        /**
         * The gallery budget check, which lowers the server-wide per-tick placement budget and so
         * runs apart from the other gallery checks.
         */
        GALLERY_BUDGET;

        /**
         * The environment's registry name.
         *
         * @return {@code somestacks_gametest:} and the constant's name in lower case
         */
        public Identifier id() {
            return Identifier.fromNamespaceAndPath(NAMESPACE, name().toLowerCase(Locale.ROOT));
        }
    }

    /**
     * One test as a loader registers it.
     *
     * @param name the test's name, unique across the catalog and each loader's own tests
     * @param timeoutTicks ticks it may run before it fails
     * @param environment the environment it runs in
     * @param body the test itself
     */
    public record Test(
            String name, int timeoutTicks, Environment environment, Consumer<GameTestHelper> body) {
        /**
         * A test in the default environment with the default timeout.
         *
         * @param name the test's name, unique across the catalog and each loader's own tests
         * @param body the test itself
         * @return the test
         */
        public static Test of(String name, Consumer<GameTestHelper> body) {
            return new Test(name, DEFAULT_TIMEOUT_TICKS, Environment.DEFAULT, body);
        }

        /**
         * This test, failing after {@code ticks} ticks instead.
         *
         * @param ticks ticks it may run before it fails
         * @return the test with that timeout
         */
        public Test timeout(int ticks) {
            return new Test(name, ticks, environment, body);
        }

        /**
         * This test, run in {@code otherEnvironment} instead.
         *
         * @param otherEnvironment the environment it runs in
         * @return the test in that environment
         */
        public Test inEnvironment(Environment otherEnvironment) {
            return new Test(name, timeoutTicks, otherEnvironment, body);
        }

        /**
         * The name the test's function and instance are registered under.
         *
         * @return {@code somestacks_gametest:} and the test's name in snake case
         */
        public Identifier id() {
            return Identifier.fromNamespaceAndPath(
                    NAMESPACE,
                    name.replaceAll("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])", "_")
                            .toLowerCase(Locale.ROOT));
        }
    }

    /**
     * One catalog test.
     *
     * @param name the test's name, unique across the catalog and each loader's own tests
     * @param loaders the loaders it runs on
     * @param timeoutTicks ticks it may run before it fails
     * @param environment the environment it runs in
     * @param body the test itself, given the running loader's hooks
     */
    private record Entry(
            String name,
            Set<Loader> loaders,
            int timeoutTicks,
            Environment environment,
            BiConsumer<GameTestHelper, LoaderHooks> body) {
        /** This test, run only on {@code loader}. */
        Entry onlyOn(Loader loader) {
            return new Entry(name, EnumSet.of(loader), timeoutTicks, environment, body);
        }

        /** This test, failing after {@code ticks} ticks instead. */
        Entry timeout(int ticks) {
            return new Entry(name, loaders, ticks, environment, body);
        }

        /** This test, run in {@code otherEnvironment} instead. */
        Entry inEnvironment(Environment otherEnvironment) {
            return new Entry(name, loaders, timeoutTicks, otherEnvironment, body);
        }
    }

    /**
     * What a catalog test reaches through the loader it runs on.
     *
     * @param loader the loader these hooks belong to
     * @param afterConfigSettles runs a check that saves the native config once that loader's config
     *     file can no longer report an earlier save over it
     * @param automation the automation view of a block entity's item access on that loader
     * @param automationPresent whether that loader's item automation reaches a block entity from a
     *     side
     * @param fakePlayers the level's fake player on that loader
     * @param join posts that loader's player-join event; null on NeoForge, where no catalog test
     *     uses it
     * @param logout posts that loader's player-leave event
     * @param protection the loader's hooks a protection mod uses
     */
    public record LoaderHooks(
            Loader loader,
            BiConsumer<GameTestHelper, Runnable> afterConfigSettles,
            Function<BlockEntity, GameTestScaffold.Automation> automation,
            AutomationChecks.AutomationProbe automationPresent,
            Function<ServerLevel, ServerPlayer> fakePlayers,
            @Nullable Consumer<ServerPlayer> join,
            Consumer<ServerPlayer> logout,
            ProtectionHooks protection) {
        /**
         * The level's fake player.
         *
         * @param helper the GameTest helper whose level the player belongs to
         * @return that level's fake player on this loader
         */
        public ServerPlayer fakePlayer(GameTestHelper helper) {
            return fakePlayers.apply(helper.getLevel());
        }

        /**
         * A fake-player factory that puts the player in Survival and resets the main hand for each
         * shared check.
         *
         * @param helper the GameTest helper whose level the player belongs to
         * @return a function that puts its argument in the level's fake player's main hand and
         *     returns that player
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

        /**
         * The player-join hook, for a test listed only on Fabric.
         *
         * @return {@link #join}
         */
        public Consumer<ServerPlayer> requireJoin() {
            return Objects.requireNonNull(join, "A test that posts a player join ran on " + loader);
        }
    }

    /**
     * The loader hooks through which a check acts as a claim or protection mod does.
     *
     * @param denyBlockUse refuses block use at a position through that loader's click hook
     * @param observeRemoval observes block removal at a position through that loader's break hook
     * @param vetoPlacement refuses placement at a position through that loader's placement hook
     */
    public record ProtectionHooks(
            InteractionChecks.BlockUseDenial denyBlockUse,
            ProtectionChecks.RemovalObserver observeRemoval,
            ProtectionChecks.PlacementVeto vetoPlacement) {}

    /**
     * The catalog tests that run on {@code hooks}' loader, each bound to those hooks.
     *
     * @param hooks the running loader's hooks
     * @return one test per catalog entry listed for that loader
     */
    public static List<Test> tests(LoaderHooks hooks) {
        List<Test> tests = new ArrayList<>();
        for (Entry entry : ENTRIES) {
            if (entry.loaders().contains(hooks.loader())) {
                tests.add(
                        new Test(
                                entry.name(),
                                entry.timeoutTicks(),
                                entry.environment(),
                                helper -> entry.body().accept(helper, hooks)));
            }
        }
        return tests;
    }

    /**
     * Registers each environment {@code tests} name once, then each test's instance in its
     * environment.
     *
     * @param tests the tests whose functions the loader has registered
     * @param registerEnvironment registers an environment definition under an id and returns its
     *     holder
     * @param registerTest registers a test instance under the test's id
     */
    public static void registerInstances(
            List<Test> tests,
            BiFunction<
                            Identifier,
                            TestEnvironmentDefinition<?>,
                            Holder<TestEnvironmentDefinition<?>>>
                    registerEnvironment,
            BiConsumer<Identifier, GameTestInstance> registerTest) {
        Map<Environment, Holder<TestEnvironmentDefinition<?>>> environments =
                new EnumMap<>(Environment.class);
        for (Test test : tests) {
            Holder<TestEnvironmentDefinition<?>> environment =
                    environments.computeIfAbsent(
                            test.environment(),
                            key -> registerEnvironment.apply(key.id(), environmentDefinition()));
            registerTest.accept(test.id(), instance(test, environment));
        }
    }

    /**
     * The definition each {@link Environment} is registered with: an empty set of definitions.
     *
     * @return a definition that changes nothing before or after its tests
     */
    private static TestEnvironmentDefinition<?> environmentDefinition() {
        return new TestEnvironmentDefinition.AllOf(List.of());
    }

    /**
     * The test instance that runs {@code test}'s registered function in the empty structure.
     *
     * @param test the test
     * @param environment the registered environment {@code test} names
     * @return the instance to register under {@code test.id()}
     */
    private static GameTestInstance instance(
            Test test, Holder<TestEnvironmentDefinition<?>> environment) {
        return new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, test.id()),
                new TestData<>(
                        environment,
                        STRUCTURE,
                        test.timeoutTicks(),
                        0,
                        true,
                        Rotation.NONE,
                        false,
                        1,
                        1,
                        false,
                        1));
    }

    /**
     * A test whose check saves the native config. It runs alone in {@code environment}, and only
     * once {@link LoaderHooks#afterConfigSettles} says the loader's config file can no longer
     * report an earlier save over it: NeoForge's config file watcher rereads a saved file off the
     * server thread, so a reread of another check's save could replace values this check just set.
     */
    private static Entry savingNativeConfig(
            String name, Environment environment, BiConsumer<GameTestHelper, LoaderHooks> check) {
        return test(
                        name,
                        (helper, hooks) ->
                                hooks.afterConfigSettles()
                                        .accept(helper, () -> check.accept(helper, hooks)))
                .inEnvironment(environment);
    }

    private static Entry test(String name, BiConsumer<GameTestHelper, LoaderHooks> body) {
        return new Entry(
                name,
                EnumSet.allOf(Loader.class),
                DEFAULT_TIMEOUT_TICKS,
                Environment.DEFAULT,
                body);
    }
}
