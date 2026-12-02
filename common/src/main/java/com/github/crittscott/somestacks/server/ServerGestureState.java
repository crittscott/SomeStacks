package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.util.StackMode;

import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server-side placement mode and modifier state last reported by each connected client. */
public final class ServerGestureState {
    private static final State DEFAULT = new State(StackMode.STORAGE_STACK, false);
    private static final Map<UUID, State> states = new HashMap<>();

    private ServerGestureState() {}

    /**
     * The player's last reported state, or Storage mode with the modifier released when the client
     * has sent none this session. Never records anything.
     *
     * @param player the player whose state is wanted
     * @return the recorded state, or the shared default; never null
     */
    public static State get(ServerPlayer player) {
        return states.getOrDefault(player.getUUID(), DEFAULT);
    }

    /**
     * Records a client's reported state; called on the server thread by {@code GestureStatePkt}.
     *
     * @param player the player whose client reported the state
     * @param mode the placement mode the client has selected
     * @param modifierDown whether the client reports the gesture modifier key held
     */
    public static void set(ServerPlayer player, StackMode mode, boolean modifierDown) {
        states.put(player.getUUID(), new State(mode, modifierDown));
    }

    /**
     * Forgets a player's reported state, so {@link #get} answers the default until the client
     * reports again. Called when the player disconnects.
     *
     * @param playerId the UUID of the player to forget
     */
    public static void clear(UUID playerId) {
        states.remove(playerId);
    }

    /**
     * One client's reported gesture state.
     *
     * @param mode the placement mode the client has selected
     * @param modifierDown whether the gesture modifier key is held
     */
    public record State(StackMode mode, boolean modifierDown) {}
}
