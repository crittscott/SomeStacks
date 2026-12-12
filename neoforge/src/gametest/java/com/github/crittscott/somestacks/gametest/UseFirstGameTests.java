package com.github.crittscott.somestacks.gametest;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.Objects;

import javax.annotation.Nullable;

/**
 * NeoForge's use-first GameTest, NeoForge only because Fabric has no use-first item hook, and the
 * probe item whose {@code onItemUseFirst} the check counts, registered in the test mod's namespace.
 */
@EventBusSubscriber(modid = SomeStacksGameTests.MOD_ID)
public final class UseFirstGameTests {
    /** The probe item, set when the item registry is built. */
    @Nullable private static Item probe;

    private UseFirstGameTests() {}

    /**
     * See {@link UseFirstChecks#claimedStackClicksSkipTheHeldItemsUseFirstHook}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void claimedStackClicksSkipTheHeldItemsUseFirstHook(GameTestHelper helper) {
        UseFirstChecks.claimedStackClicksSkipTheHeldItemsUseFirstHook(
                helper,
                NeoForgeGameTestSupport.HOOKS.playerFactory(helper),
                Objects.requireNonNull(probe, "Use-first probe item was not registered"));
    }

    /**
     * Registers the probe item, whose use-first hook records each call and takes the click.
     *
     * @param event the registry event; only the item registry is handled
     */
    @SubscribeEvent
    public static void registerProbe(RegisterEvent event) {
        event.register(
                Registries.ITEM,
                helper -> {
                    Identifier id =
                            Identifier.fromNamespaceAndPath(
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
