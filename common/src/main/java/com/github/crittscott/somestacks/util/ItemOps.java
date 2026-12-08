package com.github.crittscott.somestacks.util;

import com.github.crittscott.somestacks.ServerConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.lighting.LightEngine;

/**
 * Item handling shared by all three stack types: what a hand can accept, how a taken stack reaches
 * the player, how a broken block sheds its contents, and how stored items add up to a light level.
 */
public final class ItemOps {
    private ItemOps() {}

    /** Divides a stored block's own emission to give the light one slot holding it adds. */
    private static final int LIGHT_SHARE_DIVISOR = 4;

    /**
     * Whether an extraction may land in this hand: it must be empty, or hold the same item and data
     * components with room left. This keeps a player's hand from being swapped out mid-gesture.
     *
     * @param hand the stack currently in the hand; not modified
     * @param offer the stack the extraction would hand over; not modified
     * @return false if {@code offer} is empty; otherwise true if the hand is empty or can stack at
     *     least one more of {@code offer}
     */
    public static boolean canTakeIntoHand(ItemStack hand, ItemStack offer) {
        if (offer.isEmpty()) return false;
        if (hand.isEmpty()) return true;
        return ItemStack.isSameItemSameComponents(hand, offer)
                && hand.getCount() < hand.getMaxStackSize();
    }

    /**
     * Moves as much of {@code incoming} into {@code hand} as it will hold, growing the hand in
     * place. The caller shrinks the source by the amount reported.
     *
     * @param hand the stack to grow; nothing moves when it is empty
     * @param incoming the source stack; not modified
     * @return how many items moved, zero when the two do not stack
     */
    public static int mergeIntoStack(ItemStack hand, ItemStack incoming) {
        if (hand.isEmpty() || incoming.isEmpty()) return 0;
        if (!ItemStack.isSameItemSameComponents(hand, incoming)) return 0;
        int can = Math.min(incoming.getCount(), hand.getMaxStackSize() - hand.getCount());
        hand.grow(can);
        return can;
    }

    /**
     * Drops every nonempty handler slot at the block position without mutating the handler.
     *
     * @param handler the slots whose stacks are dropped
     * @param level the level to drop the items into
     * @param pos the block position to drop the items at
     */
    public static void dropAllItems(SlotAccess handler, Level level, BlockPos pos) {
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
            }
        }
    }

    /**
     * Puts an extracted stack in the player's hand, merging with what is already there, and drops
     * whatever will not fit at their feet.
     *
     * @param player the player receiving the stack
     * @param hand the hand the stack goes into
     * @param taken the extracted stack; it becomes the hand's stack when the hand is empty, and is
     *     otherwise shrunk by the amount merged
     */
    public static void giveToPlayerOrDrop(Player player, InteractionHand hand, ItemStack taken) {
        ItemStack handStack = player.getItemInHand(hand);

        if (handStack.isEmpty()) {
            player.setItemInHand(hand, taken);
            taken = ItemStack.EMPTY;
        } else {
            int moved = mergeIntoStack(handStack, taken);
            taken.shrink(moved);
            player.setItemInHand(hand, handStack);
        }

        if (!taken.isEmpty()) {
            player.drop(taken, false);
        }
    }

    /**
     * Whether every slot in the handler is empty.
     *
     * @param handler the slots to check
     * @return true if no slot holds an item
     */
    public static boolean isHandlerEmpty(SlotAccess handler) {
        for (int i = 0; i < handler.getSlots(); i++) {
            if (!handler.getStackInSlot(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /**
     * Adds each occupied slot's BlockItem light emission divided by {@link #LIGHT_SHARE_DIVISOR},
     * rounded down per slot, and caps the sum at the vanilla maximum of 15.
     *
     * @param handler the stored slots
     * @return the light level, from 0 to 15
     */
    public static int calculateLightLevelFromItems(SlotAccess handler) {
        int totalLight = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BlockItem bi) {
                int blockLight = bi.getBlock().defaultBlockState().getLightEmission();
                totalLight += blockLight / LIGHT_SHARE_DIVISOR;
            }
        }
        return Math.min(totalLight, LightEngine.MAX_LEVEL);
    }

    /**
     * Whether the server config bars this item's namespace. Disabled contents may still be removed.
     *
     * @param stack the stack to check
     * @return true if the item's mod is disabled; false for an empty stack
     */
    public static boolean isItemFromDisabledMod(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }

        Identifier itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return ServerConfig.isModDisabled(itemId.getNamespace());
    }

    /**
     * {@link #isItemFromDisabledMod} for a deposit path, telling the player when it refuses.
     *
     * @param stack the stack being deposited
     * @param player the player shown the overlay message when the deposit is refused
     * @return true if the item's mod is disabled and the deposit must be refused
     */
    public static boolean checkDisabledModAndNotify(ItemStack stack, Player player) {
        if (isItemFromDisabledMod(stack)) {
            String modId = BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
            player.sendOverlayMessage(
                    Component.translatable("somestacks.message.disabled_mod", modId));
            return true;
        }
        return false;
    }

    /**
     * Whether the server config bars this item by id. Disabled contents may still be removed.
     *
     * @param stack the stack to check
     * @return true if the item is disabled; false for an empty stack
     */
    public static boolean isItemDisabled(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }

        Identifier itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return ServerConfig.isItemDisabled(itemId);
    }

    /**
     * {@link #isItemDisabled} for a deposit path, telling the player when it refuses.
     *
     * @param stack the stack being deposited
     * @param player the player shown the overlay message when the deposit is refused
     * @return true if the item is disabled and the deposit must be refused
     */
    public static boolean checkDisabledItemAndNotify(ItemStack stack, Player player) {
        if (isItemDisabled(stack)) {
            Identifier itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
            player.sendOverlayMessage(
                    Component.translatable("somestacks.message.disabled_item", itemId.toString()));
            return true;
        }
        return false;
    }
}
