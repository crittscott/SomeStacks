package com.github.crittscott.somestacks.util;

import net.minecraft.world.entity.player.Player;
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
 * <p>{@link ViewRay#of} defines the segment's length and reach allowance.
 *
 * @param eye the start of the segment, at the player's eyes
 * @param end the far end of the segment
 */
public record ViewRay(Vec3 eye, Vec3 end) {
    // Vanilla reach allowance plus the distance through the far corner of the clicked block.
    private static final double BLOCK_CROSSING = 2.0;

    /**
     * Builds a reach-length ray along the player's look direction.
     *
     * @param player the looking player
     * @return the player's view ray
     */
    public static ViewRay of(Player player) {
        Vec3 eye = player.getEyePosition(1.0f);
        double length = player.blockInteractionRange() + BLOCK_CROSSING;
        return new ViewRay(eye, eye.add(player.getLookAngle().scale(length)));
    }

    /**
     * Builds a reach-length ray through the exact point carried by a vanilla block interaction.
     *
     * @param player the interacting player
     * @param hitLocation the interaction's hit point
     * @return a ray from the player's eyes through {@code hitLocation}
     */
    public static ViewRay through(Player player, Vec3 hitLocation) {
        Vec3 eye = player.getEyePosition(1.0f);
        Vec3 direction = hitLocation.subtract(eye);
        if (direction.lengthSqr() < 1.0E-8) {
            direction = player.getLookAngle();
        } else {
            direction = direction.normalize();
        }
        double length = player.blockInteractionRange() + BLOCK_CROSSING;
        return new ViewRay(eye, eye.add(direction.scale(length)));
    }

    /**
     * Nearest occupied hit; equal distances retain ascending slot order.
     *
     * @param slots the slots to test for occupancy
     * @param boxAt each slot's box in world coordinates
     * @return the occupied slot the ray meets first, or -1 when it meets none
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
     * @param count the number of slots
     * @param slots the slots to test for occupancy, or null to treat every slot as empty
     * @param boxAt each slot's box in world coordinates
     * @return the last empty slot the ray meets before the first occupied one; the farthest slot it
     *     meets when every slot it meets is empty; -1 when the first slot it meets is occupied or
     *     it meets none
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
