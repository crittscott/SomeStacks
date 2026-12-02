package com.github.crittscott.somestacks.util;

import net.minecraft.world.item.ItemStack;

import javax.annotation.Nonnull;

/**
 * A numbered range of item slots, matching the Forge and NeoForge {@code IItemHandler} contract so
 * the code written against it reads like ordinary item-handler code. It is the per-block storage
 * ({@link StackItemStorage}) that block entities, renderers, and cell math read; automation reaches
 * whole runs through {@code StackRunItemAccess} instead.
 */
public interface SlotAccess {
    /**
     * The number of slots, indexed {@code [0, getSlots())}.
     *
     * @return the slot count
     */
    int getSlots();

    /**
     * The stack in {@code slot}, or {@link ItemStack#EMPTY} if the slot is empty; never null.
     *
     * @param slot the slot index, in {@code [0, getSlots())}
     * @return the stack held in the slot
     */
    @Nonnull
    ItemStack getStackInSlot(int slot);

    /**
     * Inserts as much of {@code stack} into {@code slot} as {@link #isItemValid} and {@link
     * #getSlotLimit} allow. Returns the remainder that was not accepted — {@link ItemStack#EMPTY}
     * if all of it was — and never mutates {@code stack} itself, though it may store that instance,
     * so callers must not mutate it afterward. When {@code simulate} is {@code true}, the slot is
     * left unchanged and only the would-be remainder is computed.
     *
     * @param slot the slot index, in {@code [0, getSlots())}
     * @param stack the stack to insert
     * @param simulate true to compute the result without changing the slot
     * @return the part of {@code stack} not accepted, or {@link ItemStack#EMPTY} if all of it was
     */
    @Nonnull
    ItemStack insertItem(int slot, @Nonnull ItemStack stack, boolean simulate);

    /**
     * Removes up to {@code amount} items from {@code slot} and returns the stack that was removed —
     * {@link ItemStack#EMPTY} if the slot was empty. When {@code simulate} is {@code true}, the
     * slot is left unchanged and only the would-be result is computed.
     *
     * @param slot the slot index, in {@code [0, getSlots())}
     * @param amount the most items to remove
     * @param simulate true to compute the result without changing the slot
     * @return the removed stack, or {@link ItemStack#EMPTY} if nothing was removed
     */
    @Nonnull
    ItemStack extractItem(int slot, int amount, boolean simulate);

    /**
     * The maximum stack size {@code slot} accepts, independent of the item's own max stack size.
     *
     * @param slot the slot index, in {@code [0, getSlots())}
     * @return the slot's capacity in items
     */
    int getSlotLimit(int slot);

    /**
     * Whether {@code stack} is allowed in {@code slot} at all, before any capacity check.
     *
     * @param slot the slot index, in {@code [0, getSlots())}
     * @param stack the stack to test
     * @return true when the slot admits the item
     */
    boolean isItemValid(int slot, @Nonnull ItemStack stack);
}
