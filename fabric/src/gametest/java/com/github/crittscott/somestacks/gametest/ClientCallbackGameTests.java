package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.client.FabricClientEvents;
import com.github.crittscott.somestacks.client.FabricClientSetup;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Fabric development-client registration for {@link ClientCallbackChecks#run}. Fabric's {@code
 * UseBlockCallback} returns one {@link InteractionResult} with no separate block-use or item-use
 * denial, so this reports only whether the click was consumed.
 */
public final class ClientCallbackGameTests implements ClientModInitializer {
    /** Set only while {@link #claimedClick} runs; the claim listener passes otherwise. */
    private static final AtomicBoolean CLAIMING = new AtomicBoolean();

    /**
     * Creates the initializer; Fabric Loader instantiates it as a {@code client} entrypoint of the
     * GameTest mod.
     */
    public ClientCallbackGameTests() {}

    /**
     * Registers the local /ssclienttest smoke command in a client running the test mod, and a
     * default-phase block-use listener that claims a click with {@code SUCCESS}, as a claim mod
     * does, only while {@link #claimedClick} runs.
     */
    // spotless:off
    @Override
    public void onInitializeClient() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) ->
                CLAIMING.get() && level.isClientSide ? InteractionResult.SUCCESS : InteractionResult.PASS);
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) ->
                dispatcher.register(ClientCommandManager.literal("ssclienttest").executes(ctx ->
                        ClientCallbackChecks.run((hand, hit) -> {
                            Minecraft client = Minecraft.getInstance();
                            InteractionResult result = FabricClientEvents.onUseBlock(client.player, client.level, hand, hit);
                            // InteractionResult.SUCCESS is a shared constant; the check asks whether that exact result was returned.
                            @SuppressWarnings("ReferenceEquality")
                            boolean succeeded = result == InteractionResult.SUCCESS;
                            return ClientCallbackChecks.Result.consumedOnly(succeeded);
                        }, (be, tag, initial) -> be.loadWithComponents(tag,
                                Objects.requireNonNull(be.getLevel(), "Client stack has no level").registryAccess()),
                                ClientCallbackGameTests::claimedClick,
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
     * The result is consumed when that claim is the callback's result.
     */
    private static ClientCallbackChecks.Result claimedClick(BlockHitResult hit) {
        CLAIMING.set(true);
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
            return ClientCallbackChecks.Result.consumedOnly(
                    InteractionResult.SUCCESS.equals(result));
        } finally {
            CLAIMING.set(false);
        }
    }
}
