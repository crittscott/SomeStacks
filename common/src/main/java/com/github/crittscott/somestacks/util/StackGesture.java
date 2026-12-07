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

    /** Stack-mode key held, right-click in the air: cycle the placement mode. */
    CYCLE_MODE,

    /**
     * Stack-mode key held with an empty hand in Toggle Permanent mode, right-click a Storage Stack:
     * toggle whether its pile keeps empty blocks.
     */
    TOGGLE_PERMANENT,

    /** Shift-right-click a Storage or Singles Stack with a redstone torch: rotate its layout. */
    ROTATE_BLOCK,

    /** Shift-right-click a Singles Stack with a soul torch: rotate one item in it. */
    ROTATE_ITEM,

    /**
     * Stack-mode key held with an item, outside Toggle Permanent mode, right-click a block: deposit
     * the held item into a stack, placing one first when the block is not a stack.
     */
    DEPOSIT,

    /** Plain right-click on a stack block: extract an item from it. */
    EXTRACT;

    /**
     * Classifies a right-click into the gesture it makes. Only main-hand clicks produce a gesture.
     *
     * @param clicked the stack block type of the clicked block, or null when the click is in the
     *     air or on a block that is not a stack block
     * @param mode the player's selected placement mode
     * @param modifier whether the stack-mode key is held
     * @param shift whether the player is sneaking
     * @param held the item in the player's main hand
     * @param hittingBlock whether the click targets a block rather than air
     * @param hand the hand the click is made with
     * @return the gesture the click makes, or {@link #NONE} when it is not one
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
     * Whether this gesture consumes the click, so the held item's ordinary use does not run
     * locally. Empty-hand air cycling has no local item use to suppress.
     *
     * @param held the item in the player's main hand
     * @return true for every gesture except {@link #NONE} and empty-hand {@link #CYCLE_MODE}
     */
    public boolean consumesLocalUse(ItemStack held) {
        return this != NONE && (this != CYCLE_MODE || !held.isEmpty());
    }
}
