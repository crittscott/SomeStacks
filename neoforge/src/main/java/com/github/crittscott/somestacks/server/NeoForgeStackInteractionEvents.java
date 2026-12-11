package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.util.TriState;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Applies Some Stacks gestures from NeoForge's actual server-side right-click events, keeps a held
 * item's NeoForge use-first hook from acting before a stack gesture, and keeps a held item from
 * being used by an air click the client claimed as a mode cycle.
 */
@EventBusSubscriber(modid = SomeStacksCommon.MODID)
public final class NeoForgeStackInteractionEvents {
    private NeoForgeStackInteractionEvents() {}

    /**
     * Translates the shared routing of a server-side block click ({@link
     * StackInteractions#routeUseFirstClick}) into this event, passing on the block and item denials
     * earlier listeners set. Runs at {@code LOWEST} so protection mods and other listeners decide
     * first; a click an earlier listener cancels never arrives.
     *
     * @param event the server-side block click; canceled with block and item use denied when a
     *     gesture handles it
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        switch (StackInteractions.routeUseFirstClick(
                event.getEntity(),
                event.getHand(),
                event.getHitVec(),
                event.getUseBlock() != TriState.FALSE,
                event.getUseItem() != TriState.FALSE)) {
            case HANDLED -> {
                event.setCanceled(true);
                event.setUseBlock(TriState.FALSE);
                event.setUseItem(TriState.FALSE);
                event.setCancellationResult(InteractionResult.SUCCESS);
            }
            case DENY_ITEM_ONLY -> event.setUseItem(TriState.FALSE);
            case PASS -> {}
        }
    }

    /**
     * Cancels a server-side item use that the client claimed as an air gesture ({@link
     * ServerGestureState#consumeAirUseClaim}): NeoForge's client still sends the use-item packet
     * for an item click its listener canceled. {@code HIGHEST}, like the client listener, so no
     * other listener uses the item first; {@code receiveCanceled}, so the claim is used up even
     * when another listener canceled the use.
     *
     * @param event the item click; the client-side firing holds no claim
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (ServerGestureState.consumeAirUseClaim(event.getEntity(), event.getHand())) {
            event.setCanceled(true);
        }
    }
}
