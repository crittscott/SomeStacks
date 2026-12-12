package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;

import java.util.Collection;

/**
 * Development-only mod entry point that makes Forge discover this source set's GameTests, and the
 * holder that generates the {@link GameTestCatalog} tests for Forge.
 */
@Mod(SomeStacksGameTests.MOD_ID)
@GameTestHolder(SomeStacksCommon.MODID)
public final class SomeStacksGameTests {
    /** Mod id of the development-only test mod, separate from the shipped mod's id. */
    public static final String MOD_ID = "somestacks_gametest";

    /**
     * Called by Forge when it loads this mod, and by vanilla's GameTest registry to call {@link
     * #catalogTests}; registers nothing itself.
     */
    public SomeStacksGameTests() {}

    /**
     * The catalog tests, for Forge.
     *
     * @return those tests, bound to {@link ForgeGameTestSupport#HOOKS}
     */
    @GameTestGenerator
    public static Collection<TestFunction> catalogTests() {
        return GameTestCatalog.testFunctions(ForgeGameTestSupport.HOOKS);
    }
}
