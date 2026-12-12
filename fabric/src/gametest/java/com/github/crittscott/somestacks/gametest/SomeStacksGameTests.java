package com.github.crittscott.somestacks.gametest;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.registry.DynamicRegistrySetupCallback;
import net.fabricmc.fabric.api.event.registry.DynamicRegistryView;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestInstance;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The development-only GameTest mod's initializer: registers the catalog's Fabric tests and
 * Fabric's own as test functions, the protection hooks they arm, and, when the server loads its
 * registries, their environments and test instances.
 */
public final class SomeStacksGameTests implements ModInitializer {
    private static final List<GameTestCatalog.Test> TESTS = tests();

    /** Creates the initializer; Fabric instantiates it from the test mod's main entrypoint. */
    public SomeStacksGameTests() {}

    @Override
    public void onInitialize() {
        ProtectionGameTests.registerHooks();
        for (GameTestCatalog.Test test : TESTS) {
            Registry.register(BuiltInRegistries.TEST_FUNCTION, test.id(), test.body());
        }
        DynamicRegistrySetupCallback.EVENT.register(SomeStacksGameTests::registerGameTests);
    }

    /**
     * Registers each environment the tests name, then each test's instance in its environment, into
     * the registries the server is about to fill from its data packs.
     */
    // Fabric's GameTest API makes test instances only from @GameTest methods, one method per test,
    // so the catalog's tests are added here, where Fabric hands over the registries being loaded
    // before the data packs fill them.
    private static void registerGameTests(DynamicRegistryView registries) {
        Optional<Registry<TestEnvironmentDefinition<?>>> environmentRegistry =
                registries.getOptional(Registries.TEST_ENVIRONMENT);
        Optional<Registry<GameTestInstance>> instanceRegistry =
                registries.getOptional(Registries.TEST_INSTANCE);
        // The callback fires once for each group of registries the server loads; only one group
        // holds the test registries, and it holds both.
        if (environmentRegistry.isEmpty() && instanceRegistry.isEmpty()) return;
        if (environmentRegistry.isEmpty() || instanceRegistry.isEmpty()) {
            throw new IllegalStateException(
                    "Test environments and test instances load in different registry groups");
        }
        GameTestCatalog.registerInstances(
                TESTS,
                (id, definition) ->
                        Registry.registerForHolder(environmentRegistry.get(), id, definition),
                (id, instance) -> Registry.register(instanceRegistry.get(), id, instance));
    }

    private static List<GameTestCatalog.Test> tests() {
        List<GameTestCatalog.Test> tests =
                new ArrayList<>(GameTestCatalog.tests(FabricGameTestSupport.HOOKS));
        tests.addAll(ConfigurationGameTests.tests());
        tests.addAll(FabricTransferGameTests.tests());
        tests.addAll(InteractionGameTests.tests());
        tests.addAll(ProtectionGameTests.tests());
        return List.copyOf(tests);
    }
}
