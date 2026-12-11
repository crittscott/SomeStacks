package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.Objects;

import javax.annotation.Nullable;

/**
 * NeoForge delegates for {@link UseFirstChecks}, and the probe item whose {@code onItemUseFirst}
 * the check counts, registered in the test mod's namespace.
 */
@GameTestHolder(SomeStacksCommon.MODID)
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = SomeStacksGameTests.MOD_ID)
public final class UseFirstGameTests {
    /** The probe item, set when the item registry is built. */
    @Nullable private static Item probe;

    private UseFirstGameTests() {}

    /**
     * See {@link UseFirstChecks#claimedStackClicksSkipTheHeldItemsUseFirstHook}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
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
