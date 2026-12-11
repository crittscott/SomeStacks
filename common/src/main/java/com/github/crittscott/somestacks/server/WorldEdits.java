package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.PlatformServices;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.util.ViewRay;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Vanilla world-edit mechanics for stack placement, growth, and removal: the one placement gate,
 * world border and spawn protection, entity obstruction, actor propagation, and the actual block
 * edit. Automation identity and loader-native claim/logging hooks are delegated to {@link
 * EditAuthority}.
 */
public final class WorldEdits {
    // Consultation suppresses recursive gesture dispatch. The loader's placing guard protects
    // snapshot capture; StackRun's automation edit guard separately protects transaction commits
    // and structural mutation.
    private static boolean consultingAdjacent;

    private WorldEdits() {}

    /**
     * Vanilla's own gate on a block interaction: world border and spawn protection.
     *
     * @param sp the player, or automation actor, interacting with the block
     * @param pos the position of the block
     * @return true when vanilla forbids {@code sp} to interact at {@code pos}
     */
    public static boolean isProtected(ServerPlayer sp, BlockPos pos) {
        return !sp.level().mayInteract(sp, pos);
    }

    /** Resolves player-attributed edits or the level's automation identity in one place. */
    private static ServerPlayer actor(ServerLevel level, @Nullable ServerPlayer actor) {
        return actor != null ? actor : PlatformServices.editAuthority().automationActor(level);
    }

    /**
     * The one gate on putting a block at {@code pos}, without side effects: build height,
     * replaceability, vanilla's item-placement check ({@link ServerPlayer#mayUseItemAt}) for the
     * actor's main-hand item against the block at {@code pos.relative(placedAgainst)}, world border
     * and spawn protection, and the loader's protection queries. {@link #placeChecked} applies it
     * to every placement; player placement and growth simulation ask it first, so they refuse
     * before promising anything. A null actor uses the level's automation identity.
     *
     * <p>The item-placement check rather than {@code mayBuild} alone is what an Adventure mode
     * player's {@code can_place_on} item answers to, so a player who may place a stack by gesture
     * may also grow one by depositing that item. Automation holds nothing, so only its build
     * ability counts. Spawn protection exempts operators, so the answer depends on the actor.
     *
     * @param source the player the placement is attributed to, or null for automation
     * @param level the level the block would be placed in
     * @param pos the position the block would be placed at
     * @param placedAgainst the direction from {@code pos} to the block the new one is placed
     *     against
     * @return whether every part of the gate allows the placement
     */
    public static boolean mayPlace(
            @Nullable ServerPlayer source,
            ServerLevel level,
            BlockPos pos,
            Direction placedAgainst) {
        ServerPlayer actor = actor(level, source);
        return !level.isOutsideBuildHeight(pos)
                && level.getBlockState(pos).canBeReplaced()
                && actor.mayUseItemAt(pos, placedAgainst.getOpposite(), actor.getMainHandItem())
                && !isProtected(actor, pos)
                && PlatformServices.editAuthority().mayPlace(actor, level, pos);
    }

    /**
     * Consults destination protection without allowing the consultation to execute gestures.
     * Gestures refuse while a consultation is running, so the consultation cannot reenter itself.
     *
     * @param player the player whose neighboring click would edit the destination
     * @param pos the destination stack's position, in the player's level
     * @return true when vanilla protection and the loader's authority both allow the edit
     */
    // PMD.UnusedAssignment: consultingAdjacent is read by the stack gesture listeners the
    // consultation reaches while it runs, which PMD's flow analysis cannot see.
    @SuppressWarnings("PMD.UnusedAssignment")
    public static boolean mayUseAdjacent(ServerPlayer player, BlockPos pos) {
        if (isProtected(player, pos)) {
            return false;
        }
        consultingAdjacent = true;
        try {
            return PlatformServices.editAuthority().mayUseAdjacent(player, pos);
        } finally {
            consultingAdjacent = false;
        }
    }

    /**
     * Whether a {@link #mayUseAdjacent} consultation of other listeners is running. The flag is
     * server-wide; consultations run on the server thread. Every gesture entry point refuses while
     * it is set, so a consulted listener cannot start a gesture.
     *
     * @return whether a consultation is running
     */
    public static boolean isConsultingAdjacent() {
        return consultingAdjacent;
    }

    /**
     * Destination hit used by loader protection listeners for a neighboring deposit.
     *
     * @param player the player making the neighboring deposit
     * @param pos the position of the destination stack
     * @return where the player's view ray meets the destination's interaction shape, or a hit on
     *     the top face at the block's center when the ray misses it
     */
    public static BlockHitResult adjacentHit(ServerPlayer player, BlockPos pos) {
        var level = player.level();
        var ray = ViewRay.of(player);
        BlockHitResult hit =
                level.getBlockState(pos)
                        .getInteractionShape(level, pos)
                        .clip(ray.eye(), ray.end(), pos);
        return hit != null
                ? hit
                : new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
    }

