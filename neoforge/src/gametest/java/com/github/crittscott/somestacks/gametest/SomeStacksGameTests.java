package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Consumer;

/**
 * Development-only mod that registers the NeoForge GameTest functions: every {@link
 * GameTestCatalog} test listed for NeoForge, and the NeoForge-only test in {@link
 * UseFirstGameTests}. Each function's test instance, which supplies its structure, timeout, and
 * test environment, is the datapack file named as its id.
 */
@Mod(SomeStacksGameTests.MOD_ID)
public final class SomeStacksGameTests {
    /** The mod id of this development-only GameTest mod. */
    public static final String MOD_ID = "somestacks_gametest";

    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
            DeferredRegister.create(BuiltInRegistries.TEST_FUNCTION, SomeStacksCommon.MODID);

    static {
        GameTestCatalog.testFunctions(NeoForgeGameTestSupport.HOOKS)
                .forEach((id, function) -> TEST_FUNCTIONS.register(id.getPath(), () -> function));
        TEST_FUNCTIONS.register(
                "claimed_stack_clicks_skip_the_held_items_use_first_hook",
                () -> UseFirstGameTests::claimedStackClicksSkipTheHeldItemsUseFirstHook);
    }

    /**
     * Registers this mod's test functions.
     *
     * @param modBus this mod's event bus, which receives the test-function register
     */
    public SomeStacksGameTests(IEventBus modBus) {
        TEST_FUNCTIONS.register(modBus);
    }
}
