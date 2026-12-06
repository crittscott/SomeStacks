package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeBar;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeSingles;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeStorage;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.policy;

import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.network.FabricHandshakeChecks;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

/**
 * The automation surface and the saved state behind it: the whole-run storage exposed on every
 * side, each type's update tag round-tripping the contents and presentation state it is responsible
 * for, and the world policy file Fabric reads, writes, and migrates itself.
 */
public final class CapabilityAndPersistenceGameTests implements FabricGameTest {
    /**
     * Internal Fabric lookup check: query all six sides and the unsided storage of each stack type;
     * every lookup must expose item storage.
     *
     * <p>To check manually, place each type with one admissible item and attach a Transfer API
     * machine to each face in turn. Each attachment can access contents. The unsided lookup is
     * internal.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void itemStorageIsAvailableFromEverySide(GameTestHelper helper) {
        StorageStackBE storage = placeStorage(helper, ORIGIN);
        SinglesStackBE singles = placeSingles(helper, ORIGIN.east(3));
        BarStackBE bar = placeBar(helper, ORIGIN.east(6));

        for (Direction side : Direction.values()) {
            check(sidedStorage(storage, side) != null, "Storage storage missing on " + side);
            check(sidedStorage(singles, side) != null, "Singles storage missing on " + side);
            check(sidedStorage(bar, side) != null, "Bar storage missing on " + side);
        }
        check(sidedStorage(storage, null) != null, "Storage storage missing on null side");
        check(sidedStorage(singles, null) != null, "Singles storage missing on null side");
        check(sidedStorage(bar, null) != null, "Bar storage missing on null side");
        helper.succeed();
    }

    /** The storage an automation caller finds on {@code side}, or null when none is registered. */
    @Nullable
    private static Storage<ItemVariant> sidedStorage(
            BlockEntity blockEntity, @Nullable Direction side) {
        return ItemStorage.SIDED.find(
                (ServerLevel) blockEntity.getLevel(),
                blockEntity.getBlockPos(),
                blockEntity.getBlockState(),
                blockEntity,
                side);
    }

