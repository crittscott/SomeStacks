package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.ServerConfig;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInstance;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import javax.annotation.Nullable;

/**
 * Every GameTest that runs a shared check, listed once with its name, timeout, environment, and the
 * loaders it runs on. Each loader turns this list into its tests through {@link #testsFor},
 * supplying the {@link LoaderHooks} that reach its own events, fake player, and automation API.
 * Each loader registers a test function for each of these tests and of its own, then their
 * environments and test instances through {@link #registerInstances}, and checks at server start
 * through {@link #checkEveryTestHasAnInstance} that none was left without one. A test whose whole
 * scenario is a loader's own mechanism stays in that loader's GameTest classes, which list it as a
 * {@link Test}.
 */
public final class GameTestCatalog {
    // Declared first: the environment names below read it.
    /** The namespace of the test mod, which owns every test environment the catalog names. */
    private static final String NAMESPACE = "somestacks_gametest";

    /**
     * Environment of the command permission and persistence check, which saves the native config;
     * see {@link #savingNativeConfig}.
     */
    public static final String CONFIG_COMMAND_EDITS = NAMESPACE + ":config_command_edits";

    /**
     * Environment of the config-file reload check, which moves the running server's policy away
     * from its file and so runs apart from every check that reads that policy.
     */
    public static final String CONFIG_FILE_RELOAD = NAMESPACE + ":config_file_reload";

    /**
     * Environment of the list command reply check, which saves the native config; see {@link
     * #savingNativeConfig}.
     */
    public static final String CONFIG_LIST_REPLIES = NAMESPACE + ":config_list_replies";

    /**
     * Environment of the server policy persistence check, which saves the native config; see {@link
     * #savingNativeConfig}.
     */
    public static final String CONFIG_NATIVE_SAVE = NAMESPACE + ":config_native_save";

    /**
     * Environment of the tests that need none of their own. It is the test mod's own, not {@code
     * minecraft:default}, because NeoForge's registration event hands out holders only for the
     * environments it registers.
     */
    public static final String DEFAULT_ENVIRONMENT = NAMESPACE + ":default";

    /** Ticks a test may run before it fails, unless its entry sets its own. */
    public static final int DEFAULT_TIMEOUT_TICKS = 100;

    /**
     * Environment of the gallery budget check, which lowers the server-wide per-tick placement
     * budget and so runs apart from the other gallery checks.
     */
    public static final String GALLERY_BUDGET = NAMESPACE + ":gallery_budget";

    /** The empty structure every test runs in, as the shared fixtures supply it. */
    public static final String STRUCTURE = "somestacks:somestacks_empty";

