package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.server.level.ServerPlayer;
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
     * Handles sneaking torch rotation and clicks that reach a stack through a neighboring block,
     * passing on the block and item denials earlier listeners set, and cancels the click when one
     * ran. Otherwise, a main-hand click on a stack block whose own use applies the gesture the
     * client claims (see {@link StackInteractions#reachesStackGesture}) has its item use denied:
     * Forge still calls the block's use methods, which apply the gesture, but skips the held item's
     * {@code onItemUseFirst}, which would otherwise run first and could take the click. The
     * destination probe {@link WorldEdits#mayUseAdjacent} posts is left alone, since it must report
     * only other listeners' verdicts. Runs at {@code LOWEST} so protection mods and other listeners
     * decide first; a click an earlier listener cancels never arrives.
     *
     * @param event the block click; only the server-side firing is handled
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide()) {
            return;
        }

        ServerPlayer player = (ServerPlayer) event.getEntity();
        boolean blockAllowed = event.getUseBlock() != Event.Result.DENY;
        boolean itemAllowed = event.getUseItem() != Event.Result.DENY;
        if (StackInteractions.handleUnroutedClick(
                player, event.getHand(), event.getHitVec(), blockAllowed, itemAllowed)) {
            event.setCanceled(true);
            event.setUseBlock(Event.Result.DENY);
            event.setUseItem(Event.Result.DENY);
            event.setCancellationResult(InteractionResult.SUCCESS);
        } else if (blockAllowed
                && StackInteractions.reachesStackGesture(player, event.getHand(), event.getPos())) {
            event.setUseItem(Event.Result.DENY);
        }
    }
}
