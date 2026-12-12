package com.github.crittscott.somestacks.gametest;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;
import net.minecraftforge.registries.RegisterEvent.RegisterHelper;

import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import javax.annotation.Nullable;

/**
 * The development-only GameTest mod on Forge: registers the use-first probe item and every test
 * function, the {@link GameTestCatalog} entries bound to {@link ForgeGameTestSupport#hooks} and the
 * tests of {@link ForgeNativeGameTests}. Datapack test instances supply their structure and timing.
 */
@Mod(SomeStacksGameTests.MOD_ID)
public final class SomeStacksGameTests {
    /** The test mod's id, under which Forge loads this class and its client registrations. */
    public static final String MOD_ID = GameTestCatalog.NAMESPACE;

    /** The probe item, set when the item registry is built. */
    @Nullable private static Item probe;

    /**
     * Subscribes {@link #register} to the registry event on the mod bus.
     *
     * @param context the loading context Forge supplies to the test mod, which provides the mod bus
     */
    public SomeStacksGameTests(FMLJavaModLoadingContext context) {
        RegisterEvent.getBus(context.getModBusGroup()).addListener(SomeStacksGameTests::register);
    }

    /**
     * Registers the probe item into the item registry and the test functions into the test function
     * registry. Forge builds the item registry first, so the probe exists when the catalog's hooks
     * are bound.
     */
    private static void register(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.ITEMS, SomeStacksGameTests::registerProbe);
        event.register(
                Registries.TEST_FUNCTION,
                helper -> {
                    Item useFirstProbe =
                            Objects.requireNonNull(
                                    probe, "Use-first probe item was not registered first");
                    registerAll(
                            helper,
                            GameTestCatalog.testFunctions(
                                    ForgeGameTestSupport.hooks(useFirstProbe)));
                    registerAll(helper, ForgeNativeGameTests.testFunctions());
                });
    }

    private static void registerAll(
            RegisterHelper<Consumer<GameTestHelper>> helper,
            Map<String, Consumer<GameTestHelper>> functions) {
        functions.forEach((name, function) ->
                helper.register(Identifier.fromNamespaceAndPath(MOD_ID, name), function));
    }

    /** Registers the probe item, whose use-first hook records each call and takes the click. */
    private static void registerProbe(RegisterHelper<Item> helper) {
        Identifier id = Identifier.fromNamespaceAndPath(MOD_ID, "use_first_probe");
        Item item =
                new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id))) {
                    @Override
                    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
                        UseFirstChecks.recordUseFirst();
                        return InteractionResult.SUCCESS;
                    }
                };
        helper.register(id, item);
        probe = item;
    }
}