    // Declared after the constants its entries read.
    // CPD-OFF: a declaration table; each entry names a different check, and the shape the entries
    // repeat is the table's columns.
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
                                    ProtectionChecks.adjacentStackConsultsDestinationProtection(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.protection().denyAdjacentUse(),
                                            hooks.protection().observeAdjacentUse())),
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
                                            helper, hooks.automationLookup())),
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
                    // NeoForge only: its client still sends the server the item use its listener
                    // canceled, which the claim must stop. Fabric's client sends none.
                    test(
                                    "claimedAirCycleSpendsNoHeldItem",
                                    (helper, hooks) ->
                                            InteractionChecks.claimedAirCycleSpendsNoHeldItem(
                                                    helper, hooks.playerFactory(helper)))
                            .onlyOn(Loader.NEOFORGE),
                    // NeoForge only: onItemUseFirst is NeoForge's item hook, and the probe item
                    // that counts it is registered there. Fabric has no such hook.
                    test(
                                    "claimedStackClicksSkipTheHeldItemsUseFirstHook",
                                    (helper, hooks) ->
                                            UseFirstChecks
                                                    .claimedStackClicksSkipTheHeldItemsUseFirstHook(
                                                            helper,
                                                            hooks.playerFactory(helper),
                                                            hooks.requireNeoForge()
                                                                    .useFirstProbe()
                                                                    .get()))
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
                    // NeoForge only: it drives NeoForge's config reload event, the report of its
                    // config file watcher. Fabric's server config has no watcher; /ss reload
                    // rereads it.
                    test(
                                    "configFileReloadReachesTheRunningServer",
                                    (helper, hooks) ->
                                            ConfigurationChecks
                                                    .configFileReloadReachesTheRunningServer(
                                                            helper,
                                                            ServerConfig.backend(),
                                                            hooks.requireNeoForge()
                                                                    .reloadOwnConfig(),
                                                            hooks.requireNeoForge()
                                                                    .reloadForeignConfig()))
                            .in(CONFIG_FILE_RELOAD)
                            .onlyOn(Loader.NEOFORGE),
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
                    // Fabric only: only Fabric's MinecraftMixin consults this predicate. NeoForge
                    // cycles from its own click events.
                    test(
                                    "emptyMainHandAirClickIgnoresOccupiedOffhand",
                                    (helper, hooks) ->
                                            ClientGestureChecks
                                                    .emptyMainHandAirClickIgnoresOccupiedOffhand(
                                                            helper,
                                                            hooks.fakePlayer()
                                                                    .apply(helper.getLevel())))
                            .onlyOn(Loader.FABRIC),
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
                                    CONFIG_LIST_REPLIES,
                                    (helper, hooks) ->
                                            ConfigurationChecks
                                                    .listCommandRepliesExistInLanguageFile(helper))
                            .timeout(ConfigurationChecks.LIST_REPLIES_TIMEOUT_TICKS),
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
                    // Fabric only: it counts the mod's own policy packets. NeoForge delivers server
                    // policy to clients through its own SERVER-config sync.
                    test(
                                    "policyReachesConnectedPlayersOnlyWhenItChanges",
                                    (helper, hooks) ->
                                            ConfigurationChecks
                                                    .policyReachesConnectedPlayersOnlyWhenItChanges(
                                                            helper, hooks.requireFabric().join()))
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
                                            helper, hooks.fakePlayer().apply(helper.getLevel()))),
                    test(
                            "queuedStorageGalleryBuildsFloorRowsAndCompletionTotals",
                            (helper, hooks) ->
                                    RenderGalleryChecks
                                            .queuedStorageGalleryBuildsFloorRowsAndCompletionTotals(
                                                    helper,
                                                    hooks.fakePlayer().apply(helper.getLevel()))),
                    test(
                                    "queuedStorageGallerySpreadsWorkAcrossTicks",
                                    (helper, hooks) ->
                                            RenderGalleryChecks
                                                    .queuedStorageGallerySpreadsWorkAcrossTicks(
                                                            helper,
                                                            hooks.fakePlayer()
                                                                    .apply(helper.getLevel())))
                            .in(GALLERY_BUDGET),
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
                                    CONFIG_COMMAND_EDITS,
                                    (helper, hooks) ->
                                            ConfigurationChecks
                                                    .serverCommandsEnforcePermissionsAndPersistEdits(
                                                            helper, hooks.playerFactory(helper)))
                            .timeout(ConfigurationChecks.SERVER_COMMANDS_TIMEOUT_TICKS),
                    savingNativeConfig(
                            "serverPolicyPersistsCommandLists",
                            CONFIG_NATIVE_SAVE,
                            (helper, hooks) ->
                                    ConfigurationChecks.serverPolicyPersistsCommandLists(
                                            helper, hooks.serverConfigFile())),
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
                                                    helper, hooks.playerFactory(helper))),
                    // NeoForge only: a refusal only the placement event gives exists only there.
                    // Fabric's protection refusal is part of WorldEdits.mayPlace, which growth asks
                    // before any offer.
                    test(
                                    "vetoedAutomationGrowthIsRememberedForTheTick",
                                    (helper, hooks) ->
                                            AutomationChecks
                                                    .vetoedAutomationGrowthIsRememberedForTheTick(
                                                            helper,
                                                            hooks.automation(),
                                                            hooks.requireNeoForge()
                                                                    .countPlacementVetoes()))
                            .onlyOn(Loader.NEOFORGE)
                            .timeout(20));

    // CPD-ON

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
     * @param name the test's name, unique across the catalog and each loader's own tests
     * @param loaders the loaders it runs on
     * @param timeoutTicks ticks it may run before it fails
     * @param environment the test environment it runs in, which also sets its batch
     * @param body the test itself, given the running loader's hooks
     */
    private record Entry(
            String name,
            Set<Loader> loaders,
            int timeoutTicks,
            String environment,
            BiConsumer<GameTestHelper, LoaderHooks> body) {
        /** This test, run in {@code otherEnvironment} instead. */
        Entry in(String otherEnvironment) {
            return new Entry(name, loaders, timeoutTicks, otherEnvironment, body);
        }

        /** This test, run only on {@code loader}. */
        Entry onlyOn(Loader loader) {
            return new Entry(name, EnumSet.of(loader), timeoutTicks, environment, body);
        }

        /** This test, failing after {@code ticks} ticks instead. */
        Entry timeout(int ticks) {
            return new Entry(name, loaders, ticks, environment, body);
        }
    }

    /**
     * What a catalog test reaches only on Fabric.
     *
     * @param join invokes Fabric's play-join event for a player already on the server's list
     */
    public record FabricHooks(Consumer<ServerPlayer> join) {}

    /**
     * What a catalog test reaches through the loader it runs on.
     *
     * @param loader the loader these hooks belong to
     * @param automation the automation view of a stack block entity's item access on that loader
     * @param automationLookup asks that loader's automation lookup for a block entity's item access
     *     on a side
     * @param fakePlayer the level's fake player on that loader
     * @param fabric the hooks only Fabric has; null on NeoForge
     * @param logout posts that loader's player-leave event
     * @param neoForge the hooks only NeoForge has; null on Fabric
     * @param protection the loader's hooks a protection mod uses
     * @param serverConfigFile the file the loader writes the server config to, where its backend's
     *     reload returns the loader's in-memory values rather than rereading that file; null where
     *     the reload rereads it
     */
    public record LoaderHooks(
            Loader loader,
            Function<BlockEntity, GameTestScaffold.Automation> automation,
            AutomationChecks.SidedLookup automationLookup,
            Function<ServerLevel, ServerPlayer> fakePlayer,
            @Nullable FabricHooks fabric,
            Consumer<ServerPlayer> logout,
            @Nullable NeoForgeHooks neoForge,
            ProtectionHooks protection,
            @Nullable Path serverConfigFile) {
        /**
         * A fake-player factory that puts the level's fake player in Survival and resets its main
         * hand for each shared check.
         *
         * @param helper the GameTest helper whose level supplies the fake player
         * @return a factory that takes the main-hand stack and returns the prepared fake player
         */
        public Function<ItemStack, ServerPlayer> playerFactory(GameTestHelper helper) {
            ServerLevel level = helper.getLevel();
            return mainHand -> {
                ServerPlayer player = fakePlayer.apply(level);
                // Checks expect Survival spending; the shared fake player keeps whatever mode it
                // last had.
                player.setGameMode(GameType.SURVIVAL);
                player.setItemInHand(InteractionHand.MAIN_HAND, mainHand);
                return player;
            };
        }

        /**
         * The Fabric hooks, for a test listed only on Fabric.
         *
         * @return {@link #fabric}
         */
        public FabricHooks requireFabric() {
            return Objects.requireNonNull(fabric, "A test listed only on Fabric ran on " + loader);
        }

        /**
         * The NeoForge hooks, for a test listed only on NeoForge.
         *
         * @return {@link #neoForge}
         */
        public NeoForgeHooks requireNeoForge() {
            return Objects.requireNonNull(
                    neoForge, "A test listed only on NeoForge ran on " + loader);
        }
    }

    /**
     * What a catalog test reaches only on NeoForge.
     *
     * @param countPlacementVetoes refuses and reports placements through NeoForge's place event
     * @param reloadForeignConfig hands the mod's config listener NeoForge's reload event for a
     *     config that is not the mod's
     * @param reloadOwnConfig hands the mod's config listener NeoForge's reload event for the mod's
     *     server config
     * @param useFirstProbe the test mod's probe item, whose use-first hook calls {@link
     *     UseFirstChecks#recordUseFirst}
     */
    public record NeoForgeHooks(
            AutomationChecks.CountingPlacementVeto countPlacementVetoes,
            Runnable reloadForeignConfig,
            Runnable reloadOwnConfig,
            Supplier<Item> useFirstProbe) {}

    /**
     * The loader hooks through which a check acts as a claim or protection mod does.
     *
     * @param denyAdjacentUse each way the loader lets a protection mod refuse use at a neighboring
     *     deposit's destination
     * @param denyBlockUse refuses block use at a position through that loader's click hook
     * @param observeAdjacentUse watches, allowing it, a neighboring deposit's consultation of that
     *     loader's protection hook at its destination
     * @param observeRemoval observes and decides block removal at a position through that loader's
     *     break hook
     * @param vetoPlacement refuses placement at a position through that loader's placement hook
     */
    public record ProtectionHooks(
            List<ProtectionChecks.AdjacentUseDenial> denyAdjacentUse,
            InteractionChecks.BlockUseDenial denyBlockUse,
            ProtectionChecks.AdjacentUseObserver observeAdjacentUse,
            ProtectionChecks.RemovalObserver observeRemoval,
            ProtectionChecks.PlacementVeto vetoPlacement) {}

    /**
     * One test as a loader registers it, bound to that loader's hooks.
     *
     * @param name the test's name, unique across the catalog and the loader's own tests
     * @param timeoutTicks ticks it may run before it fails
     * @param environment the namespaced test environment it runs in
     * @param body the test itself
     */
    public record Test(
            String name, int timeoutTicks, String environment, Consumer<GameTestHelper> body) {
        /**
         * A test with the default timeout and environment, as a loader's own tests mostly are.
         *
         * @param name the test's name
         * @param body the test itself
         * @return the test
         */
        public static Test withDefaults(String name, Consumer<GameTestHelper> body) {
            return new Test(name, DEFAULT_TIMEOUT_TICKS, DEFAULT_ENVIRONMENT, body);
        }

        /**
         * The id of this test's function and instance: the test mod's namespace and the name's
         * words split by underscores in lower case.
         *
         * @return the test's id
         */
        public Identifier id() {
            return Identifier.fromNamespaceAndPath(
                    NAMESPACE, name.replaceAll("([A-Z])", "_$1").toLowerCase(Locale.ROOT));
        }
    }

    /**
     * Fails server start unless every test in {@code tests}, whose functions the loader registered,
     * has a test instance in the server's registry, so that no registered test goes silently unrun.
     *
     * @param server the started server
     * @param tests every test whose function the loader registered
     * @throws IllegalStateException naming each test without an instance
     */
    public static void checkEveryTestHasAnInstance(MinecraftServer server, List<Test> tests) {
        var instances = server.registryAccess().lookupOrThrow(Registries.TEST_INSTANCE);
        List<String> missing = new ArrayList<>();
        for (Test test : tests) {
            if (!instances.containsKey(test.id())) {
                missing.add(test.id().toString());
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException(
                    "Registered GameTest functions have no test instance: "
                            + String.join(", ", missing));
        }
    }

    /**
     * Registers each environment {@code tests} name once, as an empty one, then each test's
     * instance, which runs its registered function in {@link #STRUCTURE} in that environment.
     *
     * @param tests the tests whose functions the loader has registered under {@link Test#id}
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
        Map<String, Holder<TestEnvironmentDefinition<?>>> environments = new HashMap<>();
        for (Test test : tests) {
            Holder<TestEnvironmentDefinition<?>> environment =
                    environments.computeIfAbsent(
                            test.environment(),
                            name ->
                                    registerEnvironment.apply(
                                            Identifier.parse(name),
                                            new TestEnvironmentDefinition.AllOf(List.of())));
            registerTest.accept(test.id(), instance(test, environment));
        }
    }

    /** The test instance that runs {@code test}'s registered function in the empty structure. */
    private static GameTestInstance instance(
            Test test, Holder<TestEnvironmentDefinition<?>> environment) {
        return new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, test.id()),
                // Vanilla's defaults beyond the environment, structure and timeout: no setup ticks,
                // required, unrotated, not manual-only, one attempt that must succeed, no sky
                // access, and the padding of one block a data-pack instance gets.
                new TestData<>(
                        environment,
                        Identifier.parse(STRUCTURE),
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
     * A test whose check saves the native config. It runs in its own {@code environment}, and
     * starts only once a save an earlier batch made has been reported by NeoForge's config file
     * watcher, which rereads the file on its own thread after a save: a report arriving while
     * another check saves can put stale file values in place of those just set. The wait is
     * harmless where no watcher exists.
     */
    private static Entry savingNativeConfig(
            String name, String environment, BiConsumer<GameTestHelper, LoaderHooks> check) {
        return test(
                        name,
                        (helper, hooks) ->
                                helper.runAfterDelay(
                                        ConfigurationChecks.FILE_WATCHER_SETTLE_TICKS,
                                        () -> check.accept(helper, hooks)))
                .in(environment);
    }

    private static Entry test(String name, BiConsumer<GameTestHelper, LoaderHooks> body) {
        return new Entry(
                name,
                EnumSet.allOf(Loader.class),
                DEFAULT_TIMEOUT_TICKS,
                DEFAULT_ENVIRONMENT,
                body);
    }

    /**
     * The catalog tests that run on {@code hooks}' loader, each bound to those hooks.
     *
     * @param hooks the running loader's hooks
     * @return one test per catalog entry listed for that loader, in name order
     */
    public static List<Test> testsFor(LoaderHooks hooks) {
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
}
