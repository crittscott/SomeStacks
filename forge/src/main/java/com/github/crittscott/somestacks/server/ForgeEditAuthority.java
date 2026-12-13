package com.github.crittscott.somestacks.server;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

/**
 * Forge's {@link EditAuthority}: a fake player with the shared {@link
 * EditAuthority#AUTOMATION_PROFILE} stands in for automation, and claim, protection, and logging
 * mods are given the chance to veto through the ordinary Forge placement and break events.
 */
public final class ForgeEditAuthority implements EditAuthority {
    @Override
    public boolean mayUseAdjacent(ServerPlayer player, BlockPos pos) {
        // Forge has no general permission-query event, so this deliberately probes destination
        // protection with RightClickBlock. The WorldEdits guard suppresses our own gestures;
        // foreign listeners still receive the event and may perform gameplay actions.
        PlayerInteractEvent.RightClickBlock event =
                ForgeHooks.onRightClickBlock(
                        player,
                        InteractionHand.MAIN_HAND,
                        pos,
                        WorldEdits.adjacentHit(player, pos));
        return !event.isCanceled()
                && event.getUseBlock() != Event.Result.DENY
                && event.getUseItem() != Event.Result.DENY;
    }

    @Override
    public ServerPlayer automationActor(ServerLevel level) {
        return FakePlayerFactory.get(level, AUTOMATION_PROFILE);
    }

    private boolean placing;

    /**
     * Places under Forge's snapshot capture, the way Forge's own item placement does, rather than
     * with the shorter snapshot, {@code setBlock}, place event, restore-on-veto pattern. Outside
     * capture, {@code setBlock} runs the new block's {@code onPlace} and notifies neighbors before
     * the event can veto: a Storage stack would inherit permanence and schedule settlement, and
     * neighbors would react to a block that is then rolled back. Under capture those side effects
     * are held back, so they run here only after the event allows the placement. Any captured
     * snapshots beyond the first are reported through the multi-place event, as Forge's item
     * placement reports them.
     */
    @Override
    public boolean place(
            ServerPlayer placer,
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            Direction placedAgainst) {
        return capturedPlacement(placer, level, pos, state, placedAgainst, true);
    }

    /**
     * Forge offers claim mods no question to answer but the placement event, so the trial is a real
     * captured placement whose event is posted and which is then undone whether the event allowed
     * it or not. Like a vetoed {@link #place}, it never runs the new block's {@code onPlace} or
     * notifies neighbors; listeners do see a placement event for it.
     */
    @Override
    public boolean placementTrial(
            ServerPlayer placer,
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            Direction placedAgainst) {
        return capturedPlacement(placer, level, pos, state, placedAgainst, false);
    }

    /**
     * Places {@code state} under snapshot capture and posts the placement event. When the event
     * allows it and {@code keep} is set, the held-back placement side effects run; otherwise every
     * captured snapshot is restored.
     *
     * @return whether the placement was made and the event allowed it
     */
    // PMD.UnusedAssignment: placing is a reentrancy guard; a nested place call reads it while this
    // one runs, which PMD's flow analysis cannot see.
    @SuppressWarnings("PMD.UnusedAssignment")
    private boolean capturedPlacement(
            ServerPlayer placer,
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            Direction placedAgainst,
            boolean keep) {
        if (placing || level.captureBlockSnapshots || level.restoringBlockSnapshots) {
            return false;
        }
        placing = true;
        int firstSnapshot = level.capturedBlockSnapshots.size();
        var snapshots = new ArrayList<BlockSnapshot>();
        try {
            boolean placed;
            level.captureBlockSnapshots = true;
            try {
                placed = level.setBlock(pos, state, Block.UPDATE_ALL);
            } finally {
                level.captureBlockSnapshots = false;
                snapshots.addAll(
                        level.capturedBlockSnapshots.subList(
                                firstSnapshot, level.capturedBlockSnapshots.size()));
                level.capturedBlockSnapshots
                        .subList(firstSnapshot, level.capturedBlockSnapshots.size())
                        .clear();
            }
            boolean allowed =
                    placed
                            && !snapshots.isEmpty()
                            && !(snapshots.size() == 1
                                    ? ForgeEventFactory.onBlockPlace(
                                            placer, snapshots.get(0), placedAgainst)
                                    : ForgeEventFactory.onMultiBlockPlace(
                                            placer, snapshots, placedAgainst));
            if (!allowed || !keep) {
                WorldEdits.undoPlacement(() -> restore(level, snapshots));
                return allowed;
            }
            for (BlockSnapshot snapshot : snapshots) {
                BlockState previous = snapshot.getReplacedBlock();
                BlockState current = level.getBlockState(snapshot.getPos());
                current.onPlace(level, snapshot.getPos(), previous, false);
                level.markAndNotifyBlock(
                        snapshot.getPos(),
                        level.getChunkAt(snapshot.getPos()),
                        previous,
                        current,
                        snapshot.getFlag(),
                        Block.UPDATE_LIMIT);
            }
            return true;
        } finally {
            placing = false;
        }
    }

    /** Restores captured snapshots newest first, capturing nothing the restoration itself does. */
    private static void restore(ServerLevel level, List<BlockSnapshot> snapshots) {
        level.restoringBlockSnapshots = true;
        level.captureBlockSnapshots = true;
        int rollbackStart = level.capturedBlockSnapshots.size();
        try {
            for (int i = snapshots.size() - 1; i >= 0; i--) {
                snapshots.get(i).restore(true, false);
            }
        } finally {
            level.captureBlockSnapshots = false;
            level.capturedBlockSnapshots
                    .subList(rollbackStart, level.capturedBlockSnapshots.size())
                    .clear();
            level.restoringBlockSnapshots = false;
        }
    }

    @Override
    public boolean vetoesRemoval(
            ServerLevel level,
            ServerPlayer actor,
            BlockPos pos,
            BlockState state,
            @Nullable BlockEntity blockEntity) {
        BlockEvent.BreakEvent evt = new BlockEvent.BreakEvent(level, pos, state, actor);
        return MinecraftForge.EVENT_BUS.post(evt);
    }
}
