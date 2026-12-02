package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.client.measure.AutoRenderProfiles;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Forge client game-bus listeners: local gestures and the state sync before ordinary block-use
 * packets, client command registration, gesture-sync reset on joining and leaving, and
 * measured-cache saving on leaving and shutdown.
 */
@Mod.EventBusSubscriber(value = Dist.CLIENT)
public final class ForgeClientEvents {
    private ForgeClientEvents() {}

    /**
     * Registers the client-local render commands. Forge hands a command to the server when the
     * client tree does not know it, so the server's own {@code ss} forms still reach it.
     *
     * @param event Forge's client command registration event whose dispatcher receives them
     */
    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        ClientRenderCommands.register(
                event.getDispatcher(),
                new ClientRenderCommands.Feedback<>() {
                    @Override
                    public void success(CommandSourceStack source, Component message) {
                        source.sendSuccess(() -> message, false);
                    }

                    @Override
                    public void failure(CommandSourceStack source, Component message) {
                        source.sendFailure(message);
                    }
                });
    }

    /**
     * Hands an empty-handed click at nothing to {@link ClientGestures#airClick}, which may cycle
     * the mode; there is no item use to cancel. {@code HIGHEST}, like {@link #onRightClickItem}, so
     * the gesture sees the click before any other mod's listener.
     *
     * @param evt the empty-handed click, which Forge posts on the client only
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickEmpty(PlayerInteractEvent.RightClickEmpty evt) {
        ClientGestures.airClick(
                evt.getEntity(), evt.getHand(), ForgeClientSetup.STACK_MODE_KEY.isDown());
    }

    /**
     * Client side: hands an item use to {@link ClientGestures#airClick} and cancels the use with
     * {@code CONSUME} when it claims it (the Stack Modifier is down). {@code HIGHEST} so the
     * cancellation lands before any other mod acts on the item use.
     *
     * @param evt the item use; a server-side event is ignored
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem evt) {
        if (!evt.getLevel().isClientSide()) return;

        if (ClientGestures.airClick(
                evt.getEntity(), evt.getHand(), ForgeClientSetup.STACK_MODE_KEY.isDown())) {
            evt.setCanceled(true);
            // CONSUME ends the client's hand loop without a swing; left at PASS the off hand's item
            // would be used next. Forge still sends the use packet, which the server refuses.
            evt.setCancellationResult(InteractionResult.CONSUME);
        }
    }

    /**
     * Client side: hands a block click to {@link ClientGestures#blockClick} and, when it claims the
     * click, cancels it and denies both block use and item use. {@code LOWEST} so a listener at any
     * higher priority that takes the click keeps it. {@code receiveCanceled} because vanilla sends
     * the block-use packet even for a canceled click, and the server must read that packet with the
     * current mode and modifier state, so a canceled click still sends the state.
     *
     * @param evt the block click; a server-side event is ignored
     */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onRightClick(PlayerInteractEvent.RightClickBlock evt) {
        if (!evt.getLevel().isClientSide()) {
            return;
        }
        boolean modifierDown = ForgeClientSetup.STACK_MODE_KEY.isDown();
        if (evt.isCanceled()) {
            ClientGestures.syncState(modifierDown);
            return;
        }

        if (ClientGestures.blockClick(
                evt.getEntity(), evt.getLevel(), evt.getPos(), modifierDown)) {
            evt.setCanceled(true);
            evt.setUseBlock(Event.Result.DENY);
            evt.setUseItem(Event.Result.DENY);
            // The cancellation result is what the client's own interaction chain sees. Left at the
            // default PASS it reads as "nobody handled this" and the click falls through to using
            // the held item, so a bucket empties itself into the space the gesture is aiming at.
            evt.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    /**
     * Forgets the state last sent, so the next click sends the new connection current state.
     *
     * @param event the client's login to a world or server
     */
    @SubscribeEvent
    public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        ClientGestures.resetSync();
    }

    /**
     * Forgets the state last sent and saves measured profiles when leaving a world or server.
     *
     * @param event the client's logout from a world or server
     */
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientGestures.resetSync();
        AutoRenderProfiles.saveCache();
    }

    /**
     * Saves measured profiles at shutdown, including measurements made outside a world.
     *
     * @param event Forge's game shutdown event
     */
    @SubscribeEvent
    public static void onGameShuttingDown(GameShuttingDownEvent event) {
        AutoRenderProfiles.saveCache();
    }
}
