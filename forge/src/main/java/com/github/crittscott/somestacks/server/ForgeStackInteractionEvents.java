package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.world.InteractionResult;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Applies Some Stacks gestures from Forge's actual server-side right-click event, and keeps a held
 * item's Forge use-first hook from acting before a stack gesture.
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
     * @param event the block click; only the server-side firing is handled
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        switch (StackInteractions.routeUseFirstClick(
                event.getEntity(),
                event.getHand(),
                event.getHitVec(),
                event.getUseBlock() != Event.Result.DENY,
                event.getUseItem() != Event.Result.DENY)) {
            case HANDLED -> {
                event.setCanceled(true);
                event.setUseBlock(Event.Result.DENY);
                event.setUseItem(Event.Result.DENY);
                event.setCancellationResult(InteractionResult.SUCCESS);
            }
            case DENY_ITEM_ONLY -> event.setUseItem(Event.Result.DENY);
            case PASS -> {}
        }
    }
}
