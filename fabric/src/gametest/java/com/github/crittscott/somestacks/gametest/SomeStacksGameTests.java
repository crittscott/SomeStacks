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
     * entrypoint, and vanilla's GameTest registry instantiates it to call {@link #catalogTests}.
     */
    public SomeStacksGameTests() {}

    /**
     * The catalog tests, for Fabric.
     *
     * @return those tests, bound to {@link FabricGameTestSupport#HOOKS}
     */
    @GameTestGenerator
    public static Collection<TestFunction> catalogTests() {
        return GameTestCatalog.testFunctions(FabricGameTestSupport.HOOKS);
    }
}
