package com.github.crittscott.somestacks.gametest;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Development-only entry point of the Fabric GameTest mod. It registers the {@link GameTestCatalog}
 * tests and Fabric's own into vanilla's test function registry; the test instances that run them
 * are the {@code test_instance} files in this mod's data.
 *
 * <p>Fabric API's {@code @GameTest} would make one annotated method per test, with its timeout
 * restated there; registering the functions directly lets the catalog list each shared test once.
 */
public final class SomeStacksGameTests implements ModInitializer {
    /** Created by Fabric Loader for the {@code main} entrypoint. */
    public SomeStacksGameTests() {}

    @Override
    public void onInitialize() {
        ProtectionGameTests.install();
        Map<String, Consumer<GameTestHelper>> tests =
                new LinkedHashMap<>(GameTestCatalog.testFunctions(FabricGameTestSupport.HOOKS));
        tests.put(
                "adjacent_stack_consults_destination_protection",
                ProtectionGameTests::adjacentStackConsultsDestinationProtection);
        tests.put(
                "automation_actor_uses_version_specific_player",
                ProtectionGameTests::automationActorUsesVersionSpecificPlayer);
        tests.put(
                "bar_growth_answers_to_protection_queries",
                ProtectionGameTests::barGrowthAnswersToProtectionQueries);
        tests.put(
                "empty_main_hand_air_click_ignores_occupied_offhand",
                InteractionGameTests::emptyMainHandAirClickIgnoresOccupiedOffhand);
        tests.put(
                "headroom_rollback_restores_water_and_commit_grows_each_type",
                FabricTransferGameTests::headroomRollbackRestoresWaterAndCommitGrowsEachType);
        tests.put(
                "item_automation_is_available_from_every_side",
                AutomationGameTests::itemAutomationIsAvailableFromEverySide);
        tests.put(
                "native_server_policy_persists_command_lists",
                ConfigurationGameTests::nativeServerPolicyPersistsCommandLists);
        tests.put(
                "placement_and_adjacent_deposits_work_without_claims",
                ProtectionGameTests::placementAndAdjacentDepositsWorkWithoutClaims);
        tests.put(
                "player_placement_consults_destination",
                ProtectionGameTests::playerPlacementConsultsDestination);
        tests.put(
                "policy_reaches_connected_players_only_when_it_changes",
                ConfigurationGameTests::policyReachesConnectedPlayersOnlyWhenItChanges);
        tests.put(
                "positional_extraction_rolls_back_and_commits_movement",
                FabricTransferGameTests::positionalExtractionRollsBackAndCommitsMovement);
        tests.put(
                "protocol_refusal_tells_missing_mod_from_version_mismatch",
                ConfigurationGameTests::protocolRefusalTellsMissingModFromVersionMismatch);
        tests.put(
                "refused_resource_is_turned_away_before_any_position",
                FabricTransferGameTests::refusedResourceIsTurnedAwayBeforeAnyPosition);
        tests.put(
                "repeated_lookups_share_one_run_ledger",
                FabricTransferGameTests::repeatedLookupsShareOneRunLedger);
        tests.put(
                "singles_growth_answers_to_protection_queries",
                ProtectionGameTests::singlesGrowthAnswersToProtectionQueries);
        tests.put(
                "staged_insertion_is_invisible_until_commit",
                FabricTransferGameTests::stagedInsertionIsInvisibleUntilCommit);
        tests.put(
                "staged_support_fills_cells_and_headroom_bottom_up",
                FabricTransferGameTests::stagedSupportFillsCellsAndHeadroomBottomUp);
        tests.put(
                "storage_growth_answers_to_protection_queries",
                ProtectionGameTests::storageGrowthAnswersToProtectionQueries);
        tests.put(
                "storage_slot_replacement_uses_staged_capacity",
                FabricTransferGameTests::storageSlotReplacementUsesStagedCapacity);
        tests.put(
                "storage_util_moves_items_from_chest_into_run",
                FabricTransferGameTests::storageUtilMovesItemsFromChestIntoRun);
        tests.put(
                "transaction_allows_only_one_structural_extraction_position",
                FabricTransferGameTests::transactionAllowsOnlyOneStructuralExtractionPosition);
        tests.put(
                "whole_storage_insert_extract_and_nested_rollback_are_atomic",
                FabricTransferGameTests::wholeStorageInsertExtractAndNestedRollbackAreAtomic);
        tests.forEach((name, function) ->
                Registry.register(
                        BuiltInRegistries.TEST_FUNCTION,
                        Identifier.fromNamespaceAndPath(GameTestCatalog.TEST_MOD_ID, name),
                        function));
    }
}
