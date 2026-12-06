package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeBar;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeSingles;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeStorage;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StorageStackBE;

import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;

/**
 * The automation surface and the saved state behind it: the item handler exposed on every side, a
 * run advertising its reachable headroom, and each type's update tag round-tripping the contents
 * and presentation state it is responsible for.
 */
@GameTestHolder(SomeStacksCommon.MODID)
public final class AutomationAndPersistenceGameTests {
    private AutomationAndPersistenceGameTests() {}

    /**
     * To reproduce in-game: connect sided item automation to each face of every stack type and
     * verify every face exposes the same inventory.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void itemCapabilityIsAvailableFromEverySide(GameTestHelper helper) {
        StorageStackBE storage = placeStorage(helper, ORIGIN);
        SinglesStackBE singles = placeSingles(helper, ORIGIN.east(3));
        BarStackBE bar = placeBar(helper, ORIGIN.east(6));

        for (Direction side : Direction.values()) {
            check(
                    storage.getCapability(ForgeCapabilities.ITEM_HANDLER, side).isPresent(),
                    "Storage capability missing on " + side);
            check(
                    singles.getCapability(ForgeCapabilities.ITEM_HANDLER, side).isPresent(),
                    "Singles capability missing on " + side);
            check(
                    bar.getCapability(ForgeCapabilities.ITEM_HANDLER, side).isPresent(),
                    "Bar capability missing on " + side);
        }
        check(
                storage.getCapability(ForgeCapabilities.ITEM_HANDLER, null).isPresent(),
                "Storage capability missing on null side");
        check(
                singles.getCapability(ForgeCapabilities.ITEM_HANDLER, null).isPresent(),
                "Singles capability missing on null side");
        check(
                bar.getCapability(ForgeCapabilities.ITEM_HANDLER, null).isPresent(),
                "Bar capability missing on null side");
        helper.succeed();
    }

    /**
     * See {@link AutomationChecks#singleBlocksAdvertiseConfiguredHeadroom}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void singleBlockCapabilitiesAdvertiseConfiguredHeadroom(GameTestHelper helper) {
        AutomationChecks.singleBlocksAdvertiseConfiguredHeadroom(
                helper, GameTestSupport::automation);
    }

    /**
     * See {@link
     * AutomationAndPersistenceChecks#storageDiskSaveRoundTripsItemsRotationAndPermanence}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void storageDiskSaveRoundTripsItemsRotationAndPermanence(GameTestHelper helper) {
        AutomationAndPersistenceChecks.storageDiskSaveRoundTripsItemsRotationAndPermanence(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#singlesDiskSaveRoundTripsItemsAndBothRotations}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void singlesDiskSaveRoundTripsItemsAndBothRotations(GameTestHelper helper) {
        AutomationAndPersistenceChecks.singlesDiskSaveRoundTripsItemsAndBothRotations(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#barDiskSaveRoundTripsItems}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void barDiskSaveRoundTripsItems(GameTestHelper helper) {
        AutomationAndPersistenceChecks.barDiskSaveRoundTripsItems(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#updateTagsCarryRenderStateAndOmitServerOnlyData}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void updateTagsCarryRenderStateAndOmitServerOnlyData(GameTestHelper helper) {
        AutomationAndPersistenceChecks.updateTagsCarryRenderStateAndOmitServerOnlyData(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#updateTagOmitsContainerContentsAndBookPages}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void updateTagOmitsContainerContentsAndBookPages(GameTestHelper helper) {
        AutomationAndPersistenceChecks.updateTagOmitsContainerContentsAndBookPages(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#unreadableSavedItemsAreKeptAsideOnDisk}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void unreadableSavedItemsAreKeptAsideOnDisk(GameTestHelper helper) {
        AutomationAndPersistenceChecks.unreadableSavedItemsAreKeptAsideOnDisk(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#setAsideItemsRecoverIntoFreeSlots}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void setAsideItemsRecoverIntoFreeSlots(GameTestHelper helper) {
        AutomationAndPersistenceChecks.setAsideItemsRecoverIntoFreeSlots(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#unversionedSaveUpgradesItemsOnLoad}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void unversionedSaveUpgradesItemsOnLoad(GameTestHelper helper) {
        AutomationAndPersistenceChecks.unversionedSaveUpgradesItemsOnLoad(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#migrationDefersUntilChunkAttachment}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void migrationDefersUntilChunkAttachment(GameTestHelper helper) {
        AutomationAndPersistenceChecks.migrationDefersUntilChunkAttachment(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#legacyNbtAndComponentItemsMigrateTogether}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void legacyNbtAndComponentItemsMigrateTogether(GameTestHelper helper) {
        AutomationAndPersistenceChecks.legacyNbtAndComponentItemsMigrateTogether(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#releasedSinglesFormatLoads}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void releasedSinglesFormatLoads(GameTestHelper helper) {
        AutomationAndPersistenceChecks.releasedSinglesFormatLoads(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#releasedBarFormatLoads}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void releasedBarFormatLoads(GameTestHelper helper) {
        AutomationAndPersistenceChecks.releasedBarFormatLoads(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#structureRotationTransformsRotatableStackFacing}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void structureRotationTransformsRotatableStackFacing(GameTestHelper helper) {
        AutomationAndPersistenceChecks.structureRotationTransformsRotatableStackFacing(helper);
    }

    /**
     * See {@link AutomationAndPersistenceChecks#cachedShapesInvalidateWhenContentsChange}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void cachedShapesInvalidateWhenContentsChange(GameTestHelper helper) {
        AutomationAndPersistenceChecks.cachedShapesInvalidateWhenContentsChange(
                helper, GameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link AutomationChecks#reentrantStructuralEditIsRefused}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void reentrantStructuralEditIsRefused(GameTestHelper helper) {
        AutomationChecks.reentrantStructuralEditIsRefused(helper, GameTestSupport::automation);
    }

    /**
     * See {@link AutomationChecks#singlesSimulationDoesNotMutateAnyStack}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void capabilitySimulationDoesNotMutateAnyStack(GameTestHelper helper) {
        AutomationChecks.singlesSimulationDoesNotMutateAnyStack(
                helper, GameTestSupport::automation);
    }

    /**
     * See {@link SynchronizationChecks#clientInventoryUpdatesRejectMalformedDataAtomically}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void clientInventoryUpdatesRejectMalformedDataAtomically(GameTestHelper helper) {
        SynchronizationChecks.clientInventoryUpdatesRejectMalformedDataAtomically(helper);
    }

    /**
     * See {@link SynchronizationChecks#clientSinglesUpdatesValidateRotationBeforeInventory}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void clientSinglesUpdatesValidateRotationBeforeInventory(GameTestHelper helper) {
        SynchronizationChecks.clientSinglesUpdatesValidateRotationBeforeInventory(helper);
    }
}
