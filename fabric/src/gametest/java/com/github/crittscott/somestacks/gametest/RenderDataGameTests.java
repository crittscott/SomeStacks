package com.github.crittscott.somestacks.gametest;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/**
 * Client resource-pack data rules that need no client: Bar texture mapping parsing and the
 * resource-pack render-override layer's rank against the player's own overrides.
 */
public final class RenderDataGameTests implements FabricGameTest {
    /**
     * Creates the test holder; Fabric Loader instantiates it as a {@code fabric-gametest}
     * entrypoint.
     */
    public RenderDataGameTests() {}

    /**
     * See {@link RenderDataChecks#barMappingFilesParseTintsAndKeepGoodEntries}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void barMappingFilesParseTintsAndKeepGoodEntries(GameTestHelper helper) {
        RenderDataChecks.barMappingFilesParseTintsAndKeepGoodEntries(helper);
    }

    /**
     * See {@link RenderDataChecks#userOverrideBeatsPackOverrideUntilReset}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void userOverrideBeatsPackOverrideUntilReset(GameTestHelper helper) {
        RenderDataChecks.userOverrideBeatsPackOverrideUntilReset(helper);
    }
}
