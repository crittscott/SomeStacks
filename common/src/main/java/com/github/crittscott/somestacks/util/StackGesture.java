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
    /** The click makes no stack gesture. */
    NONE,
    /** Modifier-click not aimed at a block: cycle the player's stack mode. */
    CYCLE_MODE,
    /** Empty-hand modifier-click on a Storage Stack in toggle-permanent mode. */
    TOGGLE_PERMANENT,
    /** Shift-click with a redstone torch on a Storage or Singles Stack: rotate the block. */
    ROTATE_BLOCK,
    /** Shift-click with a soul torch on a Singles Stack: turn the targeted item. */
    ROTATE_ITEM,
    /** Modifier-click with an item in hand, outside toggle-permanent mode: deposit it. */
    DEPOSIT,
    /** Plain click on a stack block: extract from it. */
    EXTRACT;

    /**
     * Classifies a click into the gesture it makes, by hand, held item, modifier keys, stack mode,
     * and what was clicked. Only main-hand clicks make gestures.
     *
     * @param clicked the stack type of the clicked block, or null when the block is not a stack or
     *     no block is hit
     * @param mode the player's current stack mode
     * @param modifier whether the mod's modifier key is held
     * @param shift whether shift is held
     * @param held the stack in the clicking hand
     * @param hittingBlock whether the click is aimed at a block
     * @param hand the hand that clicked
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
     * Whether this gesture replaces the held item's own use on the client. Empty-hand air cycling
     * has no local item use to suppress.
     *
     * @param held the stack in the clicking hand
     * @return false for {@link #NONE} and for {@link #CYCLE_MODE} with an empty hand; otherwise
     *     true
     */
    public boolean consumesLocalUse(ItemStack held) {
        return this != NONE && (this != CYCLE_MODE || !held.isEmpty());
    }
}
