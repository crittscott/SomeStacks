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
     * The player's last reported state, or Storage mode with the modifier up when this session has
     * no report from them; reading never records a state.
     *
     * @param player the player whose state is read
     * @return the player's last reported state, or the default state; never null
     */
    public static State get(ServerPlayer player) {
        return states.getOrDefault(player.getUUID(), DEFAULT);
    }

    /**
     * Records a decoded report from the player's client; called on the server thread.
     *
     * @param player the player whose client sent the report
     * @param mode the placement mode the client reported
     * @param modifierDown whether the client reported the stack modifier key held down
     */
    public static void set(ServerPlayer player, StackMode mode, boolean modifierDown) {
        states.put(player.getUUID(), new State(mode, modifierDown));
    }

    /**
     * Forgets one player's reported state, so gestures read the default until their client reports
     * again; called when the player logs out.
     *
     * @param playerId the UUID of the player whose state is forgotten
     */
    public static void clear(UUID playerId) {
        states.remove(playerId);
    }

    /** Forgets every player's reported state; called when a server session starts or stops. */
    public static void clearAll() {
        states.clear();
    }

    /**
     * One client's reported gesture state.
     *
     * @param mode the placement mode selected on the client
     * @param modifierDown whether the stack modifier key is held down
     */
    public record State(StackMode mode, boolean modifierDown) {}
}
