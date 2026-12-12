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
    /** The mod id of the GameTest mod, matching its {@code META-INF/mods.toml}. */
    public static final String MOD_ID = "somestacks_gametest";

    /** Creates the GameTest mod instance; Forge instantiates it reflectively from {@code @Mod}. */
    public SomeStacksGameTests() {}

    /**
     * The catalog tests that run on Forge.
     *
     * @return those tests, bound to {@link ForgeGameTestSupport#HOOKS}
     */
    @GameTestGenerator
    public static Collection<TestFunction> catalogTests() {
        return GameTestCatalog.testFunctions(ForgeGameTestSupport.HOOKS);
    }
}
