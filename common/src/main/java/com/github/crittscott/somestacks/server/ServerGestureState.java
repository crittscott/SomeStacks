package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.util.StackMode;

import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Per-player server gesture state: the placement mode and modifier last reported by each connected
 * client, and the pacing of the rotation sounds that player's gestures play. One record per player
 * holds both, and logout or a session change forgets it whole.
 */
public final class ServerGestureState {
    /** Minimum ticks between rotation sounds initiated by the same player. */
    private static final long ROTATION_SOUND_INTERVAL_TICKS = 4L;

    private static final State DEFAULT = new State(StackMode.STORAGE_STACK, false);
    private static final Map<UUID, PlayerRecord> records = new HashMap<>();

    private ServerGestureState() {}

    /**
     * The player's last reported state, or Storage mode with the modifier up when this session has
     * no report from them; reading never records a state.
     *
     * @param player the player whose state is read
     * @return the player's last reported state, or the default state; never null
     */
    public static State get(ServerPlayer player) {
        PlayerRecord record = records.get(player.getUUID());
        return record == null ? DEFAULT : record.state;
    }

    /**
     * Records a decoded report from the player's client; called on the server thread.
     *
     * @param player the player whose client sent the report
     * @param mode the placement mode the client reported
     * @param modifierDown whether the client reported the stack modifier key held down
     */
    public static void set(ServerPlayer player, StackMode mode, boolean modifierDown) {
        recordOf(player.getUUID()).state = new State(mode, modifierDown);
    }

    /**
     * Claims this player's rotation-sound allowance, returning false while the previous rotation
     * sound is still within the pacing interval; the rotation itself has already happened.
     *
     * @param player the player whose rotation would play the sound
     * @return true when the sound may play now, and the claim is recorded at the current game time;
     *     false while the previous sound is within the interval
     */
    public static boolean claimRotationSound(ServerPlayer player) {
        PlayerRecord record = recordOf(player.getUUID());
        long tick = player.serverLevel().getGameTime();
        if (record.hasSounded && tick - record.lastSoundTick < ROTATION_SOUND_INTERVAL_TICKS) {
            return false;
        }
        record.hasSounded = true;
        record.lastSoundTick = tick;
        return true;
    }

    /**
     * Forgets one player's rotation-sound pacing, keeping their reported gesture state.
     *
     * @param playerId the UUID of the player whose pacing is forgotten
     */
    public static void resetRotationSound(UUID playerId) {
        PlayerRecord record = records.get(playerId);
        if (record != null) {
            record.hasSounded = false;
        }
    }

    /**
     * Forgets one player's reported state and sound pacing, so gestures read the default until
     * their client reports again; called when the player logs out.
     *
     * @param playerId the UUID of the player whose record is forgotten
     */
    public static void clear(UUID playerId) {
        records.remove(playerId);
    }

    /** Forgets every player's record; called when a server session starts or stops. */
    public static void clearAll() {
        records.clear();
    }

    private static PlayerRecord recordOf(UUID playerId) {
        return records.computeIfAbsent(playerId, id -> new PlayerRecord());
    }

    /** One player's mutable server record. */
    private static final class PlayerRecord {
        private State state = DEFAULT;
        private boolean hasSounded;
        private long lastSoundTick;
    }

    /**
     * One client's reported gesture state.
     *
     * @param mode the placement mode selected on the client
     * @param modifierDown whether the stack modifier key is held down
     */
    public record State(StackMode mode, boolean modifierDown) {}
}
