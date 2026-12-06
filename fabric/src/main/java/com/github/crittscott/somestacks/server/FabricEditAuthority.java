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
 * Fabric's {@link EditAuthority}: the automation actor is Fabric API's native {@link FakePlayer}
 * with the shared {@link EditAuthority#AUTOMATION_PROFILE}. Removal answers to Common Protection
 * API and Fabric API's block-break event, so claim and protection mods can veto cleanup. Vetoed
 * removals report cancellation; successful removals report completion with the original actor,
 * block state, and block entity.
 *
 * <p>Placement has no comparable vanilla click to consult: automated growth has no player gesture
 * for the mod's placement-protection hook (the native block-use callback) to fire, and Fabric API
 * has no generic "a block was placed" event the way Forge's block-place event is. Placement instead
 * queries each installed protection provider: Common Protection API, a required dependency that
 * covers every claim mod implementing it, and FTB Chunks and Open Parties and Claims directly
 * through {@link FtbChunksProtection} and {@link OpacProtection}. A deposit into a neighboring
 * stack asks Common Protection API whether the player may interact with the destination. These are
 * pure queries: no gameplay callback runs for a click that never happened.
 */
public final class FabricEditAuthority implements EditAuthority {
    @Override
    public ServerPlayer automationActor(ServerLevel level) {
        return FakePlayer.get(level, AUTOMATION_PROFILE);
    }

    /**
     * The claim-protection integrations this authority consults, by display name. Common Protection
     * API is required, so it is always listed; its presence does not show that any claim mod has
     * registered a provider with it.
     *
     * @return the display names of the consulted integrations
     */
    public static List<String> detectedIntegrations() {
        List<String> names = new ArrayList<>();
        names.add("Common Protection API");
        if (FtbChunksProtection.isLoaded()) names.add("FTB Chunks");
        if (OpacProtection.isLoaded()) names.add("Open Parties and Claims");
        return names;
    }

    @Override
    public boolean mayPlace(ServerPlayer placer, ServerLevel level, BlockPos pos) {
        return CommonProtection.canPlaceBlock(level, pos, placer.getGameProfile(), placer)
                && !(FtbChunksProtection.isLoaded() && FtbChunksProtection.prevents(placer, pos))
                && !(OpacProtection.isLoaded() && OpacProtection.prevents(level, placer, pos));
    }

    /** Fabric has no placement event; the providers were asked through {@link #mayPlace}. */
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
    public boolean mayUseAdjacent(ServerPlayer player, BlockPos pos) {
        return CommonProtection.canInteractBlock(
                player.serverLevel(), pos, player.getGameProfile(), player);
    }

    @Override
    public boolean vetoesRemoval(
            ServerLevel level,
            ServerPlayer actor,
            BlockPos pos,
            BlockState state,
            @Nullable BlockEntity blockEntity) {
        boolean queryAllowed =
                CommonProtection.canBreakBlock(level, pos, actor.getGameProfile(), actor);
        if (queryAllowed
                && PlayerBlockBreakEvents.BEFORE
                        .invoker()
                        .beforeBlockBreak(level, actor, pos, state, blockEntity)) return false;
        PlayerBlockBreakEvents.CANCELED
                .invoker()
                .onBlockBreakCanceled(level, actor, pos, state, blockEntity);
        return true;
    }

    @Override
    public void afterRemoval(
            ServerLevel level,
            ServerPlayer actor,
            BlockPos pos,
            BlockState state,
            @Nullable BlockEntity blockEntity) {
        PlayerBlockBreakEvents.AFTER
                .invoker()
                .afterBlockBreak(level, actor, pos, state, blockEntity);
    }
}
