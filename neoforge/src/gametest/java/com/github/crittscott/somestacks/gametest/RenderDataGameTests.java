package com.github.crittscott.somestacks.gametest;

import net.minecraft.gametest.framework.GameTestHelper;

/**
 * Client resource-pack data rules that need no client: Bar texture mapping parsing and the
 * resource-pack render-override layer's rank against the player's own overrides.
 */
public final class RenderDataGameTests {
    private RenderDataGameTests() {}

    /**
     * See {@link RenderDataChecks#barMappingFilesParseTintsAndKeepGoodEntries}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void barMappingFilesParseTintsAndKeepGoodEntries(GameTestHelper helper) {
        RenderDataChecks.barMappingFilesParseTintsAndKeepGoodEntries(helper);
    }

    /**
     * See {@link RenderDataChecks#userOverrideBeatsPackOverrideUntilReset}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void userOverrideBeatsPackOverrideUntilReset(GameTestHelper helper) {
        RenderDataChecks.userOverrideBeatsPackOverrideUntilReset(helper);
    }
}
