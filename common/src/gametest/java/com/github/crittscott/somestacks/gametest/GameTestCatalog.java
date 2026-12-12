package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import javax.annotation.Nullable;

/**
 * Every GameTest whose scenario is the same on each loader it runs on, listed once with its name,
 * loaders, timeout, and batch. Each loader's {@code SomeStacksGameTests} generates that loader's
 * tests from this list through {@link #testFunctions}, supplying the {@link LoaderHooks} that reach
 * its own events, fake player, and automation API. A test whose scenario needs more of a loader
 * than those hooks stays in that loader's own GameTest classes.
 */
public final class GameTestCatalog {
    /**
     * Batch of the command permission and persistence check, which saves the server config; see
     * {@link #savingServerConfig}.
     */
    private static final String COMMAND_EDIT_BATCH =
            SomeStacksCommon.MODID + ".config_command_edits";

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

    /**
     * Batch of the list command reply check, which saves the server config; see {@link
     * #savingServerConfig}.
     */
    private static final String LIST_REPLY_BATCH = SomeStacksCommon.MODID + ".config_list_replies";

    /**
     * Batch of the native config persistence check, which saves the native config; see {@link
     * #savingServerConfig}.
     */
    private static final String NATIVE_SAVE_BATCH = SomeStacksCommon.MODID + ".config_native_save";

    /**
     * Batch of the connected-player policy check, which saves the server config; see {@link
     * #savingServerConfig}.
     */
    private static final String POLICY_SYNC_BATCH = SomeStacksCommon.MODID + ".config_policy_sync";

    /**
     * The empty structure every catalog test runs in, as {@code data/somestacks/structure} holds
     * it.
     */
    static final String TEMPLATE = SomeStacksCommon.MODID + ":somestacks_empty";

