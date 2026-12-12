package com.github.crittscott.somestacks.gametest;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/**
 * Registers the catalog tests that run on Fabric as test functions. Fabric API builds test
 * functions and their test instances in code only for {@code @GameTest} methods; a catalog test's
 * test instance is a datapack file instead, which the game test server runs as it runs Fabric's.
 */
public final class SomeStacksGameTests implements ModInitializer {
    /** Creates the initializer Fabric instantiates from the {@code main} entrypoint. */
    public SomeStacksGameTests() {}

    @Override
    public void onInitialize() {
        GameTestCatalog.testFunctions(FabricGameTestSupport.HOOKS)
                .forEach((path, function) ->
                        Registry.register(
                                BuiltInRegistries.TEST_FUNCTION,
                                Identifier.fromNamespaceAndPath(GameTestCatalog.NAMESPACE, path),
                                function));
    }
}
