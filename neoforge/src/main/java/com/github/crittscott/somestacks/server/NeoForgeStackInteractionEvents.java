package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Applies Some Stacks gestures from NeoForge's actual server-side right-click event, and keeps a
 * held item's NeoForge use-first hook from acting before a stack gesture.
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
     * @param event the block click; only the server-side firing is handled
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
}
