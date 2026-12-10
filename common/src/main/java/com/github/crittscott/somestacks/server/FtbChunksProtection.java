package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.PlatformServices;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

/**
 * Optional FTB Chunks claim queries for the loader edit authorities that consult FTB Chunks
 * directly, because it is not assumed to answer through their native events or other protection
 * APIs. FTB Chunks' types are referenced only inside this class, and callers reach it only after
 * {@link #isLoaded()} confirms the mod is present, so a server without it never loads them.
 */
public final class FtbChunksProtection {
    private static final boolean LOADED =
            !PlatformServices.modVersion("ftbchunks").equals(PlatformServices.UNKNOWN_VERSION);

    private FtbChunksProtection() {}

    /**
     * Whether FTB Chunks is installed.
     *
     * @return true when the {@code ftbchunks} mod is loaded
     */
    public static boolean isLoaded() {
        return LOADED;
    }

    /**
     * Whether FTB Chunks refuses {@code actor} block edits, such as placement, at {@code pos}.
     *
     * @param actor the player, real or automation, making the edit
     * @param pos the position edited
     * @return true when FTB Chunks' claim protection forbids the edit
     */
    public static boolean preventsEdit(ServerPlayer actor, BlockPos pos) {
        return prevents(actor, pos, Protection.EDIT_BLOCK);
    }

    /**
     * Whether FTB Chunks refuses {@code actor} block interaction at {@code pos}.
     *
     * @param actor the player, real or automation, using the block
     * @param pos the position used
     * @return true when FTB Chunks' claim protection forbids the interaction
     */
    public static boolean preventsInteraction(ServerPlayer actor, BlockPos pos) {
        return prevents(actor, pos, Protection.INTERACT_BLOCK);
    }

    private static boolean prevents(ServerPlayer actor, BlockPos pos, Protection protection) {
        return FTBChunksAPI.api()
                .getManager()
                .shouldPreventInteraction(actor, InteractionHand.MAIN_HAND, pos, protection, null);
    }
}
