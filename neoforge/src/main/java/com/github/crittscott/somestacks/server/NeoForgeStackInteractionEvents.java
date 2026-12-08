package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.TriState;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Applies Some Stacks gestures from NeoForge's actual server-side right-click event, and keeps a
 * held item's NeoForge use-first hook from acting before a stack gesture.
 */
@EventBusSubscriber(modid = SomeStacksCommon.MODID)
public final class NeoForgeStackInteractionEvents {
    private NeoForgeStackInteractionEvents() {}

    /**
     * Handles sneaking torch rotation and clicks that reach a stack through a neighboring block,
     * passing on the block and item denials earlier listeners set, and cancels the click when one
     * ran. Otherwise, a main-hand click on a stack block whose own use applies the gesture the
     * client claims (see {@link StackInteractions#reachesStackGesture}) has its item use denied:
     * NeoForge still calls the block's use methods, which apply the gesture, but skips the held
     * item's {@code onItemUseFirst}, which would otherwise run first and could take the click. The
     * destination probe {@link WorldEdits#mayUseAdjacent} posts is left alone, since it must report
     * only other listeners' verdicts. Runs at {@code LOWEST} so protection mods and other listeners
     * decide first; a click an earlier listener cancels never arrives.
     *
     * @param event the server-side block click; canceled with block and item use denied when a
     *     gesture handles it
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide()) {
            return;
        }

        ServerPlayer player = (ServerPlayer) event.getEntity();
        boolean blockAllowed = event.getUseBlock() != TriState.FALSE;
        boolean itemAllowed = event.getUseItem() != TriState.FALSE;
        if (StackInteractions.handleUnroutedClick(
                player, event.getHand(), event.getHitVec(), blockAllowed, itemAllowed)) {
            event.setCanceled(true);
            event.setUseBlock(TriState.FALSE);
            event.setUseItem(TriState.FALSE);
            event.setCancellationResult(InteractionResult.SUCCESS);
        } else if (blockAllowed
                && StackInteractions.reachesStackGesture(player, event.getHand(), event.getPos())) {
            event.setUseItem(TriState.FALSE);
        }
    }
}
