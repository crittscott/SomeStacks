package com.github.crittscott.somestacks.gametest;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;

/**
 * The render-gallery world builder: that a queued gallery lays out its floor and rows as described
 * and reports the totals it finished with, spread across ticks by the configured placement limit.
 * Also the render tools' client data: the user override file that {@code /ss write changed} saves,
 * override layer precedence, and Bar texture mapping files.
 */
public final class RenderGalleryGameTests implements FabricGameTest {
    /**
     * Loader entry point for {@link
     * RenderGalleryChecks#queuedStorageGalleryBuildsFloorRowsAndCompletionTotals}; see that method
     * for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE, timeoutTicks = 100)
    public void queuedStorageGalleryBuildsFloorRowsAndCompletionTotals(GameTestHelper helper) {
        ServerPlayer player = FakePlayer.get(helper.getLevel());
        RenderGalleryChecks.queuedStorageGalleryBuildsFloorRowsAndCompletionTotals(helper, player);
    }

    /**
     * See {@link RenderGalleryChecks#queuedStorageGallerySpreadsWorkAcrossTicks}. Its own batch
     * keeps every other gallery out of the queue it ticks.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE, batch = "somestacks_gallery_budget")
    public void queuedStorageGallerySpreadsWorkAcrossTicks(GameTestHelper helper) {
        RenderGalleryChecks.queuedStorageGallerySpreadsWorkAcrossTicks(
                helper, FakePlayer.get(helper.getLevel()));
    }

    /**
     * See {@link RenderGalleryChecks#commandsEnforcePolicyAndGalleryPermissions} for permissions
     * and manual checks.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE, batch = "somestacks_commands")
    public void commandsEnforcePolicyAndGalleryPermissions(GameTestHelper helper) {
        RenderGalleryChecks.commandsEnforcePolicyAndGalleryPermissions(
                helper, FakePlayer.get(helper.getLevel()));
    }

    /**
     * See {@link RenderGalleryChecks#galleryItemsAreInIdOrderWithoutDeniedItems}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE, batch = "somestacks_commands")
    public void galleryItemsAreInIdOrderWithoutDeniedItems(GameTestHelper helper) {
        RenderGalleryChecks.galleryItemsAreInIdOrderWithoutDeniedItems(helper);
    }

    /**
     * See {@link RenderOverrideChecks#barMappingFilesParseTintsAndKeepGoodEntries}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void barMappingFilesParseTintsAndKeepGoodEntries(GameTestHelper helper) {
        RenderOverrideChecks.barMappingFilesParseTintsAndKeepGoodEntries(helper);
    }

    /**
     * See {@link RenderOverrideChecks#malformedFieldsKeepTheEntrysValidFields}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void malformedFieldsKeepTheEntrysValidFields(GameTestHelper helper) {
        RenderOverrideChecks.malformedFieldsKeepTheEntrysValidFields(helper);
    }

    /**
     * See {@link
     * RenderOverrideChecks#userFileIsNeverOverwrittenWhenUnreadableAndKeepsMalformedEntries}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void userFileIsNeverOverwrittenWhenUnreadableAndKeepsMalformedEntries(
            GameTestHelper helper) {
        RenderOverrideChecks.userFileIsNeverOverwrittenWhenUnreadableAndKeepsMalformedEntries(
                helper);
    }

    /**
     * See {@link RenderOverrideChecks#userOverrideBeatsPackOverrideUntilReset}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void userOverrideBeatsPackOverrideUntilReset(GameTestHelper helper) {
        RenderOverrideChecks.userOverrideBeatsPackOverrideUntilReset(helper);
    }
}
