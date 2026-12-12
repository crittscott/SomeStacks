package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Consumer;

/**
 * The development-only GameTest mod, which registers every GameTest that runs on NeoForge as a test
 * function in the {@code somestacks} namespace: the {@link GameTestCatalog} tests, bound to {@link
 * NeoForgeGameTestSupport#HOOKS}, and NeoForge's own tests. The test instance of each of NeoForge's
 * own tests, which gives its structure, timeout, and environment, is {@code
 * data/somestacks/test_instance/<name>.json} in this source set's resources.
 */
@Mod(SomeStacksGameTests.MOD_ID)
public final class SomeStacksGameTests {
    /** The test mod's id, under which NeoForge loads this class as a mod. */
    public static final String MOD_ID = "somestacks_gametest";

    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
            DeferredRegister.create(BuiltInRegistries.TEST_FUNCTION, SomeStacksCommon.MODID);

    /**
     * Registers every test function that runs on NeoForge.
     *
     * @param modBus the test mod's event bus, which NeoForge passes when it constructs the mod
     */
    public SomeStacksGameTests(IEventBus modBus) {
        GameTestCatalog.register(NeoForgeGameTestSupport.HOOKS, SomeStacksGameTests::register);
        register(
                "adjacent_stack_consults_destination_protection",
                ProtectionGameTests::adjacentStackConsultsDestinationProtection);
        register(
                "automation_growth_names_the_block_placed_against",
                NeoForgeTransferGameTests::automationGrowthNamesTheBlockPlacedAgainst);
        register(
                "claimed_air_cycle_spends_no_held_item",
                helper ->
                        InteractionChecks.claimedAirCycleSpendsNoHeldItem(
                                helper, NeoForgeGameTestSupport.HOOKS.playerFactory(helper)));
        register(
                "claimed_stack_clicks_skip_the_held_items_use_first_hook",
                UseFirstGameTests::claimedStackClicksSkipTheHeldItemsUseFirstHook);
        register(
                "config_file_reload_reaches_the_running_server",
                ConfigurationGameTests::configFileReloadReachesTheRunningServer);
        register(
                "headroom_rollback_restores_water_and_commit_grows_each_type",
                NeoForgeTransferGameTests::headroomRollbackRestoresWaterAndCommitGrowsEachType);
        register(
                "list_command_replies_exist_in_language_file",
                ConfigurationGameTests::listCommandRepliesExistInLanguageFile);
        register(
                "native_server_policy_persists_command_lists",
                ConfigurationGameTests::nativeServerPolicyPersistsCommandLists);
        register(
                "place_event_names_the_block_placed_against",
                ProtectionGameTests::placeEventNamesTheBlockPlacedAgainst);
        register(
                "placement_veto_refuses_offer_before_commit",
                NeoForgeTransferGameTests::placementVetoRefusesOfferBeforeCommit);
        register(
                "positional_extraction_rolls_back_and_commits_movement",
                NeoForgeTransferGameTests::positionalExtractionRollsBackAndCommitsMovement);
        register(
                "repeated_lookups_share_one_run_ledger",
                NeoForgeTransferGameTests::repeatedLookupsShareOneRunLedger);
        register(
                "server_commands_enforce_permissions_and_persist_edits",
                ConfigurationGameTests::serverCommandsEnforcePermissionsAndPersistEdits);
        register(
                "stack_placement_notifies_neighbors_only_once_accepted",
                ProtectionGameTests::stackPlacementNotifiesNeighborsOnlyOnceAccepted);
        register(
                "staged_insertion_is_invisible_until_commit",
                NeoForgeTransferGameTests::stagedInsertionIsInvisibleUntilCommit);
        register(
                "staged_support_fills_cells_and_headroom_bottom_up",
                NeoForgeTransferGameTests::stagedSupportFillsCellsAndHeadroomBottomUp);
        register(
                "storage_slot_replacement_uses_staged_capacity",
                NeoForgeTransferGameTests::storageSlotReplacementUsesStagedCapacity);
        register(
                "transaction_allows_only_one_structural_extraction_position",
                NeoForgeTransferGameTests::transactionAllowsOnlyOneStructuralExtractionPosition);
        register(
                "vetoed_automation_growth_is_remembered_for_the_tick",
                ProtectionGameTests::vetoedAutomationGrowthIsRememberedForTheTick);
        register(
                "whole_storage_insert_extract_and_nested_rollback_are_atomic",
                NeoForgeTransferGameTests::wholeStorageInsertExtractAndNestedRollbackAreAtomic);
        TEST_FUNCTIONS.register(modBus);
    }

    /** Registers {@code test} as the test function {@code somestacks:<name>}. */
    private static void register(String name, Consumer<GameTestHelper> test) {
        TEST_FUNCTIONS.register(name, () -> test);
    }
}
