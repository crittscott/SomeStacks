package com.github.crittscott.somestacks.util;

import net.minecraft.world.item.ItemStack;

import javax.annotation.Nonnull;

/**
 * A read-only view of numbered local item slots for geometry, rendering, drops, and inventory
 * reads. Mutations belong to StackItemStorage; loader-native automation adapts whole runs.
 */
public interface SlotAccess {
    /**
     * The number of slots, indexed {@code [0, getSlots())}.
     *
     * @return the slot count
     */
    int getSlots();

    /**
     * The stack in {@code slot}, or {@link ItemStack#EMPTY} if the slot is empty; never null. This
     * is the live stored stack, not a copy: changing it bypasses change notification, so callers
     * must not modify it and must copy it before keeping or editing it.
     *
     * @param slot the slot index, from 0 to {@link #getSlots()} - 1
     * @return the live stack in {@code slot}, or {@link ItemStack#EMPTY}
     */
    @Nonnull
    ItemStack getStackInSlot(int slot);
}
