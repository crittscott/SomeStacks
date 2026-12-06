package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeBar;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeSingles;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeStorage;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StorageStackBE;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

import javax.annotation.Nullable;

/**
 * The automation surface and the saved state behind it: the whole-run storage exposed on every
 * side, a run advertising its reachable headroom, and each type's update tag round-tripping the
 * contents and presentation state it is responsible for.
 */
public final class AutomationAndPersistenceGameTests implements FabricGameTest {
    /**
     * Creates the test holder; Fabric Loader instantiates it as a {@code fabric-gametest}
     * entrypoint.
     */
    public AutomationAndPersistenceGameTests() {}

    /**
     * To reproduce in-game: connect sided item automation to each face of every stack type and
     * verify every face exposes the same inventory.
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
     * See {@link AutomationChecks#singleBlocksAdvertiseConfiguredHeadroom}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void singleBlockStorageAdvertisesConfiguredHeadroom(GameTestHelper helper) {
        AutomationChecks.singleBlocksAdvertiseConfiguredHeadroom(
                helper, FabricGameTestSupport::automation);
    }

    /**
     * See {@link
     * AutomationAndPersistenceChecks#storageDiskSaveRoundTripsItemsRotationAndPermanence}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void storageDiskSaveRoundTripsItemsRotationAndPermanence(GameTestHelper helper) {
        AutomationAndPersistenceChecks.storageDiskSaveRoundTripsItemsRotationAndPermanence(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#singlesDiskSaveRoundTripsItemsAndBothRotations}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void singlesDiskSaveRoundTripsItemsAndBothRotations(GameTestHelper helper) {
        AutomationAndPersistenceChecks.singlesDiskSaveRoundTripsItemsAndBothRotations(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#barDiskSaveRoundTripsItems}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void barDiskSaveRoundTripsItems(GameTestHelper helper) {
        AutomationAndPersistenceChecks.barDiskSaveRoundTripsItems(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#updateTagsCarryRenderStateAndOmitServerOnlyData}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void updateTagsCarryRenderStateAndOmitServerOnlyData(GameTestHelper helper) {
        AutomationAndPersistenceChecks.updateTagsCarryRenderStateAndOmitServerOnlyData(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#updateTagOmitsContainerContentsAndBookPages}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void updateTagOmitsContainerContentsAndBookPages(GameTestHelper helper) {
        AutomationAndPersistenceChecks.updateTagOmitsContainerContentsAndBookPages(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#unreadableSavedItemsAreKeptAsideOnDisk}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void unreadableSavedItemsAreKeptAsideOnDisk(GameTestHelper helper) {
        AutomationAndPersistenceChecks.unreadableSavedItemsAreKeptAsideOnDisk(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#setAsideItemsRecoverIntoFreeSlots}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void setAsideItemsRecoverIntoFreeSlots(GameTestHelper helper) {
        AutomationAndPersistenceChecks.setAsideItemsRecoverIntoFreeSlots(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#unversionedSaveUpgradesItemsOnLoad}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void unversionedSaveUpgradesItemsOnLoad(GameTestHelper helper) {
        AutomationAndPersistenceChecks.unversionedSaveUpgradesItemsOnLoad(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#migrationDefersUntilChunkAttachment}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void migrationDefersUntilChunkAttachment(GameTestHelper helper) {
        AutomationAndPersistenceChecks.migrationDefersUntilChunkAttachment(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#legacyNbtAndComponentItemsMigrateTogether}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void legacyNbtAndComponentItemsMigrateTogether(GameTestHelper helper) {
        AutomationAndPersistenceChecks.legacyNbtAndComponentItemsMigrateTogether(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#releasedSinglesFormatLoads}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void releasedSinglesFormatLoads(GameTestHelper helper) {
        AutomationAndPersistenceChecks.releasedSinglesFormatLoads(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#releasedBarFormatLoads}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void releasedBarFormatLoads(GameTestHelper helper) {
        AutomationAndPersistenceChecks.releasedBarFormatLoads(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#structureRotationTransformsRotatableStackFacing}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void structureRotationTransformsRotatableStackFacing(GameTestHelper helper) {
        AutomationAndPersistenceChecks.structureRotationTransformsRotatableStackFacing(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#cachedShapesInvalidateWhenContentsChange}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void cachedShapesInvalidateWhenContentsChange(GameTestHelper helper) {
        AutomationAndPersistenceChecks.cachedShapesInvalidateWhenContentsChange(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link AutomationChecks#reentrantStructuralEditIsRefused}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void reentrantStructuralEditIsRefused(GameTestHelper helper) {
        AutomationChecks.reentrantStructuralEditIsRefused(
                helper, FabricGameTestSupport::automation);
    }

    /**
     * See {@link AutomationChecks#singlesSimulationDoesNotMutateAnyStack}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void simulatedInsertionDoesNotMutateAnyStack(GameTestHelper helper) {
        AutomationChecks.singlesSimulationDoesNotMutateAnyStack(
                helper, FabricGameTestSupport::automation);
    }

    /**
     * See {@link SynchronizationChecks#clientInventoryUpdatesRejectMalformedDataAtomically}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void clientInventoryUpdatesRejectMalformedDataAtomically(GameTestHelper helper) {
        SynchronizationChecks.clientInventoryUpdatesRejectMalformedDataAtomically(helper);
    }

    /**
     * See {@link SynchronizationChecks#clientSinglesUpdatesValidateRotationBeforeInventory}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void clientSinglesUpdatesValidateRotationBeforeInventory(GameTestHelper helper) {
        SynchronizationChecks.clientSinglesUpdatesValidateRotationBeforeInventory(helper);
    }
}
