package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.util.StackMode;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Server-side placement mode and modifier state last reported by each connected client, and each
 * client's one-shot claim of its next held-item use.
 */
public final class ServerGestureState {
    private static final State DEFAULT = new State(StackMode.STORAGE_STACK, false);

    /** Players whose client claimed its last air click as a gesture and has not used it since. */
    private static final Set<UUID> airUseClaims = new HashSet<>();

    private static final Map<UUID, State> states = new HashMap<>();

    private ServerGestureState() {}

    /**
     * Records that the player's client claimed its last air click as a gesture, so the held-item
     * use that follows it is the gesture's and not the item's; called on the server thread by
     * {@code GestureStatePkt} after {@link #set}.
     *
     * @param player the player whose client claimed the click
     */
    public static void claimAirUse(ServerPlayer player) {
        airUseClaims.add(player.getUUID());
    }

    /**
     * Forgets the state and any air-use claim recorded for a player, so a later {@link #get}
     * returns the default until their client reports again; called when the player disconnects.
     *
     * @param playerId the player's UUID
     */
    public static void clear(UUID playerId) {
        states.remove(playerId);
        airUseClaims.remove(playerId);
    }

    /**
     * Takes the player's air-use claim for a server-side held-item use, so the loader cancels that
     * use. A claim answers one main-hand use; an off-hand use, a client-side firing, or a player
     * without a claim leaves the use alone and any claim in place.
     *
     * @param player the player using the item, on either side
     * @param hand the hand the item is used from
     * @return true when the use is the claimed gesture's and must not reach the item
     */
    public static boolean consumeAirUseClaim(Player player, InteractionHand hand) {
        return player instanceof ServerPlayer
                && hand == InteractionHand.MAIN_HAND
                && airUseClaims.remove(player.getUUID());
    }

    /**
     * The player's last reported state, or Storage mode with the modifier released when the client
     * has sent none this session. Never records anything.
     *
     * @param player the player whose reported state to look up
     * @return the player's recorded state, or the default state when none is recorded
     */
    public static State get(ServerPlayer player) {
        return states.getOrDefault(player.getUUID(), DEFAULT);
    }

    /**
     * Records a client's reported state and drops any air-use claim an earlier report made; called
     * on the server thread by {@code GestureStatePkt}.
     *
     * @param player the player whose client sent the state
     * @param mode the placement mode the client reports
     * @param modifierDown whether the client reports the gesture modifier key held
     */
    public static void set(ServerPlayer player, StackMode mode, boolean modifierDown) {
        states.put(player.getUUID(), new State(mode, modifierDown));
        airUseClaims.remove(player.getUUID());
    }

    /**
     * One client's reported gesture state.
     *
     * @param mode the client's selected placement mode
     * @param modifierDown whether the client's gesture modifier key is held
     */
    public record State(StackMode mode, boolean modifierDown) {}
}
