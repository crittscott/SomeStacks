package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.network.GestureStatePkt;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.StackGesture;
import com.github.crittscott.somestacks.util.StackMode;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

import java.util.function.Consumer;

import javax.annotation.Nullable;

/**
 * The client's side of stack gestures: the selected mode, the decision whether a right-click is the
 * mod's, and the mode/modifier state the server reads that click with. Each loader hook passes its
 * own Stack Modifier key state to {@link #airClick} or {@link #blockClick} and translates the
 * returned claim into its native result.
 */
public final class ClientGestures {
    private ClientGestures() {}

    /** The translation key naming the stack-mode key mapping in the controls screen. */
    public static final String STACK_MODE_KEY_TRANSLATION_KEY =
            "key." + SomeStacksCommon.MODID + ".stack_mode";

    /** The stack-mode key mapping's default key, which players may rebind. */
    public static final int DEFAULT_STACK_MODE_KEY = InputConstants.KEY_V;

    /** The id of the mod's key mapping category in the controls screen. */
    public static final Identifier KEY_CATEGORY_ID =
            Identifier.fromNamespaceAndPath(SomeStacksCommon.MODID, "main");

    private static StackMode stackMode = StackMode.STORAGE_STACK;
    @Nullable private static StackMode lastSentMode;
    private static boolean lastSentModifier;
    private static boolean lastSentClaim;
    @Nullable private static Consumer<CustomPacketPayload> sender;

    /**
     * Replaces the loader sender and returns its predecessor; null detaches the sender.
     *
     * @param sender the function that sends a payload to the server, or null to detach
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
     * Returns the placement mode the player has selected on this client.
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
     * Shows the selected mode's name to the player as an overlay (action bar) message.
     *
     * @param player the local player who sees the message
     */
    public static void displayModeMessage(Player player) {
        Component modeComponent = Component.translatable(stackMode.getTranslationKey());
        player.sendOverlayMessage(
                Component.translatable("somestacks.message.storage_mode", modeComponent));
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
     * sender the loader's client initializer installed. State that carried an air-use claim is
     * always followed by a plain report, so the server drops a claim no item use spent.
     *
     * @param modifierDown whether the stack-mode modifier key is held now
     */
    public static void syncState(boolean modifierDown) {
        if (lastSentMode == stackMode && lastSentModifier == modifierDown && !lastSentClaim) {
            return;
        }
        send(new GestureStatePkt(stackMode, modifierDown));
    }

    /** Sends {@code state} and records it as the last state sent on this connection. */
    // Each loader's client initializer installs sender before any interaction can call this; only
    // GameTests swap it, and they restore it.
    @SuppressWarnings("NullAway")
    private static void send(GestureStatePkt state) {
        sender.accept(state);
        lastSentMode = state.mode();
        lastSentModifier = state.modifierDown();
        lastSentClaim = state.airUseClaimed();
    }

    /** Forces the next interaction to establish state on a new connection. */
    public static void resetSync() {
        lastSentMode = null;
    }

    /**
     * Handles a right-click that is not a block click, reading whether the crosshair is on a block
     * from the client.
     *
     * @param player the local player who clicked
     * @param hand the hand the click is for
     * @param modifierDown whether the stack-mode modifier key is held
     * @return whether the mod claims the held item's use, so the loader hook cancels it
     * @see #airClick(Player, InteractionHand, boolean, boolean)
     */
    public static boolean airClick(Player player, InteractionHand hand, boolean modifierDown) {
        return airClick(
                player, hand, modifierDown, isHittingBlock(Minecraft.getInstance().hitResult));
    }

    /**
     * Handles a right-click that is not a block click: an empty-hand click at open air, or a
     * held-item use. Sends the current state first. An item use aimed at a block follows a block
     * click no gesture claimed and is left to vanilla. At open air, {@link StackGesture#CYCLE_MODE}
     * advances the mode, sends the new state, and shows the mode. When the cycle claims a held
     * item's use, that state also carries the claim, because a loader may still send the server the
     * item use its client hook canceled, and the server must then refuse it too.
     *
     * @param player the local player who clicked
     * @param hand the hand the click is for; only the main hand yields a gesture
     * @param modifierDown whether the stack-mode modifier key is held
     * @param hittingBlock whether the crosshair is on a block rather than in the air
     * @return whether the mod claims the held item's use, so the loader hook cancels it; an
     *     empty-hand cycle claims nothing, since there is no item use to take
     */
    public static boolean airClick(
            Player player, InteractionHand hand, boolean modifierDown, boolean hittingBlock) {
        syncState(modifierDown);
        if (hittingBlock) return false;
        StackGesture gesture =
                StackGesture.classify(
                        null,
                        stackMode,
                        modifierDown,
                        player.isShiftKeyDown(),
                        player.getMainHandItem(),
                        false,
                        hand);
        boolean claimed = gesture.consumesLocalUse(player.getMainHandItem());
        if (gesture == StackGesture.CYCLE_MODE) {
            cycleMode();
            if (claimed) {
                send(new GestureStatePkt(stackMode, true, true));
            } else {
                syncState(true);
            }
            displayModeMessage(player);
        }
        return claimed;
    }

    /**
     * Handles a right-click on a block. The state is sent first, because vanilla follows with the
     * block-use packet the server reads with it, whatever this returns.
     *
     * @param player the local player who clicked
     * @param level the level holding the clicked block
     * @param hand the hand the click is for
     * @param pos the clicked block
     * @param modifierDown whether the stack-mode modifier key is held
     * @return whether the click is a stack gesture (see {@link StackGesture#claimsBlockClick}), so
     *     the loader hook takes it from the block's and the held item's own use
     */
    public static boolean blockClick(
            Player player, Level level, InteractionHand hand, BlockPos pos, boolean modifierDown) {
        syncState(modifierDown);
        return StackGesture.claimsBlockClick(
                BlockType.of(level.getBlockState(pos).getBlock()),
                stackMode,
                modifierDown,
                player.isShiftKeyDown(),
                player.getMainHandItem(),
                hand);
    }

    /**
     * Whether an input is the main-hand air click used for empty-hand placement-mode cycling.
     *
     * @param player the local player whose main hand is checked
     * @param hit the current crosshair hit, or null when there is none
     * @return true if the main hand is empty and the hit is a miss
     */
    public static boolean isEmptyMainHandAirClick(Player player, @Nullable HitResult hit) {
        return player.getMainHandItem().isEmpty()
                && hit != null
                && hit.getType() == HitResult.Type.MISS;
    }

    private static boolean isHittingBlock(@Nullable HitResult hit) {
        return hit != null && hit.getType() == HitResult.Type.BLOCK;
    }
}
