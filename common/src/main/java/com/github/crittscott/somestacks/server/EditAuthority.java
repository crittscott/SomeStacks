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
     * @return the integration display names, empty when there are none
     */
    default List<String> detectedIntegrations() {
        return List.of();
    }

    /**
     * Side-effect-free placement permission, where the loader provides a query API. {@link
     * WorldEdits#mayPlace} asks it as the last part of the placement gate.
     *
     * @param placer the player placing, or the level's automation identity
     * @param level the level to place in
     * @param pos the position the new block would occupy
     * @return true unless the loader's protection query refuses the placement; true by default
     */
    default boolean mayPlace(ServerPlayer placer, ServerLevel level, BlockPos pos) {
        return true;
    }

    /**
     * Places a block, through the loader's placement event where it has one. {@link
     * WorldEdits#placeChecked} has already applied the placement gate, {@link #mayPlace} included.
     *
     * @param placer the player placing, or the level's automation identity
     * @param level the level to place in
     * @param pos the position the new block occupies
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
     * @param player the player depositing into a neighboring block
     * @param pos the destination block's position
     * @return true if the loader's listeners allow the use; false by default
     */
    boolean mayUseAdjacent(ServerPlayer player, BlockPos pos);

    /**
     * The actor automation-driven growth and removal are attributed to.
     *
     * @param level the level the automation acts in
     * @return the automation identity for that level, a server player carrying {@link
     *     #AUTOMATION_PROFILE}
     */
    ServerPlayer automationActor(ServerLevel level);

    /**
     * Whether a claim, protection, or logging mod refuses this removal.
     *
     * @param actor the player removing, or the level's automation identity
     * @param level the level the block is in
     * @param pos the position of the block to remove
     * @param state the block's current state
     * @param blockEntity the block's current block entity, or null if it has none
     * @return true if the removal must not happen
     */
    boolean vetoesRemoval(
            ServerPlayer actor,
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            @Nullable BlockEntity blockEntity);

    /**
     * Reports a completed removal to loader-native observers. Does nothing by default.
     *
     * @param actor the player who removed the block, or the level's automation identity
     * @param level the level the block was in
     * @param pos the position the block was removed from
     * @param state the block's state before removal
     * @param blockEntity the block entity the block had before removal, or null if it had none
     */
    default void afterRemoval(
            ServerPlayer actor,
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            @Nullable BlockEntity blockEntity) {}
}
