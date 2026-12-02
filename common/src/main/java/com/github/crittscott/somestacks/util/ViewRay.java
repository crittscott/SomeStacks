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
 * @param eye the start of the segment, at the player's eye
 * @param end the far end of the segment, past the player's block reach
 */
public record ViewRay(Vec3 eye, Vec3 end) {
    /**
     * Nearest occupied hit; equal distances retain ascending slot order.
     *
     * @param slots the block's storage, whose empty slots are skipped
     * @param boxAt the world-space box of each slot's cell
     * @return the index of the nearest occupied slot the segment hits, or -1 when it hits none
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
     * @param count the number of cells to trace, indexed {@code [0, count)}
     * @param slots the block's storage, or null when every cell is empty
     * @param boxAt the world-space box of each cell
     * @return the index of the last empty cell the segment crosses before the first occupied one
     *     (the farthest empty cell it crosses when it meets no occupied cell), or -1 when it
     *     crosses no empty cell before an occupied one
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
