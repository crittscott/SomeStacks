package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.client.ClientGestures;
import com.github.crittscott.somestacks.client.FabricClientEvents;
import com.github.crittscott.somestacks.client.FabricClientSetup;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Fabric development-client registration for {@link ClientCallbackChecks#run}. Fabric's {@code
 * UseBlockCallback} returns one {@link InteractionResult} with no separate block-use or item-use
 * denial, so this reports only whether the click was consumed.
 */
public final class ClientCallbackGameTests implements ClientModInitializer {
    /** Set only while {@link #earlierClaimStillSyncs} runs; the claim listener passes otherwise. */
    private static boolean claiming;

    /** Creates the client test entry point; Fabric instantiates it from its client entrypoint. */
    public ClientCallbackGameTests() {}

    /**
     * Registers the local /ssclienttest smoke command in a client running the test mod, and a
     * default-phase block-use listener that claims a click with {@code SUCCESS}, as a claim mod
     * does, only while {@link #earlierClaimStillSyncs} runs.
     */
    // spotless:off
    @Override
    public void onInitializeClient() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) ->
                claiming && level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.PASS);
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) ->
                dispatcher.register(ClientCommands.literal("ssclienttest").executes(ctx ->
                        ClientCallbackChecks.run(FabricClientSetup.STACK_MODE_KEY.isDown(), (hand, hit) -> {
                            Minecraft client = Minecraft.getInstance();
                            LocalPlayer player = Objects.requireNonNull(client.player, "client player is loaded during the client GameTest");
                            ClientLevel level = Objects.requireNonNull(client.level, "client level is loaded during the client GameTest");
                            InteractionResult result = FabricClientEvents.onUseBlock(player, level, hand, hit);
                            // onUseBlock returns the InteractionResult.SUCCESS constant itself for a consumed click.
                            @SuppressWarnings("ReferenceEquality")
                            boolean consumed = result == InteractionResult.SUCCESS;
                            return ClientCallbackChecks.Result.consumedOnly(consumed);
                        }, (be, tag, initial) -> be.loadWithComponents(TagValueInput.create(
                                ProblemReporter.DISCARDING,
                                Objects.requireNonNull(be.getLevel(), "Fixture block entity is in the client level").registryAccess(),
                                tag)), ClientCallbackGameTests::earlierClaimStillSyncs,
                                new ClientCallbackChecks.AirClicks(FabricClientSetup.STACK_MODE_KEY, null,
                                        ClientCallbackGameTests::useItem)))));
    }
    // spotless:on

    /**
     * Fires Fabric's item-use callback through its invoker, which stops at the first listener that
     * does not pass. Fabric's empty-hand air click has no callback: the mod reaches it through a
     * mixin on vanilla's private {@code startUseItem}, which stays a manual check.
     */
    private static boolean useItem(InteractionHand hand) {
        Minecraft client = Minecraft.getInstance();
        InteractionResult result =
                UseItemCallback.EVENT
                        .invoker()
                        .interact(
                                Objects.requireNonNull(client.player, "No local player"),
                                Objects.requireNonNull(client.level, "No client level"),
                                hand);
        // InteractionResult.PASS is a shared constant; any other result means a listener took it.
        @SuppressWarnings("ReferenceEquality")
        boolean taken = result != InteractionResult.PASS;
        return taken;
    }

    /**
     * Fires Fabric's block-use callback for a main-hand click while the default-phase claim
     * listener takes it with {@code SUCCESS}, for which Fabric still sends the block-use packet.
     * The earlier result must stand, and the gesture state must still be sent for that packet.
     *
     * @param hit the targeted stack block hit that the claim listener takes
     */
    private static void earlierClaimStillSyncs(BlockHitResult hit) {
        List<CustomPacketPayload> sent = new ArrayList<>();
        Consumer<CustomPacketPayload> previousSender = ClientGestures.setSender(sent::add);
        ClientGestures.resetSync();
        claiming = true;
        try {
            Minecraft client = Minecraft.getInstance();
            InteractionResult result =
                    UseBlockCallback.EVENT
                            .invoker()
                            .interact(
                                    Objects.requireNonNull(client.player, "No local player"),
                                    Objects.requireNonNull(client.level, "No client level"),
                                    InteractionHand.MAIN_HAND,
                                    hit);
            GameTestScaffold.checkEquals(
                    InteractionResult.SUCCESS, result, "Earlier listener's claim was replaced");
            GameTestScaffold.checkEquals(1, sent.size(), "Gesture state sent for a claimed click");
        } finally {
            claiming = false;
            ClientGestures.setSender(previousSender);
            ClientGestures.resetSync();
        }
    }
}
