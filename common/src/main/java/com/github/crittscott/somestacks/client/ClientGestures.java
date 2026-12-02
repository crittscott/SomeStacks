package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.network.GestureStatePkt;
import com.github.crittscott.somestacks.util.StackMode;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;

import java.util.function.Consumer;

import javax.annotation.Nullable;

/** Shared client gesture state and its loader-specific state-sync sender. */
public final class ClientGestures {
    private ClientGestures() {}

    /** Translation key naming the stack-mode key mapping in the controls screen. */
    public static final String STACK_MODE_KEY_TRANSLATION_KEY =
            "key." + SomeStacksCommon.MODID + ".stack_mode";

    /** Translation key naming this mod's key mapping category in the controls screen. */
    public static final String KEY_CATEGORY_TRANSLATION_KEY =
            "key.categories." + SomeStacksCommon.MODID;

    private static StackMode stackMode = StackMode.STORAGE_STACK;
    @Nullable private static StackMode lastSentMode;
    private static boolean lastSentModifier;
    @Nullable private static Consumer<CustomPacketPayload> sender;

    /**
     * Replaces the loader sender and returns its predecessor; null detaches the sender.
     *
     * @param sender the function that sends a payload to the server, or null to detach
     * @return the sender this replaced, or null when none was installed
     */
    @Nullable
    public static Consumer<CustomPacketPayload> setSender(
            @Nullable Consumer<CustomPacketPayload> sender) {
        Consumer<CustomPacketPayload> previous = ClientGestures.sender;
        ClientGestures.sender = sender;
        return previous;
    }

    /**
     * Returns the locally selected placement mode.
     *
     * @return the selected mode; Storage Stack until it is cycled or moved off a type the server
     *     disables
     */
    public static StackMode currentMode() {
        return stackMode;
    }

    /**
     * Advances the selected mode along {@link StackMode#next()}, skipping server-disabled block
     * types. Toggle Permanent is always available, so the walk ends there at the latest. This
     * changes local selection only; it neither sends state nor displays a message.
     */
    public static void cycleMode() {
        do {
            stackMode = stackMode.next();
        } while (!isSelectable(stackMode));
    }

    /**
     * Shows the selected placement mode in the player's action bar.
     *
     * @param player the local player to show the message to
     */
    public static void displayModeMessage(Player player) {
        Component modeComponent = Component.translatable(stackMode.getTranslationKey());
        player.displayClientMessage(
                Component.translatable("somestacks.message.storage_mode", modeComponent), true);
    }

    /**
     * Moves the selection off a block type the current server policy disables, as {@link
     * #cycleMode()} would, so a placement never names a type the server refuses.
     *
     * @return whether the selected mode changed
     */
    public static boolean leaveDisabledMode() {
        if (isSelectable(stackMode)) {
            return false;
        }
        cycleMode();
        return true;
    }

    private static boolean isSelectable(StackMode mode) {
        return !mode.isBlockType() || StackState.isBlockTypeEnabled(mode.toBlockType());
    }

    /**
     * Sends only state that changed since the last interaction on this connection, through the
     * sender the loader's client initializer installed.
     *
     * @param modifierDown whether the stack-mode key is held during this interaction
     */
    // Each loader's client networking setup installs the sender before any use packet can be sent.
    @SuppressWarnings("NullAway")
    public static void syncState(boolean modifierDown) {
        if (lastSentMode == stackMode && lastSentModifier == modifierDown) {
            return;
        }
        sender.accept(new GestureStatePkt(stackMode, modifierDown));
        lastSentMode = stackMode;
        lastSentModifier = modifierDown;
    }

    /** Forces the next interaction to establish state on a new connection. */
    public static void resetSync() {
        lastSentMode = null;
    }

    /**
     * Whether an input is the main-hand air click used for empty-hand placement-mode cycling.
     *
     * @param player the clicking player
     * @param hit the crosshair hit at the click, or null when there is none
     * @return whether the main hand is empty and the hit is a miss
     */
    public static boolean isEmptyMainHandAirClick(Player player, @Nullable HitResult hit) {
        return player.getMainHandItem().isEmpty()
                && hit != null
                && hit.getType() == HitResult.Type.MISS;
    }

    /**
     * Classifies the loader's current crosshair hit without consulting the client singleton.
     *
     * @param hit the crosshair hit, or null when there is none
     * @return whether the hit is a block hit
     */
    public static boolean isHittingBlock(@Nullable HitResult hit) {
        return hit != null && hit.getType() == HitResult.Type.BLOCK;
    }
}
