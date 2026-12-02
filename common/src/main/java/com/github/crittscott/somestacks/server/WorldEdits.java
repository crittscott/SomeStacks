package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.PlatformServices;
import com.github.crittscott.somestacks.util.ViewRays;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Vanilla world-edit mechanics for stack placement, growth, and removal: the one placement gate,
 * world border and spawn protection, entity obstruction, actor propagation, and the actual block
 * edit. Automation identity and loader-native claim/logging hooks are delegated to {@link
 * EditAuthority}.
 */
public final class WorldEdits {
    private static final ThreadLocal<Boolean> consultingAdjacent =
            ThreadLocal.withInitial(() -> false);

    private WorldEdits() {}

    /**
     * Vanilla's own gate on a block interaction: world border and spawn protection.
     *
     * @param sp the player who would interact
     * @param pos the position of the interaction
     * @return true when vanilla forbids the player to interact at {@code pos}
     */
    public static boolean isProtected(ServerPlayer sp, BlockPos pos) {
        return !sp.serverLevel().mayInteract(sp, pos);
    }

    /**
     * The one gate on putting a block at {@code pos}, without side effects: build height,
     * replaceability, vanilla's item-placement check ({@link Player#mayUseItemAt}) for the actor's
     * main-hand item against the block at {@code pos.relative(placedAgainst)}, world border and
     * spawn protection, and the loader's protection queries. {@link #placeChecked} applies it to
     * every placement; player placement and growth simulation ask it first, so they refuse before
     * promising anything. A null actor uses the level's automation identity.
     *
     * <p>The item-placement check rather than {@link Player#mayBuild} alone is what an Adventure
     * mode player's {@code can_place_on} item answers to, so a player who may place a stack by
     * gesture may also grow one by depositing that item. Automation holds nothing, so only its
     * build ability counts. Spawn protection exempts operators, so the answer depends on the actor.
     *
     * @param actor the player the placement is attributed to, or null for the level's automation
     *     identity
     * @param level the level the block would be placed in
     * @param pos the position the block would occupy
     * @param placedAgainst the direction from {@code pos} to the block the new one is placed
     *     against
     * @return whether the placement passes every part of the gate
     */
    public static boolean mayPlace(
            @Nullable ServerPlayer actor,
            ServerLevel level,
            BlockPos pos,
            Direction placedAgainst) {
        ServerPlayer editor = actor != null ? actor : automationActor(level);
        return !level.isOutsideBuildHeight(pos)
                && level.getBlockState(pos).canBeReplaced()
                && editor.mayUseItemAt(pos, placedAgainst.getOpposite(), editor.getMainHandItem())
                && !isProtected(editor, pos)
                && PlatformServices.editAuthority().mayPlace(editor, level, pos);
    }

    /**
     * Consults destination protection without allowing the consultation to execute gestures.
     * Refuses at once while a consultation is already in progress on this thread.
     *
     * @param player the player whose neighboring click would edit the destination
     * @param pos the destination stack's position
     * @return whether vanilla and the loader's protection allow the edit
     */
    public static boolean mayUseAdjacent(ServerPlayer player, BlockPos pos) {
        if (isConsultingAdjacent() || isProtected(player, pos)) {
            return false;
        }
        consultingAdjacent.set(true);
        try {
            return PlatformServices.editAuthority().mayUseAdjacent(player, pos);
        } finally {
            consultingAdjacent.remove();
        }
    }

    /**
     * Whether this thread is inside {@link #mayUseAdjacent}'s consultation of other listeners.
     * Every gesture entry point refuses while it is set, so a consulted listener cannot start a
     * gesture.
     *
     * @return true while this thread is consulting
     */
    public static boolean isConsultingAdjacent() {
        return consultingAdjacent.get();
    }

