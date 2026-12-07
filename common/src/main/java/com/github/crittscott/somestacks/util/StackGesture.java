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
    /** Not a stack gesture; the click proceeds as vanilla would handle it. */
    NONE,
    /** Advance the placement mode; the modifier is held while not clicking a block. */
    CYCLE_MODE,
    /**
     * Toggle a Storage Stack pile's permanence with an empty hand and the modifier held, in Toggle
     * Permanent mode.
     */
    TOGGLE_PERMANENT,
    /** Rotate a Storage or Singles Stack block, with a redstone torch while sneaking. */
    ROTATE_BLOCK,
    /** Rotate one item in a Singles Stack, with a soul torch while sneaking. */
    ROTATE_ITEM,
    /** Deposit the held item, or place a stack of the selected type, with the modifier held. */
    DEPOSIT,
    /** Take an item out of the clicked stack block. */
    EXTRACT;

    /**
     * Decides which gesture a click is, from the clicked stack type, the selected mode, the
     * modifier and sneak keys, the held item, and the hand. Only main-hand clicks are gestures.
     *
     * @param clicked the stack type of the clicked block, or null when it is not a stack block or
     *     no block is hit
     * @param mode the player's selected placement mode
     * @param modifier whether the placement modifier key is held
     * @param shift whether the player is sneaking
     * @param held the item in the hand making the click
     * @param hittingBlock whether the click targets a block rather than air
     * @param hand the hand making the click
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
     * Whether this gesture replaces the held item's own local use. Empty-hand air cycling has no
     * local item use to suppress.
     *
     * @param held the item in the hand making the click
     * @return true if the client should consume the click instead of using the item
     */
    public boolean consumesLocalUse(ItemStack held) {
        return this != NONE && (this != CYCLE_MODE || !held.isEmpty());
    }
}