    /**
     * The actor automation-driven growth and removal are attributed to.
     *
     * @param level the level the automated edit happens in
     * @return the loader's fake player for automation in {@code level}
     */
    public static ServerPlayer automationActor(ServerLevel level) {
        return PlatformServices.editAuthority().automationActor(level);
    }

    /**
     * Vanilla's placement obstruction test for a block-local collision shape.
     *
     * @param level the level to test in
     * @param pos the block position the shape is relative to
     * @param localShape the collision shape in block-local coordinates
     * @return whether the shape is empty or no entity obstructs it at {@code pos}
     */
    public static boolean isUnobstructed(ServerLevel level, BlockPos pos, VoxelShape localShape) {
        return localShape.isEmpty()
                || level.isUnobstructed(null, localShape.move(pos.getX(), pos.getY(), pos.getZ()));
    }

    /**
     * Places {@code state} at {@code pos} after {@link #mayPlace} and an obstruction test. Loader
     * placement transactions defer publication until protection accepts the edit, restoring
     * captured state and block-entity data on denial. {@code finalCollision} is the completed
     * placement's collision shape, since a block-entity stack can start empty and acquire its real
     * shape only with its first deposit. A null placer uses the level's automation identity.
     *
     * @param source the player the placement is attributed to, or null for automation
     * @param level the level to place the block in
     * @param pos the position to place the block at
     * @param state the block state to place
     * @param placedAgainst the direction from {@code pos} to the block the new one is placed
     *     against
     * @param finalCollision the completed placement's collision shape, block-local
     * @return whether the block was placed; false when the gate, an obstruction, or the loader
     *     refused it
     */
    public static boolean placeChecked(
            @Nullable ServerPlayer source,
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            Direction placedAgainst,
            VoxelShape finalCollision) {
        ServerPlayer placer = actor(level, source);
        if (!mayPlace(placer, level, pos, placedAgainst)
                || !isUnobstructed(level, pos, finalCollision)) {
            return false;
        }
        // The loader takes the clicked face, as mayUseItemAt in mayPlace does.
        Direction clickedFace = placedAgainst.getOpposite();
        if (!PlatformServices.editAuthority().place(placer, level, pos, state, clickedFace)) {
            return false;
        }
        completePlacement(placer, level, pos);
        return true;
    }

    /**
     * Finishes loader-accepted placement with the actor callback and one placement game event.
     * NeoForge's deferred automation growth calls it once a transfer commit publishes the block.
     *
     * @param placer the player, or automation actor, the placement is attributed to
     * @param level the level the block was placed in
     * @param pos the position of the placed block
     */
    public static void completePlacement(ServerPlayer placer, ServerLevel level, BlockPos pos) {
        BlockState placedState = level.getBlockState(pos);
        placedState
                .getBlock()
                .setPlacedBy(level, pos, placedState, placer, placer.getMainHandItem());
        level.gameEvent(GameEvent.BLOCK_PLACE, pos, GameEvent.Context.of(placer, placedState));
    }

    /**
     * Removes a stack block on behalf of a player or automation, preserving that identity through
     * vanilla protection, loader-native removal events, and the emitted game event.
     *
     * <p>Vanilla's game-mode break restriction ({@link ServerPlayer#blockActionRestricted}) applies
     * as it does to breaking by hand, so an Adventure mode player whose main-hand item may not
     * break the block leaves an emptied stack standing; this is the removal counterpart of the
     * item-placement check {@link #mayPlace} applies. Automation acts in Survival mode.
     *
     * <p>A block that still holds set-aside recovery entries ({@link
     * com.github.crittscott.somestacks.util.StackItemStorage#hasRetainedItems}) is never removed,
     * so those entries survive until their item returns.
     *
     * @param source the player removing the block, or null for automation
     * @param level the level holding the block
     * @param pos the block's position
     * @return true when the block was removed; false when protection, a restriction, retained
     *     recovery data, a loader veto, or the level refused the removal
     */
    public static boolean removeChecked(
            @Nullable ServerPlayer source, ServerLevel level, BlockPos pos) {
        ServerPlayer actor = actor(level, source);
        if (isProtected(actor, pos)
                || actor.blockActionRestricted(level, pos, actor.gameMode.getGameModeForPlayer())) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity instanceof StackBlockEntity stack && stack.getItems().hasRetainedItems()) {
            return false;
        }
        if (PlatformServices.editAuthority().vetoesRemoval(actor, level, pos, state, blockEntity)) {
            return false;
        }
        // An emptied stack vanishes without break effects. Level.destroyBlock would also play the
        // break particles and sound, so the removal and its BLOCK_DESTROY game event are made
        // separately.
        if (!level.removeBlock(pos, false)) {
            return false;
        }
        PlatformServices.editAuthority().afterRemoval(actor, level, pos, state, blockEntity);
        level.gameEvent(GameEvent.BLOCK_DESTROY, pos, GameEvent.Context.of(actor, state));
        return true;
    }
}
