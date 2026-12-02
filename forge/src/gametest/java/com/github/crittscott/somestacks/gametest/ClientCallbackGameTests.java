package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.client.ClientEvents;
import com.github.crittscott.somestacks.client.ClientGestures;
import com.github.crittscott.somestacks.client.ClientSetup;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Forge development-client registration for {@link ClientCallbackChecks#run}. */
@Mod.EventBusSubscriber(modid = SomeStacksGameTests.MOD_ID, value = Dist.CLIENT)
public final class ClientCallbackGameTests {
    private ClientCallbackGameTests() {}

    /**
     * Registers the local /ssclienttest smoke command in a client running the test mod.
     *
     * @param event the client-command registration event whose dispatcher receives the command
     */
    // spotless:off
    @SubscribeEvent
    public static void register(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("ssclienttest").executes(ctx ->
                ClientCallbackChecks.run(ClientSetup.STACK_MODE_KEY.isDown(), (hand, hit) -> {
                    var click = new PlayerInteractEvent.RightClickBlock(
                            Minecraft.getInstance().player, hand, hit.getBlockPos(), hit);
                    ClientEvents.onRightClick(click);
                    // The gesture listener cancels with the InteractionResult.SUCCESS singleton.
                    @SuppressWarnings("ReferenceEquality")
                    boolean consumed = click.isCanceled() && click.getCancellationResult() == InteractionResult.SUCCESS;
                    return ClientCallbackChecks.Result.withDenials(consumed,
                            click.getUseBlock() == Event.Result.DENY, click.getUseItem() == Event.Result.DENY);
                }, ClientCallbackGameTests::earlierCancellationSurvives)));
    }
    // spotless:on

    /**
     * Posts a main-hand click on the event bus behind a temporary highest-priority listener that
     * cancels it. The gesture listener runs last, so the earlier result must survive with nothing
     * denied, while gesture state is still sent for the block-use packet that follows.
     */
    private static void earlierCancellationSurvives(BlockHitResult hit) {
        Consumer<PlayerInteractEvent.RightClickBlock> canceler =
                click -> {
                    click.setCanceled(true);
                    click.setCancellationResult(InteractionResult.FAIL);
                };
        List<CustomPacketPayload> sent = new ArrayList<>();
        Consumer<CustomPacketPayload> previousSender = ClientGestures.setSender(sent::add);
        ClientGestures.resetSync();
        MinecraftForge.EVENT_BUS.addListener(
                EventPriority.HIGHEST, false, PlayerInteractEvent.RightClickBlock.class, canceler);
        try {
            var click =
                    new PlayerInteractEvent.RightClickBlock(
                            Minecraft.getInstance().player,
                            InteractionHand.MAIN_HAND,
                            hit.getBlockPos(),
                            hit);
            MinecraftForge.EVENT_BUS.post(click);
            // The earlier listener's InteractionResult.FAIL singleton must survive unchanged.
            @SuppressWarnings("ReferenceEquality")
            boolean earlierResultKept =
                    click.isCanceled() && click.getCancellationResult() == InteractionResult.FAIL;
            GameTestScaffold.check(
                    earlierResultKept, "Gesture listener replaced an earlier listener's result");
            GameTestScaffold.check(
                    click.getUseBlock() != Event.Result.DENY
                            && click.getUseItem() != Event.Result.DENY,
                    "Gesture listener denied a click an earlier listener canceled");
            GameTestScaffold.checkEquals(1, sent.size(), "Gesture state sent for a canceled click");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(canceler);
            ClientGestures.setSender(previousSender);
            ClientGestures.resetSync();
        }
    }
}
