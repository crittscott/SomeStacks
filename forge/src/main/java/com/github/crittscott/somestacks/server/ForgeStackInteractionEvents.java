package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.StackGestures;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Applies the gestures vanilla does not route to a stack block's own use method (sneaking torch
 * rotations and clicks on a neighboring block) after Forge's ordinary right-click protection
 * listeners, keeps a held item's Forge use-first hook from acting before a stack gesture, and keeps
 * a Stack Modifier item use from reaching the held item.
 */
@Mod.EventBusSubscriber(modid = SomeStacksCommon.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ForgeStackInteractionEvents {
    private ForgeStackInteractionEvents() {}

    /**
     * Whether the click at {@code pos} is a gesture on an existing stack block, by the rule the
     * client applies with the player's reported gesture state. A modified item click on any other
     * block is also claimed by the client, but {@link StackInteractions#handleUnroutedClick} has
     * then either applied it, canceling the click, or refused it; denying the item there would
     * change the outcome of a click the mod does not act on.
     */
    private static boolean claimsStackClick(ServerPlayer player, BlockPos pos) {
        BlockType clicked = BlockType.of(player.level().getBlockState(pos).getBlock());
        if (clicked == null) {
            return false;
        }
        ServerGestureState.State gesture = ServerGestureState.get(player);
        return StackGestures.claimsBlockClick(
                gesture.modifierDown(),
                gesture.mode(),
                player.isShiftKeyDown(),
                player.getMainHandItem(),
                clicked);
    }

    /**
     * Server side: performs a sneaking rotation or neighboring-block gesture, passing on whether
     * earlier listeners denied the block or item use, and cancels the click with {@code SUCCESS}
     * when a gesture ran. Otherwise, a main-hand click on a stack block that the client's block
     * rules claim (see {@link StackGestures#claimsBlockClick}) has its item use denied, so Forge
     * still calls the block's use method, which applies the gesture, but skips the held item's
     * {@code onItemUseFirst}, which would otherwise run first and could end the click. Neither
     * applies to the destination probe {@link WorldEdits#mayUseAdjacent} posts, which must report
     * only other listeners' verdicts. Runs at {@code LOWEST} so protection and other mods'
     * listeners decide first; an already-canceled click never reaches it.
     *
     * @param event the block click; client-side events and non-server players are ignored
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer player))
            return;
        boolean blockAllowed = event.getUseBlock() != Event.Result.DENY;
        boolean itemAllowed = event.getUseItem() != Event.Result.DENY;
        if (StackInteractions.handleUnroutedClick(
                player, event.getHand(), event.getHitVec(), blockAllowed, itemAllowed)) {
            event.setCanceled(true);
            event.setUseBlock(Event.Result.DENY);
            event.setUseItem(Event.Result.DENY);
            event.setCancellationResult(InteractionResult.SUCCESS);
        } else if (event.getHand() == InteractionHand.MAIN_HAND
                && !WorldEdits.isConsultingAdjacent()
                && claimsStackClick(player, event.getPos())) {
            event.setUseItem(Event.Result.DENY);
        }
    }

    /**
     * Refuses the item use a Stack Modifier air click still sends. Runs at {@code HIGHEST} so no
     * other mod acts on an item use the client already treated as consumed by the mode cycle.
     *
     * @param event the item use; client-side events and non-server players are ignored
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer player))
            return;
        if (StackInteractions.modifierClaimsItemUse(player, event.getHand())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }
}
