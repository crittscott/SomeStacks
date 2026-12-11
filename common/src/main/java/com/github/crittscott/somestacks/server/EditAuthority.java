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
import java.util.List;
import java.util.UUID;

import javax.annotation.Nullable;

/**
 * The loader-specific half of stack world edits: who performs automation, and whether a claim or
 * logging mod vetoes an edit. {@link WorldEdits} owns the vanilla mechanics and actor propagation.
 *
 * <p>The loader supplies this authority as part of its {@link PlatformServices.Backend} before any
 * world logic can run.
 */
public interface EditAuthority {
    /**
     * The loader-independent identity of Some Stacks automation, which each loader's {@link
     * #automationActor} uses: the name {@code [SomeStacks]} and a name-based UUID derived from the
     * UTF-8 bytes of {@code somestacks:automation}, the same in every world and session.
     */
    GameProfile AUTOMATION_PROFILE =
            new GameProfile(
                    UUID.nameUUIDFromBytes(
                            (SomeStacksCommon.MODID + ":automation")
                                    .getBytes(StandardCharsets.UTF_8)),
                    "[SomeStacks]");

    /**
     * Display names of installed protection mods this authority queries directly, beyond the
     * loader's native events; empty when it queries none.
     *
     * @return the protection mods' display names, or an empty list
     */
    default List<String> detectedIntegrations() {
        return List.of();
    }

    /**
     * Side-effect-free placement permission, where the loader provides a query API. {@link
     * WorldEdits#mayPlace} asks it as the last part of the placement gate.
     *
     * @param placer the player, or the automation actor, that would place the block
     * @param level the level the block would be placed in
     * @param pos the position the block would occupy
     * @return false when a protection mod refuses the placement; true by default
     */
    default boolean mayPlace(ServerPlayer placer, ServerLevel level, BlockPos pos) {
        return true;
    }

    /**
     * Places a block, through the loader's placement event where it has one. {@link
     * WorldEdits#placeChecked} has already applied the placement gate, {@link #mayPlace} included.
     *
     * @param placer the player, or the automation actor, placing the block
     * @param level the level to place the block in
     * @param pos the position the block will occupy
     * @param state the block state to place
     * @param clickedFace the face of the block placed against that the new one is placed on, as
     *     vanilla's {@code UseOnContext.getClickedFace()}; that block is at {@code
     *     pos.relative(clickedFace.getOpposite())}
     * @return true when the block was placed and kept; false when the block was not set or a
     *     placement listener refused it
     */
    boolean place(
            ServerPlayer placer,
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            Direction clickedFace);

    /**
     * Whether a neighboring click may edit an existing destination stack without another click.
     *
     * @param player the player whose click would edit the destination stack
     * @param pos the destination stack's position
     * @return true when the loader's protection lets the player use the destination
     */
    boolean mayUseAdjacent(ServerPlayer player, BlockPos pos);

    /**
     * The actor automation-driven growth and removal are attributed to.
     *
     * @param level the level the automated edit happens in
     * @return a server player carrying the {@link #AUTOMATION_PROFILE} identity in that level
     */
    ServerPlayer automationActor(ServerLevel level);

    /**
     * Whether a claim, protection, or logging mod refuses this removal.
     *
     * @param actor the player, or the automation actor, removing the block
     * @param level the level the block is in
     * @param pos the block's position
     * @param state the block's current state
     * @param blockEntity the block's block entity, or null when it has none
     * @return true when the removal must not happen
     */
    boolean vetoesRemoval(
            ServerPlayer actor,
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            @Nullable BlockEntity blockEntity);

    /**
     * Reports a completed removal to loader-native observers.
     *
     * @param actor the player, or the automation actor, that removed the block
     * @param level the level the block was in
     * @param pos the removed block's position
     * @param state the block's state before removal
     * @param blockEntity the block's block entity before removal, or null when it had none
     */
    default void afterRemoval(
            ServerPlayer actor,
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            @Nullable BlockEntity blockEntity) {}
}
