package com.github.crittscott.somestacks.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Development-only mod of NeoForge's GameTests. It registers the {@link GameTestCatalog} tests and
 * NeoForge's own into vanilla's test function registry; the test instances that run them are the
 * {@code test_instance} files in this mod's data, those in common shared with Fabric.
 */
@Mod(SomeStacksGameTests.MOD_ID)
public final class SomeStacksGameTests {
    /** The test mod's id, under which NeoForge loads this development-only mod. */
    public static final String MOD_ID = GameTestCatalog.TEST_MOD_ID;

    /**
     * Mod constructor NeoForge calls on loading the test mod; registers the test functions.
     *
     * @param modBus the test mod's event bus
     */
    public SomeStacksGameTests(IEventBus modBus) {
        DeferredRegister<Consumer<GameTestHelper>> functions =
                DeferredRegister.create(BuiltInRegistries.TEST_FUNCTION, MOD_ID);
        Map<String, Consumer<GameTestHelper>> tests =
                new LinkedHashMap<>(GameTestCatalog.testFunctions(NeoForgeGameTestSupport.HOOKS));
        tests.put(
                "adjacent_stack_consults_destination_protection",
                ProtectionGameTests::adjacentStackConsultsDestinationProtection);
        tests.put(
                "automation_growth_names_the_block_placed_against",
                NeoForgeTransferGameTests::automationGrowthNamesTheBlockPlacedAgainst);
        tests.put(
                "claimed_stack_clicks_skip_the_held_items_use_first_hook",
                UseFirstGameTests::claimedStackClicksSkipTheHeldItemsUseFirstHook);
        tests.put(
                "config_file_reload_reaches_the_running_server",
                ConfigurationGameTests::configFileReloadReachesTheRunningServer);
        tests.put(
                "headroom_rollback_restores_water_and_commit_grows_each_type",
                NeoForgeTransferGameTests::headroomRollbackRestoresWaterAndCommitGrowsEachType);
        tests.put(
                "item_automation_is_available_from_every_side",
                AutomationGameTests::itemAutomationIsAvailableFromEverySide);
        tests.put(
                "native_server_policy_persists_command_lists",
                ConfigurationGameTests::nativeServerPolicyPersistsCommandLists);
        tests.put(
                "place_event_names_the_block_placed_against",
                ProtectionGameTests::placeEventNamesTheBlockPlacedAgainst);
        tests.put(
                "placement_veto_refuses_offer_before_commit",
                NeoForgeTransferGameTests::placementVetoRefusesOfferBeforeCommit);
        tests.put(
                "positional_extraction_rolls_back_and_commits_movement",
                NeoForgeTransferGameTests::positionalExtractionRollsBackAndCommitsMovement);
        tests.put(
                "repeated_lookups_share_one_run_ledger",
                NeoForgeTransferGameTests::repeatedLookupsShareOneRunLedger);
        tests.put(
                "stack_placement_notifies_neighbors_only_once_accepted",
                ProtectionGameTests::stackPlacementNotifiesNeighborsOnlyOnceAccepted);
        tests.put(
                "staged_insertion_is_invisible_until_commit",
                NeoForgeTransferGameTests::stagedInsertionIsInvisibleUntilCommit);
        tests.put(
                "staged_support_fills_cells_and_headroom_bottom_up",
                NeoForgeTransferGameTests::stagedSupportFillsCellsAndHeadroomBottomUp);
        tests.put(
                "storage_slot_replacement_uses_staged_capacity",
                NeoForgeTransferGameTests::storageSlotReplacementUsesStagedCapacity);
        tests.put(
                "transaction_allows_only_one_structural_extraction_position",
                NeoForgeTransferGameTests::transactionAllowsOnlyOneStructuralExtractionPosition);
        tests.put(
                "vetoed_automation_growth_is_remembered_for_the_tick",
                ProtectionGameTests::vetoedAutomationGrowthIsRememberedForTheTick);
        tests.put(
                "whole_storage_insert_extract_and_nested_rollback_are_atomic",
                NeoForgeTransferGameTests::wholeStorageInsertExtractAndNestedRollbackAreAtomic);
        tests.forEach((name, function) -> functions.register(name, () -> function));
        functions.register(modBus);
    }
}
