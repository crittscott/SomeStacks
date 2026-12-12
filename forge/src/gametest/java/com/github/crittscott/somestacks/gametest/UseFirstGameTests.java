package com.github.crittscott.somestacks.gametest;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

import java.util.Objects;

import javax.annotation.Nullable;

/**
 * The Forge use-first test and the probe item whose {@code onItemUseFirst} {@link UseFirstChecks}
 * counts, registered in the test mod's namespace. It stays out of the {@link GameTestCatalog}
 * because the probe overrides Forge's own {@code Item.onItemUseFirst}.
 */
public final class UseFirstGameTests {
    /** The probe item, set when the item registry is built. */
    @Nullable private static Item probe;

    private UseFirstGameTests() {}

    /**
     * See {@link UseFirstChecks#claimedStackClicksSkipTheHeldItemsUseFirstHook}.
     *
     * @param helper the GameTest helper running this test
     */
    public static void claimedStackClicksSkipTheHeldItemsUseFirstHook(GameTestHelper helper) {
        UseFirstChecks.claimedStackClicksSkipTheHeldItemsUseFirstHook(
                helper,
                ForgeGameTestSupport.HOOKS.playerFactory(helper),
                Objects.requireNonNull(probe, "Use-first probe item was not registered"));
    }

    /**
     * Registers the probe item, whose use-first hook records each call and takes the click.
     * Subscribed to the mod bus by {@link SomeStacksGameTests}.
     *
     * @param event the registry event; only the item registry is handled
     */
    static void registerProbe(RegisterEvent event) {
        event.register(
                ForgeRegistries.Keys.ITEMS,
                helper -> {
                    ResourceLocation id =
                            ResourceLocation.fromNamespaceAndPath(
                                    SomeStacksGameTests.MOD_ID, "use_first_probe");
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
                    probe = item;
                });
    }
}
