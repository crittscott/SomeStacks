package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;
import static com.github.crittscott.somestacks.gametest.InteractionChecks.HAND;

import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.server.ServerGestureState;
import com.github.crittscott.somestacks.util.StackMode;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.function.Function;

/**
 * A held item's {@code onItemUseFirst} hook against stack gestures. Forge and NeoForge run that
 * hook before the clicked block's use methods; Fabric has no such hook, so only those two loaders
 * register this check, each with a probe item whose hook calls {@link #recordUseFirst} and takes
 * the click.
 */
public final class UseFirstChecks {
    /** How many times a probe item's use-first hook has run since the check last reset it. */
    private static int useFirstCalls;

    private UseFirstChecks() {}

    /** Counts one run of a probe item's use-first hook; called by the loaders' probe items. */
    public static void recordUseFirst() {
        useFirstCalls++;
    }

    /**
     * A stack click the mod claims also denies the held item's use-first hook, while a click it
     * does not claim leaves that hook to act.
     *
     * <p>To reproduce: on Forge or NeoForge, hold a modded tool that acts on blocks before they
     * respond (a wrench or configurator that works through the loader's {@code onItemUseFirst}).
     * Hold the Stack Modifier in Storage mode and right-click a Storage Stack with it: the tool is
     * deposited and its own action does not happen. Release the modifier and plain-click the stack:
     * the stack takes the click as an extraction, and the tool again does nothing. Sneak-click the
     * stack, then plain-click a stone block: the tool acts as usual both times, since the mod
     * claims neither click.
     *
     * <p>Internally the clicks run through vanilla's server block use with the probe item, whose
     * hook returns {@code SUCCESS} and would end each click before the stack's own use.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     * @param probe the loader's probe item, whose use-first hook calls {@link #recordUseFirst}
     */
    public static void claimedStackClicksSkipTheHeldItemsUseFirstHook(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory, Item probe) {
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, ORIGIN);
        storage.getItems()
                .insertItem(InteractionChecks.STORAGE_CENTER, new ItemStack(Items.STONE, 3));
        BlockPos pile = storage.getBlockPos();
        BlockPos stone = pile.south(2);
        helper.getLevel().setBlock(stone, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        useFirstCalls = 0;
        ServerPlayer player = playerFactory.apply(new ItemStack(probe));
        try {
            ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
            check(click(player, pile), "Modified click on the stack was not consumed");
            checkEquals(0, useFirstCalls, "Use-first hook ran before the deposit");
            checkEquals(
                    1, GameTestScaffold.count(storage.getItems(), probe), "Probe not deposited");
            check(player.getMainHandItem().isEmpty(), "Deposit left the probe in hand");

            player.setItemInHand(HAND, new ItemStack(probe));
            ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
            check(click(player, pile), "Plain click on the stack was not consumed");
            checkEquals(0, useFirstCalls, "Use-first hook ran before the extraction");

            player.setShiftKeyDown(true);
            click(player, pile);
            checkEquals(1, useFirstCalls, "Sneaking click on the stack skipped the item's hook");
            player.setShiftKeyDown(false);

            click(player, stone);
            checkEquals(2, useFirstCalls, "Plain click on stone skipped the item's hook");
        } finally {
            player.setShiftKeyDown(false);
            player.setItemInHand(HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /** Right-clicks the west face of {@code pos} at its center through the real block use. */
    private static boolean click(ServerPlayer player, BlockPos pos) {
        return InteractionChecks.use(player, InteractionChecks.aim(player, pos, 0.5, 0.5, 0.5));
    }
}
