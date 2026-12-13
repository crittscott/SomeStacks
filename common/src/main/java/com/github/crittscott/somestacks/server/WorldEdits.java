package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.PlatformServices;
import com.github.crittscott.somestacks.util.ViewRay;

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
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Vanilla world-edit mechanics for player placement, growth, and removal: the one placement gate,
 * world border and spawn protection, entity obstruction, and the actual block placement/removal.
 * The one loader-specific authority — the automation actor, protection callbacks, and loader
 * completion notifications — is delegated to {@link EditAuthority}.
 */
public final class WorldEdits {
    private WorldEdits() {}

    // Consultation suppresses recursive gesture dispatch and runs only on the server thread. The
    // Forge placement guard separately protects snapshot capture, and StackRun's automation edit
    // guard protects automation's structural edits.
    private static boolean consultingAdjacent;

    // Set on the server thread while a loader undoes a placement it tried or that protection
    // vetoed; see isUndoingPlacement.
    private static boolean undoingPlacement;

    /**
     * Vanilla's own gate on a block interaction: world border and spawn protection.
     *
     * @param sp the player interacting
     * @param pos the position interacted with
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
     * every placement; player placement and growth ask it first to refuse before promising
     * anything. A null actor uses the level's automation identity.
     *
     * <p>The item-placement check rather than {@link Player#mayBuild} alone is what an Adventure
     * mode player's {@code CanPlaceOn} item answers to, so a player who may place a stack by
     * gesture may also grow one by depositing that item. Automation holds nothing, so only its
     * build ability counts.
     *
     * @param actor the player placing, or null for the level's automation actor
     * @param level the level the block would be placed in
     * @param pos the position the block would occupy
     * @param placedAgainst the direction from {@code pos} to the block the new one is placed
     *     against
     * @return true when every check allows the placement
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
     * The actor automation-driven growth and removal are attributed to.
     *
     * @param level the level the automated edit happens in
     * @return the loader's automation fake player in {@code level}; never null
     */
    public static ServerPlayer automationActor(ServerLevel level) {
        return PlatformServices.editAuthority().automationActor(level);
    }

    /**
     * Consults destination protection without allowing the consultation to run a gesture. Its one
     * caller is a gesture, which never runs during a consultation, so it is never reentered.
     *
     * @param player the player whose click would deposit
     * @param pos the position of the destination stack
     * @return true when neither vanilla nor the loader's protection forbids using the destination
     */
    // PMD.UnusedAssignment: consultingAdjacent is read by the stack gesture listeners the
    // consultation reaches while it runs, which PMD's flow analysis cannot see.
    @SuppressWarnings("PMD.UnusedAssignment")
    public static boolean mayUseAdjacent(ServerPlayer player, BlockPos pos) {
        if (isProtected(player, pos)) return false;
        consultingAdjacent = true;
        try {
            return PlatformServices.editAuthority().mayUseAdjacent(player, pos);
        } finally {
            consultingAdjacent = false;
        }
    }

    /**
     * Whether {@link #mayUseAdjacent} is consulting destination protection; every gesture entry
     * point refuses while it is, so the probe cannot run a gesture.
     *
     * @return true while a {@link #mayUseAdjacent} consultation is running
     */
    public static boolean isConsultingAdjacent() {
        return consultingAdjacent;
    }

