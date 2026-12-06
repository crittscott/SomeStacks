package com.github.crittscott.somestacks.server;

import eu.pb4.common.protection.api.CommonProtection;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

/**
 * Pure destination permission queries through Common Protection API and, when installed, FTB
 * Chunks, followed by Fabric's native block-break lifecycle. Providers receive the same player
 * identity for queries and committed edits.
 */
public final class FabricEditAuthority implements EditAuthority {
    private final Map<ResourceKey<Level>, ServerPlayer> actors = new HashMap<>();

    /** Creates the authority with no automation actors yet. */
    public FabricEditAuthority() {}

    @Override
    public ServerPlayer automationActor(ServerLevel level) {
        return actors.computeIfAbsent(
                level.dimension(), key -> new SyntheticPlayer(level, AutomationActor.PROFILE));
    }

    /** Releases actors retaining worlds after a server stops. */
    public void clear() {
        actors.clear();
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
                player.serverLevel(), pos, player.getGameProfile(), player);
    }

    @Override
    public boolean mayPlace(ServerPlayer placer, ServerLevel level, BlockPos pos) {
        return CommonProtection.canPlaceBlock(level, pos, placer.getGameProfile(), placer)
                && !(FtbChunksProtection.isLoaded() && FtbChunksProtection.prevents(placer, pos));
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
