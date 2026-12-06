package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * The render-gallery world builder: that a queued gallery lays out its floor and rows as described
 * and reports the totals it finished with, spread across ticks by the configured placement limit.
 * Also the render tools' client data: the user override file that {@code /ss write changed} saves,
 * override layer precedence, and Bar texture mapping files.
 */
@GameTestHolder(SomeStacksCommon.MODID)
@PrefixGameTestTemplate(false)
public final class RenderGalleryGameTests {
    private RenderGalleryGameTests() {}

    /**
     * Loader entry point for {@link
     * RenderGalleryChecks#queuedStorageGalleryBuildsFloorRowsAndCompletionTotals}; see that method
     * for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE, timeoutTicks = 100)
    public static void queuedStorageGalleryBuildsFloorRowsAndCompletionTotals(
            GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.getMinecraft(helper.getLevel());
        RenderGalleryChecks.queuedStorageGalleryBuildsFloorRowsAndCompletionTotals(helper, player);
    }

    /**
     * See {@link RenderGalleryChecks#queuedStorageGallerySpreadsWorkAcrossTicks}. Its own batch
     * keeps every other gallery out of the queue it ticks.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE, batch = "somestacks_gallery_budget")
    public static void queuedStorageGallerySpreadsWorkAcrossTicks(GameTestHelper helper) {
        RenderGalleryChecks.queuedStorageGallerySpreadsWorkAcrossTicks(
                helper, FakePlayerFactory.getMinecraft(helper.getLevel()));
    }

    /**
     * See {@link RenderGalleryChecks#commandsEnforcePolicyAndGalleryPermissions} for permissions
     * and manual checks.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE, batch = "somestacks_commands")
    public static void commandsEnforcePolicyAndGalleryPermissions(GameTestHelper helper) {
        RenderGalleryChecks.commandsEnforcePolicyAndGalleryPermissions(
                helper, FakePlayerFactory.getMinecraft(helper.getLevel()));
    }

    /**
     * See {@link RenderGalleryChecks#galleryItemsAreInIdOrderWithoutDeniedItems}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE, batch = "somestacks_commands")
    public static void galleryItemsAreInIdOrderWithoutDeniedItems(GameTestHelper helper) {
        RenderGalleryChecks.galleryItemsAreInIdOrderWithoutDeniedItems(helper);
    }

    /**
     * See {@link RenderOverrideChecks#barMappingFilesParseTintsAndKeepGoodEntries}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void barMappingFilesParseTintsAndKeepGoodEntries(GameTestHelper helper) {
        RenderOverrideChecks.barMappingFilesParseTintsAndKeepGoodEntries(helper);
    }

    /**
     * See {@link RenderOverrideChecks#malformedFieldsKeepTheEntrysValidFields}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void malformedFieldsKeepTheEntrysValidFields(GameTestHelper helper) {
        RenderOverrideChecks.malformedFieldsKeepTheEntrysValidFields(helper);
    }

    /**
     * See {@link
     * RenderOverrideChecks#userFileIsNeverOverwrittenWhenUnreadableAndKeepsMalformedEntries}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void userFileIsNeverOverwrittenWhenUnreadableAndKeepsMalformedEntries(
            GameTestHelper helper) {
        RenderOverrideChecks.userFileIsNeverOverwrittenWhenUnreadableAndKeepsMalformedEntries(
                helper);
    }

    /**
     * See {@link RenderOverrideChecks#userOverrideBeatsPackOverrideUntilReset}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void userOverrideBeatsPackOverrideUntilReset(GameTestHelper helper) {
        RenderOverrideChecks.userOverrideBeatsPackOverrideUntilReset(helper);
    }
}
