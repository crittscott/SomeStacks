package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;

import java.util.function.Consumer;

/**
 * The development-only GameTest mod's initializer, which registers every GameTest that runs on
 * Fabric as a test function in the {@code somestacks} namespace: the {@link GameTestCatalog} tests,
 * bound to {@link FabricGameTestSupport#HOOKS}, and Fabric's own tests. The test instance of each
 * of Fabric's own tests, which gives its structure, timeout, and environment, is {@code
 * data/somestacks/test_instance/<name>.json} in this source set's resources.
 */
public final class SomeStacksGameTests implements ModInitializer {
    /** Creates the initializer, which Fabric instantiates from the test mod's main entrypoint. */
    public SomeStacksGameTests() {}

    /** Registers the protection hooks the tests listen through, then every test function. */
    @Override
    public void onInitialize() {
        ProtectionGameTests.registerProtectionHooks();
        GameTestCatalog.register(FabricGameTestSupport.HOOKS, SomeStacksGameTests::register);
        register(
                "adjacent_deposits_honor_protection_queries",
                ProtectionGameTests::adjacentDepositsHonorProtectionQueries);
        register(
                "automation_actor_uses_version_specific_player",
                ProtectionGameTests::automationActorUsesVersionSpecificPlayer);
        register(
                "bar_growth_answers_to_protection_queries",
                ProtectionGameTests::barGrowthAnswersToProtectionQueries);
        register(
                "empty_main_hand_air_click_ignores_occupied_offhand",
                InteractionGameTests::emptyMainHandAirClickIgnoresOccupiedOffhand);
        register(
                "headroom_rollback_restores_water_and_commit_grows_each_type",
                FabricTransferGameTests::headroomRollbackRestoresWaterAndCommitGrowsEachType);
        register(
                "list_command_replies_exist_in_language_file",
                ConfigurationChecks::listCommandRepliesExistInLanguageFile);
        register(
                "placement_and_adjacent_deposits_work_without_claims",
                ProtectionGameTests::placementAndAdjacentDepositsWorkWithoutClaims);
        register(
                "player_placement_consults_destination",
                ProtectionGameTests::playerPlacementConsultsDestination);
        register(
                "policy_reaches_connected_players_only_when_it_changes",
                helper ->
                        ConfigurationChecks.policyReachesConnectedPlayersOnlyWhenItChanges(
                                helper, FabricGameTestSupport::join));
        register(
                "positional_extraction_rolls_back_and_commits_movement",
                FabricTransferGameTests::positionalExtractionRollsBackAndCommitsMovement);
        register(
                "protocol_refusal_tells_missing_mod_from_version_mismatch",
                ConfigurationGameTests::protocolRefusalTellsMissingModFromVersionMismatch);
        register(
                "refused_resource_is_turned_away_before_any_position",
                FabricTransferGameTests::refusedResourceIsTurnedAwayBeforeAnyPosition);
        register(
                "repeated_lookups_share_one_run_ledger",
                FabricTransferGameTests::repeatedLookupsShareOneRunLedger);
        register(
                "server_commands_enforce_permissions_and_persist_edits",
                helper ->
                        ConfigurationChecks.serverCommandsEnforcePermissionsAndPersistEdits(
                                helper, FabricGameTestSupport.HOOKS.playerFactory(helper)));
        register(
                "singles_growth_answers_to_protection_queries",
                ProtectionGameTests::singlesGrowthAnswersToProtectionQueries);
        register(
                "staged_insertion_is_invisible_until_commit",
                FabricTransferGameTests::stagedInsertionIsInvisibleUntilCommit);
        register(
                "staged_support_fills_cells_and_headroom_bottom_up",
                FabricTransferGameTests::stagedSupportFillsCellsAndHeadroomBottomUp);
        register(
                "storage_growth_answers_to_protection_queries",
                ProtectionGameTests::storageGrowthAnswersToProtectionQueries);
        register(
                "storage_slot_replacement_uses_staged_capacity",
                FabricTransferGameTests::storageSlotReplacementUsesStagedCapacity);
        register(
                "storage_util_moves_items_from_chest_into_run",
                FabricTransferGameTests::storageUtilMovesItemsFromChestIntoRun);
        register(
                "toml_server_policy_persists_command_lists",
                ConfigurationGameTests::tomlServerPolicyPersistsCommandLists);
        register(
                "transaction_allows_only_one_structural_extraction_position",
                FabricTransferGameTests::transactionAllowsOnlyOneStructuralExtractionPosition);
        register(
                "whole_storage_insert_extract_and_nested_rollback_are_atomic",
                FabricTransferGameTests::wholeStorageInsertExtractAndNestedRollbackAreAtomic);
    }

    /** Registers {@code test} as the test function {@code somestacks:<name>}. */
    private static void register(String name, Consumer<GameTestHelper> test) {
        Registry.register(
                BuiltInRegistries.TEST_FUNCTION,
                Identifier.fromNamespaceAndPath(SomeStacksCommon.MODID, name),
                test);
    }
}
