package com.github.crittscott.somestacks.gametest;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

/**
 * Registers the {@link GameTestCatalog} tests listed for Fabric as test functions; Fabric Loader
 * runs it as this development-only mod's {@code main} entrypoint. Each function's test instance,
 * which supplies its structure, timeout, and test environment, is the datapack file named as its
 * id. The Fabric-only tests are {@code @GameTest} methods of the {@code fabric-gametest}
 * entrypoints instead.
 */
public final class SomeStacksGameTests implements ModInitializer {
    /** Creates the entrypoint; Fabric Loader instantiates it. */
    public SomeStacksGameTests() {}

    @Override
    public void onInitialize() {
        GameTestCatalog.testFunctions(FabricGameTestSupport.HOOKS)
                .forEach((id, function) ->
                        Registry.register(BuiltInRegistries.TEST_FUNCTION, id, function));
    }
}
