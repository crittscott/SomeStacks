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
 * The Fabric GameTest mod's initializer: registers every Some Stacks test that runs on Fabric as a
 * vanilla test function named {@code somestacks_gametest:<name>}, the {@link GameTestCatalog}
 * entries bound to {@link FabricGameTestSupport#hooks} beside Fabric's own tests, and installs the
 * Fabric listeners and Common Protection API provider those tests answer through.
 *
 * <p>Registration is direct rather than through Fabric API's {@code @GameTest} entrypoint, which
 * registers one function per annotated method and offers no way to register the catalog's tests.
 */
public final class SomeStacksGameTests implements ModInitializer {
    /**
     * Creates the initializer that Fabric Loader instantiates from the test mod's {@code main}
     * entrypoint.
     */
    public SomeStacksGameTests() {}

    @Override
    public void onInitialize() {
        ProtectionGameTests.registerListeners();
        Map<String, Consumer<GameTestHelper>> functions =
                new LinkedHashMap<>(GameTestCatalog.testFunctions(FabricGameTestSupport.hooks()));
        functions.putAll(ownTests());
        functions.forEach((name, function) ->
                Registry.register(
                        BuiltInRegistries.TEST_FUNCTION,
                        Identifier.fromNamespaceAndPath(GameTestCatalog.NAMESPACE, name),
                        function));
    }

    /** Fabric's own tests, which drive Fabric's own API, by test name. */
    private static Map<String, Consumer<GameTestHelper>> ownTests() {
        Map<String, Consumer<GameTestHelper>> tests = new LinkedHashMap<>();
        tests.put(
                "server_policy_persists_command_lists",
                ConfigurationGameTests::serverPolicyPersistsCommandLists);
        tests.put(
                "protocol_refusal_tells_missing_mod_from_version_mismatch",
                ConfigurationGameTests::protocolRefusalTellsMissingModFromVersionMismatch);
        tests.put(
                "staged_insertion_is_invisible_until_commit",
                FabricTransferGameTests::stagedInsertionIsInvisibleUntilCommit);
        tests.put(
                "whole_storage_insert_extract_and_nested_rollback_are_atomic",
                FabricTransferGameTests::wholeStorageInsertExtractAndNestedRollbackAreAtomic);
        tests.put(
                "storage_util_moves_items_from_chest_into_run",
                FabricTransferGameTests::storageUtilMovesItemsFromChestIntoRun);
        tests.put(
                "transaction_allows_only_one_structural_extraction_position",
                FabricTransferGameTests::transactionAllowsOnlyOneStructuralExtractionPosition);
        tests.put(
                "repeated_lookups_share_one_run_ledger",
                FabricTransferGameTests::repeatedLookupsShareOneRunLedger);
        tests.put(
                "headroom_rollback_restores_water_and_commit_grows_each_type",
                FabricTransferGameTests::headroomRollbackRestoresWaterAndCommitGrowsEachType);
        tests.put(
                "staged_support_fills_cells_and_headroom_bottom_up",
                FabricTransferGameTests::stagedSupportFillsCellsAndHeadroomBottomUp);
        tests.put(
                "positional_extraction_rolls_back_and_commits_movement",
                FabricTransferGameTests::positionalExtractionRollsBackAndCommitsMovement);
        tests.put(
                "storage_slot_replacement_uses_staged_capacity",
                FabricTransferGameTests::storageSlotReplacementUsesStagedCapacity);
        tests.put(
                "refused_resource_is_turned_away_before_any_position",
                FabricTransferGameTests::refusedResourceIsTurnedAwayBeforeAnyPosition);
        tests.put(
                "empty_main_hand_air_click_ignores_occupied_offhand",
                InteractionGameTests::emptyMainHandAirClickIgnoresOccupiedOffhand);
        tests.put(
                "automation_growth_consults_protection_without_synthetic_click",
                ProtectionGameTests::automationGrowthConsultsProtectionWithoutSyntheticClick);
        tests.put(
                "automation_actor_uses_version_specific_player",
                ProtectionGameTests::automationActorUsesVersionSpecificPlayer);
        tests.put(
                "destination_consultation_runs_before_placement",
                ProtectionGameTests::destinationConsultationRunsBeforePlacement);
        tests.put(
                "adjacent_deposits_honor_protection_queries",
                ProtectionGameTests::adjacentDepositsHonorProtectionQueries);
        tests.put(
                "placement_and_adjacent_deposits_work_without_claims",
                ProtectionGameTests::placementAndAdjacentDepositsWorkWithoutClaims);
        tests.put(
                "allowed_adjacent_deposit_uses_protection_query",
                ProtectionGameTests::allowedAdjacentDepositUsesProtectionQuery);
        return tests;
    }
}
