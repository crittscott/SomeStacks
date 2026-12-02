package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.client.measure.AutoRenderProfiles;
import com.github.crittscott.somestacks.command.SsCommand;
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
 * Fabric client event callbacks: local gestures and the state sync before ordinary block-use
 * packets, client command registration, gesture-sync reset on joining and leaving, and
 * measured-cache saving on leaving and client stop.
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
            new ResourceLocation(SomeStacksCommon.MODID, "gesture_sync");

    private FabricClientEvents() {}

    /**
     * Registers the client gesture callbacks, the client commands, and the connection and
     * client-stop callbacks. Runs once from {@link FabricClientSetup#onInitializeClient}.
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

        // Claimed ahead of the default phase: an earlier non-PASS listener would end the chain
        // before the gesture is seen. CONSUME ends the client's hand loop without a swing.
        UseItemCallback.EVENT.register(
                FabricStackInteractionEvents.STACK_MODIFIER_PHASE,
                (player, level, hand) -> {
                    if (!level.isClientSide) {
                        return InteractionResultHolder.pass(player.getItemInHand(hand));
                    }

                    // Vanilla calls this only for a nonempty hand; MinecraftMixin covers the empty
                    // main hand at air.
                    return ClientGestures.airClick(
                                    player, hand, FabricClientSetup.STACK_MODE_KEY.isDown())
                            ? InteractionResultHolder.consume(player.getItemInHand(hand))
                            : InteractionResultHolder.pass(player.getItemInHand(hand));
                });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            ClientRenderCommands.register(
                    dispatcher,
                    new ClientRenderCommands.Feedback<>() {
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

        // Forgets the state last sent, so the next click sends the new connection current state.
        ClientPlayConnectionEvents.JOIN.register(
                (handler, sender, client) -> ClientGestures.resetSync());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientGestures.resetSync();
            AutoRenderProfiles.saveCache();
        });
        // Also saves measurements made outside a world.
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> AutoRenderProfiles.saveCache());
    }

    /**
     * Client side: hands a block click to {@link ClientGestures#blockClick}. {@code SUCCESS} for a
     * claimed click suppresses local block and item use while Fabric still sends the block-use
     * packet the server acts on.
     *
     * @param player the player clicking the block
     * @param level the level the click happens in; on the server side the click is passed through
     * @param hand the hand Fabric is offering the click for; the gesture does not depend on it
     * @param hit the clicked block, face, and hit location
     * @return {@code SUCCESS} when the client claims the click, otherwise {@code PASS}
     */
    public static InteractionResult onUseBlock(
            Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide) {
            return InteractionResult.PASS;
        }
        return ClientGestures.blockClick(
                        player, level, hit.getBlockPos(), FabricClientSetup.STACK_MODE_KEY.isDown())
                ? InteractionResult.SUCCESS
                : InteractionResult.PASS;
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
                ClientCommandManager.literal(SsCommand.ROOT)
                        .then(
                                ClientCommandManager.argument(
                                                "server_command", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            throw CommandSyntaxException.BUILT_IN_EXCEPTIONS
                                                    .dispatcherUnknownCommand()
                                                    .create();
                                        })));
    }
}
