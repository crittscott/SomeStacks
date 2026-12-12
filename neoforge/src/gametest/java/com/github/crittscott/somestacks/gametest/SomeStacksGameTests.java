package com.github.crittscott.somestacks.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Consumer;

/**
 * Registers the catalog tests that run on NeoForge, and NeoForge's own GameTests, as test
 * functions. Each test's instance, which sets its timeout and environment, is a datapack file in
 * {@code data/somestacks_gametest/test_instance}: the common GameTest resources hold the catalog's,
 * and NeoForge's own resources hold those of its own tests and of catalog tests listed only for it.
 */
@Mod(SomeStacksGameTests.MOD_ID)
public final class SomeStacksGameTests {
    /** The test mod's id and the namespace of its test functions. */
    public static final String MOD_ID = GameTestCatalog.NAMESPACE;

    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
            DeferredRegister.create(BuiltInRegistries.TEST_FUNCTION, MOD_ID);

    static {
        GameTestCatalog.testFunctions(NeoForgeGameTestSupport.HOOKS)
                .forEach((path, function) -> TEST_FUNCTIONS.register(path, () -> function));
        TEST_FUNCTIONS.register(
                "adjacent_stack_consults_destination_protection",
                () -> ProtectionGameTests::adjacentStackConsultsDestinationProtection);
        TEST_FUNCTIONS.register(
                "automation_growth_names_the_block_placed_against",
                () -> NeoForgeTransferGameTests::automationGrowthNamesTheBlockPlacedAgainst);
        TEST_FUNCTIONS.register(
                "claimed_stack_clicks_skip_the_held_items_use_first_hook",
                () -> UseFirstGameTests::claimedStackClicksSkipTheHeldItemsUseFirstHook);
        TEST_FUNCTIONS.register(
                "config_file_reload_reaches_the_running_server",
                () -> ConfigurationGameTests::configFileReloadReachesTheRunningServer);
        TEST_FUNCTIONS.register(
                "headroom_rollback_restores_water_and_commit_grows_each_type",
                () ->
                        NeoForgeTransferGameTests
                                ::headroomRollbackRestoresWaterAndCommitGrowsEachType);
        TEST_FUNCTIONS.register(
                "item_access_is_available_from_every_side",
                () -> NeoForgeTransferGameTests::itemAccessIsAvailableFromEverySide);
        TEST_FUNCTIONS.register(
                "native_server_policy_persists_command_lists",
                () -> ConfigurationGameTests::nativeServerPolicyPersistsCommandLists);
        TEST_FUNCTIONS.register(
                "place_event_names_the_block_placed_against",
                () -> ProtectionGameTests::placeEventNamesTheBlockPlacedAgainst);
        TEST_FUNCTIONS.register(
                "placement_veto_refuses_offer_before_commit",
                () -> NeoForgeTransferGameTests::placementVetoRefusesOfferBeforeCommit);
        TEST_FUNCTIONS.register(
                "positional_extraction_rolls_back_and_commits_movement",
                () -> NeoForgeTransferGameTests::positionalExtractionRollsBackAndCommitsMovement);
        TEST_FUNCTIONS.register(
                "repeated_lookups_share_one_run_ledger",
                () -> NeoForgeTransferGameTests::repeatedLookupsShareOneRunLedger);
        TEST_FUNCTIONS.register(
                "stack_placement_notifies_neighbors_only_once_accepted",
                () -> ProtectionGameTests::stackPlacementNotifiesNeighborsOnlyOnceAccepted);
        TEST_FUNCTIONS.register(
                "staged_insertion_is_invisible_until_commit",
                () -> NeoForgeTransferGameTests::stagedInsertionIsInvisibleUntilCommit);
        TEST_FUNCTIONS.register(
                "staged_support_fills_cells_and_headroom_bottom_up",
                () -> NeoForgeTransferGameTests::stagedSupportFillsCellsAndHeadroomBottomUp);
        TEST_FUNCTIONS.register(
                "storage_slot_replacement_uses_staged_capacity",
                () -> NeoForgeTransferGameTests::storageSlotReplacementUsesStagedCapacity);
        TEST_FUNCTIONS.register(
                "transaction_allows_only_one_structural_extraction_position",
                () ->
                        NeoForgeTransferGameTests
                                ::transactionAllowsOnlyOneStructuralExtractionPosition);
        TEST_FUNCTIONS.register(
                "vetoed_automation_growth_is_remembered_for_the_tick",
                () -> NeoForgeTransferGameTests::vetoedAutomationGrowthIsRememberedForTheTick);
        TEST_FUNCTIONS.register(
                "whole_storage_insert_extract_and_nested_rollback_are_atomic",
                () ->
                        NeoForgeTransferGameTests
                                ::wholeStorageInsertExtractAndNestedRollbackAreAtomic);
    }

    /**
     * Registers the test functions on the test mod's bus.
     *
     * @param modBus the test mod's event bus
     */
    public SomeStacksGameTests(IEventBus modBus) {
        TEST_FUNCTIONS.register(modBus);
    }
}
