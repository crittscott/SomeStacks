package com.github.crittscott.somestacks.server;

import eu.pb4.common.protection.api.CommonProtection;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

/**
 * Pure destination permission queries through Common Protection API and, when installed, FTB
 * Chunks, followed by Fabric's native block-break lifecycle. Providers receive the same player
 * identity for queries and committed edits; automation acts as Fabric API's {@link FakePlayer} for
 * the level, which protection mods recognize as a machine rather than a player.
 */
public final class FabricEditAuthority implements EditAuthority {
    /** Creates the authority. */
    public FabricEditAuthority() {}

    @Override
    public ServerPlayer automationActor(ServerLevel level) {
        return FakePlayer.get(level, AUTOMATION_PROFILE);
    }

    /**
     * Common Protection API is a required dependency, so it is always queried; its presence does
     * not show that a claim mod registered a provider.
     */
    @Override
    public List<String> detectedIntegrations() {
        List<String> names = new ArrayList<>();
        names.add("Common Protection API");
        if (FtbChunksProtection.isLoaded()) names.add("FTB Chunks");
        return names;
    }

    @Override
    public boolean mayUseAdjacent(ServerPlayer player, BlockPos pos) {
        return CommonProtection.canInteractBlock(
                        player.serverLevel(), pos, player.getGameProfile(), player)
                && !(FtbChunksProtection.isLoaded()
                        && FtbChunksProtection.preventsInteraction(player, pos));
    }

    @Override
    public boolean mayPlace(ServerPlayer placer, ServerLevel level, BlockPos pos) {
        return CommonProtection.canPlaceBlock(level, pos, placer.getGameProfile(), placer)
                && !(FtbChunksProtection.isLoaded()
                        && FtbChunksProtection.preventsEdit(placer, pos));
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
                CommonProtection.canBreakBlock(level, pos, actor.getGameProfile(), actor)
                        && PlayerBlockBreakEvents.BEFORE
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
