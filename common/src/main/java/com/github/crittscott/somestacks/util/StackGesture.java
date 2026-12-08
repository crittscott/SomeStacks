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

    /** Modifier-click on air: cycle the placement mode. */
    CYCLE_MODE,

    /** Empty-hand modifier-click on a Storage Stack in Toggle Permanent mode. */
    TOGGLE_PERMANENT,

    /** Shift-click with a redstone torch on a Storage or Singles Stack: rotate the block. */
    ROTATE_BLOCK,

    /** Shift-click with a soul torch on a Singles Stack: rotate one item. */
    ROTATE_ITEM,

    /**
     * Modifier-click without Shift on a block with an item in a stack-type mode: deposit or place a
     * stack.
     */
    DEPOSIT,

    /** Plain click on a stack: extract. */
    EXTRACT;

    /**
     * Classifies a main-hand click; an off-hand click is never a gesture.
     *
     * @param clicked the stack type of the clicked block, or null when it is not a stack
     * @param mode the player's current placement mode
     * @param modifier whether the stack-mode modifier key is held
     * @param shift whether sneak is held
     * @param held the item in the clicking hand
     * @param hittingBlock whether the click hit a block rather than air
     * @param hand the clicking hand
     * @return the gesture the click makes, or {@link #NONE}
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
     * @param held the item in the clicking hand
     * @return whether the item's own use must not run
     */
    public boolean consumesLocalUse(ItemStack held) {
        return this != NONE && (this != CYCLE_MODE || !held.isEmpty());
    }
}
