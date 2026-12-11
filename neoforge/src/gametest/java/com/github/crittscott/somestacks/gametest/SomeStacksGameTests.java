package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.TestFunction;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.gametest.GameTestHolder;

import java.util.Collection;

/**
 * Development-only mod entry point that makes NeoForge discover this source set's GameTests, and
 * the holder that generates the {@link GameTestCatalog} tests for NeoForge.
 */
@Mod(SomeStacksGameTests.MOD_ID)
@GameTestHolder(SomeStacksCommon.MODID)
public final class SomeStacksGameTests {
    /** Mod id of this GameTest mod, as declared in its {@code neoforge.mods.toml}. */
    public static final String MOD_ID = "somestacks_gametest";

    /** Constructed by NeoForge when it loads the {@code @Mod} class; registers nothing. */
    public SomeStacksGameTests() {}

    /**
     * The catalog tests that run on NeoForge.
     *
     * @return those tests, bound to {@link NeoForgeGameTestSupport#HOOKS}
     */
    @GameTestGenerator
    public static Collection<TestFunction> catalogTests() {
        return GameTestCatalog.testFunctions(NeoForgeGameTestSupport.HOOKS);
    }
}
