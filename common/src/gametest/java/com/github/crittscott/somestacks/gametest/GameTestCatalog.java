package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.ServerConfig;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.nio.file.Path;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import javax.annotation.Nullable;

/**
 * Every GameTest whose scenario is the same on each loader it runs on, listed once with its name,
 * the loaders it runs on, and its call into the shared check. Each loader registers its own entries
 * through {@link #testFunctions} as vanilla test functions named {@code
 * somestacks_gametest:<name>}, supplying the {@link LoaderHooks} that reach its own events, fake
 * player, and automation API. A test whose scenario needs more of a loader than those hooks stays
 * in that loader's own GameTest classes and is registered there beside these.
 *
 * <p>A test's structure, timeout, and environment are vanilla test-instance data with the same id,
 * under {@code data/somestacks_gametest/test_instance}: in common for a test every loader registers
 * with the same instance, and in the loader's own resources otherwise. {@link
 * #everyTestFunctionHasATestInstance} fails when a registered test has no instance, which would
 * otherwise leave it silently unrun.
 */
public final class GameTestCatalog {
    /**
     * The namespace of every Some Stacks test function and test instance: the GameTest mod's id.
     */
    public static final String NAMESPACE = "somestacks_gametest";

    private static final List<Entry> ENTRIES =
            List.of(
                    withPlayer(
                            "adjacent_deposits_fill_grounded_cells",
                            ProtectionChecks::adjacentDepositsFillGroundedCells),
                    // Forge and NeoForge consult a neighbor deposit's destination through their
                    // block-use event, whose cancellation and two use denials this drives. Fabric
                    // consults its Common Protection API provider instead, which Fabric's own
                    // protection tests drive.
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
                    withPlayer(
                            "adventure_extraction_keeps_empty_block",
                            ProtectionChecks::adventureExtractionKeepsEmptyBlock),
                    withPlayer(
                            "adventure_mode_refuses_rotation_and_permanence_but_not_deposit_or_extraction",
                            ProtectionChecks
                                    ::adventureModeRefusesRotationAndPermanenceButNotDepositOrExtraction),
                    check(
                            "adventure_placement_and_growth_share_the_build_check",
                            InteractionChecks::adventurePlacementAndGrowthShareTheBuildCheck),
                    withPlayer(
                            "air_rules_and_disabled_mode_cycling",
                            ClientGestureChecks::airRulesAndDisabledModeCycling),
                    withAutomation(
                            "automation_backfills_without_dropping",
                            AutomationChecks::barAutomationBackfillsWithoutDropping),
                    test(
                            "automation_is_available_from_every_side",
                            (helper, hooks) ->
                                    AutomationAndPersistenceChecks
                                            .automationIsAvailableFromEverySide(
                                                    helper, hooks.automationPresent())),
                    check(
                            "automation_uses_shared_identity",
                            ProtectionChecks::automationUsesSharedIdentity),
                    withAutomation(
                            "backfill_keeps_a_bar_it_would_no_longer_accept",
                            AutomationChecks::barBackfillKeepsAStoredItemNoLongerAccepted),
                    check(
                            "bar_disk_save_round_trips_items",
                            AutomationAndPersistenceChecks::barDiskSaveRoundTripsItems),
                    withPlayer(
                            "bar_gesture_deposit_refuses_non_ingots",
                            InteractionChecks::barGestureDepositRefusesNonIngots),
                    withAutomation(
                            "bar_growth_answers_to_protection_in_simulation_and_commit",
                            ProtectionChecks::barGrowthAnswersToProtectionInSimulationAndCommit),
                    withAutomation(
                            "bar_growth_rejects_an_obstructing_entity_in_simulation_and_commit",
                            ProtectionChecks
                                    ::barGrowthRejectsAnObstructingEntityInSimulationAndCommit),
                    withAutomation(
                            "bar_insertion_answers_for_the_position_it_is_given",
                            AutomationChecks::barInsertionAnswersForThePositionItIsGiven),
                    check(
                            "bar_mapping_files_parse_tints_and_keep_good_entries",
                            RenderDataChecks::barMappingFilesParseTintsAndKeepGoodEntries),
                    withAutomation(
                            "bar_simulation_does_not_mutate_extraction",
                            AutomationChecks::barSimulationDoesNotMutateExtraction),
                    withPlayer(
                            "block_rules_respect_precedence_and_hands",
                            ClientGestureChecks::blockRulesRespectPrecedenceAndHands),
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
                    check(
                            "breaking_full_column_consolidates_drops",
                            BarColumnChecks::breakingFullColumnConsolidatesDrops),
                    check(
                            "breaking_lower_block_collapses_dependent_upper_block",
                            BarColumnChecks::breakingLowerBlockCollapsesDependentUpperBlock),
                    check(
                            "breaking_middle_block_drops_its_contents_and_splits_the_pile",
                            StoragePileChecks::breakingMiddleBlockDropsItsContentsAndSplitsThePile),
                    check(
                            "breaking_middle_block_drops_its_contents_without_closing_the_gap",
                            SinglesColumnChecks
                                    ::breakingMiddleBlockDropsItsContentsWithoutClosingTheGap),
                    check(
                            "bricks_are_bar_items_but_brick_blocks_are_not",
                            BarColumnChecks::bricksAreBarItemsButBrickBlocksAreNot),
                    withPlayer(
                            "cached_shapes_invalidate_when_contents_change",
                            AutomationAndPersistenceChecks
                                    ::cachedShapesInvalidateWhenContentsChange),
                    withPlayer(
                            "checked_placement_places_in_bounds_and_rejects_outside_build_height",
                            ProtectionChecks
                                    ::checkedPlacementPlacesInBoundsAndRejectsOutsideBuildHeight),
                    withPlayer(
                            "checked_placement_rejects_an_obstructing_entity",
                            ProtectionChecks::checkedPlacementRejectsAnObstructingEntity),
                    // Only Forge and NeoForge consume a claimed air click on the server, in their
                    // server item-click event, because their client still sends the item use its
                    // listener canceled. Fabric registers no server consumer of the claim.
                    withPlayer(
                                    "claimed_air_cycle_spends_no_held_item",
                                    InteractionChecks::claimedAirCycleSpendsNoHeldItem)
                            .onlyOn(Loader.FORGE, Loader.NEOFORGE),
                    // Fabric has no use-first hook on items, so there is no probe item to register.
                    test(
                                    "claimed_stack_clicks_skip_the_held_items_use_first_hook",
                                    (helper, hooks) ->
                                            UseFirstChecks
                                                    .claimedStackClicksSkipTheHeldItemsUseFirstHook(
                                                            helper,
                                                            hooks.playerFactory(helper),
                                                            hooks.requireForgeFamily()
                                                                    .useFirstProbe()))
                            .onlyOn(Loader.FORGE, Loader.NEOFORGE),
                    check(
                            "client_inventory_updates_reject_malformed_data_atomically",
                            SynchronizationChecks
                                    ::clientInventoryUpdatesRejectMalformedDataAtomically),
                    check(
                            "client_singles_updates_validate_rotation_before_inventory",
                            SynchronizationChecks
                                    ::clientSinglesUpdatesValidateRotationBeforeInventory),
                    withPlayer(
                            "collapse_does_not_merge_different_components",
                            BarColumnChecks::collapseDoesNotMergeDifferentComponents),
                    check(
                            "command_help_and_namespace_limits",
                            PolicyParityChecks::commandHelpAndNamespaceLimits),
                    check(
                            "comparator_contribution_loads_and_tracks_mutations",
                            StoragePileChecks::comparatorContributionLoadsAndTracksMutations),
                    check(
                            "comparator_follows_a_column_losing_a_block",
                            SinglesColumnChecks::comparatorFollowsAColumnLosingABlock),
                    check(
                            "comparator_follows_a_content_change",
                            StoragePileChecks::comparatorFollowsAContentChange),
                    check(
                            "comparator_follows_joined_columns",
                            SinglesColumnChecks::comparatorFollowsJoinedColumns),
                    check(
                            "comparator_reads_the_whole_column_from_every_block",
                            SinglesColumnChecks::comparatorReadsTheWholeColumnFromEveryBlock),
                    check(
                            "comparator_reads_the_whole_pile_from_every_block",
                            StoragePileChecks::comparatorReadsTheWholePileFromEveryBlock),
                    check(
                            "comparator_reserves_zero_for_an_empty_column",
                            SinglesColumnChecks::comparatorReservesZeroForAnEmptyColumn),
                    check(
                            "comparator_reserves_zero_for_an_empty_pile",
                            StoragePileChecks::comparatorReservesZeroForAnEmptyPile),
                    check(
                            "config_decoder_rejects_malformed_counts_and_namespaces",
                            SynchronizationChecks
                                    ::configDecoderRejectsMalformedCountsAndNamespaces),
                    // Fabric has no native config system and so no loader reload event; its policy
                    // file is reread only by /ss reload, which other tests cover.
                    test(
                                    "config_file_reload_reaches_connected_players",
                                    (helper, hooks) -> {
                                        ForgeFamilyHooks family = hooks.requireForgeFamily();
                                        ConfigurationChecks.configFileReloadReachesConnectedPlayers(
                                                helper,
                                                family.nativeConfig(),
                                                family.postNativeConfigReload(),
                                                family.postForeignConfigReload());
                                    })
                            .onlyOn(Loader.FORGE, Loader.NEOFORGE),
                    check(
                            "config_snapshots_round_trip_and_publish_atomically",
                            SynchronizationChecks::configSnapshotsRoundTripAndPublishAtomically),
                    check(
                            "contents_drop_with_block_drops_disabled",
                            BarColumnChecks::contentsDropWithBlockDropsDisabled),
                    withPlayer(
                            "creative_deposit_fills_the_stack_without_spending_the_hand",
                            ProtectionChecks::creativeDepositFillsTheStackWithoutSpendingTheHand),
                    test(
                            "denied_cleanup_emits_only_block_change",
                            (helper, hooks) ->
                                    InteractionChecks.deniedCleanupEmitsOnlyBlockChange(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.protection().observeRemoval())),
                    withAutomation(
                            "denied_items_refuse_deposits_and_only_mod_denial_stops_automation",
                            InteractionChecks
                                    ::deniedItemsRefuseDepositsAndOnlyModDenialStopsAutomation),
                    withPlayer(
                            "deposit_down_through_an_upper_block_fills_its_bottom_cell",
                            SinglesColumnChecks::depositDownThroughAnUpperBlockFillsItsBottomCell),
                    check(
                            "deposit_fills_compatible_partial_before_empty_slot",
                            StoragePileChecks::depositFillsCompatiblePartialBeforeEmptySlot),
                    check(
                            "deposit_trace_stops_at_last_empty_before_occupied_bar",
                            BarColumnChecks::depositTraceStopsAtLastEmptyBeforeOccupiedBar),
                    check(
                            "deposit_trace_stops_at_last_empty_before_occupied_cell",
                            SinglesColumnChecks::depositTraceStopsAtLastEmptyBeforeOccupiedCell),
                    check(
                            "deposit_trace_uses_farthest_cell_when_nothing_is_occupied",
                            SinglesColumnChecks::depositTraceUsesFarthestCellWhenNothingIsOccupied),
                    check(
                            "differently_oriented_seam_uses_footprint_overlap",
                            BarColumnChecks::differentlyOrientedSeamUsesFootprintOverlap),
                    check(
                            "differently_rotated_blocks_share_visual_seam_columns",
                            SinglesColumnChecks::differentlyRotatedBlocksShareVisualSeamColumns),
                    withAutomation(
                            "disabled_types_refuse_new_blocks_but_keep_existing_ones",
                            InteractionChecks::disabledTypesRefuseNewBlocksButKeepExistingOnes),
                    withPlayer(
                            "draw_down_keeps_an_item_it_would_no_longer_accept",
                            SinglesColumnChecks::drawDownKeepsAnItemItWouldNoLongerAccept),
                    check(
                            "empty_temporary_pile_disappears_but_permanent_pile_remains",
                            StoragePileChecks::emptyTemporaryPileDisappearsButPermanentPileRemains),
                    check(
                            "every_stack_type_blocks_pistons",
                            InteractionChecks::everyStackTypeBlocksPistons),
                    check(
                            "every_test_function_has_a_test_instance",
                            GameTestCatalog::everyTestFunctionHasATestInstance),
                    withPlayer(
                            "extraction_draws_across_differently_rotated_block_boundary",
                            SinglesColumnChecks
                                    ::extractionDrawsAcrossDifferentlyRotatedBlockBoundary),
                    withPlayer(
                            "extraction_events_follow_block_survival",
                            InteractionChecks::extractionEventsFollowBlockSurvival),
                    withPlayer(
                            "extraction_preserves_an_existing_gap",
                            SinglesColumnChecks::extractionPreservesAnExistingGap),
                    withPlayer(
                            "extraction_refuses_incompatible_or_full_hands",
                            InteractionChecks::extractionRefusesIncompatibleOrFullHands),
                    withPlayer(
                            "extraction_settles_on_scheduled_block_tick",
                            StoragePileChecks::extractionSettlesOnScheduledBlockTick),
                    withPlayer(
                            "extraction_shifts_one_column_and_carries_item_rotation",
                            SinglesColumnChecks::extractionShiftsOneColumnAndCarriesItemRotation),
                    withPlayer(
                            "full_pile_grows_by_one_block",
                            StoragePileChecks::fullPileGrowsByOneBlock),
                    withPlayer(
                            "full_top_face_places_the_selected_stack_type",
                            InteractionChecks::fullTopFacePlacesTheSelectedStackType),
                    check(
                            "gallery_messages_exist_in_language_file",
                            RenderGalleryChecks::galleryMessagesExistInLanguageFile),
                    withPlayer(
                            "gesture_state_tracks_mode_and_modifier",
                            InteractionChecks::gestureStateTracksModeAndModifier),
                    check(
                            "gesture_sync_sends_changes_and_resets",
                            ClientGestureChecks::gestureSyncSendsChangesAndResets),
                    check(
                            "ingot_tag_controls_bar_and_singles_admission",
                            ConfigurationChecks::ingotTagControlsBarAndSinglesAdmission),
                    withPlayer(
                            "interaction_reads_only_the_main_hand",
                            InteractionChecks::interactionReadsOnlyTheMainHand),
                    withPlayer(
                            "item_rotation_targets_only_an_occupied_cell",
                            InteractionChecks::itemRotationTargetsOnlyAnOccupiedCell),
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
                    check(
                            "malformed_gesture_state_fails_during_decoding",
                            InteractionChecks::malformedGestureStateFailsDuringDecoding),
                    withAutomation(
                            "maximum_height_refuses_growth_and_hides_headroom",
                            InteractionChecks::maximumHeightRefusesGrowthAndHidesHeadroom),
                    test(
                            "mixed_storage_settlement_uses_automation_for_cleanup",
                            (helper, hooks) ->
                                    ProtectionChecks.mixedStorageSettlementUsesAutomationForCleanup(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.automation(),
                                            hooks.protection().observeRemoval())),
                    check(
                            "namespace_selection_ignores_case_and_reports_skips",
                            RenderGalleryChecks::namespaceSelectionIgnoresCaseAndReportsSkips),
                    withAutomation(
                            "obstruction_prevents_growth_and_simulation_reports_no_room",
                            AutomationChecks
                                    ::storageObstructionPreventsGrowthAndSimulationReportsNoRoom),
                    check(
                            "ordinary_placement_below_permanent_pile_repairs_derived_state",
                            StoragePileChecks
                                    ::ordinaryPlacementBelowPermanentPileRepairsDerivedState),
                    check(
                            "override_json_round_trips_valid_fields_and_skips_malformed_ones",
                            ConfigurationChecks
                                    ::overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes),
                    check(
                            "override_json_uses_inclusive_bounds",
                            ConfigurationChecks::overrideJsonUsesInclusiveBounds),
                    withPlayer(
                            "permanence_requires_an_empty_hand",
                            InteractionChecks::permanenceRequiresAnEmptyHand),
                    // Fabric has no place event; its placement asks the Common Protection API,
                    // whose placement query names no block placed against.
                    test(
                                    "place_event_names_the_block_placed_against",
                                    (helper, hooks) ->
                                            ProtectionChecks.placeEventNamesTheBlockPlacedAgainst(
                                                    helper,
                                                    hooks.playerFactory(helper),
                                                    hooks.requireForgeFamily().observePlacement()))
                            .onlyOn(Loader.FORGE, Loader.NEOFORGE),
                    withPlayer(
                            "placement_into_water_keeps_the_water",
                            ProtectionChecks::placementIntoWaterKeepsTheWater),
                    test(
                            "placement_publication_answers_to_veto",
                            (helper, hooks) ->
                                    ProtectionChecks.placementPublicationAnswersToVeto(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.protection().vetoPlacement())),
                    withPlayer(
                            "placement_replaces_clicked_vegetation",
                            ProtectionChecks::placementReplacesClickedVegetation),
                    test(
                            "player_bar_extraction_uses_player_for_cleanup",
                            (helper, hooks) ->
                                    ProtectionChecks.playerBarExtractionUsesPlayerForCleanup(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.protection().observeRemoval())),
                    withPlayer(
                            "player_cascade_consolidates_across_blocks",
                            BarColumnChecks::playerCascadeConsolidatesAcrossBlocks),
                    withPlayer(
                            "player_extraction_drops_unsupported_bars",
                            BarColumnChecks::playerExtractionDropsUnsupportedBars),
                    test(
                            "player_extraction_uses_player_for_cleanup",
                            (helper, hooks) ->
                                    ProtectionChecks.playerExtractionUsesPlayerForCleanup(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.protection().observeRemoval())),
                    withPlayer(
                            "player_mutation_emits_block_change",
                            InteractionChecks::playerMutationEmitsBlockChange),
                    test(
                            "player_placement_and_growth_answer_to_loader_veto",
                            (helper, hooks) ->
                                    ProtectionChecks.playerPlacementAndGrowthAnswerToLoaderVeto(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.protection().vetoPlacement())),
                    test(
                            "player_placement_and_growth_award_placed_block",
                            (helper, hooks) ->
                                    ProtectionChecks.playerPlacementAndGrowthAwardPlacedBlock(
                                            helper,
                                            GameTestScaffold.advancementPlayerFactory(helper))),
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
                    check(
                            "previous_release_save_upgrades_on_load",
                            AutomationAndPersistenceChecks::previousReleaseSaveUpgradesOnLoad),
                    test(
                            "queued_bar_gallery_builds_rows_and_fills_bars",
                            (helper, hooks) ->
                                    RenderGalleryChecks.queuedBarGalleryBuildsRowsAndFillsBars(
                                            helper,
                                            hooks.survivalPlayers().apply(helper.getLevel()))),
                    test(
                            "queued_storage_gallery_builds_floor_rows_and_completion_totals",
                            (helper, hooks) ->
                                    RenderGalleryChecks
                                            .queuedStorageGalleryBuildsFloorRowsAndCompletionTotals(
                                                    helper,
                                                    hooks.survivalPlayers()
                                                            .apply(helper.getLevel()))),
                    test(
                            "queued_storage_gallery_spreads_work_across_ticks",
                            (helper, hooks) ->
                                    RenderGalleryChecks.queuedStorageGallerySpreadsWorkAcrossTicks(
                                            helper,
                                            hooks.survivalPlayers().apply(helper.getLevel()))),
                    withAutomation(
                            "reentrant_structural_edit_is_refused",
                            AutomationChecks::reentrantStructuralEditIsRefused),
                    test(
                            "refused_removal_still_lets_the_bars_above_come_down",
                            (helper, hooks) ->
                                    ProtectionChecks.refusedRemovalStillLetsTheBarsAboveComeDown(
                                            helper,
                                            hooks.playerFactory(helper),
                                            hooks.protection().observeRemoval())),
                    check(
                            "released_bar_format_loads",
                            AutomationAndPersistenceChecks::releasedBarFormatLoads),
                    check(
                            "released_singles_format_loads",
                            AutomationAndPersistenceChecks::releasedSinglesFormatLoads),
                    withPlayer(
                            "rotation_validates_held_item_and_block_type",
                            InteractionChecks::rotationValidatesHeldItemAndBlockType),
                    savingNativeConfig(
                            "server_commands_enforce_permissions_and_persist_edits",
                            (helper, hooks) ->
                                    ConfigurationChecks
                                            .serverCommandsEnforcePermissionsAndPersistEdits(
                                                    helper, hooks.playerFactory(helper))),
                    // Fabric has no native config system; its own test of the same name drives
                    // the policy file Fabric keeps instead.
                    savingNativeConfig(
                                    "server_policy_persists_command_lists",
                                    (helper, hooks) -> {
                                        ForgeFamilyHooks family = hooks.requireForgeFamily();
                                        ConfigurationChecks.nativeConfigPersistsCommandLists(
                                                helper,
                                                family.nativeConfig(),
                                                family.nativeConfigFile()
                                                        .apply(helper.getLevel().getServer()));
                                    })
                            .onlyOn(Loader.FORGE, Loader.NEOFORGE),
                    check(
                            "set_aside_items_recover_into_free_slots",
                            AutomationAndPersistenceChecks::setAsideItemsRecoverIntoFreeSlots),
                    check(
                            "settle_consolidates_exact_identity_and_packs_down",
                            StoragePileChecks::settleConsolidatesExactIdentityAndPacksDown),
                    test(
                            "settle_keeps_an_empty_top_block_whose_removal_is_refused",
                            (helper, hooks) ->
                                    ProtectionChecks
                                            .settleKeepsAnEmptyTopBlockWhoseRemovalIsRefused(
                                                    helper, hooks.protection().observeRemoval())),
                    check(
                            "settle_writes_only_changed_cells_with_fresh_stacks",
                            StoragePileChecks::settleWritesOnlyChangedCellsWithFreshStacks),
                    withPlayer(
                            "shift_keeps_an_item_it_would_no_longer_accept",
                            SinglesColumnChecks::shiftKeepsAnItemItWouldNoLongerAccept),
                    check(
                            "singles_disk_save_round_trips_items_and_both_rotations",
                            AutomationAndPersistenceChecks
                                    ::singlesDiskSaveRoundTripsItemsAndBothRotations),
                    withAutomation(
                            "singles_extraction_uses_the_player_gravity_path",
                            AutomationChecks::singlesExtractionUsesThePlayerGravityPath),
                    withAutomation(
                            "singles_growth_answers_to_protection_in_simulation_and_commit",
                            ProtectionChecks
                                    ::singlesGrowthAnswersToProtectionInSimulationAndCommit),
                    withAutomation(
                            "singles_growth_rejects_an_obstructing_entity_in_simulation_and_commit",
                            ProtectionChecks
                                    ::singlesGrowthRejectsAnObstructingEntityInSimulationAndCommit),
                    withAutomation(
                            "singles_insertion_answers_for_the_cell_it_is_given",
                            AutomationChecks::singlesInsertionAnswersForTheCellItIsGiven),
                    withAutomation(
                            "singles_walk_fills_from_the_bottom",
                            AutomationChecks::singlesWalkFillsFromTheBottom),
                    withPlayer(
                            "sneaking_permanence_toggle_ignores_the_off_hand",
                            InteractionChecks::sneakingPermanenceToggleIgnoresTheOffHand),
                    withPlayer(
                            "stack_actions_play_their_types_sounds",
                            InteractionChecks::stackActionsPlayTheirTypesSounds),
                    // Forge and NeoForge post a place event that can refuse a placement already set
                    // in the level, and a neighbor-notification event this counts. Fabric has
                    // neither: its placement asks the Common Protection API before anything is set.
                    test(
                                    "stack_placement_notifies_neighbors_only_once_accepted",
                                    (helper, hooks) -> {
                                        ForgeFamilyHooks family = hooks.requireForgeFamily();
                                        ProtectionChecks
                                                .stackPlacementNotifiesNeighborsOnlyOnceAccepted(
                                                        helper,
                                                        hooks.playerFactory(helper),
                                                        family.observePlacement(),
                                                        family.observeNeighbors(),
                                                        family.snapshotsIdle());
                                    })
                            .onlyOn(Loader.FORGE, Loader.NEOFORGE),
                    check(
                            "standalone_bottom_is_grounded_and_floating_cell_is_rejected",
                            SinglesColumnChecks
                                    ::standaloneBottomIsGroundedAndFloatingCellIsRejected),
                    withAutomation(
                            "storage_cap_applies_to_players_automation_and_settlement",
                            StoragePileChecks::storageCapAppliesToPlayersAutomationAndSettlement),
                    check(
                            "storage_disk_migration_preserves_over_cap_contents",
                            StoragePileChecks::storageDiskMigrationPreservesOverCapContents),
                    check(
                            "storage_disk_save_round_trips_items_rotation_and_permanence",
                            AutomationAndPersistenceChecks
                                    ::storageDiskSaveRoundTripsItemsRotationAndPermanence),
                    withAutomation(
                            "storage_from_every_block_addresses_the_same_pile",
                            AutomationChecks::storageFromEveryBlockAddressesTheSamePile),
                    withAutomation(
                            "storage_growth_answers_to_protection_in_simulation_and_commit",
                            ProtectionChecks
                                    ::storageGrowthAnswersToProtectionInSimulationAndCommit),
                    withAutomation(
                            "storage_growth_rejects_an_obstructing_entity_in_simulation_and_commit",
                            ProtectionChecks
                                    ::storageGrowthRejectsAnObstructingEntityInSimulationAndCommit),
                    withAutomation(
                            "storage_insertion_answers_for_the_slot_it_is_given",
                            AutomationChecks::storageInsertionAnswersForTheSlotItIsGiven),
                    check(
                            "stored_light_is_per_occupied_slot_and_capped",
                            StoragePileChecks::storedLightIsPerOccupiedSlotAndCapped),
                    check(
                            "structure_rotation_transforms_rotatable_stack_facing",
                            AutomationAndPersistenceChecks
                                    ::structureRotationTransformsRotatableStackFacing),
                    withPlayer(
                            "supported_neighbor_survives_player_extraction",
                            BarColumnChecks::supportedNeighborSurvivesPlayerExtraction),
                    check(
                            "toml_policy_parses_round_trips_and_migrates",
                            TomlPolicyChecks::tomlPolicyParsesRoundTripsAndMigrates),
                    withPlayer(
                            "top_face_modified_clicks_are_consumed",
                            ClientGestureChecks::topFaceModifiedClicksAreConsumed),
                    check(
                            "unreadable_policy_reload_keeps_active_policy",
                            PolicyParityChecks::unreadablePolicyReloadKeepsActivePolicy),
                    check(
                            "unreadable_saved_items_are_kept_aside_on_disk",
                            AutomationAndPersistenceChecks::unreadableSavedItemsAreKeptAsideOnDisk),
                    check(
                            "update_tag_omits_container_contents_and_book_pages",
                            AutomationAndPersistenceChecks
                                    ::updateTagOmitsContainerContentsAndBookPages),
                    check(
                            "update_tags_carry_render_state_and_omit_server_only_data",
                            AutomationAndPersistenceChecks
                                    ::updateTagsCarryRenderStateAndOmitServerOnlyData),
                    check(
                            "upper_bar_requires_overlapping_support",
                            BarColumnChecks::upperBarRequiresOverlappingSupport),
                    check(
                            "upper_cell_uses_the_cell_immediately_below",
                            SinglesColumnChecks::upperCellUsesTheCellImmediatelyBelow),
                    check(
                            "user_override_beats_pack_override_until_reset",
                            RenderDataChecks::userOverrideBeatsPackOverrideUntilReset),
                    check(
                            "validity_and_bottom_grounding_are_enforced",
                            BarColumnChecks::validityAndBottomGroundingAreEnforced),
                    withPlayer(
                            "vanilla_interaction_reaches_deposit_extract_and_placement",
                            InteractionChecks::vanillaInteractionReachesDepositExtractAndPlacement),
                    // Forge and NeoForge can refuse automation growth through their place event
                    // alone, a refusal the pile must remember. Fabric has no place event; its
                    // growth asks the Common Protection API before placing anything.
                    test(
                                    "vetoed_automation_growth_is_remembered_for_the_tick",
                                    (helper, hooks) -> {
                                        ForgeFamilyHooks family = hooks.requireForgeFamily();
                                        AutomationChecks
                                                .vetoedAutomationGrowthIsRememberedForTheTick(
                                                        helper,
                                                        hooks.automation(),
                                                        family.observePlacement(),
                                                        family.simulationFiresPlaceEvent());
                                    })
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
     * @param name the test's name, the path of its test function and test instance ids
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
     * What a catalog test reaches only on Forge and NeoForge, which Fabric has no counterpart for:
     * their block-use, place, and neighbor-notification events, the block snapshot capture they add
     * to the level, their native server config and its reload event, and their item use-first hook.
     *
     * @param nativeConfig the loader's native server config backend, whose file the reload events
     *     report
     * @param nativeConfigFile the TOML file that loader manages for {@code nativeConfig} on a
     *     server
     * @param observeNeighbors listens to that loader's neighbor-notification event
     * @param observePlacement listens to that loader's place event, and cancels it where the
     *     listener answers false
     * @param postForeignConfigReload hands {@code nativeConfig}'s listener that loader's config
     *     reload event for a config the loader tracks that is not the mod's server config
     * @param postNativeConfigReload hands {@code nativeConfig}'s listener that loader's config
     *     reload event for the mod's server config
     * @param probeBlockUse listens to that loader's block-use event
     * @param simulationFiresPlaceEvent whether a simulated automation insertion that grows a pile
     *     fires that loader's place event, as a transaction that places tentatively does, rather
     *     than placing nothing until the commit
     * @param snapshotsIdle whether a level has no block snapshot capture under way or left over
     * @param useFirstProbe the loader's registered item whose use-first hook calls {@link
     *     UseFirstChecks#recordUseFirst}
     */
    public record ForgeFamilyHooks(
            ServerConfig.Backend nativeConfig,
            Function<MinecraftServer, Path> nativeConfigFile,
            ProtectionChecks.NeighborObserver observeNeighbors,
            ProtectionChecks.PlacementObserver observePlacement,
            Runnable postForeignConfigReload,
            Runnable postNativeConfigReload,
            ProtectionChecks.BlockUseProbe probeBlockUse,
            boolean simulationFiresPlaceEvent,
            Predicate<ServerLevel> snapshotsIdle,
            Item useFirstProbe) {}

    /**
     * What a catalog test reaches through the loader it runs on.
     *
     * @param loader the loader these hooks belong to
     * @param afterConfigSettles runs a check that saves the native config once that loader's config
     *     file watcher can no longer report an earlier save over it
     * @param automation the automation view of a block entity's item access on that loader
     * @param automationPresent whether that loader exposes a block entity's item access from a
     *     side, or from no particular side
     * @param forgeFamily the hooks only Forge and NeoForge have; null on Fabric
     * @param join posts that loader's player-join event
     * @param logout posts that loader's player-leave event
     * @param protection the loader's hooks a protection mod uses
     * @param survivalPlayers the level's fake player on that loader, set to spend items as in
     *     Survival
     */
    public record LoaderHooks(
            Loader loader,
            BiConsumer<GameTestHelper, Runnable> afterConfigSettles,
            Function<BlockEntity, GameTestScaffold.Automation> automation,
            AutomationAndPersistenceChecks.AutomationPresence automationPresent,
            @Nullable ForgeFamilyHooks forgeFamily,
            Consumer<ServerPlayer> join,
            Consumer<ServerPlayer> logout,
            ProtectionHooks protection,
            Function<ServerLevel, ServerPlayer> survivalPlayers) {
        /**
         * A fake-player factory that resets the main hand for each shared check.
         *
         * @param helper the GameTest helper whose level the player belongs to
         * @return a function that puts its argument in the level's Survival fake player's main hand
         *     and returns that player
         */
        public Function<ItemStack, ServerPlayer> playerFactory(GameTestHelper helper) {
            ServerLevel level = helper.getLevel();
            return mainHand -> {
                ServerPlayer player = survivalPlayers.apply(level);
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

    /** A test whose check needs only the GameTest helper. */
    private static Entry check(String name, Consumer<GameTestHelper> check) {
        return test(name, (helper, hooks) -> check.accept(helper));
    }

    /**
     * No in-game form: guards the GameTest registration itself. Every Some Stacks test function the
     * running loader registered has a test instance with the same id, and every Some Stacks test
     * instance names a registered function; a function without an instance would never run, and the
     * GameTest server reports nothing for it.
     *
     * @param helper the GameTest helper running this check
     */
    private static void everyTestFunctionHasATestInstance(GameTestHelper helper) {
        Set<String> functions = paths(BuiltInRegistries.TEST_FUNCTION.keySet());
        Set<String> instances =
                paths(
                        helper.getLevel()
                                .registryAccess()
                                .lookupOrThrow(Registries.TEST_INSTANCE)
                                .keySet());
        Set<String> withoutInstance = new TreeSet<>(functions);
        withoutInstance.removeAll(instances);
        Set<String> withoutFunction = new TreeSet<>(instances);
        withoutFunction.removeAll(functions);
        GameTestScaffold.check(
                withoutInstance.isEmpty(),
                "Test functions without an instance: " + withoutInstance);
        GameTestScaffold.check(
                withoutFunction.isEmpty(), "Test instances without a function: " + withoutFunction);
        helper.succeed();
    }

    private static Set<String> paths(Collection<Identifier> ids) {
        Set<String> paths = new TreeSet<>();
        for (Identifier id : ids) {
            if (id.getNamespace().equals(NAMESPACE)) {
                paths.add(id.getPath());
            }
        }
        return paths;
    }

    /**
     * A test whose check saves the native config, run only once {@link
     * LoaderHooks#afterConfigSettles} says the loader's config file watcher can no longer report an
     * earlier save over it.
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
     * The catalog tests that run on {@code hooks}' loader, each bound to those hooks.
     *
     * @param hooks the running loader's hooks
     * @return each such test's name, the path of its test function id, mapped to its function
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

    /** A test whose check drives the running loader's automation view. */
    private static Entry withAutomation(
            String name,
            BiConsumer<GameTestHelper, Function<BlockEntity, GameTestScaffold.Automation>> check) {
        return test(name, (helper, hooks) -> check.accept(helper, hooks.automation()));
    }

    /** A test whose check acts through the running loader's Survival fake player. */
    private static Entry withPlayer(
            String name, BiConsumer<GameTestHelper, Function<ItemStack, ServerPlayer>> check) {
        return test(name, (helper, hooks) -> check.accept(helper, hooks.playerFactory(helper)));
    }
}
