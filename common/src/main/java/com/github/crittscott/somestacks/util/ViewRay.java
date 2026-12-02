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
 * @param eye the start of the segment, the player's eye position
 * @param end the far end of the segment, past the player's block reach
 */
public record ViewRay(Vec3 eye, Vec3 end) {
    // Vanilla reach allowance plus the distance through the far corner of the clicked block.
    private static final double BLOCK_CROSSING = 2.0;

    /**
     * Builds a reach-length ray along the player's look direction.
     *
     * @param player the player whose eye, look direction and block reach define the ray
     * @return a ray from the player's eye, as long as their block reach plus the crossing allowance
     */
    public static ViewRay of(Player player) {
        Vec3 eye = player.getEyePosition(1.0f);
        double length = player.blockInteractionRange() + BLOCK_CROSSING;
        return new ViewRay(eye, eye.add(player.getLookAngle().scale(length)));
    }

    /**
     * Builds a reach-length ray through the exact point carried by a vanilla block interaction.
     *
     * @param player the player whose eye and block reach define the ray
     * @param hitLocation the world-space point the interaction hit; when it is at the eye, the
     *     player's look direction is used instead
     * @return a ray from the player's eye toward {@code hitLocation}, as long as their block reach
     *     plus the crossing allowance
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
     * @param slots the contents of the block's cells, indexed by slot
     * @param boxAt the world-space box of each slot's cell
     * @return the slot of the nearest non-empty cell the ray crosses, or -1 if it crosses none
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
     * @param count the number of cells, slots 0 to {@code count - 1}
     * @param slots the contents of the block's cells, or null to treat every cell as empty
     * @param boxAt the world-space box of each slot's cell
     * @return the slot of the farthest empty cell the ray crosses before any occupied one, or -1 if
     *     the first cell it crosses is occupied or it crosses none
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
