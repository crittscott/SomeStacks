package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.nio.file.Path;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import javax.annotation.Nullable;

/**
 * Every GameTest whose scenario lives in the shared checks, listed once with its name, the loaders
 * it runs on, and its call into that check. Each loader's {@code SomeStacksGameTests} registers
 * {@link #testFunctions} for itself into the test-function registry, supplying the {@link
 * LoaderHooks} that reach its own events, fake player, and automation API.
 *
 * <p>A test's structure, timeout, and test environment are its test instance, {@code
 * data/somestacks/test_instance/<name>.json}: in the shared GameTest resources for a test that runs
 * on every loader, and in each loader's own GameTest resources for a test that runs only on some.
 * The GameTest server runs every test instance it loads, so a test listed here without its instance
 * does not run, and an instance whose function a loader does not register stops that loader's data
 * pack from loading.
 *
 * <p>A test whose scenario needs more of a loader than these hooks stays in that loader's own
 * GameTest classes.
 */
public final class GameTestCatalog {
    private static final List<Entry> ENTRIES =
            List.of(
                    test(
                            "adjacent_deposits_fill_grounded_cells",
                            (helper, hooks) -> {
                                ProtectionChecks.adjacentDepositsFillGroundedCells(
                                        helper, hooks.playerFactory(helper));
                                helper.succeed();
                            }),
                    test(
                                    "adjacent_stack_consults_destination_protection",
                                    (helper, hooks) ->
                                            ProtectionChecks
                                                    .adjacentStackConsultsDestinationProtection(
                                                            helper,
                                                            hooks.playerFactory(helper),
                                                            hooks.requireForgeFamily()
                                                                    .probeBlockUse()))
                            .onlyOn(Loader.FORGE, Loader.NEOFORGE),
                    test(
                            "adventure_extraction_keeps_empty_block",
                            (helper, hooks) ->
                                    ProtectionChecks.adventureExtractionKeepsEmptyBlock(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "adventure_mode_refuses_rotation_and_permanence_but_not_deposit_or_extraction",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .adventureModeRefusesRotationAndPermanenceButNotDepositOrExtraction(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "adventure_placement_and_growth_share_the_build_check",
                            (helper, hooks) ->
                                    InteractionChecks.adventurePlacementAndGrowthShareTheBuildCheck(
                                            helper)),
                    test(
                            "air_rules_and_disabled_mode_cycling",
                            (helper, hooks) ->
                                    ClientGestureChecks.airRulesAndDisabledModeCycling(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "automation_backfills_without_dropping",
                            (helper, hooks) ->
                                    AutomationChecks.barAutomationBackfillsWithoutDropping(
                                            helper, hooks.automation())),
                    test(
                            "automation_uses_shared_identity",
                            (helper, hooks) ->
                                    ProtectionChecks.automationUsesSharedIdentity(helper)),
                    test(
                            "backfill_keeps_a_bar_it_would_no_longer_accept",
                            (helper, hooks) ->
                                    AutomationChecks.barBackfillKeepsAStoredItemNoLongerAccepted(
                                            helper, hooks.automation())),
                    test(
                            "bar_disk_save_round_trips_items",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks.barDiskSaveRoundTripsItems(
                                            helper)),
                    test(
                            "bar_gesture_deposit_refuses_non_ingots",
                            (helper, hooks) ->
                                    InteractionChecks.barGestureDepositRefusesNonIngots(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "bar_growth_answers_to_protection_in_simulation_and_commit",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .barGrowthAnswersToProtectionInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    test(
                            "bar_growth_rejects_an_obstructing_entity_in_simulation_and_commit",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .barGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    test(
                            "bar_insertion_answers_for_the_position_it_is_given",
                            (helper, hooks) ->
                                    AutomationChecks.barInsertionAnswersForThePositionItIsGiven(
                                            helper, hooks.automation())),
                    test(
                            "bar_mapping_files_parse_tints_and_keep_good_entries",
                            (helper, hooks) ->
                                    RenderDataChecks.barMappingFilesParseTintsAndKeepGoodEntries(
                                            helper)),
                    test(
                            "bar_simulation_does_not_mutate_extraction",
                            (helper, hooks) ->
                                    AutomationChecks.barSimulationDoesNotMutateExtraction(
                                            helper, hooks.automation())),
                    test(
                            "block_rules_respect_precedence_and_hands",
                            (helper, hooks) ->
                                    ClientGestureChecks.blockRulesRespectPrecedenceAndHands(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "block_use_denial_freezes_stack_gestures",
                            (helper, hooks) ->
                                    InteractionChecks.blockUseDenialFreezesStackGestures(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.protection().denyBlockUse())),
                    test(
                            "breaking_a_stack_charges_its_cleanup_to_the_breaker",
                            (helper, hooks) ->
                                    ProtectionChecks.breakingAStackChargesItsCleanupToTheBreaker(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.protection().observeRemoval())),
                    test(
                            "breaking_full_column_consolidates_drops",
                            (helper, hooks) ->
                                    BarColumnChecks.breakingFullColumnConsolidatesDrops(helper)),
                    test(
                            "breaking_lower_block_collapses_dependent_upper_block",
                            (helper, hooks) ->
                                    BarColumnChecks.breakingLowerBlockCollapsesDependentUpperBlock(
                                            helper)),
                    test(
                            "breaking_middle_block_drops_its_contents_and_splits_the_pile",
                            (helper, hooks) ->
                                    StoragePileChecks
                                            .breakingMiddleBlockDropsItsContentsAndSplitsThePile(
                                                    helper)),
                    test(
                            "breaking_middle_block_drops_its_contents_without_closing_the_gap",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .breakingMiddleBlockDropsItsContentsWithoutClosingTheGap(
                                                    helper)),
                    test(
                            "bricks_are_bar_items_but_brick_blocks_are_not",
                            (helper, hooks) ->
                                    BarColumnChecks.bricksAreBarItemsButBrickBlocksAreNot(helper)),
                    test(
                            "cached_shapes_invalidate_when_contents_change",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .cachedShapesInvalidateWhenContentsChange(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "checked_placement_places_in_bounds_and_rejects_outside_build_height",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .checkedPlacementPlacesInBoundsAndRejectsOutsideBuildHeight(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "checked_placement_rejects_an_obstructing_entity",
                            (helper, hooks) ->
                                    ProtectionChecks.checkedPlacementRejectsAnObstructingEntity(
                                            helper, hooks.playerFactory(helper))),
                    test(
                                    "claimed_air_cycle_spends_no_held_item",
                                    (helper, hooks) ->
                                            InteractionChecks.claimedAirCycleSpendsNoHeldItem(
                                                    helper, hooks.playerFactory(helper)))
                            .onlyOn(Loader.FORGE, Loader.NEOFORGE),
                    test(
                            "client_inventory_updates_reject_malformed_data_atomically",
                            (helper, hooks) ->
                                    SynchronizationChecks
                                            .clientInventoryUpdatesRejectMalformedDataAtomically(
                                                    helper)),
                    test(
                            "client_singles_updates_validate_rotation_before_inventory",
                            (helper, hooks) ->
                                    SynchronizationChecks
                                            .clientSinglesUpdatesValidateRotationBeforeInventory(
                                                    helper)),
                    test(
                            "collapse_does_not_merge_different_components",
                            (helper, hooks) ->
                                    BarColumnChecks.collapseDoesNotMergeDifferentComponents(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "command_help_and_namespace_limits",
                            (helper, hooks) ->
                                    PolicyParityChecks.commandHelpAndNamespaceLimits(helper)),
                    test(
                            "comparator_contribution_loads_and_tracks_mutations",
                            (helper, hooks) ->
                                    StoragePileChecks.comparatorContributionLoadsAndTracksMutations(
                                            helper)),
                    test(
                            "comparator_follows_a_column_losing_a_block",
                            (helper, hooks) ->
                                    SinglesColumnChecks.comparatorFollowsAColumnLosingABlock(
                                            helper)),
                    test(
                            "comparator_follows_a_content_change",
                            (helper, hooks) ->
                                    StoragePileChecks.comparatorFollowsAContentChange(helper)),
                    test(
                            "comparator_follows_joined_columns",
                            (helper, hooks) ->
                                    SinglesColumnChecks.comparatorFollowsJoinedColumns(helper)),
                    test(
                            "comparator_reads_the_whole_column_from_every_block",
                            (helper, hooks) ->
                                    SinglesColumnChecks.comparatorReadsTheWholeColumnFromEveryBlock(
                                            helper)),
                    test(
                            "comparator_reads_the_whole_pile_from_every_block",
                            (helper, hooks) ->
                                    StoragePileChecks.comparatorReadsTheWholePileFromEveryBlock(
                                            helper)),
                    test(
                            "comparator_reserves_zero_for_an_empty_column",
                            (helper, hooks) ->
                                    SinglesColumnChecks.comparatorReservesZeroForAnEmptyColumn(
                                            helper)),
                    test(
                            "comparator_reserves_zero_for_an_empty_pile",
                            (helper, hooks) ->
                                    StoragePileChecks.comparatorReservesZeroForAnEmptyPile(helper)),
                    test(
                            "config_decoder_rejects_malformed_counts_and_namespaces",
                            (helper, hooks) ->
                                    SynchronizationChecks
                                            .configDecoderRejectsMalformedCountsAndNamespaces(
                                                    helper)),
                    test(
                                    "config_file_reload_reaches_connected_players",
                                    (helper, hooks) -> {
                                        ForgeFamilyHooks forge = hooks.requireForgeFamily();
                                        ConfigurationChecks.configFileReloadReachesConnectedPlayers(
                                                helper,
                                                forge.nativeConfig(),
                                                () -> forge.reportOwnConfigReload().accept(helper),
                                                () ->
                                                        forge.reportOtherConfigReload()
                                                                .accept(helper));
                                    })
                            .onlyOn(Loader.FORGE, Loader.NEOFORGE),
                    test(
                            "config_snapshots_round_trip_and_publish_atomically",
                            (helper, hooks) ->
                                    SynchronizationChecks
                                            .configSnapshotsRoundTripAndPublishAtomically(helper)),
                    test(
                            "contents_drop_with_block_drops_disabled",
                            (helper, hooks) ->
                                    BarColumnChecks.contentsDropWithBlockDropsDisabled(helper)),
                    test(
                            "creative_deposit_fills_the_stack_without_spending_the_hand",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .creativeDepositFillsTheStackWithoutSpendingTheHand(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "denied_cleanup_emits_only_block_change",
                            (helper, hooks) ->
                                    InteractionChecks.deniedCleanupEmitsOnlyBlockChange(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.protection().observeRemoval())),
                    test(
                            "denied_items_refuse_deposits_and_only_mod_denial_stops_automation",
                            (helper, hooks) ->
                                    InteractionChecks
                                            .deniedItemsRefuseDepositsAndOnlyModDenialStopsAutomation(
                                                    helper, hooks.automation())),
                    test(
                            "deposit_down_through_an_upper_block_fills_its_bottom_cell",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .depositDownThroughAnUpperBlockFillsItsBottomCell(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "deposit_fills_compatible_partial_before_empty_slot",
                            (helper, hooks) ->
                                    StoragePileChecks.depositFillsCompatiblePartialBeforeEmptySlot(
                                            helper)),
                    test(
                            "deposit_trace_stops_at_last_empty_before_occupied_bar",
                            (helper, hooks) ->
                                    BarColumnChecks.depositTraceStopsAtLastEmptyBeforeOccupiedBar(
                                            helper)),
                    test(
                            "deposit_trace_stops_at_last_empty_before_occupied_cell",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .depositTraceStopsAtLastEmptyBeforeOccupiedCell(
                                                    helper)),
                    test(
                            "deposit_trace_uses_farthest_cell_when_nothing_is_occupied",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .depositTraceUsesFarthestCellWhenNothingIsOccupied(
                                                    helper)),
                    test(
                            "differently_oriented_seam_uses_footprint_overlap",
                            (helper, hooks) ->
                                    BarColumnChecks.differentlyOrientedSeamUsesFootprintOverlap(
                                            helper)),
                    test(
                            "differently_rotated_blocks_share_visual_seam_columns",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .differentlyRotatedBlocksShareVisualSeamColumns(
                                                    helper)),
                    test(
                            "disabled_types_refuse_new_blocks_but_keep_existing_ones",
                            (helper, hooks) ->
                                    InteractionChecks
                                            .disabledTypesRefuseNewBlocksButKeepExistingOnes(
                                                    helper, hooks.automation())),
                    test(
                            "draw_down_keeps_an_item_it_would_no_longer_accept",
                            (helper, hooks) ->
                                    SinglesColumnChecks.drawDownKeepsAnItemItWouldNoLongerAccept(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "empty_temporary_pile_disappears_but_permanent_pile_remains",
                            (helper, hooks) ->
                                    StoragePileChecks
                                            .emptyTemporaryPileDisappearsButPermanentPileRemains(
                                                    helper)),
                    test(
                            "every_stack_type_blocks_pistons",
                            (helper, hooks) ->
                                    InteractionChecks.everyStackTypeBlocksPistons(helper)),
                    test(
                            "extraction_draws_across_differently_rotated_block_boundary",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .extractionDrawsAcrossDifferentlyRotatedBlockBoundary(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "extraction_events_follow_block_survival",
                            (helper, hooks) ->
                                    InteractionChecks.extractionEventsFollowBlockSurvival(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "extraction_preserves_an_existing_gap",
                            (helper, hooks) ->
                                    SinglesColumnChecks.extractionPreservesAnExistingGap(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "extraction_refuses_incompatible_or_full_hands",
                            (helper, hooks) ->
                                    InteractionChecks.extractionRefusesIncompatibleOrFullHands(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "extraction_settles_on_scheduled_block_tick",
                            (helper, hooks) ->
                                    StoragePileChecks.extractionSettlesOnScheduledBlockTick(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "extraction_shifts_one_column_and_carries_item_rotation",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .extractionShiftsOneColumnAndCarriesItemRotation(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "full_pile_grows_by_one_block",
                            (helper, hooks) ->
                                    StoragePileChecks.fullPileGrowsByOneBlock(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "full_top_face_places_the_selected_stack_type",
                            (helper, hooks) ->
                                    InteractionChecks.fullTopFacePlacesTheSelectedStackType(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "gallery_messages_exist_in_language_file",
                            (helper, hooks) ->
                                    RenderGalleryChecks.galleryMessagesExistInLanguageFile(helper)),
                    test(
                            "gesture_state_tracks_mode_and_modifier",
                            (helper, hooks) ->
                                    InteractionChecks.gestureStateTracksModeAndModifier(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "gesture_sync_sends_changes_and_resets",
                            (helper, hooks) ->
                                    ClientGestureChecks.gestureSyncSendsChangesAndResets(helper)),
                    test(
                            "ingot_tag_controls_bar_and_singles_admission",
                            (helper, hooks) ->
                                    ConfigurationChecks.ingotTagControlsBarAndSinglesAdmission(
                                            helper)),
                    test(
                            "interaction_reads_only_the_main_hand",
                            (helper, hooks) ->
                                    InteractionChecks.interactionReadsOnlyTheMainHand(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "item_access_is_available_from_every_side",
                            (helper, hooks) ->
                                    AutomationChecks.itemAccessIsAvailableFromEverySide(
                                            helper, hooks.exposesItemAccess())),
                    test(
                            "item_rotation_targets_only_an_occupied_cell",
                            (helper, hooks) ->
                                    InteractionChecks.itemRotationTargetsOnlyAnOccupiedCell(
                                            helper, hooks.playerFactory(helper))),
                    savingNativeConfig(
                            "list_command_replies_exist_in_language_file",
                            (helper, hooks) ->
                                    ConfigurationChecks.listCommandRepliesExistInLanguageFile(
                                            helper)),
                    test(
                            "logout_resets_gesture_state_and_sound_pacing",
                            (helper, hooks) ->
                                    InteractionChecks.logoutResetsGestureStateAndSoundPacing(
                                            helper, hooks.playerFactory(helper), hooks.logout())),
                    test(
                            "malformed_gesture_state_fails_during_decoding",
                            (helper, hooks) ->
                                    InteractionChecks.malformedGestureStateFailsDuringDecoding(
                                            helper)),
                    test(
                            "maximum_height_refuses_growth_and_hides_headroom",
                            (helper, hooks) ->
                                    InteractionChecks.maximumHeightRefusesGrowthAndHidesHeadroom(
                                            helper, hooks.automation())),
                    test(
                            "mixed_storage_settlement_uses_automation_for_cleanup",
                            (helper, hooks) ->
                                    ProtectionChecks.mixedStorageSettlementUsesAutomationForCleanup(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.automation(),
                                            hooks.protection().observeRemoval())),
                    test(
                            "namespace_selection_ignores_case_and_reports_skips",
                            (helper, hooks) ->
                                    RenderGalleryChecks
                                            .namespaceSelectionIgnoresCaseAndReportsSkips(helper)),
                    savingNativeConfig(
                                    "native_server_policy_persists_command_lists",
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
                            "obstruction_prevents_growth_and_simulation_reports_no_room",
                            (helper, hooks) ->
                                    AutomationChecks
                                            .storageObstructionPreventsGrowthAndSimulationReportsNoRoom(
                                                    helper, hooks.automation())),
                    test(
                            "ordinary_placement_below_permanent_pile_repairs_derived_state",
                            (helper, hooks) ->
                                    StoragePileChecks
                                            .ordinaryPlacementBelowPermanentPileRepairsDerivedState(
                                                    helper)),
                    test(
                            "override_json_round_trips_valid_fields_and_skips_malformed_ones",
                            (helper, hooks) ->
                                    ConfigurationChecks
                                            .overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes(
                                                    helper)),
                    test(
                            "override_json_uses_inclusive_bounds",
                            (helper, hooks) ->
                                    ConfigurationChecks.overrideJsonUsesInclusiveBounds(helper)),
                    test(
                            "permanence_requires_an_empty_hand",
                            (helper, hooks) ->
                                    InteractionChecks.permanenceRequiresAnEmptyHand(
                                            helper, hooks.playerFactory(helper))),
                    test(
                                    "place_event_names_the_block_placed_against",
                                    (helper, hooks) ->
                                            ProtectionChecks.placeEventNamesTheBlockPlacedAgainst(
                                                    helper,
                                                    hooks.playerFactory(helper),
                                                    hooks.requireForgeFamily().observePlacement()))
                            .onlyOn(Loader.FORGE, Loader.NEOFORGE),
                    test(
                            "placement_into_water_keeps_the_water",
                            (helper, hooks) ->
                                    ProtectionChecks.placementIntoWaterKeepsTheWater(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "placement_publication_answers_to_veto",
                            (helper, hooks) ->
                                    ProtectionChecks.placementPublicationAnswersToVeto(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.protection().vetoPlacement())),
                    test(
                            "placement_replaces_clicked_vegetation",
                            (helper, hooks) ->
                                    ProtectionChecks.placementReplacesClickedVegetation(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "player_bar_extraction_uses_player_for_cleanup",
                            (helper, hooks) ->
                                    ProtectionChecks.playerBarExtractionUsesPlayerForCleanup(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.protection().observeRemoval())),
                    test(
                            "player_cascade_consolidates_across_blocks",
                            (helper, hooks) ->
                                    BarColumnChecks.playerCascadeConsolidatesAcrossBlocks(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "player_extraction_drops_unsupported_bars",
                            (helper, hooks) ->
                                    BarColumnChecks.playerExtractionDropsUnsupportedBars(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "player_extraction_uses_player_for_cleanup",
                            (helper, hooks) ->
                                    ProtectionChecks.playerExtractionUsesPlayerForCleanup(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.protection().observeRemoval())),
                    test(
                            "player_mutation_emits_block_change",
                            (helper, hooks) ->
                                    InteractionChecks.playerMutationEmitsBlockChange(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "player_placement_and_growth_answer_to_loader_veto",
                            (helper, hooks) ->
                                    ProtectionChecks.playerPlacementAndGrowthAnswerToLoaderVeto(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.protection().vetoPlacement())),
                    test(
                            "player_placement_awards_criterion_after_deposit",
                            (helper, hooks) ->
                                    InteractionChecks.playerPlacementAwardsCriterionAfterDeposit(
                                            helper)),
                    test(
                            "player_storage_settlement_uses_player_for_cleanup",
                            (helper, hooks) ->
                                    ProtectionChecks.playerStorageSettlementUsesPlayerForCleanup(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.protection().observeRemoval())),
                    savingNativeConfig(
                            "policy_reaches_connected_players_only_when_it_changes",
                            (helper, hooks) ->
                                    ConfigurationChecks
                                            .policyReachesConnectedPlayersOnlyWhenItChanges(
                                                    helper, hooks.join())),
                    test(
                            "queued_bar_gallery_builds_rows_and_fills_bars",
                            (helper, hooks) -> {
                                ServerPlayer player = hooks.fakePlayers().apply(helper.getLevel());
                                RenderGalleryChecks.queuedBarGalleryBuildsRowsAndFillsBars(
                                        helper, player);
                            }),
                    test(
                            "queued_storage_gallery_builds_floor_rows_and_completion_totals",
                            (helper, hooks) -> {
                                ServerPlayer player = hooks.fakePlayers().apply(helper.getLevel());
                                RenderGalleryChecks
                                        .queuedStorageGalleryBuildsFloorRowsAndCompletionTotals(
                                                helper, player);
                            }),
                    test(
                            "queued_storage_gallery_spreads_work_across_ticks",
                            (helper, hooks) -> {
                                ServerPlayer player = hooks.fakePlayers().apply(helper.getLevel());
                                RenderGalleryChecks.queuedStorageGallerySpreadsWorkAcrossTicks(
                                        helper, player);
                            }),
                    test(
                            "reentrant_structural_edit_is_refused",
                            (helper, hooks) ->
                                    AutomationChecks.reentrantStructuralEditIsRefused(
                                            helper, hooks.automation())),
                    test(
                            "refused_removal_still_lets_the_bars_above_come_down",
                            (helper, hooks) ->
                                    ProtectionChecks.refusedRemovalStillLetsTheBarsAboveComeDown(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.protection().observeRemoval())),
                    test(
                            "released_bar_format_loads",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks.releasedBarFormatLoads(helper)),
                    test(
                            "released_singles_format_loads",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks.releasedSinglesFormatLoads(
                                            helper)),
                    test(
                            "rotation_validates_held_item_and_block_type",
                            (helper, hooks) ->
                                    InteractionChecks.rotationValidatesHeldItemAndBlockType(
                                            helper, hooks.playerFactory(helper))),
                    savingNativeConfig(
                            "server_commands_enforce_permissions_and_persist_edits",
                            (helper, hooks) ->
                                    ConfigurationChecks
                                            .serverCommandsEnforcePermissionsAndPersistEdits(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                            "set_aside_items_recover_into_free_slots",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .setAsideItemsRecoverIntoFreeSlots(helper)),
                    test(
                            "settle_consolidates_exact_identity_and_packs_down",
                            (helper, hooks) ->
                                    StoragePileChecks.settleConsolidatesExactIdentityAndPacksDown(
                                            helper)),
                    test(
                            "settle_keeps_an_empty_top_block_whose_removal_is_refused",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .settleKeepsAnEmptyTopBlockWhoseRemovalIsRefused(
                                                    helper, hooks.protection().observeRemoval())),
                    test(
                            "settle_writes_only_changed_cells_with_fresh_stacks",
                            (helper, hooks) ->
                                    StoragePileChecks.settleWritesOnlyChangedCellsWithFreshStacks(
                                            helper)),
                    test(
                            "shift_keeps_an_item_it_would_no_longer_accept",
                            (helper, hooks) ->
                                    SinglesColumnChecks.shiftKeepsAnItemItWouldNoLongerAccept(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "singles_disk_save_round_trips_items_and_both_rotations",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .singlesDiskSaveRoundTripsItemsAndBothRotations(
                                                    helper)),
                    test(
                            "singles_extraction_uses_the_player_gravity_path",
                            (helper, hooks) ->
                                    AutomationChecks.singlesExtractionUsesThePlayerGravityPath(
                                            helper, hooks.automation())),
                    test(
                            "singles_growth_answers_to_protection_in_simulation_and_commit",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .singlesGrowthAnswersToProtectionInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    test(
                            "singles_growth_rejects_an_obstructing_entity_in_simulation_and_commit",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .singlesGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    test(
                            "singles_insertion_answers_for_the_cell_it_is_given",
                            (helper, hooks) ->
                                    AutomationChecks.singlesInsertionAnswersForTheCellItIsGiven(
                                            helper, hooks.automation())),
                    test(
                            "singles_walk_fills_from_the_bottom",
                            (helper, hooks) ->
                                    AutomationChecks.singlesWalkFillsFromTheBottom(
                                            helper, hooks.automation())),
                    test(
                            "sneaking_permanence_toggle_ignores_the_off_hand",
                            (helper, hooks) ->
                                    InteractionChecks.sneakingPermanenceToggleIgnoresTheOffHand(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "stack_actions_play_their_types_sounds",
                            (helper, hooks) ->
                                    InteractionChecks.stackActionsPlayTheirTypesSounds(
                                            helper, hooks.playerFactory(helper))),
                    test(
                                    "stack_placement_notifies_neighbors_only_once_accepted",
                                    (helper, hooks) -> {
                                        ForgeFamilyHooks forge = hooks.requireForgeFamily();
                                        ProtectionChecks
                                                .stackPlacementNotifiesNeighborsOnlyOnceAccepted(
                                                        helper,
                                                        hooks.playerFactory(helper),
                                                        forge.observePlacement(),
                                                        forge.observeNeighbors(),
                                                        forge.snapshotsIdle());
                                    })
                            .onlyOn(Loader.FORGE, Loader.NEOFORGE),
                    test(
                            "standalone_bottom_is_grounded_and_floating_cell_is_rejected",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .standaloneBottomIsGroundedAndFloatingCellIsRejected(
                                                    helper)),
                    test(
                            "storage_cap_applies_to_players_automation_and_settlement",
                            (helper, hooks) ->
                                    StoragePileChecks
                                            .storageCapAppliesToPlayersAutomationAndSettlement(
                                                    helper, hooks.automation())),
                    test(
                            "storage_disk_migration_preserves_over_cap_contents",
                            (helper, hooks) ->
                                    StoragePileChecks.storageDiskMigrationPreservesOverCapContents(
                                            helper)),
                    test(
                            "storage_disk_save_round_trips_items_rotation_and_permanence",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .storageDiskSaveRoundTripsItemsRotationAndPermanence(
                                                    helper)),
                    test(
                            "storage_from_every_block_addresses_the_same_pile",
                            (helper, hooks) ->
                                    AutomationChecks.storageFromEveryBlockAddressesTheSamePile(
                                            helper, hooks.automation())),
                    test(
                            "storage_growth_answers_to_protection_in_simulation_and_commit",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .storageGrowthAnswersToProtectionInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    test(
                            "storage_growth_rejects_an_obstructing_entity_in_simulation_and_commit",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .storageGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    test(
                            "storage_insertion_answers_for_the_slot_it_is_given",
                            (helper, hooks) ->
                                    AutomationChecks.storageInsertionAnswersForTheSlotItIsGiven(
                                            helper, hooks.automation())),
                    test(
                            "stored_light_is_per_occupied_slot_and_capped",
                            (helper, hooks) ->
                                    StoragePileChecks.storedLightIsPerOccupiedSlotAndCapped(
                                            helper)),
                    test(
                            "structure_rotation_transforms_rotatable_stack_facing",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .structureRotationTransformsRotatableStackFacing(
                                                    helper)),
                    test(
                            "supported_neighbor_survives_player_extraction",
                            (helper, hooks) ->
                                    BarColumnChecks.supportedNeighborSurvivesPlayerExtraction(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "toml_policy_parses_round_trips_and_migrates",
                            (helper, hooks) ->
                                    TomlPolicyChecks.tomlPolicyParsesRoundTripsAndMigrates(helper)),
                    test(
                            "top_face_modified_clicks_are_consumed",
                            (helper, hooks) ->
                                    ClientGestureChecks.topFaceModifiedClicksAreConsumed(
                                            helper, hooks.playerFactory(helper))),
                    test(
                            "unreadable_policy_reload_keeps_active_policy",
                            (helper, hooks) ->
                                    PolicyParityChecks.unreadablePolicyReloadKeepsActivePolicy(
                                            helper)),
                    test(
                            "unreadable_saved_items_are_kept_aside_on_disk",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .unreadableSavedItemsAreKeptAsideOnDisk(helper)),
                    test(
                            "unversioned_save_upgrades_items_on_load",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .unversionedSaveUpgradesItemsOnLoad(helper)),
                    test(
                            "update_tag_omits_container_contents_and_book_pages",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .updateTagOmitsContainerContentsAndBookPages(helper)),
                    test(
                            "update_tags_carry_render_state_and_omit_server_only_data",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .updateTagsCarryRenderStateAndOmitServerOnlyData(
                                                    helper)),
                    test(
                            "upper_bar_requires_overlapping_support",
                            (helper, hooks) ->
                                    BarColumnChecks.upperBarRequiresOverlappingSupport(helper)),
                    test(
                            "upper_cell_uses_the_cell_immediately_below",
                            (helper, hooks) ->
                                    SinglesColumnChecks.upperCellUsesTheCellImmediatelyBelow(
                                            helper)),
                    test(
                            "user_override_beats_pack_override_until_reset",
                            (helper, hooks) ->
                                    RenderDataChecks.userOverrideBeatsPackOverrideUntilReset(
                                            helper)),
                    test(
                            "validity_and_bottom_grounding_are_enforced",
                            (helper, hooks) ->
                                    BarColumnChecks.validityAndBottomGroundingAreEnforced(helper)),
                    test(
                            "vanilla_interaction_reaches_deposit_extract_and_placement",
                            (helper, hooks) ->
                                    InteractionChecks
                                            .vanillaInteractionReachesDepositExtractAndPlacement(
                                                    helper, hooks.playerFactory(helper))),
                    test(
                                    "vetoed_automation_growth_is_remembered_for_the_tick",
                                    (helper, hooks) ->
                                            AutomationChecks
                                                    .vetoedAutomationGrowthIsRememberedForTheTick(
                                                            helper,
                                                            hooks.automation(),
                                                            hooks.protection().vetoPlacement()))
                            .onlyOn(Loader.FORGE, Loader.NEOFORGE));

    private GameTestCatalog() {}

    /** The loaders a catalog test can run on. */
    public enum Loader {
        /** The Fabric loader. */
        FABRIC,
        /** The Forge loader. */
        FORGE,
        /** The NeoForge loader. */
        NEOFORGE
    }

    /**
     * One catalog test.
     *
     * @param name the path of the test's function and instance ids, unique across the catalog and
     *     each loader's own tests
     * @param loaders the loaders it runs on
     * @param body the test itself, given the running loader's hooks
     */
    private record Entry(
            String name, Set<Loader> loaders, BiConsumer<GameTestHelper, LoaderHooks> body) {
        /** This test, run only on {@code first} and {@code rest}. */
        Entry onlyOn(Loader first, Loader... rest) {
            return new Entry(name, EnumSet.of(first, rest), body);
        }
    }

    /**
     * What a catalog test reaches only on Forge and NeoForge: the three-way answer of their
     * block-use event (cancel, deny block use, deny item use), their place and
     * neighbor-notification events, the block snapshot capture they add to the level, and their
     * native config and its reload event.
     *
     * @param nativeConfig the loader's native server config backend
     * @param nativeConfigFile the TOML file the loader writes that config to, for a server
     * @param observeNeighbors listens to that loader's neighbor-notification event
     * @param observePlacement listens to that loader's place event
     * @param probeBlockUse listens to that loader's block-use event
     * @param reportOtherConfigReload hands the native backend's reload listener the loader's reload
     *     event for a config that is not the mod's server config
     * @param reportOwnConfigReload hands the native backend's reload listener the loader's reload
     *     event for the mod's server config
     * @param snapshotsIdle whether a level has no block snapshot capture under way or left over
     */
    public record ForgeFamilyHooks(
            ServerConfig.Backend nativeConfig,
            Function<MinecraftServer, Path> nativeConfigFile,
            ProtectionChecks.NeighborObserver observeNeighbors,
            ProtectionChecks.PlacementObserver observePlacement,
            ProtectionChecks.BlockUseProbe probeBlockUse,
            Consumer<GameTestHelper> reportOtherConfigReload,
            Consumer<GameTestHelper> reportOwnConfigReload,
            Predicate<ServerLevel> snapshotsIdle) {}

    /**
     * What a catalog test reaches through the loader it runs on.
     *
     * @param loader the loader these hooks belong to
     * @param afterConfigSettles runs a check that saves the server config, after whatever wait that
     *     loader needs so its config file watcher does not report an earlier save over the check's
     *     values
     * @param automation the automation view of a block entity's item access on that loader
     * @param exposesItemAccess whether a block entity exposes that loader's item access on a side,
     *     or with no side given
     * @param fakePlayers the level's fake player on that loader
     * @param forgeFamily the hooks only Forge and NeoForge have; null on Fabric
     * @param join posts that loader's player-join event
     * @param logout posts that loader's player-leave event
     * @param protection the loader's hooks a protection mod uses
     */
    public record LoaderHooks(
            Loader loader,
            BiConsumer<GameTestHelper, Runnable> afterConfigSettles,
            Function<BlockEntity, GameTestScaffold.Automation> automation,
            AutomationChecks.ItemAccessQuery exposesItemAccess,
            Function<ServerLevel, ServerPlayer> fakePlayers,
            @Nullable ForgeFamilyHooks forgeFamily,
            Consumer<ServerPlayer> join,
            Consumer<ServerPlayer> logout,
            ProtectionHooks protection) {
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
     * A test whose check saves the server config to its file. Its test instance names a test
     * environment of its own, so the GameTest server runs it apart from every other test, and it
     * starts through {@link LoaderHooks#afterConfigSettles}.
     */
    private static Entry savingNativeConfig(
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

    /**
     * The catalog tests that run on {@code hooks}' loader, each bound to those hooks, by the id its
     * test instance names as its function.
     *
     * @param hooks the running loader's hooks
     * @return one test function per catalog test listed for that loader, in catalog order
     */
    public static Map<ResourceLocation, Consumer<GameTestHelper>> testFunctions(LoaderHooks hooks) {
        Map<ResourceLocation, Consumer<GameTestHelper>> functions = new LinkedHashMap<>();
        for (Entry entry : ENTRIES) {
            if (entry.loaders().contains(hooks.loader())) {
                functions.put(
                        ResourceLocation.fromNamespaceAndPath(SomeStacksCommon.MODID, entry.name()),
                        helper -> entry.body().accept(helper, hooks));
            }
        }
        return functions;
    }
}
