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

    /**
     * The actor automation-driven growth and removal are attributed to.
     *
     * @param level the level the automated edit happens in
     * @return the loader's fake player for {@link #AUTOMATION_PROFILE} in {@code level}; never null
     */
    ServerPlayer automationActor(ServerLevel level);

    /**
     * Side-effect-free placement permission, where the loader offers protection queries. It is the
     * loader's part of {@link WorldEdits#mayPlace}, which every placement passes before {@link
     * #place}.
     *
     * @param placer the player, or automation actor, placing the block
     * @param level the level the block would be placed in
     * @param pos the position the block would occupy
     * @return true when the loader's protection allows the placement; the default allows it
     */
    default boolean mayPlace(ServerPlayer placer, ServerLevel level, BlockPos pos) {
        return true;
    }

    /**
     * Places a block {@link #mayPlace} has allowed, through any loader-native placement event,
     * restoring denied state before publication.
     *
     * @param placer the player, or automation actor, the placement is attributed to
     * @param level the level to place the block in
     * @param pos the position the block occupies
     * @param state the block state to place
     * @param placedAgainst the direction from {@code pos} to the block the new one is placed
     *     against
     * @return true when the block was placed and kept; false when placement failed or was denied
     *     and the prior state was restored
     */
    boolean place(
            ServerPlayer placer,
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            Direction placedAgainst);

    /**
     * Whether the loader's placement event would allow a placement {@link #mayPlace} has allowed,
     * learned by trying it: on a loader whose protection mods answer only through a placement
     * event, the block is placed, the event is posted, and the placement is undone whatever the
     * answer, so the world is left as it was. The default allows it, for a loader whose {@link
     * #mayPlace} already asks protection without side effects.
     *
     * @param placer the player, or automation actor, the placement would be attributed to
     * @param level the level the block would be placed in
     * @param pos the position the block would occupy
     * @param state the block state that would be placed
     * @param placedAgainst the direction from {@code pos} to the block the new one would be placed
     *     against
     * @return true when the placement event allowed the trial placement
     */
    default boolean placementTrial(
            ServerPlayer placer,
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            Direction placedAgainst) {
        return true;
    }

    /**
     * Whether a neighboring click may deposit into an existing destination stack.
     *
     * @param player the player whose click would deposit
     * @param pos the position of the destination stack
     * @return true when the loader's protection allows the player to use the destination
     */
    boolean mayUseAdjacent(ServerPlayer player, BlockPos pos);

    /**
     * Whether a claim, protection, or logging mod refuses this removal.
     *
     * @param level the level the block is removed from
     * @param actor the player, or automation actor, the removal is attributed to
     * @param pos the position of the block to remove
     * @param state the block state about to be removed
     * @param blockEntity the block entity at {@code pos}, or null when there is none
     * @return true when the removal is refused and must not happen
     */
    boolean vetoesRemoval(
            ServerLevel level,
            ServerPlayer actor,
            BlockPos pos,
            BlockState state,
            @Nullable BlockEntity blockEntity);

    /**
     * Reports a successful removal with the actor, state, and entity captured before the edit.
     *
     * @param level the level the block was removed from
     * @param actor the player, or automation actor, the removal is attributed to
     * @param pos the position the block was removed from
     * @param state the block state captured before removal
     * @param blockEntity the block entity captured before removal, or null when there was none
     */
    default void afterRemoval(
            ServerLevel level,
            ServerPlayer actor,
            BlockPos pos,
            BlockState state,
            @Nullable BlockEntity blockEntity) {}
}
