package com.github.crittscott.somestacks.server;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

/**
 * Optional FTB Chunks integration for {@link FabricEditAuthority}, queried in addition to Common
 * Protection API for placement and growth and for deposits through a neighboring block, since FTB
 * Chunks is not assumed to answer through that API and Fabric has no place or neighbor-use event
 * for it to hook. FTB Chunks' types are referenced only inside this class, and callers reach it
 * only after {@link #isLoaded()} confirms the mod is present, so a server without it never loads
 * them.
 */
final class FtbChunksProtection {
    private static final boolean LOADED = FabricLoader.getInstance().isModLoaded("ftbchunks");

    private FtbChunksProtection() {}

    static boolean isLoaded() {
        return LOADED;
    }

    /** Whether FTB Chunks refuses {@code actor} block edits, such as placement, at {@code pos}. */
    static boolean preventsEdit(ServerPlayer actor, BlockPos pos) {
        return prevents(actor, pos, Protection.EDIT_BLOCK);
    }

    /** Whether FTB Chunks refuses {@code actor} block interaction at {@code pos}. */
    static boolean preventsInteraction(ServerPlayer actor, BlockPos pos) {
        return prevents(actor, pos, Protection.INTERACT_BLOCK);
    }

    private static boolean prevents(ServerPlayer actor, BlockPos pos, Protection protection) {
        return FTBChunksAPI.api()
                .getManager()
                .shouldPreventInteraction(actor, InteractionHand.MAIN_HAND, pos, protection, null);
    }
}
