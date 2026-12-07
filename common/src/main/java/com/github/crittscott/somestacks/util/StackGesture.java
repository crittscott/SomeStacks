package com.github.crittscott.somestacks.util;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;

/**
 * Pure gesture intent; target resolution, authority, and loader packet behavior stay with their
 * callers.
 */
public enum StackGesture {
    /** No stack gesture; the click is left to vanilla handling. */
    NONE,
    /** Advances the selected {@link StackMode}: a modifier click that hits no block. */
    CYCLE_MODE,
    /** Toggles the permanence of the clicked Storage Stack pile. */
    TOGGLE_PERMANENT,
    /** Rotates the layout of the clicked Storage or Singles Stack a quarter turn. */
    ROTATE_BLOCK,
    /** Rotates the targeted item in the clicked Singles Stack. */
    ROTATE_ITEM,
    /** Deposits the held item, into the clicked stack or a new one of the selected mode's type. */
    DEPOSIT,
    /** Takes an item out of the clicked stack. */
    EXTRACT;

    /**
     * Decides what a click means from the player's input state and what it hits. Only main-hand
     * clicks gesture: modifier clicks deposit, toggle, or cycle the mode; shift clicks holding a
     * redstone or soul torch rotate; and a plain click on a stack extracts.
     *
     * @param clicked the stack type of the clicked block, or null when it is not a stack block
     * @param mode the player's selected stack mode
     * @param modifier whether the stack-mode modifier key is held
     * @param shift whether the player is sneaking
     * @param held the item in the player's main hand
     * @param hittingBlock whether the click targets a block at all
     * @param hand the hand the click is for
     * @return the gesture, or {@link #NONE} when the click is not a stack gesture
     */
    public static StackGesture classify(
            @Nullable BlockType clicked,
            StackMode mode,
            boolean modifier,
            boolean shift,
            ItemStack held,
            boolean hittingBlock,
            InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return NONE;
        if (!hittingBlock) return modifier ? CYCLE_MODE : NONE;
        if (modifier
                && held.isEmpty()
                && mode == StackMode.TOGGLE_PERMANENT
                && clicked == BlockType.STORAGE_STACK) return TOGGLE_PERMANENT;
        if (shift
                && held.is(Items.REDSTONE_TORCH)
                && (clicked == BlockType.STORAGE_STACK || clicked == BlockType.SINGLES_STACK))
            return ROTATE_BLOCK;
        if (shift && held.is(Items.SOUL_TORCH) && clicked == BlockType.SINGLES_STACK)
            return ROTATE_ITEM;
        if (modifier && !shift && !held.isEmpty() && mode != StackMode.TOGGLE_PERMANENT)
            return DEPOSIT;
        return !modifier && !shift && clicked != null ? EXTRACT : NONE;
    }

    /**
     * Whether a right-click on a block is a stack gesture, so the clicking side takes it from the
     * block's and the held item's own use. Every gesture a block click can make claims it; only the
     * main hand makes one.
     *
     * @param clicked the stack type of the clicked block, or null when it is not a stack block
     * @param mode the player's selected stack mode
     * @param modifier whether the placement modifier key is held
     * @param shift whether shift is held
     * @param held the main-hand stack
     * @param hand the hand that clicked
     * @return true when {@link #classify} names a gesture for this block click
     */
    public static boolean claimsBlockClick(
            @Nullable BlockType clicked,
            StackMode mode,
            boolean modifier,
            boolean shift,
            ItemStack held,
            InteractionHand hand) {
        return classify(clicked, mode, modifier, shift, held, true, hand) != NONE;
    }

    /**
     * Whether the client should suppress the held item's own use for this gesture. Empty-hand air
     * cycling has no local item use to suppress.
     *
     * @param held the item in the player's main hand
     * @return true if the local item use must be suppressed
     */
    public boolean consumesLocalUse(ItemStack held) {
        return this != NONE && (this != CYCLE_MODE || !held.isEmpty());
    }
}
