package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.network.GestureStatePkt;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.StackGesture;
import com.github.crittscott.somestacks.util.StackMode;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;

import java.util.function.Consumer;

import javax.annotation.Nullable;

/** Shared client gesture state and its loader-specific state-sync sender. */
public final class ClientGestures {
    private ClientGestures() {}

    /** Translation key naming the stack-mode key binding in the controls screen. */
    public static final String STACK_MODE_KEY_TRANSLATION_KEY =
            "key." + SomeStacksCommon.MODID + ".stack_mode";

    /** Id of the controls-screen key category holding this mod's key bindings. */
    public static final Identifier KEY_CATEGORY_ID =
            Identifier.fromNamespaceAndPath(SomeStacksCommon.MODID, "main");

    private static StackMode stackMode = StackMode.STORAGE_STACK;
    @Nullable private static StackMode lastSentMode;
    private static boolean lastSentModifier;
    @Nullable private static Consumer<CustomPacketPayload> sender;

    /**
     * Replaces the loader sender and returns its predecessor; null detaches the sender.
     *
     * @param sender sends a payload to the server, or null to detach
     * @return the sender installed before this call, or null if none was
     */
    @Nullable
    public static Consumer<CustomPacketPayload> setSender(
            @Nullable Consumer<CustomPacketPayload> sender) {
        Consumer<CustomPacketPayload> previous = ClientGestures.sender;
        ClientGestures.sender = sender;
        return previous;
    }

    /**
     * The placement mode the player has selected on this client.
     *
     * @return the selected mode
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
     * Shows the selected mode in the player's action bar.
     *
     * @param player the local player to show it to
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
        return !mode.isBlockType() || ClientServerSettings.isBlockTypeEnabled(mode.toBlockType());
    }

    /**
     * Sends only state that changed since the last interaction on this connection, through the
     * sender the loader's client initializer installed.
     *
     * @param modifierDown whether the stack-mode modifier key is held now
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
     * Recognizes client intent and performs the client-owned air-cycle action. A cycle also sends
     * the new mode and shows it to the player.
     *
     * @param player the local player clicking
     * @param hand the hand the click uses; only the main hand makes a gesture
     * @param clicked the Some Stacks block type under the crosshair, or null when the target is not
     *     one or there is no block target
     * @param hittingBlock whether the click targets a block rather than air
     * @param modifier whether the stack-mode modifier key is held
     * @return the recognized gesture, {@link StackGesture#NONE} when the click is not one
     */
    public static StackGesture processClick(
            Player player,
            InteractionHand hand,
            @Nullable BlockType clicked,
            boolean hittingBlock,
            boolean modifier) {
        StackGesture gesture =
                StackGesture.classify(
                        clicked,
                        stackMode,
                        modifier,
                        player.isShiftKeyDown(),
                        player.getMainHandItem(),
                        hittingBlock,
                        hand);
        if (gesture == StackGesture.CYCLE_MODE) {
            cycleMode();
            syncState(true);
            displayModeMessage(player);
        }
        return gesture;
    }

    /**
     * Whether an input is the main-hand air click used for empty-hand placement-mode cycling.
     *
     * @param player the local player clicking
     * @param hit the crosshair hit, or null when there is none
     * @return true when the main hand is empty and the hit is a miss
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
     * @return true when the hit targets a block
     */
    public static boolean isHittingBlock(@Nullable HitResult hit) {
        return hit != null && hit.getType() == HitResult.Type.BLOCK;
    }
}
