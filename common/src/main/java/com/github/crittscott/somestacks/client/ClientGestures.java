package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.network.GestureStatePkt;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.StackGestures;
import com.github.crittscott.somestacks.util.StackMode;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

import org.lwjgl.glfw.GLFW;

import java.util.function.Consumer;

import javax.annotation.Nullable;

/**
 * The client's side of stack gestures: the selected mode, the decision whether a right-click is the
 * mod's, and the mode/modifier state the server reads that click with. Each loader hook passes its
 * own Stack Modifier key state to {@link #airClick} or {@link #blockClick} and translates the
 * returned claim into its native result.
 */
public final class ClientGestures {
    /** The GLFW key code the Stack Modifier key mapping is bound to by default. */
    public static final int DEFAULT_STACK_MODIFIER_KEY = GLFW.GLFW_KEY_V;

    /** Translation key of the Controls category that holds the mod's key mappings. */
    public static final String KEY_CATEGORY = "key.categories.somestacks";

    /** Translation key and name of the Stack Modifier key mapping. */
    public static final String STACK_MODIFIER_KEY_ID = "key.somestacks.stack_mode";

    @Nullable private static StackMode lastSentMode;
    private static boolean lastSentModifier;
    @Nullable private static Consumer<GestureStatePkt> sender;
    private static StackMode stackMode = StackMode.STORAGE_STACK;

    private ClientGestures() {}

    /**
     * Handles a right-click that reaches no block gesture: an empty-handed click at nothing, or a
     * held-item use. Reads whether the crosshair is on a block from the client.
     *
     * @param player the local player who clicked
     * @param hand the hand the click is for
     * @param modifierDown whether the Stack Modifier key is held
     * @return whether the mod claims the item use, so the loader hook cancels it
     * @see #airClick(Player, InteractionHand, boolean, boolean)
     */
    public static boolean airClick(Player player, InteractionHand hand, boolean modifierDown) {
        return airClick(player, hand, modifierDown, isHittingBlock());
    }

    /**
     * Handles a right-click that reaches no block gesture. A modifier click with the main hand at
     * open air cycles the mode and shows it; any other modifier main-hand item use is claimed, the
     * same use the server refuses. An empty-hand cycle claims nothing, since there is no item use
     * to take. The state is sent after the cycle, so the server reads the following click with the
     * new mode.
     *
     * @param player the local player who clicked
     * @param hand the hand the click is for
     * @param modifierDown whether the Stack Modifier key is held
     * @param hittingBlock whether the crosshair is on a block, which makes the click the item use
     *     that follows a block click no gesture claimed rather than a click at open air
     * @return whether the mod claims the item use, so the loader hook cancels it
     */
    public static boolean airClick(
            Player player, InteractionHand hand, boolean modifierDown, boolean hittingBlock) {
        boolean modifierUse = StackGestures.modifierClaimsItemUse(hand, modifierDown);
        if (modifierUse && !hittingBlock) {
            cycleMode();
            displayModeMessage(player);
        }
        boolean claimed = modifierUse && (hittingBlock || !player.getMainHandItem().isEmpty());
        syncState(modifierDown);
        return claimed;
    }

    /**
     * Handles a right-click on a block, for either hand. The state is sent first, because vanilla
     * follows with the block-use packet the server reads with it, whatever this returns.
     *
     * @param player the local player who clicked
     * @param level the client level holding the clicked block
     * @param pos the clicked block's position
     * @param modifierDown whether the Stack Modifier key is held
     * @return whether the click is a stack gesture (see {@link StackGestures#claimsBlockClick}), so
     *     the loader hook takes it from the block's and the held item's own use
     */
    public static boolean blockClick(
            Player player, Level level, BlockPos pos, boolean modifierDown) {
        syncState(modifierDown);
        return StackGestures.claimsBlockClick(
                modifierDown,
                stackMode,
                player.isShiftKeyDown(),
                player.getMainHandItem(),
                BlockType.of(level.getBlockState(pos).getBlock()));
    }

    /**
     * The placement mode the player has selected, which the next state sync sends.
     *
     * @return the selected mode, never null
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
     * Shows the selected mode on the player's action bar.
     *
     * @param player the local player to show the message to
     */
    public static void displayModeMessage(Player player) {
        Component modeComponent = Component.translatable(stackMode.getTranslationKey());
        player.displayClientMessage(
                Component.translatable("somestacks.message.storage_mode", modeComponent), true);
    }

    private static boolean isHittingBlock() {
        HitResult hit = Minecraft.getInstance().hitResult;
        return hit != null && hit.getType() == HitResult.Type.BLOCK;
    }

    private static boolean isSelectable(StackMode mode) {
        return !mode.isBlockType() || ClientServerSettings.isBlockTypeEnabled(mode.toBlockType());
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

    /** A new connection must establish state even when the selected mode has not changed. */
    public static void resetSync() {
        lastSentMode = null;
    }

    /**
     * Installs the loader packet sender and resets synchronization so the next state sync sends
     * even unchanged mode/modifier state. Does not change the selected mode.
     *
     * @param sender sender to install, or null to clear it; syncing requires an installed sender
     * @return the previous sender, which may be null
     */
    @Nullable
    public static Consumer<GestureStatePkt> setSender(@Nullable Consumer<GestureStatePkt> sender) {
        Consumer<GestureStatePkt> previous = ClientGestures.sender;
        ClientGestures.sender = sender;
        resetSync();
        return previous;
    }

    /**
     * Sends the mode and modifier state when it differs from what was last sent. Called before the
     * loader lets a use packet proceed, so the server reads that click with this state.
     *
     * @param modifierDown whether the Stack Modifier key is held
     */
    // Each loader's client networking setup installs the sender before any use packet can be sent.
    @SuppressWarnings("NullAway")
    public static void syncState(boolean modifierDown) {
        if (lastSentMode == stackMode && lastSentModifier == modifierDown) return;
        sender.accept(new GestureStatePkt(stackMode, modifierDown));
        lastSentMode = stackMode;
        lastSentModifier = modifierDown;
    }
}
