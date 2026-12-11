package com.github.crittscott.somestacks.gametest;

import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.TestFunction;

import java.util.Collection;

/**
 * The {@code fabric-gametest} entry point that generates the {@link GameTestCatalog} tests for
 * Fabric.
 */
public final class SomeStacksGameTests {
    /**
     * Creates the entry point; Fabric Loader instantiates it as a {@code fabric-gametest}
     * entrypoint.
     */
    public SomeStacksGameTests() {}

    /**
     * The catalog tests that run on Fabric.
     *
     * @return those tests, bound to {@link FabricGameTestSupport#HOOKS}
     */
    @GameTestGenerator
    public static Collection<TestFunction> catalogTests() {
        return GameTestCatalog.testFunctions(FabricGameTestSupport.HOOKS);
    }
}
