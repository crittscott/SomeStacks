package com.github.crittscott.somestacks.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import javax.annotation.Nullable;

/**
 * The development-only GameTest mod. It registers a test function for every {@link GameTestCatalog}
 * test listed for NeoForge and for each of NeoForge's own tests, then their environments and test
 * instances through {@link GameTestCatalog#registerInstances}, so no test is declared in a data
 * pack; it checks at server start that every function has an instance; and it registers the probe
 * item {@link UseFirstChecks} counts.
 */
@Mod(SomeStacksGameTests.MOD_ID)
public final class SomeStacksGameTests {
    /** The mod id of this development-only GameTest mod. */
    public static final String MOD_ID = "somestacks_gametest";

    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
            DeferredRegister.create(BuiltInRegistries.TEST_FUNCTION, MOD_ID);

    /** The use-first probe item, set when the item registry is built. */
    @Nullable private static Item useFirstProbe;

    private final List<GameTestCatalog.Test> tests = new ArrayList<>();

    /**
     * Registers the test functions and the listeners that register the test instances and the probe
     * item and check the instances at server start; NeoForge constructs this {@code @Mod} class at
     * mod loading.
     *
     * @param modBus the mod event bus the registrations attach to
     */
    public SomeStacksGameTests(IEventBus modBus) {
        tests.addAll(GameTestCatalog.testsFor(NeoForgeGameTestSupport.hooks()));
        tests.addAll(NeoForgePlatformGameTests.tests());
        tests.addAll(NeoForgeTransferGameTests.tests());
        for (GameTestCatalog.Test test : tests) {
            Consumer<GameTestHelper> body = test.body();
            TEST_FUNCTIONS.register(test.id().getPath(), () -> body);
        }
        TEST_FUNCTIONS.register(modBus);
        modBus.addListener(this::registerTests);
        modBus.addListener(SomeStacksGameTests::registerUseFirstProbe);
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) ->
                GameTestCatalog.checkEveryTestHasAnInstance(event.getServer(), tests));
    }

    /** Registers the tests' environments and instances through NeoForge's event. */
    private void registerTests(RegisterGameTestsEvent event) {
        GameTestCatalog.registerInstances(
                tests,
                (id, definition) -> event.registerEnvironment(id, definition),
                event::registerTest);
    }

    /**
     * Registers the probe item, whose use-first hook records each call and takes the click.
     *
     * @param event the registry event; only the item registry is handled
     */
    private static void registerUseFirstProbe(RegisterEvent event) {
        event.register(
                Registries.ITEM,
                helper -> {
                    Identifier id = Identifier.fromNamespaceAndPath(MOD_ID, "use_first_probe");
                    Item item =
                            new Item(
                                    new Item.Properties()
                                            .setId(ResourceKey.create(Registries.ITEM, id))) {
                                @Override
                                public InteractionResult onItemUseFirst(
                                        ItemStack stack, UseOnContext context) {
                                    UseFirstChecks.recordUseFirst();
                                    return InteractionResult.SUCCESS;
                                }
                            };
                    helper.register(id, item);
                    useFirstProbe = item;
                });
    }

    /**
     * The probe item whose use-first hook calls {@link UseFirstChecks#recordUseFirst} and takes the
     * click.
     *
     * @return the registered probe item
     */
    public static Item useFirstProbe() {
        return Objects.requireNonNull(useFirstProbe, "Use-first probe item was not registered");
    }
}
