package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.server.ServerGestureState;
import com.github.crittscott.somestacks.util.StackMode;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

import java.util.Objects;

import javax.annotation.Nullable;

/**
 * Forge's {@code onItemUseFirst} hook against stack gestures. Forge runs a held item's use-first
 * hook before the clicked block's use method, and Fabric has no such hook, so these tests are
 * Forge-only. The test mod registers a probe item whose hook counts its calls and takes the click.
 */
@GameTestHolder(SomeStacksCommon.MODID)
@PrefixGameTestTemplate(false)
@Mod.EventBusSubscriber(modid = SomeStacksGameTests.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class UseFirstGameTests {
    /** The probe item, set when the item registry is built. */
    @Nullable private static Item probe;

    /** How many times the probe's use-first hook has run. */
    private static int useFirstCalls;

    private UseFirstGameTests() {}

    /**
     * To reproduce: on Forge, hold a modded tool that acts on blocks before they respond (a wrench
     * or configurator that works through Forge's {@code onItemUseFirst}). Hold V in a placement
     * mode and right-click a Storage Stack with it: the tool is deposited and its own action does
     * not happen. Release V and plain-click the stack: the stack's extraction runs and the tool
     * again does nothing. Sneak-click the stack, then plain-click a stone block: the tool acts as
     * usual both times, since the mod claims neither click.
     *
     * <p>Internally the clicks run through vanilla's server block use with the probe item, whose
     * hook returns {@code SUCCESS} and would end each click before the stack's own use.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void claimedStackClicksSkipTheHeldItemsUseFirstHook(GameTestHelper helper) {
        Item item = Objects.requireNonNull(probe, "Use-first probe item was not registered");
        var storage = GameTestScaffold.placeStorage(helper, ORIGIN);
        storage.getItems().setStackInSlot(0, new ItemStack(Items.STONE, 3));
        BlockPos pile = storage.getBlockPos();
        BlockPos stone = pile.south(2);
        helper.getLevel().setBlock(stone, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        useFirstCalls = 0;
        ServerPlayer fake = FakePlayerFactory.getMinecraft(helper.getLevel());
        try (InteractionChecks.PlayerScope scope = new InteractionChecks.PlayerScope(fake)) {
            ServerPlayer player = scope.player;

            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
            check(click(player, pile), "Modified click on the stack was not consumed");
            checkEquals(0, useFirstCalls, "Use-first hook ran before the deposit");
            checkEquals(1, GameTestScaffold.count(storage.getItems(), item), "Probe not deposited");
            check(player.getMainHandItem().isEmpty(), "Deposit left the probe in hand");

            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
            check(click(player, pile), "Plain click on the stack was not consumed");
            checkEquals(0, useFirstCalls, "Use-first hook ran before the extraction");

            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            player.setShiftKeyDown(true);
            click(player, pile);
            checkEquals(1, useFirstCalls, "Sneaking click on the stack skipped the item's hook");
            player.setShiftKeyDown(false);

            click(player, stone);
            checkEquals(2, useFirstCalls, "Plain click on stone skipped the item's hook");
        }
        helper.succeed();
    }

    /**
     * Registers the probe item in the test mod's namespace.
     *
     * @param event the registry event; only its item registry phase registers the probe
     */
    // Retain the 1.20.1 identifier constructor; Forge's removal warning concerns porting to 1.21.
    @SuppressWarnings("removal")
    @SubscribeEvent
    public static void registerProbe(RegisterEvent event) {
        event.register(
                ForgeRegistries.Keys.ITEMS,
                helper -> {
                    probe =
                            new Item(new Item.Properties()) {
                                @Override
                                public InteractionResult onItemUseFirst(
                                        ItemStack stack, UseOnContext context) {
                                    useFirstCalls++;
                                    return InteractionResult.SUCCESS;
                                }
                            };
                    helper.register(
                            new ResourceLocation(SomeStacksGameTests.MOD_ID, "use_first_probe"),
                            probe);
                });
    }

    /** Right-clicks the west face of {@code pos} with the main hand through the real block use. */
    private static boolean click(ServerPlayer player, BlockPos pos) {
        return ForgeGameTestSupport.click(
                player, InteractionHand.MAIN_HAND, InteractionChecks.aim(player, pos, 0.2, 0.2));
    }
}
