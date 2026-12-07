package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.SomeStacksCommon;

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
 * Forge client game-bus listeners: the three right-click events that feed {@link ClientGestures},
 * client command registration, and the join, disconnect, and shutdown lifecycle of {@link
 * SomeStacksClient}. A claimed block gesture is carried by the normal vanilla use packet; the
 * custom packet synchronizes only the selected mode and modifier state.
 *
 * <p>A canceled event denies both the block use and the item use, so a gesture never also spends
 * what the player is holding.
 */
@Mod.EventBusSubscriber(
        modid = SomeStacksCommon.MODID,
        value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ForgeClientEvents {
    private ForgeClientEvents() {}

    /**
     * Registers the client-side {@code /ss} subcommands.
     *
     * @param event the client command registration event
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
     * Hands an empty-hand click at nothing to {@link ClientGestures#airClick}, which may cycle the
     * mode. {@code HIGHEST}, like the item click, so the gesture sees the click before any other
     * mod's listener.
     *
     * @param evt the empty-hand click event
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickEmpty(PlayerInteractEvent.RightClickEmpty evt) {
        // RightClickEmpty is a pure notification: there is no vanilla action behind an empty-hand
        // air click to suppress, so the click is handed on but nothing is canceled.
        ClientGestures.airClick(
                evt.getEntity(), evt.getHand(), ForgeClientSetup.STACK_MODE_KEY.isDown());
    }

    /**
     * Hands an item use to {@link ClientGestures#airClick} and cancels the use when it claims the
     * click. {@code HIGHEST}, so another mod's listener does not use the item before a claiming
     * gesture cancels it.
     *
     * @param evt the item click event; only the client-side firing is handled
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem evt) {
        if (!evt.getLevel().isClientSide()) return;

        if (ClientGestures.airClick(
                evt.getEntity(), evt.getHand(), ForgeClientSetup.STACK_MODE_KEY.isDown())) {
            evt.setCanceled(true);
        }
    }

    /**
     * Hands a block click to {@link ClientGestures#blockClick} and, when it claims the click,
     * cancels it and denies both block use and item use. {@code LOWEST}, so a listener at any
     * higher priority that takes the click keeps it. {@code receiveCanceled}, because vanilla sends
     * the block-use packet even for a canceled click and the server must read that packet with the
     * current mode and modifier state, so a canceled click still sends the state.
     *
     * @param evt the block click event; only the client-side firing is handled
     */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onRightClick(PlayerInteractEvent.RightClickBlock evt) {
        // Only the client-side firing drives the gesture rules. In single player the integrated
        // server shares this event bus, and adjacent protection consultation re-fires
        // RightClickBlock; handling that server-side re-fire would re-run the client rules.
        if (!evt.getLevel().isClientSide()) {
            return;
        }
        boolean modifierDown = ForgeClientSetup.STACK_MODE_KEY.isDown();
        if (evt.isCanceled()) {
            ClientGestures.syncState(modifierDown);
            return;
        }
        if (ClientGestures.blockClick(
                evt.getEntity(), evt.getLevel(), evt.getHand(), evt.getPos(), modifierDown)) {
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
     * Runs {@link SomeStacksClient#onJoin} when the client joins a world or server.
     *
     * @param event the client's login to a world or server
     */
    @SubscribeEvent
    public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        SomeStacksClient.onJoin();
    }

    /**
     * Runs {@link SomeStacksClient#onDisconnect} when the client leaves a world or server, one of
     * the measured cache's two save points.
     *
     * @param event the client's logout from a world or server
     */
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        SomeStacksClient.onDisconnect();
    }

    /**
     * Runs {@link SomeStacksClient#onStopping} at shutdown, the measured cache's other save point,
     * which also saves measurements made outside a world.
     *
     * @param event Forge's game shutdown event
     */
    @SubscribeEvent
    public static void onGameShuttingDown(GameShuttingDownEvent event) {
        SomeStacksClient.onStopping();
    }
}
