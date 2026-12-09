package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The render-gallery world builder: that a queued gallery lays out its floor and rows as described
 * and reports the totals it finished with, spread across ticks by the configured placement limit.
 */
@GameTestHolder(SomeStacksCommon.MODID)
@PrefixGameTestTemplate(false)
public final class RenderGalleryGameTests {
    private RenderGalleryGameTests() {}

    /**
     * See {@link RenderGalleryChecks#queuedStorageGalleryBuildsFloorRowsAndCompletionTotals}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE, timeoutTicks = 100)
    public static void queuedStorageGalleryBuildsFloorRowsAndCompletionTotals(
            GameTestHelper helper) {
        ServerPlayer player = NeoForgeGameTestSupport.fakePlayer(helper.getLevel());
        RenderGalleryChecks.queuedStorageGalleryBuildsFloorRowsAndCompletionTotals(helper, player);
    }

    /**
     * See {@link RenderGalleryChecks#queuedStorageGallerySpreadsWorkAcrossTicks}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(batch = "somestacks_gallery_budget", template = NeoForgeGameTestSupport.TEMPLATE)
    public static void queuedStorageGallerySpreadsWorkAcrossTicks(GameTestHelper helper) {
        ServerPlayer player = NeoForgeGameTestSupport.fakePlayer(helper.getLevel());
        RenderGalleryChecks.queuedStorageGallerySpreadsWorkAcrossTicks(helper, player);
    }

    /**
     * See {@link RenderGalleryChecks#queuedBarGalleryBuildsRowsAndFillsBars}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void queuedBarGalleryBuildsRowsAndFillsBars(GameTestHelper helper) {
        ServerPlayer player = NeoForgeGameTestSupport.fakePlayer(helper.getLevel());
        RenderGalleryChecks.queuedBarGalleryBuildsRowsAndFillsBars(helper, player);
    }

    /**
     * See {@link RenderGalleryChecks#namespaceSelectionIgnoresCaseAndReportsSkips}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void namespaceSelectionIgnoresCaseAndReportsSkips(GameTestHelper helper) {
        RenderGalleryChecks.namespaceSelectionIgnoresCaseAndReportsSkips(helper);
    }
}
