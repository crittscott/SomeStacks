package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.world.InteractionResult;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Applies Some Stacks gestures from Forge's actual server-side right-click events, keeps a held
 * item's Forge use-first hook from acting before a stack gesture, and keeps a held item from being
 * used by an air click the client claimed as a mode cycle.
 */
@Mod.EventBusSubscriber(modid = SomeStacksCommon.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ForgeStackInteractionEvents {
    private ForgeStackInteractionEvents() {}

    /**
     * Translates the shared routing of a server-side block click ({@link
     * StackInteractions#routeUseFirstClick}) into this event, passing on the block and item denials
     * earlier listeners set. Runs at {@code LOWEST} so protection mods and other listeners decide
     * first; a click an earlier listener cancels never arrives.
     *
     * @param event the block click event, acted on only on the logical server
     * @return true to cancel the event after denying the block and item use because a stack gesture
     *     handled the click; false on the logical client or when no gesture applies
     */
    @SubscribeEvent(priority = Priority.LOWEST)
    public static boolean onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        switch (StackInteractions.routeUseFirstClick(
                event.getEntity(),
                event.getHand(),
                event.getHitVec(),
                event.getUseBlock() != Result.DENY,
                event.getUseItem() != Result.DENY)) {
            case HANDLED -> {
                event.setUseBlock(Result.DENY);
                event.setUseItem(Result.DENY);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return true;
            }
            case DENY_ITEM_ONLY -> event.setUseItem(Result.DENY);
            case PASS -> {}
        }
        return false;
    }

    /**
     * Cancels a server-side item use that the client claimed as an air gesture ({@link
     * ServerGestureState#consumeAirUseClaim}): Forge's client still sends the use-item packet for
     * an item click its listener canceled. {@code HIGHEST}, like the client listener, so no other
     * listener uses the item first. Unlike NeoForge's listener, it cannot receive an item click
     * another listener already canceled, since EventBus 7 has no {@code receiveCanceled}; such a
     * claim stays until the client's next gesture-state report clears it.
     *
     * @param event the item click; the client-side firing holds no claim
     * @return true to cancel the item use when it consumed the client's air-gesture claim
     */
    @SubscribeEvent(priority = Priority.HIGHEST)
    public static boolean onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        return ServerGestureState.consumeAirUseClaim(event.getEntity(), event.getHand());
    }
}
