package com.github.crittscott.somestacks.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The development-only GameTest mod: registers the catalog's NeoForge tests and NeoForge's own as
 * test functions, and, when the server loads its registries, their environments and test instances.
 */
@Mod(SomeStacksGameTests.MOD_ID)
public final class SomeStacksGameTests {
    /** Mod id of this development-only GameTest mod. */
    public static final String MOD_ID = "somestacks_gametest";

    private static final List<GameTestCatalog.Test> TESTS = tests();

    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
            DeferredRegister.create(BuiltInRegistries.TEST_FUNCTION, MOD_ID);

    /**
     * Mod constructor: registers the test functions, and the listener that registers their
     * environments and test instances, on the mod bus.
     *
     * @param modBus this mod's event bus
     */
    public SomeStacksGameTests(IEventBus modBus) {
        for (GameTestCatalog.Test test : TESTS) {
            TEST_FUNCTIONS.register(test.id().getPath(), test::body);
        }
        TEST_FUNCTIONS.register(modBus);
        modBus.addListener(SomeStacksGameTests::registerGameTests);
    }

    /** Registers each environment the tests name, then each test's instance in its environment. */
    private static void registerGameTests(RegisterGameTestsEvent event) {
        GameTestCatalog.registerInstances(TESTS, event::registerEnvironment, event::registerTest);
    }

    private static List<GameTestCatalog.Test> tests() {
        List<GameTestCatalog.Test> tests =
                new ArrayList<>(GameTestCatalog.tests(NeoForgeGameTestSupport.HOOKS));
        tests.addAll(ConfigurationGameTests.tests());
        tests.addAll(NeoForgeTransferGameTests.tests());
        tests.addAll(ProtectionGameTests.tests());
        tests.addAll(UseFirstGameTests.tests());
        return List.copyOf(tests);
    }
}
