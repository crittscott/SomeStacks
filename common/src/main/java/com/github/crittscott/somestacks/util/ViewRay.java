package com.github.crittscott.somestacks.util;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.function.IntFunction;

import javax.annotation.Nullable;

/**
 * The segment a player's view ray sweeps against a block they are interacting with: their eye
 * position out to the far end of their block reach.
 *
 * <p>Cell targeting takes the ray as a segment rather than as a direction, so how far it reaches is
 * stated where the player is known instead of assumed inside the geometry helpers. Reach is the
 * attribute rather than a fixed distance, so a player whose reach has been raised finds the cells
 * of the block they are looking at.
 *
 * <p>{@link ViewRays} defines the segment's length and reach allowance.
 *
 * @param eye the start of the segment, the player's eye position
 * @param end the far end of the segment
 */
public record ViewRay(Vec3 eye, Vec3 end) {
    /**
     * Nearest occupied hit; equal distances retain ascending slot order.
     *
     * @param slots the slots to test; only occupied slots are candidates
     * @param boxAt the world-space box of each slot index
     * @return the slot whose box the segment enters nearest the eye, or -1 when it hits none
     */
    public int nearestOccupied(SlotAccess slots, IntFunction<AABB> boxAt) {
        double closest = Double.MAX_VALUE;
        int selected = -1;
        for (int slot = 0; slot < slots.getSlots(); slot++) {
            if (slots.getStackInSlot(slot).isEmpty()) continue;
            Vec3 hit = boxAt.apply(slot).clip(eye, end).orElse(null);
            if (hit != null) {
                double distance = hit.distanceTo(eye);
                if (distance < closest) {
                    closest = distance;
                    selected = slot;
                }
            }
        }
        return selected;
    }

    /**
     * Last empty hit before the first occupied hit; null slots describe a prospective block.
     *
     * @param count the number of slots to test, indexed from 0
     * @param slots the slots' contents, or null to treat every slot as empty
     * @param boxAt the world-space box of each slot index
     * @return the farthest empty slot the segment enters before any occupied one, or -1 when no
     *     empty slot comes first
     */
    public int lastEmptyBeforeOccupied(
            int count, @Nullable SlotAccess slots, IntFunction<AABB> boxAt) {
        var hits = new ArrayList<Hit>();
        for (int slot = 0; slot < count; slot++) {
            Vec3 hit = boxAt.apply(slot).clip(eye, end).orElse(null);
            if (hit != null) hits.add(new Hit(slot, hit.distanceTo(eye)));
        }
        hits.sort(Comparator.comparingDouble(Hit::distance));
        int lastEmpty = -1;
        for (Hit hit : hits) {
            if (slots != null && !slots.getStackInSlot(hit.slot()).isEmpty()) return lastEmpty;
            lastEmpty = hit.slot();
        }
        return lastEmpty;
    }

    private record Hit(int slot, double distance) {}
}
