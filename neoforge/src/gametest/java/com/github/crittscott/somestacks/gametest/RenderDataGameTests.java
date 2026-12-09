package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Client resource-pack data rules that need no client: Bar texture mapping parsing and the
 * resource-pack render-override layer's rank against the player's own overrides.
 */
@GameTestHolder(SomeStacksCommon.MODID)
@PrefixGameTestTemplate(false)
public final class RenderDataGameTests {
    private RenderDataGameTests() {}

    /**
     * See {@link RenderDataChecks#barMappingFilesParseTintsAndKeepGoodEntries}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void barMappingFilesParseTintsAndKeepGoodEntries(GameTestHelper helper) {
        RenderDataChecks.barMappingFilesParseTintsAndKeepGoodEntries(helper);
    }

    /**
     * See {@link RenderDataChecks#userOverrideBeatsPackOverrideUntilReset}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void userOverrideBeatsPackOverrideUntilReset(GameTestHelper helper) {
        RenderDataChecks.userOverrideBeatsPackOverrideUntilReset(helper);
    }
}