    /**
     * See {@link
     * CapabilityAndPersistenceChecks#storageDiskSaveRoundTripsItemsRotationAndPermanence}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void storageDiskSaveRoundTripsItemsRotationAndPermanence(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.storageDiskSaveRoundTripsItemsRotationAndPermanence(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#singlesDiskSaveRoundTripsItemsAndBothRotations}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void singlesDiskSaveRoundTripsItemsAndBothRotations(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.singlesDiskSaveRoundTripsItemsAndBothRotations(helper);
    }

    /**
     * Loader entry point for {@link
     * CapabilityAndPersistenceChecks#releasedStorageOverCapEntriesSplitOnLoad}; see that method for
     * the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void releasedStorageOverCapEntriesSplitOnLoad(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.releasedStorageOverCapEntriesSplitOnLoad(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#barDiskSaveRoundTripsItems}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void barDiskSaveRoundTripsItems(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.barDiskSaveRoundTripsItems(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#releasedStorageFormatLoads}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void releasedStorageFormatLoads(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.releasedStorageFormatLoads(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#releasedSinglesFormatLoads}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void releasedSinglesFormatLoads(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.releasedSinglesFormatLoads(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#releasedBarFormatLoads}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void releasedBarFormatLoads(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.releasedBarFormatLoads(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#updateTagsCarryRenderStateAndOmitServerOnlyData}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void updateTagsCarryRenderStateAndOmitServerOnlyData(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.updateTagsCarryRenderStateAndOmitServerOnlyData(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#unreadableSavedItemsAreKeptAsideOnDisk}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void unreadableSavedItemsAreKeptAsideOnDisk(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.unreadableSavedItemsAreKeptAsideOnDisk(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#setAsideItemsRecoverIntoFreeSlots}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void setAsideItemsRecoverIntoFreeSlots(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.setAsideItemsRecoverIntoFreeSlots(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#clientUpdatesRejectMalformedDataAtomically}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void clientUpdatesRejectMalformedDataAtomically(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.clientUpdatesRejectMalformedDataAtomically(helper);
    }

    /**
     * See {@link
     * CapabilityAndPersistenceChecks#clientSinglesUpdatesValidateRotationBeforeInventory}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void clientSinglesUpdatesValidateRotationBeforeInventory(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.clientSinglesUpdatesValidateRotationBeforeInventory(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#structureRotationTransformsRotatableStackFacing}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void structureRotationTransformsRotatableStackFacing(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.structureRotationTransformsRotatableStackFacing(helper);
    }

    /**
     * Loader entry point for {@link
     * CapabilityAndPersistenceChecks#cachedShapesInvalidateWhenContentsChange}; see that method for
     * the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void cachedShapesInvalidateWhenContentsChange(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.cachedShapesInvalidateWhenContentsChange(helper);
    }

    /**
     * Loader entry point for {@link
     * StackFoundationChecks#nestedBatchesPublishOnlyAfterTheOuterBatch}; see that method for the
     * scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void nestedBatchesPublishOnlyAfterTheOuterBatch(GameTestHelper helper) {
        StackFoundationChecks.nestedBatchesPublishOnlyAfterTheOuterBatch(helper);
    }

    /**
     * Loader entry point for {@link
     * StackFoundationChecks#structuralEditsInvalidateRunBoundsWithinTheTick}; see that method for
     * the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void structuralEditsInvalidateRunBoundsWithinTheTick(GameTestHelper helper) {
        StackFoundationChecks.structuralEditsInvalidateRunBoundsWithinTheTick(helper);
    }

    /**
     * Loader entry point for {@link
     * StackFoundationChecks#loadedContentsRefreshComparatorFillAndShapes}; see that method for the
     * scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void loadedContentsRefreshComparatorFillAndShapes(GameTestHelper helper) {
        StackFoundationChecks.loadedContentsRefreshComparatorFillAndShapes(helper);
    }

    /**
     * Loader entry point for {@link
     * StackFoundationChecks#runContractPreservesTypeSpecificMutations}; see that method for the
     * scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void runContractPreservesTypeSpecificMutations(GameTestHelper helper) {
        StackFoundationChecks.runContractPreservesTypeSpecificMutations(helper);
    }

    /**
     * See {@link StackFoundationChecks#cachedGeometryPreservesOccupiedUnions}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void cachedGeometryPreservesOccupiedUnions(GameTestHelper helper) {
        StackFoundationChecks.cachedGeometryPreservesOccupiedUnions(helper);
    }

    /**
     * See {@link StackFoundationChecks#storedLightIsPerOccupiedSlotAndCapped}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void storedLightIsPerOccupiedSlotAndCapped(GameTestHelper helper) {
        StackFoundationChecks.storedLightIsPerOccupiedSlotAndCapped(helper);
    }

    /**
     * See {@link StackFoundationChecks#contentChangeReachesTheComparator}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void contentChangeReachesTheComparator(GameTestHelper helper) {
        StackFoundationChecks.contentChangeReachesTheComparator(helper);
    }

    /**
     * See {@link StackFoundationChecks#stacksRefusePistonsAndPathfinding}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void stacksRefusePistonsAndPathfinding(GameTestHelper helper) {
        StackFoundationChecks.stacksRefusePistonsAndPathfinding(helper);
    }

    /**
     * Loader entry point for {@link ServiceAndConfigChecks#installedServicesAndLogoutResetPacing};
     * see that method for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void installedServicesAndLogoutResetPacing(GameTestHelper helper) {
        ServiceAndConfigChecks.installedServicesAndLogoutResetPacing(
                helper, FakePlayer.get(helper.getLevel()), FabricGameTestSupport::logout);
    }

    /**
     * Loader entry point for {@link ServiceAndConfigChecks#listEditsPublishImmutablePolicy}; see
     * that method for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void listEditsPublishImmutablePolicy(GameTestHelper helper) {
        ServiceAndConfigChecks.listEditsPublishImmutablePolicy(helper);
    }

    /**
     * See {@link FabricHandshakeChecks#loginProtocolPayloadIsBounded}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void loginProtocolPayloadIsBounded(GameTestHelper helper) {
        FabricHandshakeChecks.loginProtocolPayloadIsBounded(helper);
    }

    /**
     * See {@link NetworkPolicyChecks#publicationSyncsOnlyChangedClientPolicy}.
     *
     * @param helper the GameTest helper running this test
     * @throws ReflectiveOperationException if the check cannot reach the policy's client-sync
     *     callback by reflection
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void publicationSyncsOnlyChangedClientPolicy(GameTestHelper helper)
            throws ReflectiveOperationException {
        NetworkPolicyChecks.publicationSyncsOnlyChangedClientPolicy(helper);
    }

    /**
     * See {@link NetworkPolicyChecks#admissionSeparatesPlayersAutomationAndTypes}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void admissionSeparatesPlayersAutomationAndTypes(GameTestHelper helper) {
        NetworkPolicyChecks.admissionSeparatesPlayersAutomationAndTypes(
                helper, FakePlayer.get(helper.getLevel()));
    }

    /**
     * See {@link NetworkPolicyChecks#namespacePolicyIsPreparedAndBounded}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void namespacePolicyIsPreparedAndBounded(GameTestHelper helper) {
        NetworkPolicyChecks.namespacePolicyIsPreparedAndBounded(helper);
    }

    /**
     * See {@link NetworkPolicyChecks#policyPacketsValidateBeforePublication}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void policyPacketsValidateBeforePublication(GameTestHelper helper) {
        NetworkPolicyChecks.policyPacketsValidateBeforePublication(helper);
    }

    /**
     * See {@link ServiceAndConfigChecks#numericPolicyRangesAreShared}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void numericPolicyRangesAreShared(GameTestHelper helper) {
        ServiceAndConfigChecks.numericPolicyRangesAreShared(helper);
    }

    /**
     * See {@link ServiceAndConfigChecks#reloadCommandPublishesStoredPolicy}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void reloadCommandPublishesStoredPolicy(GameTestHelper helper) {
        ServiceAndConfigChecks.reloadCommandPublishesStoredPolicy(helper);
    }

    /**
     * See {@link ServiceAndConfigChecks#commandHelpAnswersEveryTopic}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void commandHelpAnswersEveryTopic(GameTestHelper helper) {
        ServiceAndConfigChecks.commandHelpAnswersEveryTopic(helper);
    }

    /**
     * Fabric's own TOML policy file: generated explanations and ranges, malformed fields beside
     * valid ones, literal strings and trailing commas, out-of-range values corrected to their
     * bounds, a written file read back, and the preceding release's world JSON migrated once.
     *
     * <p>To reproduce: on a Fabric server, delete config/somestacks-server.toml and start; the file
     * is recreated with explanations and "Range:" lines. Edit it using comments, multiline lists,
     * and quoted item ids, set max_pile_height = 99, and run /ss reload; the log names the file and
     * reports the height corrected to 64. Run /ss deny item add minecraft:diamond and inspect the
     * saved file. A world serverconfig/somestacks-server.json from the preceding release becomes a
     * world TOML override with a .migrated archive at the next start; a JSON file that cannot be
     * parsed is left in place, and the server refuses to start with a message naming it.
     *
     * <p>Beyond what a player sees, it asserts that an unparsable TOML file reads as no policy
     * rather than as defaults.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void tomlPolicyParsesRoundTripsAndMigrates(GameTestHelper helper) {
        TomlPolicyChecks.verify(helper);
    }

    /**
     * To reproduce: on a Fabric server, run /ss gen mod add minecraft, then break the syntax of the
     * active somestacks-server.toml (for example, delete the closing bracket of a table header) and
     * run /ss reload. The reply says the server policy was not reloaded and the previous policy
     * remains active, /ss gen mod list still shows minecraft, and the server log names the file it
     * could not read. Repair the file and reload again.
     *
     * @param helper the GameTest helper running this test
     * @throws IOException if the active policy file cannot be read or overwritten
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void unreadablePolicyReloadKeepsActivePolicy(GameTestHelper helper) throws IOException {
        MinecraftServer server = helper.getLevel().getServer();
        ServerConfig.Settings before = ServerConfig.settings();
        String marker =
                "somestacks_gametest_unreadable_" + UUID.randomUUID().toString().replace("-", "");
        try {
            check(
                    ServerConfig.publish(
                            policy(before, Map.of(ServerConfig.Setting.GEN_MODS, List.of(marker)))),
                    "Fixture policy was refused");
            ServerConfig.Settings active = ServerConfig.settings();
            // The saver writes whichever file is active, so the marker shows which one that is.
            ServerConfig.save();
            Path world =
                    server.getWorldPath(LevelResource.ROOT)
                            .resolve("serverconfig/somestacks-server.toml");
            Path file =
                    Files.exists(world) && Files.readString(world).contains(marker)
                            ? world
                            : FabricLoader.getInstance()
                                    .getConfigDir()
                                    .resolve("somestacks-server.toml");
            check(Files.readString(file).contains(marker), "The saver wrote neither policy file");
            Files.writeString(file, "[piles\nmax_pile_height = ");

            checkEquals(
                    0,
                    ServiceAndConfigChecks.operatorCommand(server, "ss reload"),
                    "Reload of an unreadable policy reported success");
            checkEquals(active, ServerConfig.settings(), "Unreadable reload replaced the policy");
        } finally {
            ServerConfig.publish(before);
            ServerConfig.save();
        }
        helper.succeed();
    }
}
