package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.client.FabricClientEvents;
import com.github.crittscott.somestacks.client.FabricClientRendering;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.Minecraft;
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
    /**
     * Creates the client initializer Fabric instantiates from the {@code client} entrypoint of the
     * test mod.
     */
    public ClientCallbackGameTests() {}

    /** Registers the local /ssclienttest smoke command in a client running the test mod. */
    // spotless:off
    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) ->
                dispatcher.register(ClientCommands.literal("ssclienttest").executes(ctx ->
                        ClientCallbackChecks.run(FabricClientRendering.STACK_MODE_KEY.isDown(), (hand, hit) -> {
                            Minecraft client = Minecraft.getInstance();
                            InteractionResult result = FabricClientEvents.onUseBlock(
                                    Objects.requireNonNull(client.player, "Client command ran without a player"),
                                    Objects.requireNonNull(client.level, "Client command ran without a level"), hand, hit);
                            // onUseBlock returns the InteractionResult.SUCCESS constant itself when it consumes the click.
                            @SuppressWarnings("ReferenceEquality")
                            boolean consumed = result == InteractionResult.SUCCESS;
                            return ClientCallbackChecks.Result.consumedOnly(consumed);
                        }, (be, tag, initial) -> be.loadWithComponents(TagValueInput.create(
                                ProblemReporter.DISCARDING,
                                Objects.requireNonNull(be.getLevel(), "Client stack has no level").registryAccess(), tag)), hit -> {}))));
    }
    // spotless:on
}
