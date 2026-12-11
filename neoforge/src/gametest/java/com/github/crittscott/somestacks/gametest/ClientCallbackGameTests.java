package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.client.NeoForgeClientEvents;
import com.github.crittscott.somestacks.client.NeoForgeClientSetup;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IBlockEntityExtension;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.Objects;
import java.util.function.Consumer;

/** NeoForge development-client registration for {@link ClientCallbackChecks#run}. */
@EventBusSubscriber(modid = SomeStacksGameTests.MOD_ID, value = Dist.CLIENT)
public final class ClientCallbackGameTests {
    private ClientCallbackGameTests() {}

    /**
     * Registers the local /ssclienttest smoke command in a client running the test mod.
     *
     * @param event the client command registration event that receives /ssclienttest
     */
    // spotless:off
    @SubscribeEvent
    public static void register(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("ssclienttest").executes(ctx ->
                ClientCallbackChecks.run((hand, hit) -> {
                    var click = new PlayerInteractEvent.RightClickBlock(
                            Minecraft.getInstance().player, hand, hit.getBlockPos(), hit);
                    NeoForgeClientEvents.onRightClick(click);
                    return outcome(click, InteractionResult.SUCCESS);
                }, (be, tag, initial) -> {
                    var registries = Objects.requireNonNull(be.getLevel(), "Client stack has no level").registryAccess();
                    IBlockEntityExtension nativeEntity = (IBlockEntityExtension) be;
                    if (initial) nativeEntity.handleUpdateTag(tag, registries);
                    else nativeEntity.onDataPacket(null, ClientboundBlockEntityDataPacket.create(be, (entity, access) -> tag), registries);
                }, ClientCallbackGameTests::clickBehindEarlierCancellation,
                        new ClientCallbackChecks.AirClicks(NeoForgeClientSetup.STACK_MODE_KEY,
                                hand -> NeoForgeClientEvents.onRightClickEmpty(
                                        new PlayerInteractEvent.RightClickEmpty(Minecraft.getInstance().player, hand)),
                                hand -> {
                                    var use = new PlayerInteractEvent.RightClickItem(Minecraft.getInstance().player, hand);
                                    NeoForgeClientEvents.onRightClickItem(use);
                                    return use.isCanceled();
                                }))));
    }
    // spotless:on

    /**
     * Posts a main-hand click on the event bus behind a temporary highest-priority listener that
     * cancels it with {@code FAIL}. The gesture listener runs last; the result is consumed when the
     * click is still canceled with that earlier result.
     */
    private static ClientCallbackChecks.Result clickBehindEarlierCancellation(BlockHitResult hit) {
        Consumer<PlayerInteractEvent.RightClickBlock> canceler =
                click -> {
                    click.setCanceled(true);
                    click.setCancellationResult(InteractionResult.FAIL);
                };
        NeoForge.EVENT_BUS.addListener(
                EventPriority.HIGHEST, false, PlayerInteractEvent.RightClickBlock.class, canceler);
        try {
            var click =
                    new PlayerInteractEvent.RightClickBlock(
                            Minecraft.getInstance().player,
                            InteractionHand.MAIN_HAND,
                            hit.getBlockPos(),
                            hit);
            NeoForge.EVENT_BUS.post(click);
            return outcome(click, InteractionResult.FAIL);
        } finally {
            NeoForge.EVENT_BUS.unregister(canceler);
        }
    }

    /**
     * The outcome a click event was left with: consumed when it is canceled with exactly {@code
     * claimed}, a shared {@link InteractionResult} constant, and which uses it denies.
     */
    private static ClientCallbackChecks.Result outcome(
            PlayerInteractEvent.RightClickBlock click, InteractionResult claimed) {
        // The listener that claimed the click sets a shared InteractionResult constant; identity
        // asks whether that exact result was set.
        @SuppressWarnings("ReferenceEquality")
        boolean claimedResult = click.getCancellationResult() == claimed;
        return ClientCallbackChecks.Result.withDenials(
                click.isCanceled() && claimedResult,
                click.getUseBlock() == TriState.FALSE,
                click.getUseItem() == TriState.FALSE);
    }
}
