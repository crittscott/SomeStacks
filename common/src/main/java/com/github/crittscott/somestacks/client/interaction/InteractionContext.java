package com.github.crittscott.somestacks.client.interaction;

import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.StackMode;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

/**
 * One right-click, in the terms the rules ask about: who clicked, with which hand, which stack type
 * they hit, whether the Stack Modifier and sneak were held, and the placement mode in force. A
 * context built from an air or held-item click has no clicked block, so its clicked type is null.
 *
 * <p>The context also carries the rules' one output, {@link #cancelEvent()}, which the event
 * handler reads back after the walk to decide whether the click is taken from vanilla.
 */
public final class InteractionContext {
    @Nullable private final BlockType clickedType;
    private final StackMode currentMode;
    private final InteractionHand hand;
    private final boolean hittingBlock;
    private final boolean modifierDown;
    private final Player player;

    private boolean shouldCancel = false;

    private InteractionContext(
            Player player,
            InteractionHand hand,
            @Nullable BlockType clickedType,
            StackMode currentMode,
            boolean modifierDown,
            boolean hittingBlock) {
        this.player = player;
        this.hand = hand;
        this.clickedType = clickedType;
        this.currentMode = currentMode;
        this.modifierDown = modifierDown;
        this.hittingBlock = hittingBlock;
    }

    /** Marks the click as taken, so the event handler stops vanilla's local block or item use. */
    public void cancelEvent() {
        shouldCancel = true;
    }

    /**
     * Builds an air/item event context with the loader's explicit crosshair classification.
     *
     * @param player the clicking player
     * @param hand the hand the click event came from
     * @param currentMode the placement mode selected on the client
     * @param modifierDown whether the stack modifier key is held
     * @param hittingBlock whether the crosshair is on a block
     * @return a context with no clicked stack type
     */
    public static InteractionContext forAirClick(
            Player player,
            InteractionHand hand,
            StackMode currentMode,
            boolean modifierDown,
            boolean hittingBlock) {
        return new InteractionContext(player, hand, null, currentMode, modifierDown, hittingBlock);
    }

    /**
     * Builds a block context from the clicked position; its hit classification is always block.
     *
     * @param player the clicking player
     * @param level the level holding the clicked block
     * @param hand the hand the click event came from
     * @param pos the clicked block's position
     * @param currentMode the placement mode selected on the client
     * @param modifierDown whether the stack modifier key is held
     * @return a context whose clicked type is the block's stack type, or null for another block
     */
    public static InteractionContext forBlockClick(
            Player player,
            Level level,
            InteractionHand hand,
            BlockPos pos,
            StackMode currentMode,
            boolean modifierDown) {
        return new InteractionContext(
                player,
                hand,
                BlockType.of(level.getBlockState(pos).getBlock()),
                currentMode,
                modifierDown,
                true);
    }

    /**
     * The clicked block's stack type, or null for an ordinary block or an air click.
     *
     * @return the stack type, or null when no stack was clicked
     */
    @Nullable
    public BlockType getClickedType() {
        return clickedType;
    }

    /**
     * The placement mode selected on the client at the click.
     *
     * @return the selected mode
     */
    public StackMode getCurrentMode() {
        return currentMode;
    }

    /**
     * The main-hand item, which every gesture reads whichever hand the click came from.
     *
     * @return the player's current main-hand stack, possibly empty
     */
    public ItemStack getHeld() {
        return player.getMainHandItem();
    }

    /**
     * The player who clicked.
     *
     * @return the clicking player
     */
    public Player getPlayer() {
        return player;
    }

    /**
     * Whether the player's main hand holds an item, whichever hand the click came from.
     *
     * @return true when the main-hand stack is not empty
     */
    public boolean hasItemInHand() {
        return !player.getMainHandItem().isEmpty();
    }

    /**
     * Whether the player's crosshair is on a block. Distinguishes a click at open air, which cycles
     * the placement mode, from one that merely missed the block-click event.
     *
     * @return true when the crosshair is on a block
     */
    public boolean isHittingBlock() {
        return hittingBlock;
    }

    /**
     * Whether the click event came from the main hand.
     *
     * @return true for the main hand, false for the offhand
     */
    public boolean isMainHand() {
        return hand == InteractionHand.MAIN_HAND;
    }

    /**
     * Whether the stack modifier key was held at the click.
     *
     * @return true when the modifier is down
     */
    public boolean isModifierDown() {
        return modifierDown;
    }

    /**
     * Whether the player is sneaking.
     *
     * @return the player's sneak-key state
     */
    public boolean isShift() {
        return player.isShiftKeyDown();
    }

    /**
     * Whether a rule took the click, read by the event handler after the rule walk.
     *
     * @return true once {@link #cancelEvent()} has been called
     */
    public boolean shouldCancel() {
        return shouldCancel;
    }
}
