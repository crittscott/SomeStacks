package com.github.crittscott.somestacks.gametest;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Every GameTest whose scenario is the same on each loader it runs on, listed once with its name,
 * the loaders it runs on, and its call into the shared check. Each loader's {@code
 * SomeStacksGameTests} registers {@link #testFunctions} into vanilla's test function registry,
 * supplying the {@link LoaderHooks} that reach its own events, fake player, and automation API.
 *
 * <p>A test's timeout and test environment are not listed here: they belong to the vanilla test
 * instance, {@code data/somestacks_gametest/test_instance/<name>.json}, which names its function by
 * the same id. That file lives in {@code common/src/gametest/resources} when the test runs on both
 * loaders and in the loader's own resources otherwise. NeoForge alone can register test instances
 * from code; Fabric API registers them only for {@code @GameTest} methods, one per test.
 *
 * <p>A test whose scenario needs more of a loader than these hooks stays in that loader's own
 * GameTest classes.
 */
public final class GameTestCatalog {
    /** The GameTest mod's id: the namespace of every test function, instance, and environment. */
    public static final String TEST_MOD_ID = "somestacks_gametest";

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
                                            hooks.denyBlockUse())),
                    test(
                            "breaking_a_stack_charges_its_cleanup_to_the_breaker",
                            (helper, hooks) ->
                                    ProtectionChecks.breakingAStackChargesItsCleanupToTheBreaker(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.observeRemoval())),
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
                            .onlyOn(Loader.NEOFORGE),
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
                                            hooks.observeRemoval())),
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
                                            hooks.observeRemoval())),
                    test(
                            "namespace_selection_ignores_case_and_reports_skips",
                            (helper, hooks) ->
                                    RenderGalleryChecks
                                            .namespaceSelectionIgnoresCaseAndReportsSkips(helper)),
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
                                            hooks.vetoPlacement())),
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
                                            hooks.observeRemoval())),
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
                                            hooks.observeRemoval())),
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
                                            hooks.vetoPlacement())),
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
                                            hooks.observeRemoval())),
                    test(
                            "previous_release_save_upgrades_on_load",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .previousReleaseSaveUpgradesOnLoad(helper)),
                    test(
                            "queued_bar_gallery_builds_rows_and_fills_bars",
                            (helper, hooks) ->
                                    RenderGalleryChecks.queuedBarGalleryBuildsRowsAndFillsBars(
                                            helper, hooks.fakePlayers().apply(helper.getLevel()))),
                    test(
                            "queued_storage_gallery_builds_floor_rows_and_completion_totals",
                            (helper, hooks) ->
                                    RenderGalleryChecks
                                            .queuedStorageGalleryBuildsFloorRowsAndCompletionTotals(
                                                    helper,
                                                    hooks.fakePlayers().apply(helper.getLevel()))),
                    test(
                            "queued_storage_gallery_spreads_work_across_ticks",
                            (helper, hooks) ->
                                    RenderGalleryChecks.queuedStorageGallerySpreadsWorkAcrossTicks(
                                            helper, hooks.fakePlayers().apply(helper.getLevel()))),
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
                                            hooks.observeRemoval())),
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
                                                    helper, hooks.observeRemoval())),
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
     * @param name the test's id path, unique across the catalog and each loader's own tests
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
     * @param afterConfigSettles runs a check that saves the native config once that loader's config
     *     file can no longer report an earlier save over it
     * @param automation the automation view of a block entity's item access on that loader
     * @param denyBlockUse refuses block use at a position through that loader's click hook
     * @param fakePlayers the level's fake player on that loader
     * @param logout posts that loader's player-leave event
     * @param observeRemoval observes block removal at a position through that loader's break hook
     * @param vetoPlacement refuses placement at a position through that loader's placement hook
     */
    public record LoaderHooks(
            Loader loader,
            BiConsumer<GameTestHelper, Runnable> afterConfigSettles,
            Function<BlockEntity, GameTestScaffold.Automation> automation,
            InteractionChecks.BlockUseDenial denyBlockUse,
            Function<ServerLevel, ServerPlayer> fakePlayers,
            Consumer<ServerPlayer> logout,
            ProtectionChecks.RemovalObserver observeRemoval,
            ProtectionChecks.PlacementVeto vetoPlacement) {
        /**
         * A fake-player factory that puts the level's fake player in Survival and resets its main
         * hand for each shared check.
         *
         * @param helper the GameTest helper whose level the player belongs to
         * @return a function that puts its argument in the fake player's main hand and returns that
         *     player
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
     * @return each test's id path, in catalog order, mapped to its test function
     */
    public static Map<String, Consumer<GameTestHelper>> testFunctions(LoaderHooks hooks) {
        Map<String, Consumer<GameTestHelper>> functions = new LinkedHashMap<>();
        for (Entry entry : ENTRIES) {
            if (entry.loaders().contains(hooks.loader())) {
                functions.put(entry.name(), helper -> entry.body().accept(helper, hooks));
            }
        }
        return functions;
    }

    /**
     * A test whose check saves the native config, run once {@link LoaderHooks#afterConfigSettles}
     * allows. Its test instance names an environment of its own, so no other test saves the config
     * in the same batch: NeoForge rereads a saved config file on its own thread, and a reread of
     * one check's save can replace values another check has just set.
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
}
