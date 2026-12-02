package com.github.crittscott.somestacks.server;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

import javax.annotation.Nullable;

/** Fabric protection queries and native block-break lifecycle for player-attributed edits. */
public final class FabricEditAuthority implements EditAuthority {
    @Nullable
    private final FabricProtectionQueries protectionQueries =
            FabricLoader.getInstance().isModLoaded("common-protection-api")
                    ? new CommonProtectionQueries()
                    : null;

    /** Creates the authority, enabling Common Protection API queries when that mod is loaded. */
    public FabricEditAuthority() {}

    @Override
    public ServerPlayer automationActor(ServerLevel level) {
        return FakePlayer.get(level, AutomationActor.PROFILE);
    }

    /** Common Protection API's presence does not show that a claim mod registered a provider. */
    @Override
    public List<String> detectedIntegrations() {
        return protectionQueries != null ? List.of("Common Protection API") : List.of();
    }

    @Override
    public boolean mayUseAdjacent(ServerPlayer player, BlockPos pos) {
        if (protectionQueries != null && !protectionQueries.mayUseAdjacent(player, pos)) {
            return false;
        }
        // Fabric's invoker, like vanilla, reports a pass with the InteractionResult.PASS singleton.
        @SuppressWarnings("ReferenceEquality")
        boolean passed =
                UseBlockCallback.EVENT
                                .invoker()
                                .interact(
                                        player,
                                        player.serverLevel(),
                                        InteractionHand.MAIN_HAND,
                                        WorldEdits.adjacentHit(player, pos))
                        == InteractionResult.PASS;
        return passed;
    }

    @Override
    public boolean mayPlace(ServerPlayer placer, ServerLevel level, BlockPos pos) {
        return protectionQueries == null || protectionQueries.mayPlace(placer, level, pos);
    }

    /** Fabric has no placement event; the protection queries already ran in {@link #mayPlace}. */
    @Override
    public boolean place(
            ServerPlayer placer,
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            Direction placedAgainst) {
        return level.setBlock(pos, state, Block.UPDATE_ALL);
    }

    @Override
    public boolean vetoesRemoval(
            ServerPlayer actor,
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            @Nullable BlockEntity blockEntity) {
        boolean allowed =
                PlayerBlockBreakEvents.BEFORE
                        .invoker()
                        .beforeBlockBreak(level, actor, pos, state, blockEntity);
        if (!allowed) {
            PlayerBlockBreakEvents.CANCELED
                    .invoker()
                    .onBlockBreakCanceled(level, actor, pos, state, blockEntity);
        }
        return !allowed;
    }

    @Override
    public void afterRemoval(
            ServerPlayer actor,
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            @Nullable BlockEntity blockEntity) {
        PlayerBlockBreakEvents.AFTER
                .invoker()
                .afterBlockBreak(level, actor, pos, state, blockEntity);
    }
}