    // Declared after the constants its entries read.
    private static final List<Entry> ENTRIES =
            List.of(
                    test(
                            "adjacentDepositsFillGroundedCells",
                            (helper, hooks) ->
                                    ProtectionChecks.adjacentDepositsFillGroundedCells(
                                            helper, hooks.playerFactory(helper))),
                    test(
                                    "adjacentStackConsultsDestinationProtection",
                                    (helper, hooks) ->
                                            ProtectionChecks
                                                    .adjacentStackConsultsDestinationProtection(
                                                            helper,
                                                            hooks.playerFactory(helper),
                                                            hooks.requireForgeFamily()
                                                                    .probeBlockUse()))
                            .onlyOn(Loader.FORGE, Loader.NEOFORGE),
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
                            .onlyOn(Loader.FORGE, Loader.NEOFORGE),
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
                    test(
                            "legacyNbtAndComponentItemsMigrateTogether",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .legacyNbtAndComponentItemsMigrateTogether(helper)),
                    savingServerConfig(
                            "listCommandRepliesExistInLanguageFile",
                            LIST_REPLY_BATCH,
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
                            "migrationDefersUntilChunkAttachment",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .migrationDefersUntilChunkAttachment(helper)),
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
                    savingServerConfig(
                                    "nativeServerPolicyPersistsCommandLists",
                                    NATIVE_SAVE_BATCH,
                                    (helper, hooks) -> {
                                        ForgeFamilyHooks forge = hooks.requireForgeFamily();
                                        ConfigurationChecks.nativeServerPolicyPersistsCommandLists(
                                                helper,
                                                forge.nativeConfig(),
                                                forge.nativeConfigFile()
                                                        .apply(helper.getLevel().getServer()));
                                    })
                            .onlyOn(Loader.FORGE, Loader.NEOFORGE),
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
                                    "placeEventNamesTheBlockPlacedAgainst",
                                    (helper, hooks) ->
                                            ProtectionChecks.placeEventNamesTheBlockPlacedAgainst(
                                                    helper,
                                                    hooks.playerFactory(helper),
                                                    hooks.requireForgeFamily().observePlacement()))
                            .onlyOn(Loader.FORGE, Loader.NEOFORGE),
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
                                            ProtectionChecks
                                                    .playerStorageSettlementUsesPlayerForCleanup(
                                                            helper,
                                                            hooks.playerFactory(helper),
                                                            hooks.protection().observeRemoval()))
                            .timeout(20),
                    savingServerConfig(
                            "policyReachesConnectedPlayersOnlyWhenItChanges",
                            POLICY_SYNC_BATCH,
                            (helper, hooks) ->
                                    ConfigurationChecks
                                            .policyReachesConnectedPlayersOnlyWhenItChanges(
                                                    helper, hooks.join())),
                    test(
                            "queuedBarGalleryBuildsRowsAndFillsBars",
                            (helper, hooks) ->
                                    RenderGalleryChecks.queuedBarGalleryBuildsRowsAndFillsBars(
                                            helper, hooks.fakePlayers().apply(helper.getLevel()))),
                    test(
                            "queuedStorageGalleryBuildsFloorRowsAndCompletionTotals",
                            (helper, hooks) ->
                                    RenderGalleryChecks
                                            .queuedStorageGalleryBuildsFloorRowsAndCompletionTotals(
                                                    helper,
                                                    hooks.fakePlayers().apply(helper.getLevel()))),
                    test(
                                    "queuedStorageGallerySpreadsWorkAcrossTicks",
                                    (helper, hooks) ->
                                            RenderGalleryChecks
                                                    .queuedStorageGallerySpreadsWorkAcrossTicks(
                                                            helper,
                                                            hooks.fakePlayers()
                                                                    .apply(helper.getLevel())))
                            .inBatch(GALLERY_BUDGET_BATCH),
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
                    savingServerConfig(
                            "serverCommandsEnforcePermissionsAndPersistEdits",
                            COMMAND_EDIT_BATCH,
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
                                    "stackPlacementNotifiesNeighborsOnlyOnceAccepted",
                                    (helper, hooks) ->
                                            ProtectionChecks
                                                    .stackPlacementNotifiesNeighborsOnlyOnceAccepted(
                                                            helper,
                                                            hooks.playerFactory(helper),
                                                            hooks.requireForgeFamily()
                                                                    .observePlacement(),
                                                            hooks.requireForgeFamily()
                                                                    .observeNeighbors(),
                                                            hooks.requireForgeFamily()
                                                                    .snapshotsIdle()))
                            .onlyOn(Loader.FORGE, Loader.NEOFORGE),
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
                                            AutomationChecks
                                                    .storageInsertionAnswersForTheSlotItIsGiven(
                                                            helper, hooks.automation()))
                            .timeout(20),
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
                            "unversionedSaveUpgradesItemsOnLoad",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .unversionedSaveUpgradesItemsOnLoad(helper)),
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
                                                    helper, hooks.playerFactory(helper))),
                    test(
                                    "vetoedAutomationGrowthIsRememberedForTheTick",
                                    (helper, hooks) ->
                                            AutomationChecks
                                                    .vetoedAutomationGrowthIsRememberedForTheTick(
                                                            helper,
                                                            hooks.automation(),
                                                            hooks.protection().vetoPlacement()))
                            .onlyOn(Loader.FORGE, Loader.NEOFORGE)
                            .timeout(20));

    private GameTestCatalog() {}

    /** The loaders a catalog test can run on. */
    public enum Loader {
        /** Fabric, with Fabric API. */
        FABRIC,
        /** Forge. */
        FORGE,
        /** NeoForge. */
        NEOFORGE
    }

    /**
     * One catalog test.
     *
     * @param name the test's name, unique across the catalog and each loader's own tests
     * @param loaders the loaders it runs on
     * @param timeoutTicks ticks it may run before it fails
     * @param batch the batch it runs in
     * @param body the test itself, given the running loader's hooks
     */
    private record Entry(
            String name,
            Set<Loader> loaders,
            int timeoutTicks,
            String batch,
            BiConsumer<GameTestHelper, LoaderHooks> body) {
        /** This test, run in {@code otherBatch} instead. */
        Entry inBatch(String otherBatch) {
            return new Entry(name, loaders, timeoutTicks, otherBatch, body);
        }

        /** This test, run only on {@code first} and {@code rest}. */
        Entry onlyOn(Loader first, Loader... rest) {
            return new Entry(name, EnumSet.of(first, rest), timeoutTicks, batch, body);
        }

        /** This test, failing after {@code ticks} ticks instead. */
        Entry timeout(int ticks) {
            return new Entry(name, loaders, ticks, batch, body);
        }
    }

    /**
     * What a catalog test listed only on Forge and NeoForge reaches through those loaders: their
     * block-use, place, and neighbor-notification events, the block snapshot capture they add to
     * the level, and their native config.
     *
     * @param nativeConfig the loader's native server config backend
     * @param nativeConfigFile the TOML file the loader writes that config to, for a server
     * @param observeNeighbors listens to that loader's neighbor-notification event
     * @param observePlacement listens to that loader's place event
     * @param probeBlockUse listens to that loader's block-use event
     * @param snapshotsIdle whether a level has no block snapshot capture under way or left over
     */
    public record ForgeFamilyHooks(
            ServerConfig.Backend nativeConfig,
            Function<MinecraftServer, Path> nativeConfigFile,
            ProtectionChecks.NeighborObserver observeNeighbors,
            ProtectionChecks.PlacementObserver observePlacement,
            ProtectionChecks.BlockUseProbe probeBlockUse,
            Predicate<ServerLevel> snapshotsIdle) {}

    /**
     * What a catalog test reaches through the loader it runs on.
     *
     * @param loader the loader these hooks belong to
     * @param afterConfigSettles runs a check that saves the server config once that loader's config
     *     file watcher, where it has one, can no longer report an earlier save over it
     * @param automation the automation view of a block entity's item access on that loader
     * @param fakePlayers the fake player the shared checks act as in a level on that loader
     * @param forgeFamily the hooks only Forge and NeoForge have; null on Fabric
     * @param join posts that loader's player-join event
     * @param logout posts that loader's player-leave event
     * @param protection the loader's hooks a protection mod uses
     */
    public record LoaderHooks(
            Loader loader,
            BiConsumer<GameTestHelper, Runnable> afterConfigSettles,
            Function<BlockEntity, GameTestScaffold.Automation> automation,
            Function<ServerLevel, ServerPlayer> fakePlayers,
            @Nullable ForgeFamilyHooks forgeFamily,
            Consumer<ServerPlayer> join,
            Consumer<ServerPlayer> logout,
            ProtectionHooks protection) {
        /**
         * A fake-player factory that resets the main hand for each shared check.
         *
         * @param helper the GameTest helper whose level the player belongs to
         * @return a function that puts its argument in the main hand of the {@link #fakePlayers}
         *     player for the level and returns that player
         */
        public Function<ItemStack, ServerPlayer> playerFactory(GameTestHelper helper) {
            ServerLevel level = helper.getLevel();
            return mainHand -> {
                ServerPlayer player = fakePlayers.apply(level);
                player.setItemInHand(InteractionHand.MAIN_HAND, mainHand);
                return player;
            };
        }

        /**
         * The Forge and NeoForge hooks, for a test listed only on those loaders.
         *
         * @return {@link #forgeFamily}
         */
        public ForgeFamilyHooks requireForgeFamily() {
            return Objects.requireNonNull(
                    forgeFamily, "A test listed only on Forge and NeoForge ran on " + loader);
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
     * A test whose check saves the server config. It runs alone in {@code batch}, and only once
     * {@link LoaderHooks#afterConfigSettles} says the loader's config file watcher, where it has
     * one, can no longer report an earlier save over it.
     */
    private static Entry savingServerConfig(
            String name, String batch, BiConsumer<GameTestHelper, LoaderHooks> check) {
        return test(
                        name,
                        (helper, hooks) ->
                                hooks.afterConfigSettles()
                                        .accept(helper, () -> check.accept(helper, hooks)))
                .inBatch(batch);
    }

    private static Entry test(String name, BiConsumer<GameTestHelper, LoaderHooks> body) {
        return new Entry(
                name, EnumSet.allOf(Loader.class), DEFAULT_TIMEOUT_TICKS, DEFAULT_BATCH, body);
    }

    /**
     * The catalog tests that run on {@code hooks}' loader, each bound to those hooks.
     *
     * @param hooks the running loader's hooks
     * @return one test function per catalog test listed for that loader
     */
    public static Collection<TestFunction> testFunctions(LoaderHooks hooks) {
        List<TestFunction> functions = new ArrayList<>();
        for (Entry entry : ENTRIES) {
            if (entry.loaders().contains(hooks.loader())) {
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
        }
        return functions;
    }
}
