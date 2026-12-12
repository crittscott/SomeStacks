package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegisterEvent;

import java.util.function.Consumer;

/**
 * Development-only mod that registers the Forge GameTest functions: every {@link GameTestCatalog}
 * test listed for Forge, and the Forge-only tests in {@link ProtectionGameTests} and {@link
 * UseFirstGameTests}. Each function's test instance, which supplies its structure, timeout, and
 * test environment, is the datapack file named as its id.
 */
@Mod(SomeStacksGameTests.MOD_ID)
public final class SomeStacksGameTests {
    /** The mod id of this development-only GameTest mod. */
    public static final String MOD_ID = "somestacks_gametest";

    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
            DeferredRegister.create(Registries.TEST_FUNCTION, SomeStacksCommon.MODID);

    static {
        GameTestCatalog.testFunctions(ForgeGameTestSupport.HOOKS)
                .forEach((id, function) -> TEST_FUNCTIONS.register(id.getPath(), () -> function));
        TEST_FUNCTIONS.register(
                "automation_actor_discards_client_messages",
                () -> ProtectionGameTests::automationActorDiscardsClientMessages);
        TEST_FUNCTIONS.register(
                "claimed_stack_clicks_skip_the_held_items_use_first_hook",
                () -> UseFirstGameTests::claimedStackClicksSkipTheHeldItemsUseFirstHook);
    }

    /**
     * Registers this mod's test functions and the use-first probe item.
     *
     * @param context Forge's loading context for this mod, whose mod bus group receives the
     *     test-function register and the probe item's registration
     */
    public SomeStacksGameTests(FMLJavaModLoadingContext context) {
        BusGroup modBus = context.getModBusGroup();
        TEST_FUNCTIONS.register(modBus);
        RegisterEvent.getBus(modBus).addListener(UseFirstGameTests::registerProbe);
    }
}
