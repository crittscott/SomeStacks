package com.github.crittscott.somestacks.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Consumer;

/** Development-only test functions; datapack test instances supply their structure and timing. */
@Mod(SomeStacksGameTests.MOD_ID)
public final class SomeStacksGameTests {
    /** The mod id of the development-only GameTest mod. */
    public static final String MOD_ID = "somestacks_gametest";

    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
            DeferredRegister.create(BuiltInRegistries.TEST_FUNCTION, "somestacks");

    static {
        TEST_FUNCTIONS.register(
                "protectiongametests/adventure_extraction_keeps_empty_block",
                () -> ProtectionGameTests::adventureExtractionKeepsEmptyBlock);
        TEST_FUNCTIONS.register(
                "protectiongametests/placement_replaces_clicked_vegetation",
                () -> ProtectionGameTests::placementReplacesClickedVegetation);
        TEST_FUNCTIONS.register(
                "barcolumngametests/contents_drop_with_block_drops_disabled",
                () -> BarColumnGameTests::contentsDropWithBlockDropsDisabled);
        TEST_FUNCTIONS.register(
                "storagepilegametests/storage_disk_migration_preserves_over_cap_contents",
                () -> StoragePileGameTests::storageDiskMigrationPreservesOverCapContents);
        TEST_FUNCTIONS.register(
                "storagepilegametests/storage_cap_applies_to_players_automation_and_settlement",
                () -> StoragePileGameTests::storageCapAppliesToPlayersAutomationAndSettlement);
        TEST_FUNCTIONS.register(
                "barcolumngametests/validity_and_bottom_grounding_are_enforced",
                () -> BarColumnGameTests::validityAndBottomGroundingAreEnforced);
        TEST_FUNCTIONS.register(
                "barcolumngametests/bricks_are_bar_items_but_brick_blocks_are_not",
                () -> BarColumnGameTests::bricksAreBarItemsButBrickBlocksAreNot);
        TEST_FUNCTIONS.register(
                "barcolumngametests/upper_bar_requires_overlapping_support",
                () -> BarColumnGameTests::upperBarRequiresOverlappingSupport);
        TEST_FUNCTIONS.register(
                "barcolumngametests/player_extraction_drops_unsupported_bars",
                () -> BarColumnGameTests::playerExtractionDropsUnsupportedBars);
        TEST_FUNCTIONS.register(
                "barcolumngametests/supported_neighbor_survives_player_extraction",
                () -> BarColumnGameTests::supportedNeighborSurvivesPlayerExtraction);
        TEST_FUNCTIONS.register(
                "barcolumngametests/differently_oriented_seam_uses_footprint_overlap",
                () -> BarColumnGameTests::differentlyOrientedSeamUsesFootprintOverlap);
        TEST_FUNCTIONS.register(
                "barcolumngametests/deposit_trace_stops_at_last_empty_before_occupied_bar",
                () -> BarColumnGameTests::depositTraceStopsAtLastEmptyBeforeOccupiedBar);
        TEST_FUNCTIONS.register(
                "barcolumngametests/automation_backfills_without_dropping",
                () -> BarColumnGameTests::automationBackfillsWithoutDropping);
        TEST_FUNCTIONS.register(
                "barcolumngametests/capability_insertion_answers_for_the_position_it_is_given",
                () -> BarColumnGameTests::capabilityInsertionAnswersForThePositionItIsGiven);
        TEST_FUNCTIONS.register(
                "barcolumngametests/backfill_keeps_a_bar_it_would_no_longer_accept",
                () -> BarColumnGameTests::backfillKeepsABarItWouldNoLongerAccept);
        TEST_FUNCTIONS.register(
                "barcolumngametests/capability_simulation_does_not_mutate_extraction",
                () -> BarColumnGameTests::capabilitySimulationDoesNotMutateExtraction);
        TEST_FUNCTIONS.register(
                "barcolumngametests/breaking_lower_block_collapses_dependent_upper_block",
                () -> BarColumnGameTests::breakingLowerBlockCollapsesDependentUpperBlock);
        TEST_FUNCTIONS.register(
                "barcolumngametests/breaking_full_column_consolidates_drops",
                () -> BarColumnGameTests::breakingFullColumnConsolidatesDrops);
        TEST_FUNCTIONS.register(
                "barcolumngametests/player_cascade_consolidates_across_blocks",
                () -> BarColumnGameTests::playerCascadeConsolidatesAcrossBlocks);
        TEST_FUNCTIONS.register(
                "barcolumngametests/collapse_does_not_merge_different_components",
                () -> BarColumnGameTests::collapseDoesNotMergeDifferentComponents);
        TEST_FUNCTIONS.register(
                "protectiongametests/refused_removal_still_lets_the_bars_above_come_down",
                () -> ProtectionGameTests::refusedRemovalStillLetsTheBarsAboveComeDown);
        TEST_FUNCTIONS.register(
                "automationandpersistencegametests/item_capability_is_available_from_every_side",
                () -> AutomationAndPersistenceGameTests::itemCapabilityIsAvailableFromEverySide);
        TEST_FUNCTIONS.register(
                "automationandpersistencegametests/storage_disk_save_round_trips_items_rotation_and_permanence",
                () ->
                        AutomationAndPersistenceGameTests
                                ::storageDiskSaveRoundTripsItemsRotationAndPermanence);
        TEST_FUNCTIONS.register(
                "automationandpersistencegametests/singles_disk_save_round_trips_items_and_both_rotations",
                () ->
                        AutomationAndPersistenceGameTests
                                ::singlesDiskSaveRoundTripsItemsAndBothRotations);
        TEST_FUNCTIONS.register(
                "automationandpersistencegametests/bar_disk_save_round_trips_items",
                () -> AutomationAndPersistenceGameTests::barDiskSaveRoundTripsItems);
        TEST_FUNCTIONS.register(
                "automationandpersistencegametests/update_tags_carry_render_state_and_omit_server_only_data",
                () ->
                        AutomationAndPersistenceGameTests
                                ::updateTagsCarryRenderStateAndOmitServerOnlyData);
        TEST_FUNCTIONS.register(
                "automationandpersistencegametests/unreadable_saved_items_are_kept_aside_on_disk",
                () -> AutomationAndPersistenceGameTests::unreadableSavedItemsAreKeptAsideOnDisk);
        TEST_FUNCTIONS.register(
                "automationandpersistencegametests/set_aside_items_recover_into_free_slots",
                () -> AutomationAndPersistenceGameTests::setAsideItemsRecoverIntoFreeSlots);
        TEST_FUNCTIONS.register(
                "automationandpersistencegametests/previous_release_save_upgrades_on_load",
                () -> AutomationAndPersistenceGameTests::previousReleaseSaveUpgradesOnLoad);
        TEST_FUNCTIONS.register(
                "automationandpersistencegametests/structure_rotation_transforms_rotatable_stack_facing",
                () ->
                        AutomationAndPersistenceGameTests
                                ::structureRotationTransformsRotatableStackFacing);
        TEST_FUNCTIONS.register(
                "automationandpersistencegametests/cached_shapes_invalidate_when_contents_change",
                () -> AutomationAndPersistenceGameTests::cachedShapesInvalidateWhenContentsChange);
        TEST_FUNCTIONS.register(
                "automationandpersistencegametests/reentrant_structural_edit_is_refused",
                () -> AutomationAndPersistenceGameTests::reentrantStructuralEditIsRefused);
        TEST_FUNCTIONS.register(
                "automationandpersistencegametests/client_inventory_updates_reject_malformed_data_atomically",
                () ->
                        AutomationAndPersistenceGameTests
                                ::clientInventoryUpdatesRejectMalformedDataAtomically);
        TEST_FUNCTIONS.register(
                "automationandpersistencegametests/client_singles_updates_validate_rotation_before_inventory",
                () ->
                        AutomationAndPersistenceGameTests
                                ::clientSinglesUpdatesValidateRotationBeforeInventory);
        TEST_FUNCTIONS.register(
                "configurationgametests/override_json_round_trips_valid_fields_and_skips_malformed_ones",
                () ->
                        ConfigurationGameTests
                                ::overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes);
        TEST_FUNCTIONS.register(
                "configurationgametests/override_json_uses_inclusive_bounds",
                () -> ConfigurationGameTests::overrideJsonUsesInclusiveBounds);
        TEST_FUNCTIONS.register(
                "configurationgametests/server_commands_enforce_permissions_and_persist_edits",
                () -> ConfigurationGameTests::serverCommandsEnforcePermissionsAndPersistEdits);
        TEST_FUNCTIONS.register(
                "configurationgametests/ingot_tag_controls_bar_and_singles_admission",
                () -> ConfigurationGameTests::ingotTagControlsBarAndSinglesAdmission);
        TEST_FUNCTIONS.register(
                "configurationgametests/native_server_policy_persists_command_lists",
                () -> ConfigurationGameTests::nativeServerPolicyPersistsCommandLists);
        TEST_FUNCTIONS.register(
                "interactiongametests/malformed_gesture_state_fails_during_decoding",
                () -> InteractionGameTests::malformedGestureStateFailsDuringDecoding);
        TEST_FUNCTIONS.register(
                "interactiongametests/gesture_state_tracks_mode_and_modifier",
                () -> InteractionGameTests::gestureStateTracksModeAndModifier);
        TEST_FUNCTIONS.register(
                "interactiongametests/interaction_reads_only_the_main_hand",
                () -> InteractionGameTests::interactionReadsOnlyTheMainHand);
        TEST_FUNCTIONS.register(
                "interactiongametests/rotation_validates_held_item_and_block_type",
                () -> InteractionGameTests::rotationValidatesHeldItemAndBlockType);
        TEST_FUNCTIONS.register(
                "interactiongametests/vanilla_interaction_reaches_deposit_extract_and_placement",
                () -> InteractionGameTests::vanillaInteractionReachesDepositExtractAndPlacement);
        TEST_FUNCTIONS.register(
                "interactiongametests/item_rotation_targets_only_an_occupied_cell",
                () -> InteractionGameTests::itemRotationTargetsOnlyAnOccupiedCell);
        TEST_FUNCTIONS.register(
                "interactiongametests/player_mutation_emits_block_change",
                () -> InteractionGameTests::playerMutationEmitsBlockChange);
        TEST_FUNCTIONS.register(
                "interactiongametests/extraction_refuses_incompatible_or_full_hands",
                () -> InteractionGameTests::extractionRefusesIncompatibleOrFullHands);
        TEST_FUNCTIONS.register(
                "interactiongametests/full_top_face_places_the_selected_stack_type",
                () -> InteractionGameTests::fullTopFacePlacesTheSelectedStackType);
        TEST_FUNCTIONS.register(
                "interactiongametests/every_stack_type_blocks_pistons",
                () -> InteractionGameTests::everyStackTypeBlocksPistons);
        TEST_FUNCTIONS.register(
                "interactiongametests/extraction_events_follow_block_survival",
                () -> InteractionGameTests::extractionEventsFollowBlockSurvival);
        TEST_FUNCTIONS.register(
                "interactiongametests/config_snapshots_round_trip_and_publish_atomically",
                () -> InteractionGameTests::configSnapshotsRoundTripAndPublishAtomically);
        TEST_FUNCTIONS.register(
                "interactiongametests/config_decoder_rejects_malformed_counts_and_namespaces",
                () -> InteractionGameTests::configDecoderRejectsMalformedCountsAndNamespaces);
        TEST_FUNCTIONS.register(
                "interactiongametests/block_rules_respect_precedence_and_hands",
                () -> InteractionGameTests::blockRulesRespectPrecedenceAndHands);
        TEST_FUNCTIONS.register(
                "interactiongametests/air_rules_and_disabled_mode_cycling",
                () -> InteractionGameTests::airRulesAndDisabledModeCycling);
        TEST_FUNCTIONS.register(
                "interactiongametests/gesture_sync_sends_changes_and_resets",
                () -> InteractionGameTests::gestureSyncSendsChangesAndResets);
        TEST_FUNCTIONS.register(
                "protectiongametests/automation_uses_shared_identity",
                () -> ProtectionGameTests::automationUsesSharedIdentity);
        TEST_FUNCTIONS.register(
                "protectiongametests/checked_placement_places_in_bounds_and_rejects_outside_build_height",
                () ->
                        ProtectionGameTests
                                ::checkedPlacementPlacesInBoundsAndRejectsOutsideBuildHeight);
        TEST_FUNCTIONS.register(
                "protectiongametests/checked_placement_rejects_an_obstructing_entity",
                () -> ProtectionGameTests::checkedPlacementRejectsAnObstructingEntity);
        TEST_FUNCTIONS.register(
                "protectiongametests/creative_deposit_fills_the_stack_without_spending_the_hand",
                () -> ProtectionGameTests::creativeDepositFillsTheStackWithoutSpendingTheHand);
        TEST_FUNCTIONS.register(
                "protectiongametests/player_placement_and_growth_award_placed_block",
                () -> ProtectionGameTests::playerPlacementAndGrowthAwardPlacedBlock);
        TEST_FUNCTIONS.register(
                "protectiongametests/settle_keeps_an_empty_top_block_whose_removal_is_refused",
                () -> ProtectionGameTests::settleKeepsAnEmptyTopBlockWhoseRemovalIsRefused);
        TEST_FUNCTIONS.register(
                "protectiongametests/player_extraction_uses_player_for_cleanup",
                () -> ProtectionGameTests::playerExtractionUsesPlayerForCleanup);
        TEST_FUNCTIONS.register(
                "protectiongametests/player_storage_settlement_uses_player_for_cleanup",
                () -> ProtectionGameTests::playerStorageSettlementUsesPlayerForCleanup);
        TEST_FUNCTIONS.register(
                "protectiongametests/placement_into_water_keeps_the_water",
                () -> ProtectionGameTests::placementIntoWaterKeepsTheWater);
        TEST_FUNCTIONS.register(
                "protectiongametests/adjacent_stack_consults_destination_protection",
                () -> ProtectionGameTests::adjacentStackConsultsDestinationProtection);
        TEST_FUNCTIONS.register(
                "protectiongametests/adjacent_deposits_fill_grounded_cells",
                () -> ProtectionGameTests::adjacentDepositsFillGroundedCells);
        TEST_FUNCTIONS.register(
                "protectiongametests/placement_publication_answers_to_veto",
                () -> ProtectionGameTests::placementPublicationAnswersToVeto);
        TEST_FUNCTIONS.register(
                "protectiongametests/player_bar_extraction_uses_player_for_cleanup",
                () -> ProtectionGameTests::playerBarExtractionUsesPlayerForCleanup);
        TEST_FUNCTIONS.register(
                "protectiongametests/mixed_storage_settlement_uses_automation_for_cleanup",
                () -> ProtectionGameTests::mixedStorageSettlementUsesAutomationForCleanup);
        TEST_FUNCTIONS.register(
                "protectiongametests/storage_growth_answers_to_protection_in_simulation_and_commit",
                () -> ProtectionGameTests::storageGrowthAnswersToProtectionInSimulationAndCommit);
        TEST_FUNCTIONS.register(
                "protectiongametests/singles_growth_answers_to_protection_in_simulation_and_commit",
                () -> ProtectionGameTests::singlesGrowthAnswersToProtectionInSimulationAndCommit);
        TEST_FUNCTIONS.register(
                "protectiongametests/bar_growth_answers_to_protection_in_simulation_and_commit",
                () -> ProtectionGameTests::barGrowthAnswersToProtectionInSimulationAndCommit);
        TEST_FUNCTIONS.register(
                "protectiongametests/storage_growth_rejects_an_obstructing_entity_in_simulation_and_commit",
                () ->
                        ProtectionGameTests
                                ::storageGrowthRejectsAnObstructingEntityInSimulationAndCommit);
        TEST_FUNCTIONS.register(
                "protectiongametests/singles_growth_rejects_an_obstructing_entity_in_simulation_and_commit",
                () ->
                        ProtectionGameTests
                                ::singlesGrowthRejectsAnObstructingEntityInSimulationAndCommit);
        TEST_FUNCTIONS.register(
                "protectiongametests/bar_growth_rejects_an_obstructing_entity_in_simulation_and_commit",
                () ->
                        ProtectionGameTests
                                ::barGrowthRejectsAnObstructingEntityInSimulationAndCommit);
        TEST_FUNCTIONS.register(
                "protectiongametests/denied_cleanup_emits_only_block_change",
                () -> ProtectionGameTests::deniedCleanupEmitsOnlyBlockChange);
        TEST_FUNCTIONS.register(
                "rendergallerygametests/queued_storage_gallery_builds_floor_rows_and_completion_totals",
                () ->
                        RenderGalleryGameTests
                                ::queuedStorageGalleryBuildsFloorRowsAndCompletionTotals);
        TEST_FUNCTIONS.register(
                "rendergallerygametests/queued_storage_gallery_spreads_work_across_ticks",
                () -> RenderGalleryGameTests::queuedStorageGallerySpreadsWorkAcrossTicks);
        TEST_FUNCTIONS.register(
                "rendergallerygametests/queued_bar_gallery_builds_rows_and_fills_bars",
                () -> RenderGalleryGameTests::queuedBarGalleryBuildsRowsAndFillsBars);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/standalone_bottom_is_grounded_and_floating_cell_is_rejected",
                () -> SinglesColumnGameTests::standaloneBottomIsGroundedAndFloatingCellIsRejected);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/upper_cell_uses_the_cell_immediately_below",
                () -> SinglesColumnGameTests::upperCellUsesTheCellImmediatelyBelow);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/differently_rotated_blocks_share_visual_seam_columns",
                () -> SinglesColumnGameTests::differentlyRotatedBlocksShareVisualSeamColumns);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/extraction_shifts_one_column_and_carries_item_rotation",
                () -> SinglesColumnGameTests::extractionShiftsOneColumnAndCarriesItemRotation);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/shift_keeps_an_item_it_would_no_longer_accept",
                () -> SinglesColumnGameTests::shiftKeepsAnItemItWouldNoLongerAccept);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/draw_down_keeps_an_item_it_would_no_longer_accept",
                () -> SinglesColumnGameTests::drawDownKeepsAnItemItWouldNoLongerAccept);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/extraction_preserves_an_existing_gap",
                () -> SinglesColumnGameTests::extractionPreservesAnExistingGap);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/extraction_draws_across_differently_rotated_block_boundary",
                () -> SinglesColumnGameTests::extractionDrawsAcrossDifferentlyRotatedBlockBoundary);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/capability_insertion_answers_for_the_cell_it_is_given",
                () -> SinglesColumnGameTests::capabilityInsertionAnswersForTheCellItIsGiven);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/capability_walk_fills_the_column_from_the_bottom",
                () -> SinglesColumnGameTests::capabilityWalkFillsTheColumnFromTheBottom);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/capability_extraction_uses_the_player_gravity_path",
                () -> SinglesColumnGameTests::capabilityExtractionUsesThePlayerGravityPath);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/deposit_trace_stops_at_last_empty_before_occupied_cell",
                () -> SinglesColumnGameTests::depositTraceStopsAtLastEmptyBeforeOccupiedCell);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/deposit_trace_uses_farthest_cell_when_nothing_is_occupied",
                () -> SinglesColumnGameTests::depositTraceUsesFarthestCellWhenNothingIsOccupied);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/breaking_middle_block_drops_its_contents_without_closing_the_gap",
                () ->
                        SinglesColumnGameTests
                                ::breakingMiddleBlockDropsItsContentsWithoutClosingTheGap);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/comparator_reserves_zero_for_an_empty_column",
                () -> SinglesColumnGameTests::comparatorReservesZeroForAnEmptyColumn);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/comparator_reads_the_whole_column_from_every_block",
                () -> SinglesColumnGameTests::comparatorReadsTheWholeColumnFromEveryBlock);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/comparator_follows_a_column_losing_a_block",
                () -> SinglesColumnGameTests::comparatorFollowsAColumnLosingABlock);
        TEST_FUNCTIONS.register(
                "storagepilegametests/deposit_fills_compatible_partial_before_empty_slot",
                () -> StoragePileGameTests::depositFillsCompatiblePartialBeforeEmptySlot);
        TEST_FUNCTIONS.register(
                "storagepilegametests/full_pile_grows_by_one_block",
                () -> StoragePileGameTests::fullPileGrowsByOneBlock);
        TEST_FUNCTIONS.register(
                "storagepilegametests/capability_insertion_answers_for_the_slot_it_is_given",
                () -> StoragePileGameTests::capabilityInsertionAnswersForTheSlotItIsGiven);
        TEST_FUNCTIONS.register(
                "storagepilegametests/obstruction_prevents_growth_and_simulation_reports_no_room",
                () -> StoragePileGameTests::obstructionPreventsGrowthAndSimulationReportsNoRoom);
        TEST_FUNCTIONS.register(
                "storagepilegametests/settle_consolidates_exact_identity_and_packs_down",
                () -> StoragePileGameTests::settleConsolidatesExactIdentityAndPacksDown);
        TEST_FUNCTIONS.register(
                "storagepilegametests/extraction_settles_on_scheduled_block_tick",
                () -> StoragePileGameTests::extractionSettlesOnScheduledBlockTick);
        TEST_FUNCTIONS.register(
                "storagepilegametests/empty_temporary_pile_disappears_but_permanent_pile_remains",
                () -> StoragePileGameTests::emptyTemporaryPileDisappearsButPermanentPileRemains);
        TEST_FUNCTIONS.register(
                "storagepilegametests/capability_from_every_block_addresses_the_same_pile",
                () -> StoragePileGameTests::capabilityFromEveryBlockAddressesTheSamePile);
        TEST_FUNCTIONS.register(
                "storagepilegametests/comparator_reads_the_whole_pile_from_every_block",
                () -> StoragePileGameTests::comparatorReadsTheWholePileFromEveryBlock);
        TEST_FUNCTIONS.register(
                "storagepilegametests/ordinary_placement_below_permanent_pile_repairs_derived_state",
                () -> StoragePileGameTests::ordinaryPlacementBelowPermanentPileRepairsDerivedState);
        TEST_FUNCTIONS.register(
                "storagepilegametests/breaking_middle_block_drops_its_contents_and_splits_the_pile",
                () -> StoragePileGameTests::breakingMiddleBlockDropsItsContentsAndSplitsThePile);
        TEST_FUNCTIONS.register(
                "storagepilegametests/comparator_reserves_zero_for_an_empty_pile",
                () -> StoragePileGameTests::comparatorReservesZeroForAnEmptyPile);
        TEST_FUNCTIONS.register(
                "storagepilegametests/comparator_contribution_loads_and_tracks_mutations",
                () -> StoragePileGameTests::comparatorContributionLoadsAndTracksMutations);
        TEST_FUNCTIONS.register(
                "neoforgetransfergametests/staged_insertion_is_invisible_until_commit",
                () -> NeoForgeTransferGameTests::stagedInsertionIsInvisibleUntilCommit);
        TEST_FUNCTIONS.register(
                "neoforgetransfergametests/whole_storage_insert_extract_and_nested_rollback_are_atomic",
                () ->
                        NeoForgeTransferGameTests
                                ::wholeStorageInsertExtractAndNestedRollbackAreAtomic);
        TEST_FUNCTIONS.register(
                "neoforgetransfergametests/transaction_allows_only_one_structural_extraction_position",
                () ->
                        NeoForgeTransferGameTests
                                ::transactionAllowsOnlyOneStructuralExtractionPosition);
        TEST_FUNCTIONS.register(
                "neoforgetransfergametests/repeated_lookups_share_one_run_ledger",
                () -> NeoForgeTransferGameTests::repeatedLookupsShareOneRunLedger);
        TEST_FUNCTIONS.register(
                "neoforgetransfergametests/headroom_rollback_restores_water_and_commit_grows_each_type",
                () ->
                        NeoForgeTransferGameTests
                                ::headroomRollbackRestoresWaterAndCommitGrowsEachType);
        TEST_FUNCTIONS.register(
                "neoforgetransfergametests/staged_support_fills_cells_and_headroom_bottom_up",
                () -> NeoForgeTransferGameTests::stagedSupportFillsCellsAndHeadroomBottomUp);
        TEST_FUNCTIONS.register(
                "neoforgetransfergametests/positional_extraction_rolls_back_and_commits_movement",
                () -> NeoForgeTransferGameTests::positionalExtractionRollsBackAndCommitsMovement);
        TEST_FUNCTIONS.register(
                "neoforgetransfergametests/automation_growth_names_the_block_placed_against",
                () -> NeoForgeTransferGameTests::automationGrowthNamesTheBlockPlacedAgainst);
        TEST_FUNCTIONS.register(
                "neoforgetransfergametests/placement_veto_refuses_offer_before_commit",
                () -> NeoForgeTransferGameTests::placementVetoRefusesOfferBeforeCommit);
        TEST_FUNCTIONS.register(
                "neoforgetransfergametests/storage_slot_replacement_uses_staged_capacity",
                () -> NeoForgeTransferGameTests::storageSlotReplacementUsesStagedCapacity);
        TEST_FUNCTIONS.register(
                "automationandpersistencegametests/released_bar_format_loads",
                () -> AutomationAndPersistenceGameTests::releasedBarFormatLoads);
        TEST_FUNCTIONS.register(
                "automationandpersistencegametests/released_singles_format_loads",
                () -> AutomationAndPersistenceGameTests::releasedSinglesFormatLoads);
        TEST_FUNCTIONS.register(
                "automationandpersistencegametests/update_tag_omits_container_contents_and_book_pages",
                () ->
                        AutomationAndPersistenceGameTests
                                ::updateTagOmitsContainerContentsAndBookPages);
        TEST_FUNCTIONS.register(
                "configurationgametests/command_help_and_namespace_limits",
                () -> ConfigurationGameTests::commandHelpAndNamespaceLimits);
        TEST_FUNCTIONS.register(
                "configurationgametests/toml_policy_parses_round_trips_and_migrates",
                () -> ConfigurationGameTests::tomlPolicyParsesRoundTripsAndMigrates);
        TEST_FUNCTIONS.register(
                "interactiongametests/adventure_placement_and_growth_share_the_build_check",
                () -> InteractionGameTests::adventurePlacementAndGrowthShareTheBuildCheck);
        TEST_FUNCTIONS.register(
                "interactiongametests/bar_gesture_deposit_refuses_non_ingots",
                () -> InteractionGameTests::barGestureDepositRefusesNonIngots);
        TEST_FUNCTIONS.register(
                "interactiongametests/denied_items_refuse_deposits_and_only_mod_denial_stops_automation",
                () ->
                        InteractionGameTests
                                ::deniedItemsRefuseDepositsAndOnlyModDenialStopsAutomation);
        TEST_FUNCTIONS.register(
                "interactiongametests/disabled_types_refuse_new_blocks_but_keep_existing_ones",
                () -> InteractionGameTests::disabledTypesRefuseNewBlocksButKeepExistingOnes);
        TEST_FUNCTIONS.register(
                "interactiongametests/maximum_height_refuses_growth_and_hides_headroom",
                () -> InteractionGameTests::maximumHeightRefusesGrowthAndHidesHeadroom);
        TEST_FUNCTIONS.register(
                "interactiongametests/top_face_modified_clicks_are_consumed",
                () -> InteractionGameTests::topFaceModifiedClicksAreConsumed);
        TEST_FUNCTIONS.register(
                "protectiongametests/block_use_denial_freezes_stack_gestures",
                () -> ProtectionGameTests::blockUseDenialFreezesStackGestures);
        TEST_FUNCTIONS.register(
                "protectiongametests/breaking_a_stack_charges_its_cleanup_to_the_breaker",
                () -> ProtectionGameTests::breakingAStackChargesItsCleanupToTheBreaker);
        TEST_FUNCTIONS.register(
                "storagepilegametests/settle_writes_only_changed_cells_with_fresh_stacks",
                () -> StoragePileGameTests::settleWritesOnlyChangedCellsWithFreshStacks);
        TEST_FUNCTIONS.register(
                "storagepilegametests/stored_light_is_per_occupied_slot_and_capped",
                () -> StoragePileGameTests::storedLightIsPerOccupiedSlotAndCapped);
        TEST_FUNCTIONS.register(
                "configurationgametests/unreadable_policy_reload_keeps_active_policy",
                () -> ConfigurationGameTests::unreadablePolicyReloadKeepsActivePolicy);
        TEST_FUNCTIONS.register(
                "interactiongametests/logout_resets_gesture_state_and_sound_pacing",
                () -> InteractionGameTests::logoutResetsGestureStateAndSoundPacing);
        TEST_FUNCTIONS.register(
                "interactiongametests/permanence_requires_an_empty_hand",
                () -> InteractionGameTests::permanenceRequiresAnEmptyHand);
        TEST_FUNCTIONS.register(
                "protectiongametests/adventure_mode_refuses_rotation_and_permanence_but_not_deposit_or_extraction",
                () ->
                        ProtectionGameTests
                                ::adventureModeRefusesRotationAndPermanenceButNotDepositOrExtraction);
        TEST_FUNCTIONS.register(
                "protectiongametests/stack_placement_notifies_neighbors_only_once_accepted",
                () -> ProtectionGameTests::stackPlacementNotifiesNeighborsOnlyOnceAccepted);
        TEST_FUNCTIONS.register(
                "renderdatagametests/bar_mapping_files_parse_tints_and_keep_good_entries",
                () -> RenderDataGameTests::barMappingFilesParseTintsAndKeepGoodEntries);
        TEST_FUNCTIONS.register(
                "renderdatagametests/user_override_beats_pack_override_until_reset",
                () -> RenderDataGameTests::userOverrideBeatsPackOverrideUntilReset);
        TEST_FUNCTIONS.register(
                "rendergallerygametests/namespace_selection_ignores_case_and_reports_skips",
                () -> RenderGalleryGameTests::namespaceSelectionIgnoresCaseAndReportsSkips);
        TEST_FUNCTIONS.register(
                "storagepilegametests/comparator_follows_a_content_change",
                () -> StoragePileGameTests::comparatorFollowsAContentChange);
        TEST_FUNCTIONS.register(
                "storagepilegametests/vetoed_automation_growth_is_remembered_for_the_tick",
                () -> StoragePileGameTests::vetoedAutomationGrowthIsRememberedForTheTick);
        TEST_FUNCTIONS.register(
                "usefirstgametests/claimed_stack_clicks_skip_the_held_items_use_first_hook",
                () -> UseFirstGameTests::claimedStackClicksSkipTheHeldItemsUseFirstHook);
        TEST_FUNCTIONS.register(
                "configurationgametests/policy_reaches_connected_players_only_when_it_changes",
                () -> ConfigurationGameTests::policyReachesConnectedPlayersOnlyWhenItChanges);
        TEST_FUNCTIONS.register(
                "configurationgametests/list_command_replies_exist_in_language_file",
                () -> ConfigurationGameTests::listCommandRepliesExistInLanguageFile);
        TEST_FUNCTIONS.register(
                "configurationgametests/gallery_messages_exist_in_language_file",
                () -> ConfigurationGameTests::galleryMessagesExistInLanguageFile);
        TEST_FUNCTIONS.register(
                "configurationgametests/config_file_reload_reaches_connected_players",
                () -> ConfigurationGameTests::configFileReloadReachesConnectedPlayers);
        TEST_FUNCTIONS.register(
                "interactiongametests/claimed_air_cycle_spends_no_held_item",
                () -> InteractionGameTests::claimedAirCycleSpendsNoHeldItem);
        TEST_FUNCTIONS.register(
                "interactiongametests/stack_actions_play_their_types_sounds",
                () -> InteractionGameTests::stackActionsPlayTheirTypesSounds);
        TEST_FUNCTIONS.register(
                "interactiongametests/sneaking_permanence_toggle_ignores_the_off_hand",
                () -> InteractionGameTests::sneakingPermanenceToggleIgnoresTheOffHand);
        TEST_FUNCTIONS.register(
                "protectiongametests/player_placement_and_growth_answer_to_loader_veto",
                () -> ProtectionGameTests::playerPlacementAndGrowthAnswerToLoaderVeto);
        TEST_FUNCTIONS.register(
                "protectiongametests/place_event_names_the_block_placed_against",
                () -> ProtectionGameTests::placeEventNamesTheBlockPlacedAgainst);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/deposit_down_through_an_upper_block_fills_its_bottom_cell",
                () -> SinglesColumnGameTests::depositDownThroughAnUpperBlockFillsItsBottomCell);
        TEST_FUNCTIONS.register(
                "singlescolumngametests/comparator_follows_joined_columns",
                () -> SinglesColumnGameTests::comparatorFollowsJoinedColumns);
    }

    /**
     * Registers the test functions when the loader constructs the GameTest mod.
     *
     * @param modBus the GameTest mod's event bus
     */
    public SomeStacksGameTests(IEventBus modBus) {
        TEST_FUNCTIONS.register(modBus);
    }
}
