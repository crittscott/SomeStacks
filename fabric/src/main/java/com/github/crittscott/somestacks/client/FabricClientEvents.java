package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.command.ClientRenderCommandSyntax;
import com.github.crittscott.somestacks.server.FabricStackInteractionEvents;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Fabric client event callbacks: the interaction callbacks that feed {@link ClientGestures}, client
 * command registration with pass-through of the server's forms, and the join, disconnect, and
 * client-stop lifecycle of {@link SomeStacksClient}.
 */
public final class FabricClientEvents {
    /**
     * Block-use phase ahead of the default one, where the gesture state is sent for every block
     * click. Fabric's client hook sends the block-use packet when a listener returns {@code
     * SUCCESS}, and stops calling listeners at the first non-{@code PASS} result, so a click an
     * earlier listener takes never reaches {@link #onUseBlock}; the server must still read that
     * packet with the current mode and modifier state.
     */
    public static final ResourceLocation GESTURE_SYNC_PHASE =
            ResourceLocation.fromNamespaceAndPath(SomeStacksCommon.MODID, "gesture_sync");

    private FabricClientEvents() {}

    /**
     * Registers the client gesture-state sync listener ahead of the default block-use phase, the
     * client block-use listener in the shared gesture phase, the item-use listener for air clicks
     * with a held item, the client {@code /ss} subcommands, and the join, disconnect, and
     * client-stop hand-offs to {@link SomeStacksClient}. Runs once from the client entry point.
     */
    public static void init() {
        UseBlockCallback.EVENT.addPhaseOrdering(GESTURE_SYNC_PHASE, Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(
                GESTURE_SYNC_PHASE,
                (player, level, hand, hit) -> {
                    if (level.isClientSide) {
                        ClientGestures.syncState(FabricClientSetup.STACK_MODE_KEY.isDown());
                    }
                    return InteractionResult.PASS;
                });
        UseBlockCallback.EVENT.register(
                FabricStackInteractionEvents.STACK_GESTURES_PHASE, FabricClientEvents::onUseBlock);

        // Vanilla reaches UseItemCallback only for a nonempty hand; empty-hand air clicks arrive
        // through MinecraftMixin.
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!level.isClientSide) {
                return InteractionResultHolder.pass(player.getItemInHand(hand));
            }
            return ClientGestures.airClick(player, hand, FabricClientSetup.STACK_MODE_KEY.isDown())
                    ? InteractionResultHolder.fail(player.getItemInHand(hand))
                    : InteractionResultHolder.pass(player.getItemInHand(hand));
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            ClientRenderCommands.register(
                    dispatcher,
                    new ClientRenderCommands.Feedback<FabricClientCommandSource>() {
                        @Override
                        public void success(FabricClientCommandSource source, Component message) {
                            source.sendFeedback(message);
                        }

                        @Override
                        public void failure(FabricClientCommandSource source, Component message) {
                            source.sendError(message);
                        }
                    });
            registerServerPassThrough(dispatcher);
        });

        ClientPlayConnectionEvents.JOIN.register(
                (handler, sender, client) -> SomeStacksClient.onJoin());
        ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> SomeStacksClient.onDisconnect());
        // Also saves measurements made outside a world.
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> SomeStacksClient.onStopping());
    }

    /**
     * Fabric runs every command whose root is in the client dispatcher and sends it to the server
     * only when the client parse ends in an unknown-command or parse error. The client {@code ss}
     * tree holds only the local subcommands, so any other {@code ss} form would otherwise fail on
     * the client. Literal children win over this argument, so it catches only the server forms and
     * reports them unknown, which hands the command to vanilla's ordinary send.
     */
    private static void registerServerPassThrough(
            CommandDispatcher<FabricClientCommandSource> dispatcher) {
        dispatcher.register(
                ClientCommandManager.literal(ClientRenderCommandSyntax.ROOT)
                        .then(
                                ClientCommandManager.argument(
                                                "server_command", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            throw CommandSyntaxException.BUILT_IN_EXCEPTIONS
                                                    .dispatcherUnknownCommand()
                                                    .create();
                                        })));
    }

    /**
     * Handles Fabric's client block-use callback by handing the click to {@link
     * ClientGestures#blockClick}; SUCCESS consumes local use while Fabric still sends the vanilla
     * packet.
     *
     * @param player the player using the block
     * @param level the level the use happens in; only the client level is handled
     * @param hand the hand used
     * @param hit where the player's use landed on the block
     * @return {@code SUCCESS} when the click is a stack gesture, otherwise {@code PASS}, which also
     *     covers every server-side call
     */
    public static InteractionResult onUseBlock(
            Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide) return InteractionResult.PASS;
        return ClientGestures.blockClick(
                        player,
                        level,
                        hand,
                        hit.getBlockPos(),
                        FabricClientSetup.STACK_MODE_KEY.isDown())
                ? InteractionResult.SUCCESS
                : InteractionResult.PASS;
    }
}
