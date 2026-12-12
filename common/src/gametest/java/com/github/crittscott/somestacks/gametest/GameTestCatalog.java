package com.github.crittscott.somestacks.gametest;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Every GameTest that runs the same way on each loader, listed once with its name and the shared
 * check it runs. Each loader's {@code SomeStacksGameTests} registers these in the test-function
 * registry through {@link #register}, supplying the {@link LoaderHooks} that reach its own fake
 * player, automation API, and protection hooks. The test instance that gives each one its
 * structure, timeout, and environment is the datapack file {@code
 * data/somestacks/test_instance/<name>.json} in this source set's resources, as vanilla defines
 * test instances.
 *
 * <p>A test whose body or test instance differs by loader is registered by that loader's {@code
 * SomeStacksGameTests} instead, with its test instance in that loader's resources.
 */
public final class GameTestCatalog {
    private static final List<Entry> ENTRIES =
            List.of(
                    new Entry(
                            "adjacent_deposits_fill_grounded_cells",
                            (helper, hooks) ->
                                    ProtectionChecks.adjacentDepositsFillGroundedCells(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "adventure_extraction_keeps_empty_block",
                            (helper, hooks) ->
                                    ProtectionChecks.adventureExtractionKeepsEmptyBlock(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "adventure_mode_refuses_rotation_and_permanence_but_not_deposit_or_extraction",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .adventureModeRefusesRotationAndPermanenceButNotDepositOrExtraction(
                                                    helper, hooks.playerFactory(helper))),
                    new Entry(
                            "adventure_placement_and_growth_share_the_build_check",
                            (helper, hooks) ->
                                    InteractionChecks.adventurePlacementAndGrowthShareTheBuildCheck(
                                            helper)),
                    new Entry(
                            "air_rules_and_disabled_mode_cycling",
                            (helper, hooks) ->
                                    ClientGestureChecks.airRulesAndDisabledModeCycling(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "automation_backfills_without_dropping",
                            (helper, hooks) ->
                                    AutomationChecks.barAutomationBackfillsWithoutDropping(
                                            helper, hooks.automation())),
                    new Entry(
                            "automation_uses_shared_identity",
                            (helper, hooks) ->
                                    ProtectionChecks.automationUsesSharedIdentity(helper)),
                    new Entry(
                            "backfill_keeps_a_bar_it_would_no_longer_accept",
                            (helper, hooks) ->
                                    AutomationChecks.barBackfillKeepsAStoredItemNoLongerAccepted(
                                            helper, hooks.automation())),
                    new Entry(
                            "bar_disk_save_round_trips_items",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks.barDiskSaveRoundTripsItems(
                                            helper)),
                    new Entry(
                            "bar_gesture_deposit_refuses_non_ingots",
                            (helper, hooks) ->
                                    InteractionChecks.barGestureDepositRefusesNonIngots(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "bar_growth_answers_to_protection_in_simulation_and_commit",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .barGrowthAnswersToProtectionInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    new Entry(
                            "bar_growth_rejects_an_obstructing_entity_in_simulation_and_commit",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .barGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    new Entry(
                            "bar_insertion_answers_for_the_position_it_is_given",
                            (helper, hooks) ->
                                    AutomationChecks.barInsertionAnswersForThePositionItIsGiven(
                                            helper, hooks.automation())),
                    new Entry(
                            "bar_mapping_files_parse_tints_and_keep_good_entries",
                            (helper, hooks) ->
                                    RenderDataChecks.barMappingFilesParseTintsAndKeepGoodEntries(
                                            helper)),
                    new Entry(
                            "bar_simulation_does_not_mutate_extraction",
                            (helper, hooks) ->
                                    AutomationChecks.barSimulationDoesNotMutateExtraction(
                                            helper, hooks.automation())),
                    new Entry(
                            "block_rules_respect_precedence_and_hands",
                            (helper, hooks) ->
                                    ClientGestureChecks.blockRulesRespectPrecedenceAndHands(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "block_use_denial_freezes_stack_gestures",
                            (helper, hooks) ->
                                    InteractionChecks.blockUseDenialFreezesStackGestures(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.denyBlockUse())),
                    new Entry(
                            "breaking_a_stack_charges_its_cleanup_to_the_breaker",
                            (helper, hooks) ->
                                    ProtectionChecks.breakingAStackChargesItsCleanupToTheBreaker(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.observeRemoval())),
                    new Entry(
                            "breaking_full_column_consolidates_drops",
                            (helper, hooks) ->
                                    BarColumnChecks.breakingFullColumnConsolidatesDrops(helper)),
                    new Entry(
                            "breaking_lower_block_collapses_dependent_upper_block",
                            (helper, hooks) ->
                                    BarColumnChecks.breakingLowerBlockCollapsesDependentUpperBlock(
                                            helper)),
                    new Entry(
                            "breaking_middle_block_drops_its_contents_and_splits_the_pile",
                            (helper, hooks) ->
                                    StoragePileChecks
                                            .breakingMiddleBlockDropsItsContentsAndSplitsThePile(
                                                    helper)),
                    new Entry(
                            "breaking_middle_block_drops_its_contents_without_closing_the_gap",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .breakingMiddleBlockDropsItsContentsWithoutClosingTheGap(
                                                    helper)),
                    new Entry(
                            "bricks_are_bar_items_but_brick_blocks_are_not",
                            (helper, hooks) ->
                                    BarColumnChecks.bricksAreBarItemsButBrickBlocksAreNot(helper)),
                    new Entry(
                            "cached_shapes_invalidate_when_contents_change",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .cachedShapesInvalidateWhenContentsChange(
                                                    helper, hooks.playerFactory(helper))),
                    new Entry(
                            "checked_placement_places_in_bounds_and_rejects_outside_build_height",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .checkedPlacementPlacesInBoundsAndRejectsOutsideBuildHeight(
                                                    helper, hooks.playerFactory(helper))),
                    new Entry(
                            "checked_placement_rejects_an_obstructing_entity",
                            (helper, hooks) ->
                                    ProtectionChecks.checkedPlacementRejectsAnObstructingEntity(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "client_inventory_updates_reject_malformed_data_atomically",
                            (helper, hooks) ->
                                    SynchronizationChecks
                                            .clientInventoryUpdatesRejectMalformedDataAtomically(
                                                    helper)),
                    new Entry(
                            "client_singles_updates_validate_rotation_before_inventory",
                            (helper, hooks) ->
                                    SynchronizationChecks
                                            .clientSinglesUpdatesValidateRotationBeforeInventory(
                                                    helper)),
                    new Entry(
                            "collapse_does_not_merge_different_components",
                            (helper, hooks) ->
                                    BarColumnChecks.collapseDoesNotMergeDifferentComponents(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "command_help_and_namespace_limits",
                            (helper, hooks) ->
                                    PolicyParityChecks.commandHelpAndNamespaceLimits(helper)),
                    new Entry(
                            "comparator_contribution_loads_and_tracks_mutations",
                            (helper, hooks) ->
                                    StoragePileChecks.comparatorContributionLoadsAndTracksMutations(
                                            helper)),
                    new Entry(
                            "comparator_follows_a_column_losing_a_block",
                            (helper, hooks) ->
                                    SinglesColumnChecks.comparatorFollowsAColumnLosingABlock(
                                            helper)),
                    new Entry(
                            "comparator_follows_a_content_change",
                            (helper, hooks) ->
                                    StoragePileChecks.comparatorFollowsAContentChange(helper)),
                    new Entry(
                            "comparator_follows_joined_columns",
                            (helper, hooks) ->
                                    SinglesColumnChecks.comparatorFollowsJoinedColumns(helper)),
                    new Entry(
                            "comparator_reads_the_whole_column_from_every_block",
                            (helper, hooks) ->
                                    SinglesColumnChecks.comparatorReadsTheWholeColumnFromEveryBlock(
                                            helper)),
                    new Entry(
                            "comparator_reads_the_whole_pile_from_every_block",
                            (helper, hooks) ->
                                    StoragePileChecks.comparatorReadsTheWholePileFromEveryBlock(
                                            helper)),
                    new Entry(
                            "comparator_reserves_zero_for_an_empty_column",
                            (helper, hooks) ->
                                    SinglesColumnChecks.comparatorReservesZeroForAnEmptyColumn(
                                            helper)),
                    new Entry(
                            "comparator_reserves_zero_for_an_empty_pile",
                            (helper, hooks) ->
                                    StoragePileChecks.comparatorReservesZeroForAnEmptyPile(helper)),
                    new Entry(
                            "config_decoder_rejects_malformed_counts_and_namespaces",
                            (helper, hooks) ->
                                    SynchronizationChecks
                                            .configDecoderRejectsMalformedCountsAndNamespaces(
                                                    helper)),
                    new Entry(
                            "config_snapshots_round_trip_and_publish_atomically",
                            (helper, hooks) ->
                                    SynchronizationChecks
                                            .configSnapshotsRoundTripAndPublishAtomically(helper)),
                    new Entry(
                            "contents_drop_with_block_drops_disabled",
                            (helper, hooks) ->
                                    BarColumnChecks.contentsDropWithBlockDropsDisabled(helper)),
                    new Entry(
                            "creative_deposit_fills_the_stack_without_spending_the_hand",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .creativeDepositFillsTheStackWithoutSpendingTheHand(
                                                    helper, hooks.playerFactory(helper))),
                    new Entry(
                            "denied_cleanup_emits_only_block_change",
                            (helper, hooks) ->
                                    InteractionChecks.deniedCleanupEmitsOnlyBlockChange(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.observeRemoval())),
                    new Entry(
                            "denied_items_refuse_deposits_and_only_mod_denial_stops_automation",
                            (helper, hooks) ->
                                    InteractionChecks
                                            .deniedItemsRefuseDepositsAndOnlyModDenialStopsAutomation(
                                                    helper, hooks.automation())),
                    new Entry(
                            "deposit_down_through_an_upper_block_fills_its_bottom_cell",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .depositDownThroughAnUpperBlockFillsItsBottomCell(
                                                    helper, hooks.playerFactory(helper))),
                    new Entry(
                            "deposit_fills_compatible_partial_before_empty_slot",
                            (helper, hooks) ->
                                    StoragePileChecks.depositFillsCompatiblePartialBeforeEmptySlot(
                                            helper)),
                    new Entry(
                            "deposit_trace_stops_at_last_empty_before_occupied_bar",
                            (helper, hooks) ->
                                    BarColumnChecks.depositTraceStopsAtLastEmptyBeforeOccupiedBar(
                                            helper)),
                    new Entry(
                            "deposit_trace_stops_at_last_empty_before_occupied_cell",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .depositTraceStopsAtLastEmptyBeforeOccupiedCell(
                                                    helper)),
                    new Entry(
                            "deposit_trace_uses_farthest_cell_when_nothing_is_occupied",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .depositTraceUsesFarthestCellWhenNothingIsOccupied(
                                                    helper)),
                    new Entry(
                            "differently_oriented_seam_uses_footprint_overlap",
                            (helper, hooks) ->
                                    BarColumnChecks.differentlyOrientedSeamUsesFootprintOverlap(
                                            helper)),
                    new Entry(
                            "differently_rotated_blocks_share_visual_seam_columns",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .differentlyRotatedBlocksShareVisualSeamColumns(
                                                    helper)),
                    new Entry(
                            "disabled_types_refuse_new_blocks_but_keep_existing_ones",
                            (helper, hooks) ->
                                    InteractionChecks
                                            .disabledTypesRefuseNewBlocksButKeepExistingOnes(
                                                    helper, hooks.automation())),
                    new Entry(
                            "draw_down_keeps_an_item_it_would_no_longer_accept",
                            (helper, hooks) ->
                                    SinglesColumnChecks.drawDownKeepsAnItemItWouldNoLongerAccept(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "empty_temporary_pile_disappears_but_permanent_pile_remains",
                            (helper, hooks) ->
                                    StoragePileChecks
                                            .emptyTemporaryPileDisappearsButPermanentPileRemains(
                                                    helper)),
                    new Entry(
                            "every_stack_type_blocks_pistons",
                            (helper, hooks) ->
                                    InteractionChecks.everyStackTypeBlocksPistons(helper)),
                    new Entry(
                            "extraction_draws_across_differently_rotated_block_boundary",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .extractionDrawsAcrossDifferentlyRotatedBlockBoundary(
                                                    helper, hooks.playerFactory(helper))),
                    new Entry(
                            "extraction_events_follow_block_survival",
                            (helper, hooks) ->
                                    InteractionChecks.extractionEventsFollowBlockSurvival(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "extraction_preserves_an_existing_gap",
                            (helper, hooks) ->
                                    SinglesColumnChecks.extractionPreservesAnExistingGap(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "extraction_refuses_incompatible_or_full_hands",
                            (helper, hooks) ->
                                    InteractionChecks.extractionRefusesIncompatibleOrFullHands(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "extraction_settles_on_scheduled_block_tick",
                            (helper, hooks) ->
                                    StoragePileChecks.extractionSettlesOnScheduledBlockTick(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "extraction_shifts_one_column_and_carries_item_rotation",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .extractionShiftsOneColumnAndCarriesItemRotation(
                                                    helper, hooks.playerFactory(helper))),
                    new Entry(
                            "full_pile_grows_by_one_block",
                            (helper, hooks) ->
                                    StoragePileChecks.fullPileGrowsByOneBlock(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "full_top_face_places_the_selected_stack_type",
                            (helper, hooks) ->
                                    InteractionChecks.fullTopFacePlacesTheSelectedStackType(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "gallery_messages_exist_in_language_file",
                            (helper, hooks) ->
                                    RenderGalleryChecks.galleryMessagesExistInLanguageFile(helper)),
                    new Entry(
                            "gesture_state_tracks_mode_and_modifier",
                            (helper, hooks) ->
                                    InteractionChecks.gestureStateTracksModeAndModifier(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "gesture_sync_sends_changes_and_resets",
                            (helper, hooks) ->
                                    ClientGestureChecks.gestureSyncSendsChangesAndResets(helper)),
                    new Entry(
                            "ingot_tag_controls_bar_and_singles_admission",
                            (helper, hooks) ->
                                    ConfigurationChecks.ingotTagControlsBarAndSinglesAdmission(
                                            helper)),
                    new Entry(
                            "interaction_reads_only_the_main_hand",
                            (helper, hooks) ->
                                    InteractionChecks.interactionReadsOnlyTheMainHand(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "item_access_is_available_from_every_side",
                            (helper, hooks) ->
                                    AutomationChecks.itemAccessIsAvailableFromEverySide(
                                            helper, hooks.itemAccess())),
                    new Entry(
                            "item_rotation_targets_only_an_occupied_cell",
                            (helper, hooks) ->
                                    InteractionChecks.itemRotationTargetsOnlyAnOccupiedCell(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "logout_resets_gesture_state_and_sound_pacing",
                            (helper, hooks) ->
                                    InteractionChecks.logoutResetsGestureStateAndSoundPacing(
                                            helper, hooks.playerFactory(helper), hooks.logout())),
                    new Entry(
                            "malformed_gesture_state_fails_during_decoding",
                            (helper, hooks) ->
                                    InteractionChecks.malformedGestureStateFailsDuringDecoding(
                                            helper)),
                    new Entry(
                            "maximum_height_refuses_growth_and_hides_headroom",
                            (helper, hooks) ->
                                    InteractionChecks.maximumHeightRefusesGrowthAndHidesHeadroom(
                                            helper, hooks.automation())),
                    new Entry(
                            "mixed_storage_settlement_uses_automation_for_cleanup",
                            (helper, hooks) ->
                                    ProtectionChecks.mixedStorageSettlementUsesAutomationForCleanup(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.automation(),
                                            hooks.observeRemoval())),
                    new Entry(
                            "namespace_selection_ignores_case_and_reports_skips",
                            (helper, hooks) ->
                                    RenderGalleryChecks
                                            .namespaceSelectionIgnoresCaseAndReportsSkips(helper)),
                    new Entry(
                            "obstruction_prevents_growth_and_simulation_reports_no_room",
                            (helper, hooks) ->
                                    AutomationChecks
                                            .storageObstructionPreventsGrowthAndSimulationReportsNoRoom(
                                                    helper, hooks.automation())),
                    new Entry(
                            "ordinary_placement_below_permanent_pile_repairs_derived_state",
                            (helper, hooks) ->
                                    StoragePileChecks
                                            .ordinaryPlacementBelowPermanentPileRepairsDerivedState(
                                                    helper)),
                    new Entry(
                            "override_json_round_trips_valid_fields_and_skips_malformed_ones",
                            (helper, hooks) ->
                                    ConfigurationChecks
                                            .overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes(
                                                    helper)),
                    new Entry(
                            "override_json_uses_inclusive_bounds",
                            (helper, hooks) ->
                                    ConfigurationChecks.overrideJsonUsesInclusiveBounds(helper)),
                    new Entry(
                            "permanence_requires_an_empty_hand",
                            (helper, hooks) ->
                                    InteractionChecks.permanenceRequiresAnEmptyHand(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "placement_into_water_keeps_the_water",
                            (helper, hooks) ->
                                    ProtectionChecks.placementIntoWaterKeepsTheWater(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "placement_publication_answers_to_veto",
                            (helper, hooks) ->
                                    ProtectionChecks.placementPublicationAnswersToVeto(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.vetoPlacement())),
                    new Entry(
                            "placement_replaces_clicked_vegetation",
                            (helper, hooks) ->
                                    ProtectionChecks.placementReplacesClickedVegetation(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "player_bar_extraction_uses_player_for_cleanup",
                            (helper, hooks) ->
                                    ProtectionChecks.playerBarExtractionUsesPlayerForCleanup(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.observeRemoval())),
                    new Entry(
                            "player_cascade_consolidates_across_blocks",
                            (helper, hooks) ->
                                    BarColumnChecks.playerCascadeConsolidatesAcrossBlocks(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "player_extraction_drops_unsupported_bars",
                            (helper, hooks) ->
                                    BarColumnChecks.playerExtractionDropsUnsupportedBars(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "player_extraction_uses_player_for_cleanup",
                            (helper, hooks) ->
                                    ProtectionChecks.playerExtractionUsesPlayerForCleanup(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.observeRemoval())),
                    new Entry(
                            "player_mutation_emits_block_change",
                            (helper, hooks) ->
                                    InteractionChecks.playerMutationEmitsBlockChange(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "player_placement_and_growth_answer_to_loader_veto",
                            (helper, hooks) ->
                                    ProtectionChecks.playerPlacementAndGrowthAnswerToLoaderVeto(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.vetoPlacement())),
                    new Entry(
                            "player_placement_awards_criterion_after_deposit",
                            (helper, hooks) ->
                                    InteractionChecks.playerPlacementAwardsCriterionAfterDeposit(
                                            helper)),
                    new Entry(
                            "player_storage_settlement_uses_player_for_cleanup",
                            (helper, hooks) ->
                                    ProtectionChecks.playerStorageSettlementUsesPlayerForCleanup(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.observeRemoval())),
                    new Entry(
                            "previous_release_save_upgrades_on_load",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .previousReleaseSaveUpgradesOnLoad(helper)),
                    new Entry(
                            "queued_bar_gallery_builds_rows_and_fills_bars",
                            (helper, hooks) ->
                                    RenderGalleryChecks.queuedBarGalleryBuildsRowsAndFillsBars(
                                            helper, hooks.fakePlayer().apply(helper.getLevel()))),
                    new Entry(
                            "queued_storage_gallery_builds_floor_rows_and_completion_totals",
                            (helper, hooks) ->
                                    RenderGalleryChecks
                                            .queuedStorageGalleryBuildsFloorRowsAndCompletionTotals(
                                                    helper,
                                                    hooks.fakePlayer().apply(helper.getLevel()))),
                    new Entry(
                            "queued_storage_gallery_spreads_work_across_ticks",
                            (helper, hooks) ->
                                    RenderGalleryChecks.queuedStorageGallerySpreadsWorkAcrossTicks(
                                            helper, hooks.fakePlayer().apply(helper.getLevel()))),
                    new Entry(
                            "reentrant_structural_edit_is_refused",
                            (helper, hooks) ->
                                    AutomationChecks.reentrantStructuralEditIsRefused(
                                            helper, hooks.automation())),
                    new Entry(
                            "refused_removal_still_lets_the_bars_above_come_down",
                            (helper, hooks) ->
                                    ProtectionChecks.refusedRemovalStillLetsTheBarsAboveComeDown(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.observeRemoval())),
                    new Entry(
                            "released_bar_format_loads",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks.releasedBarFormatLoads(helper)),
                    new Entry(
                            "released_singles_format_loads",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks.releasedSinglesFormatLoads(
                                            helper)),
                    new Entry(
                            "rotation_validates_held_item_and_block_type",
                            (helper, hooks) ->
                                    InteractionChecks.rotationValidatesHeldItemAndBlockType(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "set_aside_items_recover_into_free_slots",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .setAsideItemsRecoverIntoFreeSlots(helper)),
                    new Entry(
                            "settle_consolidates_exact_identity_and_packs_down",
                            (helper, hooks) ->
                                    StoragePileChecks.settleConsolidatesExactIdentityAndPacksDown(
                                            helper)),
                    new Entry(
                            "settle_keeps_an_empty_top_block_whose_removal_is_refused",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .settleKeepsAnEmptyTopBlockWhoseRemovalIsRefused(
                                                    helper, hooks.observeRemoval())),
                    new Entry(
                            "settle_writes_only_changed_cells_with_fresh_stacks",
                            (helper, hooks) ->
                                    StoragePileChecks.settleWritesOnlyChangedCellsWithFreshStacks(
                                            helper)),
                    new Entry(
                            "shift_keeps_an_item_it_would_no_longer_accept",
                            (helper, hooks) ->
                                    SinglesColumnChecks.shiftKeepsAnItemItWouldNoLongerAccept(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "singles_disk_save_round_trips_items_and_both_rotations",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .singlesDiskSaveRoundTripsItemsAndBothRotations(
                                                    helper)),
                    new Entry(
                            "singles_extraction_uses_the_player_gravity_path",
                            (helper, hooks) ->
                                    AutomationChecks.singlesExtractionUsesThePlayerGravityPath(
                                            helper, hooks.automation())),
                    new Entry(
                            "singles_growth_answers_to_protection_in_simulation_and_commit",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .singlesGrowthAnswersToProtectionInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    new Entry(
                            "singles_growth_rejects_an_obstructing_entity_in_simulation_and_commit",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .singlesGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    new Entry(
                            "singles_insertion_answers_for_the_cell_it_is_given",
                            (helper, hooks) ->
                                    AutomationChecks.singlesInsertionAnswersForTheCellItIsGiven(
                                            helper, hooks.automation())),
                    new Entry(
                            "singles_walk_fills_from_the_bottom",
                            (helper, hooks) ->
                                    AutomationChecks.singlesWalkFillsFromTheBottom(
                                            helper, hooks.automation())),
                    new Entry(
                            "sneaking_permanence_toggle_ignores_the_off_hand",
                            (helper, hooks) ->
                                    InteractionChecks.sneakingPermanenceToggleIgnoresTheOffHand(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "stack_actions_play_their_types_sounds",
                            (helper, hooks) ->
                                    InteractionChecks.stackActionsPlayTheirTypesSounds(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "standalone_bottom_is_grounded_and_floating_cell_is_rejected",
                            (helper, hooks) ->
                                    SinglesColumnChecks
                                            .standaloneBottomIsGroundedAndFloatingCellIsRejected(
                                                    helper)),
                    new Entry(
                            "storage_cap_applies_to_players_automation_and_settlement",
                            (helper, hooks) ->
                                    StoragePileChecks
                                            .storageCapAppliesToPlayersAutomationAndSettlement(
                                                    helper, hooks.automation())),
                    new Entry(
                            "storage_disk_migration_preserves_over_cap_contents",
                            (helper, hooks) ->
                                    StoragePileChecks.storageDiskMigrationPreservesOverCapContents(
                                            helper)),
                    new Entry(
                            "storage_disk_save_round_trips_items_rotation_and_permanence",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .storageDiskSaveRoundTripsItemsRotationAndPermanence(
                                                    helper)),
                    new Entry(
                            "storage_from_every_block_addresses_the_same_pile",
                            (helper, hooks) ->
                                    AutomationChecks.storageFromEveryBlockAddressesTheSamePile(
                                            helper, hooks.automation())),
                    new Entry(
                            "storage_growth_answers_to_protection_in_simulation_and_commit",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .storageGrowthAnswersToProtectionInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    new Entry(
                            "storage_growth_rejects_an_obstructing_entity_in_simulation_and_commit",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .storageGrowthRejectsAnObstructingEntityInSimulationAndCommit(
                                                    helper, hooks.automation())),
                    new Entry(
                            "storage_insertion_answers_for_the_slot_it_is_given",
                            (helper, hooks) ->
                                    AutomationChecks.storageInsertionAnswersForTheSlotItIsGiven(
                                            helper, hooks.automation())),
                    new Entry(
                            "stored_light_is_per_occupied_slot_and_capped",
                            (helper, hooks) ->
                                    StoragePileChecks.storedLightIsPerOccupiedSlotAndCapped(
                                            helper)),
                    new Entry(
                            "structure_rotation_transforms_rotatable_stack_facing",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .structureRotationTransformsRotatableStackFacing(
                                                    helper)),
                    new Entry(
                            "supported_neighbor_survives_player_extraction",
                            (helper, hooks) ->
                                    BarColumnChecks.supportedNeighborSurvivesPlayerExtraction(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "toml_policy_parses_round_trips_and_migrates",
                            (helper, hooks) ->
                                    TomlPolicyChecks.tomlPolicyParsesRoundTripsAndMigrates(helper)),
                    new Entry(
                            "top_face_modified_clicks_are_consumed",
                            (helper, hooks) ->
                                    ClientGestureChecks.topFaceModifiedClicksAreConsumed(
                                            helper, hooks.playerFactory(helper))),
                    new Entry(
                            "unreadable_policy_reload_keeps_active_policy",
                            (helper, hooks) ->
                                    PolicyParityChecks.unreadablePolicyReloadKeepsActivePolicy(
                                            helper)),
                    new Entry(
                            "unreadable_saved_items_are_kept_aside_on_disk",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .unreadableSavedItemsAreKeptAsideOnDisk(helper)),
                    new Entry(
                            "update_tag_omits_container_contents_and_book_pages",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .updateTagOmitsContainerContentsAndBookPages(helper)),
                    new Entry(
                            "update_tags_carry_render_state_and_omit_server_only_data",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .updateTagsCarryRenderStateAndOmitServerOnlyData(
                                                    helper)),
                    new Entry(
                            "upper_bar_requires_overlapping_support",
                            (helper, hooks) ->
                                    BarColumnChecks.upperBarRequiresOverlappingSupport(helper)),
                    new Entry(
                            "upper_cell_uses_the_cell_immediately_below",
                            (helper, hooks) ->
                                    SinglesColumnChecks.upperCellUsesTheCellImmediatelyBelow(
                                            helper)),
                    new Entry(
                            "user_override_beats_pack_override_until_reset",
                            (helper, hooks) ->
                                    RenderDataChecks.userOverrideBeatsPackOverrideUntilReset(
                                            helper)),
                    new Entry(
                            "validity_and_bottom_grounding_are_enforced",
                            (helper, hooks) ->
                                    BarColumnChecks.validityAndBottomGroundingAreEnforced(helper)),
                    new Entry(
                            "vanilla_interaction_reaches_deposit_extract_and_placement",
                            (helper, hooks) ->
                                    InteractionChecks
                                            .vanillaInteractionReachesDepositExtractAndPlacement(
                                                    helper, hooks.playerFactory(helper))));

    private GameTestCatalog() {}

    /**
     * One catalog test.
     *
     * @param name the test's id path in the {@code somestacks} namespace, which its test function
     *     and test instance share
     * @param body the test itself, given the running loader's hooks
     */
    private record Entry(String name, BiConsumer<GameTestHelper, LoaderHooks> body) {}

    /**
     * What a catalog test reaches through the loader it runs on.
     *
     * @param automation the automation view of a block entity's item access on that loader
     * @param denyBlockUse refuses block use at a position through that loader's click hook
     * @param fakePlayer the level's fake player on that loader
     * @param itemAccess whether that loader's automation API exposes item access on a side
     * @param logout fires that loader's player-leave event
     * @param observeRemoval observes block removal at a position through that loader's break hook
     * @param vetoPlacement refuses placement at a position through that loader's placement hook
     */
    public record LoaderHooks(
            Function<BlockEntity, GameTestScaffold.Automation> automation,
            InteractionChecks.BlockUseDenial denyBlockUse,
            Function<ServerLevel, ServerPlayer> fakePlayer,
            AutomationChecks.ItemAccessProbe itemAccess,
            Consumer<ServerPlayer> logout,
            ProtectionChecks.RemovalObserver observeRemoval,
            ProtectionChecks.PlacementVeto vetoPlacement) {
        /**
         * A fake-player factory that puts the player in Survival and resets the main hand for each
         * check.
         *
         * @param helper the GameTest helper whose level the fake player belongs to
         * @return a function that takes the main-hand stack and returns the level's fake player set
         *     up with it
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
    }

    /**
     * Hands every catalog test to {@code registrar}, bound to {@code hooks}.
     *
     * @param hooks the running loader's hooks
     * @param registrar registers a test function under its id path in the {@code somestacks}
     *     namespace
     */
    public static void register(
            LoaderHooks hooks, BiConsumer<String, Consumer<GameTestHelper>> registrar) {
        for (Entry entry : ENTRIES) {
            registrar.accept(entry.name(), helper -> entry.body().accept(helper, hooks));
        }
    }
}
