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
    /** The click is not a stack gesture. */
    NONE,

    /** Advances the selected {@link StackMode}: a modifier click that hits no block. */
    CYCLE_MODE,

    /**
     * Toggles a Storage pile's permanence: an empty-hand modifier click on a Storage Stack in
     * Toggle Permanent mode.
     */
    TOGGLE_PERMANENT,

    /** Rotates a Storage or Singles Stack's layout: a sneaking click with a redstone torch. */
    ROTATE_BLOCK,

    /** Rotates one item in a Singles Stack: a sneaking click with a soul torch. */
    ROTATE_ITEM,

    /** Deposits the held item: a modifier click on a block with an item, in a placing mode. */
    DEPOSIT,

    /** Takes an item from the clicked stack: a plain click on a stack block. */
    EXTRACT;

    /**
     * Classifies a click by what the player holds and targets. Only main-hand clicks are gestures.
     *
     * @param clicked the stack type of the clicked block, or null when the click targets no stack
     * @param mode the player's selected stack mode
     * @param modifier whether the stack-mode key is held
     * @param shift whether the sneak key is held
     * @param held the stack in the player's main hand
     * @param hittingBlock whether the click targets a block rather than air
     * @param hand the hand the click uses
     * @return the gesture, or {@link #NONE} when the click is not one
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
     * @param mode the player's selected placement mode
     * @param modifier whether the placement modifier key is held
     * @param shift whether shift is held
     * @param held the item in the main hand
     * @param hand the hand making the click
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
     * Whether this gesture consumes the click on the client so the held item's own use does not
     * run. Empty-hand air cycling has no local item use to suppress.
     *
     * @param held the stack in the player's main hand
     * @return true for every gesture but {@link #NONE} and empty-hand {@link #CYCLE_MODE}
     */
    public boolean consumesLocalUse(ItemStack held) {
        return this != NONE && (this != CYCLE_MODE || !held.isEmpty());
    }
}