    /**
     * Destination hit used by loader protection listeners for a neighboring deposit: where the
     * player's view ray meets the block's interaction shape at {@code pos}, or a hit at the block's
     * center reporting its top face when the ray misses it.
     *
     * @param player the player making the deposit
     * @param pos the destination block's position
     * @return the hit on the destination block, never null
     */
    public static BlockHitResult adjacentHit(ServerPlayer player, BlockPos pos) {
        var level = player.serverLevel();
        var ray = ViewRays.of(player);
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
     * @return the automation actor the loader supplies for that level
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
     * @return true when the shape is empty or no entity obstructs it
     */
    public static boolean isUnobstructed(ServerLevel level, BlockPos pos, VoxelShape localShape) {
        return localShape.isEmpty()
                || level.isUnobstructed(null, localShape.move(pos.getX(), pos.getY(), pos.getZ()));
    }

    /**
     * {@link #placeChecked(ServerPlayer, ServerLevel, BlockPos, BlockState, Direction, VoxelShape)}
     * using {@code state}'s own collision shape.
     *
     * @param placer the player the placement is attributed to
     * @param level the level to place the block in
     * @param pos the position to place the block at
     * @param state the block state to place
     * @param placedAgainst the direction from {@code pos} to the block the new one is placed
     *     against
     * @return whether the block was placed
     */
    public static boolean placeChecked(
            ServerPlayer placer,
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            Direction placedAgainst) {
        VoxelShape collision = state.getCollisionShape(level, pos, CollisionContext.empty());
        return placeChecked(placer, level, pos, state, placedAgainst, collision);
    }

    /**
     * Places {@code state} at {@code pos} after {@link #mayPlace} and an obstruction test. On Forge
     * and NeoForge, the placement event's transaction defers publication until protection accepts
     * the edit, restoring captured state and block-entity data on denial. {@code finalCollision} is
     * the completed placement's collision shape, since a block-entity stack can start empty and
     * acquire its real shape only with its first deposit. A null placer uses the level's automation
     * identity.
     *
     * @param placer the player the placement is attributed to, or null for the level's automation
     *     identity
     * @param level the level to place the block in
     * @param pos the position to place the block at
     * @param state the block state to place
     * @param placedAgainst the direction from {@code pos} to the block the new one is placed
     *     against
     * @param finalCollision the completed placement's block-local collision shape, used for the
     *     obstruction test
     * @return whether the block was placed
     */
    public static boolean placeChecked(
            @Nullable ServerPlayer placer,
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            Direction placedAgainst,
            VoxelShape finalCollision) {
        ServerPlayer editor = placer != null ? placer : automationActor(level);
        if (!mayPlace(editor, level, pos, placedAgainst)
                || !isUnobstructed(level, pos, finalCollision)) {
            return false;
        }
        if (!PlatformServices.editAuthority().place(editor, level, pos, state, placedAgainst)) {
            return false;
        }
        BlockState placedState = level.getBlockState(pos);
        placedState
                .getBlock()
                .setPlacedBy(level, pos, placedState, editor, editor.getMainHandItem());
        level.gameEvent(GameEvent.BLOCK_PLACE, pos, GameEvent.Context.of(editor, placedState));
        return true;
    }

    /**
     * Removes a stack block on behalf of {@code actor}, preserving that identity through vanilla
     * protection, loader-native removal events, and the emitted game event. A null actor uses the
     * level's automation identity. Refuses a stack that still holds set-aside saved items.
     *
     * @param actor the player the removal is attributed to, or null for the level's automation
     *     identity
     * @param level the level to remove the block from
     * @param pos the position of the block to remove
     * @return whether the block was removed
     */
    public static boolean removeChecked(
            @Nullable ServerPlayer actor, ServerLevel level, BlockPos pos) {
        if (actor == null) {
            actor = automationActor(level);
        }
        if (isProtected(actor, pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (PlatformServices.editAuthority().vetoesRemoval(actor, level, pos, state, blockEntity)) {
            return false;
        }
        if (!level.removeBlock(pos, false)) {
            return false;
        }
        PlatformServices.editAuthority().afterRemoval(actor, level, pos, state, blockEntity);
        level.gameEvent(GameEvent.BLOCK_DESTROY, pos, GameEvent.Context.of(actor, state));
        return true;
    }
}
