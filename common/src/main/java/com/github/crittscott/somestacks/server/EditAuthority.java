package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.PlatformServices;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import javax.annotation.Nullable;

/**
 * The loader-specific half of automated world edits: who performs them, and whether a claim or
 * logging mod vetoes one, and how the loader reports completion. {@link WorldEdits} owns the
 * vanilla mechanics and consults this boundary for protection and notifications.
 *
 * <p>The loader's entry point supplies this authority through {@link PlatformServices.Backend}
 * before any world logic can run.
 */
public interface EditAuthority {
    /**
     * The loader-independent identity of Some Stacks automation: each loader's {@link
     * #automationActor} is a native fake player with this profile.
     */
    GameProfile AUTOMATION_PROFILE =
            new GameProfile(
                    UUID.nameUUIDFromBytes(
                            (SomeStacksCommon.MODID + ":automation")
                                    .getBytes(StandardCharsets.UTF_8)),
                    "[SomeStacks]");

    /** The actor automation-driven growth and removal are attributed to. */
    ServerPlayer automationActor(ServerLevel level);

    /**
     * Side-effect-free placement permission, where the loader offers protection queries. It is the
     * loader's part of {@link WorldEdits#mayPlace}, which every placement passes before {@link
     * #place}.
     */
    default boolean mayPlace(ServerPlayer placer, ServerLevel level, BlockPos pos) {
        return true;
    }

    /**
     * Places a block {@link #mayPlace} has allowed, through any loader-native placement event,
     * restoring denied state before publication.
     */
    boolean place(
            ServerPlayer placer,
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            Direction placedAgainst);

    /** Whether a neighboring click may deposit into an existing destination stack. */
    boolean mayUseAdjacent(ServerPlayer player, BlockPos pos);

    /** Whether a claim, protection, or logging mod refuses this removal. */
    boolean vetoesRemoval(
            ServerLevel level,
            ServerPlayer actor,
            BlockPos pos,
            BlockState state,
            @Nullable BlockEntity blockEntity);

    /** Reports a successful removal with the actor, state, and entity captured before the edit. */
    default void afterRemoval(
            ServerLevel level,
            ServerPlayer actor,
            BlockPos pos,
            BlockState state,
            @Nullable BlockEntity blockEntity) {}
}
