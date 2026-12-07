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
    /** The click is not a stack gesture and is left to vanilla. */
    NONE,
    /** The modifier is held while not aiming at a block: select the next {@link StackMode}. */
    CYCLE_MODE,
    /** The modifier is held with an empty hand on a Storage Stack in Toggle Permanent mode. */
    TOGGLE_PERMANENT,
    /** Shift with a redstone torch on a Storage or Singles Stack: rotate the block's layout. */
    ROTATE_BLOCK,
    /** Shift with a soul torch on a Singles Stack: rotate a stored item. */
    ROTATE_ITEM,
    /** The modifier is held with an item in a block-placing mode: deposit the held item. */
    DEPOSIT,
    /** A plain click on a stack block: extract an item. */
    EXTRACT;

    /**
     * Classifies a click from the inputs that decide it. Only the main hand produces gestures.
     *
     * @param clicked the stack type of the clicked block, or null when it is not a stack block
     * @param mode the player's selected stack mode
     * @param modifier whether the placement modifier key is held
     * @param shift whether shift is held
     * @param held the stack in the hand that clicked
     * @param hittingBlock whether the click targets a block
     * @param hand the hand that clicked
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
     * @param held the stack in the hand that clicked
     * @return true for every gesture except {@link #NONE} and empty-hand {@link #CYCLE_MODE}
     */
    public boolean consumesLocalUse(ItemStack held) {
        return this != NONE && (this != CYCLE_MODE || !held.isEmpty());
    }
}
