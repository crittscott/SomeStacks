package com.github.crittscott.somestacks.gametest;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import javax.annotation.Nullable;

/**
 * The development-only GameTest mod: registers every {@link GameTestCatalog} test that runs on
 * NeoForge and the NeoForge-only tests as vanilla test functions named {@code
 * somestacks_gametest:<name>}, and the probe item {@link UseFirstChecks} counts. Datapack test
 * instances with the same ids supply each test's structure and timing.
 */
@Mod(SomeStacksGameTests.MOD_ID)
public final class SomeStacksGameTests {
    /** The mod id of the development-only GameTest mod. */
    public static final String MOD_ID = GameTestCatalog.NAMESPACE;

    /** The tests that drive NeoForge's own API, beside the catalog's. */
    private static final Map<String, Consumer<GameTestHelper>> NEOFORGE_TESTS =
            Map.ofEntries(
                    Map.entry(
                            "staged_insertion_is_invisible_until_commit",
                            NeoForgeTransferGameTests::stagedInsertionIsInvisibleUntilCommit),
                    Map.entry(
                            "whole_storage_insert_extract_and_nested_rollback_are_atomic",
                            NeoForgeTransferGameTests
                                    ::wholeStorageInsertExtractAndNestedRollbackAreAtomic),
                    Map.entry(
                            "transaction_allows_only_one_structural_extraction_position",
                            NeoForgeTransferGameTests
                                    ::transactionAllowsOnlyOneStructuralExtractionPosition),
                    Map.entry(
                            "repeated_lookups_share_one_run_ledger",
                            NeoForgeTransferGameTests::repeatedLookupsShareOneRunLedger),
                    Map.entry(
                            "headroom_rollback_restores_water_and_commit_grows_each_type",
                            NeoForgeTransferGameTests
                                    ::headroomRollbackRestoresWaterAndCommitGrowsEachType),
                    Map.entry(
                            "staged_support_fills_cells_and_headroom_bottom_up",
                            NeoForgeTransferGameTests::stagedSupportFillsCellsAndHeadroomBottomUp),
                    Map.entry(
                            "positional_extraction_rolls_back_and_commits_movement",
                            NeoForgeTransferGameTests
                                    ::positionalExtractionRollsBackAndCommitsMovement),
                    Map.entry(
                            "automation_growth_names_the_block_placed_against",
                            NeoForgeTransferGameTests::automationGrowthNamesTheBlockPlacedAgainst),
                    Map.entry(
                            "placement_veto_refuses_offer_before_commit",
                            NeoForgeTransferGameTests::placementVetoRefusesOfferBeforeCommit),
                    Map.entry(
                            "storage_slot_replacement_uses_staged_capacity",
                            NeoForgeTransferGameTests::storageSlotReplacementUsesStagedCapacity));

    /** The use-first probe item, set when the item registry is built. */
    @Nullable private static Item useFirstProbe;

    /**
     * Registers the probe item and the test functions when the loader constructs the GameTest mod.
     *
     * @param modBus the GameTest mod's event bus
     */
    public SomeStacksGameTests(IEventBus modBus) {
        modBus.addListener(SomeStacksGameTests::register);
    }

    /**
     * Registers the probe item into the item registry and the test functions into the test function
     * registry. The catalog's hooks carry the probe, so the test functions are registered from it,
     * after the item registry.
     */
    private static void register(RegisterEvent event) {
        event.register(
                Registries.ITEM,
                helper -> {
                    Identifier id = Identifier.fromNamespaceAndPath(MOD_ID, "use_first_probe");
                    Item item =
                            new Item(
                                    new Item.Properties()
                                            .setId(ResourceKey.create(Registries.ITEM, id))) {
                                @Override
                                public InteractionResult onItemUseFirst(
                                        ItemStack stack, UseOnContext context) {
                                    UseFirstChecks.recordUseFirst();
                                    return InteractionResult.SUCCESS;
                                }
                            };
                    helper.register(id, item);
                    useFirstProbe = item;
                });
        event.register(
                Registries.TEST_FUNCTION,
                helper -> {
                    Item probe =
                            Objects.requireNonNull(
                                    useFirstProbe,
                                    "The item registry was not built before the test functions");
                    GameTestCatalog.testFunctions(NeoForgeGameTestSupport.hooks(probe))
                            .forEach((name, function) ->
                                    helper.register(
                                            Identifier.fromNamespaceAndPath(MOD_ID, name),
                                            function));
                    NEOFORGE_TESTS.forEach((name, function) ->
                            helper.register(
                                    Identifier.fromNamespaceAndPath(MOD_ID, name), function));
                });
    }
}
