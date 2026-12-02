package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.client.FabricClientEvents;
import com.github.crittscott.somestacks.client.FabricClientRendering;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.storage.TagValueInput;

import java.util.Objects;

/**
 * Fabric development-client registration for {@link ClientCallbackChecks#run}. Fabric's {@code
 * UseBlockCallback} returns one {@link InteractionResult} with no separate block-use or item-use
 * denial, so this reports only whether the click was consumed.
 */
public final class ClientCallbackGameTests implements ClientModInitializer {
    /** Creates the client test entry point; Fabric instantiates it from its client entrypoint. */
    public ClientCallbackGameTests() {}

    /** Registers the local /ssclienttest smoke command in a client running the test mod. */
    // spotless:off
    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) ->
                dispatcher.register(ClientCommands.literal("ssclienttest").executes(ctx ->
                        ClientCallbackChecks.run(FabricClientRendering.STACK_MODE_KEY.isDown(), (hand, hit) -> {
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
                                tag)), hit -> {}))));
    }
    // spotless:on
}