    /**
     * Destination hit reported to protection listeners for an adjacent deposit.
     *
     * @param player the player whose view ray is traced
     * @param pos the position of the destination stack
     * @return where the player's view ray meets the destination's interaction shape, or, when the
     *     ray misses it, a hit at the center of the block that reports the top face; never null
     */
    public static BlockHitResult adjacentHit(ServerPlayer player, BlockPos pos) {
        var level = player.serverLevel();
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
     * Vanilla's placement obstruction test for a block-local collision shape.
     *
     * @param level the level to test in
     * @param pos the position the shape would be placed at
     * @param localShape the collision shape in block-local coordinates
     * @return true when no entity obstructs the shape at {@code pos}
     */
    public static boolean isUnobstructed(ServerLevel level, BlockPos pos, VoxelShape localShape) {
        VoxelShape worldShape = localShape.move(pos.getX(), pos.getY(), pos.getZ());
        return level.isUnobstructed(null, worldShape);
    }

    /**
     * Places {@code state} after {@link #mayPlace} and an obstruction test, through the loader
     * transaction, restoring captured state and block-entity data when protection denies it. {@code
     * finalCollision} is the completed placement's collision shape, since a block-entity stack can
     * start empty and acquire its real shape only with its first deposit. {@code placedAgainst}
     * points from {@code pos} to the block the new one is placed against. A null placer uses the
     * level's automation identity for both placement and its game event.
     *
     * @param placer the player placing, or null for the level's automation actor
     * @param level the level to place the block in
     * @param pos the position the block occupies
     * @param state the block state to place
     * @param placedAgainst the direction from {@code pos} to the block the new one is placed
     *     against
     * @param finalCollision the completed placement's collision shape, block-local
     * @return true when the block was placed; false when a check refused it or the loader denied it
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
        level.gameEvent(
                GameEvent.BLOCK_PLACE, pos, GameEvent.Context.of(editor, level.getBlockState(pos)));
        return true;
    }

    /**
     * Whether the loader's placement event would allow automation to place {@code state} at {@code
     * pos}, for a placement {@link #mayPlace} and the obstruction test have already allowed. See
     * {@link EditAuthority#placementTrial}: on Forge this places the block, posts the placement
     * event, and undoes the placement whatever the answer.
     *
     * @param level the level the block would be placed in
     * @param pos the position the block would occupy, placed against the block below it
     * @param state the block state that would be placed
     * @return true when the loader's placement event allows the placement
     */
    public static boolean automationPlacementTrial(
            ServerLevel level, BlockPos pos, BlockState state) {
        return PlatformServices.editAuthority()
                .placementTrial(automationActor(level), level, pos, state, Direction.DOWN);
    }

    /**
     * Runs a loader's undoing of a placement, one it tried or one protection vetoed, marked so the
     * removal hooks of the undone block can tell. That block never joined a run, held nothing up
     * and stored nothing, so its removal must not settle, publish or collapse the stacks around it,
     * as an ordinary removal does. Call only on the server thread.
     *
     * @param undo restores what the placement replaced
     */
    // PMD.UnusedAssignment: undoingPlacement is read by the removal hooks undo reaches while it
    // runs, which PMD's flow analysis cannot see.
    @SuppressWarnings("PMD.UnusedAssignment")
    public static void undoPlacement(Runnable undo) {
        boolean outer = !undoingPlacement;
        undoingPlacement = true;
        try {
            undo.run();
        } finally {
            if (outer) {
                undoingPlacement = false;
            }
        }
    }

    /**
     * Whether a loader is undoing a placement through {@link #undoPlacement}; a stack block's
     * removal hook skips the run work an ordinary removal causes while it is.
     *
     * @return true while a placement is being undone
     */
    public static boolean isUndoingPlacement() {
        return undoingPlacement;
    }

    /**
     * Removes a stack block on behalf of {@code actor}, preserving that identity through vanilla
     * protection, loader-native removal events, and the emitted game event. A waterlogged block
     * leaves its water behind. A null actor uses the level's automation identity.
     *
     * <p>Vanilla's game-mode break restriction ({@link Player#blockActionRestricted}) applies as it
     * does to breaking by hand, so an Adventure mode player whose main-hand item may not break the
     * block leaves an emptied stack standing; this is the removal counterpart of the {@code
     * CanPlaceOn} rule {@link #mayPlace} applies. Automation acts in Survival mode.
     *
     * @param actor the player removing, or null for the level's automation actor
     * @param level the level to remove the block from
     * @param pos the position of the block to remove
     * @return true when the block was removed; false when protection, the game-mode restriction, or
     *     a loader veto refused it, or the removal itself failed
     */
    public static boolean removeChecked(
            @Nullable ServerPlayer actor, ServerLevel level, BlockPos pos) {
        ServerPlayer editor = actor != null ? actor : automationActor(level);
        if (isProtected(editor, pos)
                || editor.blockActionRestricted(
                        level, pos, editor.gameMode.getGameModeForPlayer())) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (PlatformServices.editAuthority()
                .vetoesRemoval(level, editor, pos, state, blockEntity)) {
            return false;
        }
        if (!level.removeBlock(pos, false)) {
            return false;
        }
        PlatformServices.editAuthority().afterRemoval(level, editor, pos, state, blockEntity);
        level.gameEvent(GameEvent.BLOCK_DESTROY, pos, GameEvent.Context.of(editor, state));
        return true;
    }
}
