package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StackBlock;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.block.StackRun;
import com.github.crittscott.somestacks.block.StoragePile;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.ItemOps;
import com.github.crittscott.somestacks.util.QuarterTurns;
import com.github.crittscott.somestacks.util.StackGesture;
import com.github.crittscott.somestacks.util.ViewRay;

import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.ToIntFunction;

/**
 * Applies stack gestures carried by the vanilla right-click interaction: one deposit, one
 * extraction, and one placement path for every stack type, the sounds they play, and the pacing of
 * rotation sounds. Rotations and permanence toggles change the block in place, so a player who may
 * not build (Adventure mode) cannot make them, as vanilla refuses such players' in-place block
 * changes; deposits and extractions stay open to them, as a vanilla container's would.
 */
public final class StackInteractions {
    private static final float ROTATION_PITCH_BASE = 0.9f;
    private static final float ROTATION_PITCH_SPREAD = 0.2f;

    /** Minimum ticks between one player's rotation sounds; rotations themselves are not paced. */
    private static final long ROTATION_SOUND_INTERVAL_TICKS = 4L;

    /** Volume of every stack action sound. */
    private static final float SOUND_VOLUME = 0.5f;

    /** Game tick of each player's last rotation sound, on the server clock. */
    private static final Map<UUID, Long> lastRotationSoundTick = new HashMap<>();

    private StackInteractions() {}

    /**
     * What a loader whose server right-click event can deny the held item's use-first hook does
     * with a click; see {@link #routeUseFirstClick}.
     */
    public enum UseFirstRouting {
        /** A gesture claimed the click: cancel it and deny both block and item use. */
        HANDLED,
        /** The stack block's own use applies a gesture: deny only the held item's use. */
        DENY_ITEM_ONLY,
        /** The click is left to vanilla and other listeners unchanged. */
        PASS
    }

    /**
     * Interprets a click on an existing stack: permanence toggle, deposit into it or placement
     * against it, or extraction. A top-face deposit the clicked stack cannot take goes to the
     * Singles or Bar Stack already standing above it, which the view ray reached through an empty
     * cell, or else places a new block there. Recognized gestures consume the click even when
     * refused; a player who may not build leaves permanence unchanged.
     */
    // Runs from StackBlock's use methods at pos, so pos holds a stack block entity.
    @SuppressWarnings("NullAway")
    private static boolean applyExistingStack(
            ServerPlayer player,
            BlockPos pos,
            BlockType type,
            Direction face,
            ViewRay ray,
            ItemStack held,
            ServerGestureState.State gesture) {
        StackGesture intent =
                StackGesture.classify(
                        type,
                        gesture.mode(),
                        gesture.modifierDown(),
                        player.isShiftKeyDown(),
                        held,
                        true,
                        InteractionHand.MAIN_HAND);
        if (intent == StackGesture.TOGGLE_PERMANENT) {
            togglePermanent(player, pos);
            return true;
        }

        if (intent == StackGesture.DEPOSIT) {
            if (face != Direction.UP
                    || ((StackBlockEntity) player.level().getBlockEntity(pos))
                            .acceptsDepositAlong(ray)) {
                deposit(player, pos, type, ray);
            } else {
                BlockPos destination = pos.relative(face);
                if (!depositIntoShapedNeighbor(player, destination, ray)) {
                    placeAndDeposit(player, gesture.mode().toBlockType(), destination, face, ray);
                }
            }
            return true;
        }

        if (intent == StackGesture.EXTRACT) {
            extract(player, pos, type, ray);
            return true;
        }

        return false;
    }

    /**
     * Claims the player's next rotation sound: true at most once per {@link
     * #ROTATION_SOUND_INTERVAL_TICKS}.
     *
     * @param player the player whose rotation would play a sound
     * @return true when the sound may play now, which starts a new interval; false while the
     *     player's previous interval is still running
     */
    private static boolean claimRotationSound(ServerPlayer player) {
        UUID id = player.getUUID();
        long tick = player.level().getGameTime();
        Long last = lastRotationSoundTick.get(id);
        if (last != null && tick - last < ROTATION_SOUND_INTERVAL_TICKS) {
            return false;
        }
        lastRotationSoundTick.put(id, tick);
        return true;
    }

    /**
     * Whether a gesture claims this block click, by the rule the client claims it with ({@link
     * StackGesture#claimsBlockClick}) applied to the player's reported gesture state and real shift
     * state.
     */
    private static boolean claimsBlockClick(
            ServerPlayer player, InteractionHand hand, BlockPos pos) {
        ServerGestureState.State gesture = ServerGestureState.get(player);
        return StackGesture.claimsBlockClick(
                BlockType.of(player.level().getBlockState(pos).getBlock()),
                gesture.mode(),
                gesture.modifierDown(),
                player.isShiftKeyDown(),
                player.getMainHandItem(),
                hand);
    }

    /**
     * Forgets a player's rotation sound pacing when that player disconnects.
     *
     * @param playerId the UUID of the player who disconnected
     */
    public static void clearRotationSoundPacing(UUID playerId) {
        lastRotationSoundTick.remove(playerId);
    }

    /**
     * Deposits the main-hand item into the stack at {@code pos}; a Storage pile that took nothing
     * because it reached the height limit says so. The callers' gesture classification has checked
     * the hand is not empty.
     */
    // Every caller passes the position of an existing stack block on the server, where a Storage
    // Stack's pile resolves.
    @SuppressWarnings("NullAway")
    private static void deposit(ServerPlayer player, BlockPos pos, BlockType type, ViewRay ray) {
        Level level = player.level();
        ItemStack held = player.getMainHandItem();
        if (ServerConfig.refusesDeposit(held, player)) {
            return;
        }

        StackBlockEntity stack = (StackBlockEntity) level.getBlockEntity(pos);
        if (depositFromHeld(player, hand -> stack.depositFromHand(ray, hand, player)) > 0) {
            playSound(level, pos, type.depositSound());
            emitBlockChange(player, pos, level.getBlockState(pos));
        } else if (stack instanceof StorageStackBE storage
                && type.admits(held)
                && !storage.pile().isBelowMaximumHeight()) {
            notifyMaximumHeight(player);
        }
    }

    /**
     * Runs {@code deposit} on the main-hand stack, which it shrinks by what it takes. A player
     * whose items are not consumed deposits from a copy, so the hand stays whole; any other
     * player's own stack is used and, when the deposit took anything, set back into the hand.
     *
     * @return how many items the deposit took
     */
    private static int depositFromHeld(ServerPlayer player, ToIntFunction<ItemStack> deposit) {
        boolean infinite = player.hasInfiniteMaterials();
        ItemStack held = player.getMainHandItem();
        ItemStack handStack = infinite ? held.copy() : held;
        int moved = deposit.applyAsInt(handStack);
        if (moved > 0 && !infinite) {
            player.setItemInHand(InteractionHand.MAIN_HAND, handStack);
        }
        return moved;
    }

    /**
     * Deposits into the Singles or Bar Stack at {@code destination}, a block next to the clicked
     * one, once that position's protection allows it. A Singles or Bar Stack's outline is only its
     * occupied cells, so a view ray through an empty cell lands on the block behind it, and the
     * deposit belongs to the stack the ray passed through.
     *
     * @return true when {@code destination} holds a Singles or Bar Stack, which consumes the click
     *     whether or not its protection allowed the deposit; false when it holds neither
     */
    private static boolean depositIntoShapedNeighbor(
            ServerPlayer player, BlockPos destination, ViewRay ray) {
        BlockType type = BlockType.of(player.level().getBlockState(destination).getBlock());
        if (type != BlockType.SINGLES_STACK && type != BlockType.BAR_STACK) {
            return false;
        }
        if (WorldEdits.mayUseAdjacent(player, destination)) {
            deposit(player, destination, type, ray);
        }
        return true;
    }

    private static void emitBlockChange(ServerPlayer player, BlockPos pos, BlockState state) {
        player.level().gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, state));
    }

    /** Emits one sensor-visible event for one successful player mutation inside a stack block. */
    private static void emitSurvivingBlockChange(
            ServerPlayer player, BlockPos pos, BlockEntity edited) {
        Level level = player.level();
        // Identity tells whether the same live block entity is still in place, not merely an equal
        // one.
        @SuppressWarnings("ReferenceEquality")
        boolean surviving = level.getBlockEntity(pos) == edited;
        if (surviving) {
            emitBlockChange(player, pos, level.getBlockState(pos));
        }
    }

    /** Takes the targeted contents into the main hand, when it can hold them. */
    // Runs from applyExistingStack, whose pos holds a stack block entity.
    @SuppressWarnings("NullAway")
    private static void extract(ServerPlayer player, BlockPos pos, BlockType type, ViewRay ray) {
        Level level = player.level();
        StackBlockEntity stack = (StackBlockEntity) level.getBlockEntity(pos);
        int index = stack.extractionTarget(ray);
        if (index < 0) {
            return;
        }
        ItemStack taken = stack.extractIntoHand(index, player.getMainHandItem(), player);
        if (!taken.isEmpty()) {
            playSound(level, pos, type.extractSound());
            ItemOps.giveToPlayerOrDrop(player, InteractionHand.MAIN_HAND, taken);
            emitSurvivingBlockChange(player, pos, stack);
        }
    }

    /**
     * Applies a modified click on a non-stack block to the adjacent position: a deposit into an
     * existing Singles or Bar Stack there once that position's protection allows it, or else a new
     * block of the selected type where vanilla would place a block for this click. Returns true
     * when the click is consumed, including a deposit the destination's own interaction checks
     * refused.
     */
    private static boolean handleAdjacentClick(ServerPlayer player, BlockHitResult hit) {
        Level level = player.level();
        BlockPos clickedPos = hit.getBlockPos();
        if (BlockType.of(level.getBlockState(clickedPos).getBlock()) != null) {
            return false;
        }

        ServerGestureState.State gesture = ServerGestureState.get(player);
        ItemStack held = player.getMainHandItem();
        if (StackGesture.classify(
                        null,
                        gesture.mode(),
                        gesture.modifierDown(),
                        player.isShiftKeyDown(),
                        held,
                        true,
                        InteractionHand.MAIN_HAND)
                != StackGesture.DEPOSIT) {
            return false;
        }

        ViewRay ray = ViewRay.through(player, hit.getLocation());
        if (depositIntoShapedNeighbor(player, clickedPos.relative(hit.getDirection()), ray)) {
            return true;
        }

        BlockPlaceContext context =
                new BlockPlaceContext(player, InteractionHand.MAIN_HAND, held, hit);
        if (context.canPlace()) {
            placeAndDeposit(
                    player,
                    gesture.mode().toBlockType(),
                    context.getClickedPos(),
                    hit.getDirection(),
                    ray);
        }
        return true;
    }

    /**
     * Handles a vanilla use call on an existing stack block. Returns true when the click is a
     * recognized gesture, which consumes it even when the action is refused. Vanilla has already
     * refused the call for a spectator and outside world border and spawn protection before the
     * block's use methods run.
     *
     * @param player the clicking player
     * @param hand the hand the click used; only the main hand is handled
     * @param hit the clicked stack block, face, and hit location
     * @param clickedType the clicked stack block's type
     * @return true when the click is a recognized gesture and is consumed; false otherwise
     */
    public static boolean handleExistingStack(
            ServerPlayer player, InteractionHand hand, BlockHitResult hit, BlockType clickedType) {
        if (WorldEdits.isConsultingAdjacent() || hand != InteractionHand.MAIN_HAND) {
            return false;
        }

        ServerGestureState.State gesture = ServerGestureState.get(player);
        ViewRay ray = ViewRay.through(player, hit.getLocation());
        ItemStack held = player.getMainHandItem();
        return applyExistingStack(
                player, hit.getBlockPos(), clickedType, hit.getDirection(), ray, held, gesture);
    }

    /**
     * Applies a sneaking gesture to the clicked stack: a torch rotation, or a modified empty-hand
     * permanence toggle, classified with the player's reported gesture state. A rotation is an
     * in-place build edit, so a player who may not build (Adventure mode) is refused and the click
     * goes on to vanilla, which also refuses that player's torch placement. A permanence toggle
     * consumes the click whether or not the player may build, as it does from the block's own use,
     * since the main hand holds nothing to hand back. Returns true when the click is consumed.
     */
    private static boolean handleSneakingGesture(ServerPlayer player, BlockHitResult hit) {
        if (!player.isShiftKeyDown()) {
            return false;
        }

        BlockPos pos = hit.getBlockPos();
        BlockType type = BlockType.of(player.level().getBlockState(pos).getBlock());
        if (type == null) {
            return false;
        }

        ServerGestureState.State gesture = ServerGestureState.get(player);
        StackGesture intent =
                StackGesture.classify(
                        type,
                        gesture.mode(),
                        gesture.modifierDown(),
                        true,
                        player.getMainHandItem(),
                        true,
                        InteractionHand.MAIN_HAND);
        return switch (intent) {
            case TOGGLE_PERMANENT -> {
                togglePermanent(player, pos);
                yield true;
            }
            case ROTATE_BLOCK, ROTATE_ITEM -> {
                if (!player.mayBuild()) {
                    yield false;
                }
                if (intent == StackGesture.ROTATE_BLOCK) {
                    rotateBlock(player, pos, type);
                } else {
                    rotateItem(player, pos, ViewRay.through(player, hit.getLocation()));
                }
                yield true;
            }
            default -> false;
        };
    }

    /**
     * Handles a loader-native server right-click that vanilla never routes to a stack block's use
     * methods: a sneaking gesture on a stack (a torch rotation, or a permanence toggle with an
     * empty main hand), which vanilla sends to the held item instead whenever either hand holds
     * something, or a modified click on a neighboring block when the selected stack belongs in the
     * adjacent position. The sneaking gesture is tried first. The loader events fire before
     * vanilla's own spectator gate, so it and world border and spawn protection are checked here. A
     * click an earlier listener denied applies nothing; {@link #routeUseFirstClick} decides whether
     * such a click is still claimed.
     *
     * @param player the clicking player
     * @param hand the hand the click used; only the main hand is handled
     * @param hit the clicked block, face, and location
     * @param blockAllowed whether earlier listeners allowed using the clicked block; false refuses
     * @param itemAllowed whether earlier listeners allowed using the held item; false refuses
     * @return true when a gesture claimed the click, which is then consumed; false when it is left
     *     to vanilla or was refused
     */
    public static boolean handleUnroutedClick(
            ServerPlayer player,
            InteractionHand hand,
            BlockHitResult hit,
            boolean blockAllowed,
            boolean itemAllowed) {
        if (WorldEdits.isConsultingAdjacent()
                || hand != InteractionHand.MAIN_HAND
                || !blockAllowed
                || !itemAllowed
                || player.isSpectator()
                || WorldEdits.isProtected(player, hit.getBlockPos())) {
            return false;
        }
        return handleSneakingGesture(player, hit) || handleAdjacentClick(player, hit);
    }

    /**
     * Whether a click at {@code pos} is a stack gesture, by the rule the client claims it with
     * applied to the player's reported gesture state, that the stack block's own use applies. Only
     * a nonsneaking click on a stack block qualifies. A sneaking click skips the block's use when
     * the player holds anything, so its gestures run from {@link #handleUnroutedClick}; a torch
     * rotation that declines leaves the torch its own use. A modified click on another block is
     * either applied there or refused, and denying the item would change a click the mod does not
     * act on. The destination probe {@link WorldEdits#mayUseAdjacent} posts never qualifies, since
     * it must report only other listeners' verdicts.
     *
     * @param player the clicking player
     * @param hand the hand the click used
     * @param pos the clicked block
     * @return true when the stack block's use will apply a gesture for this click
     */
    private static boolean reachesStackGesture(
            ServerPlayer player, InteractionHand hand, BlockPos pos) {
        return !WorldEdits.isConsultingAdjacent()
                && !player.isShiftKeyDown()
                && BlockType.of(player.level().getBlockState(pos).getBlock()) != null
                && claimsBlockClick(player, hand, pos);
    }

    /** Tells the player a stack column cannot grow because it reached the configured height. */
    private static void notifyMaximumHeight(ServerPlayer player) {
        player.displayClientMessage(
                Component.translatable(
                        "somestacks.message.maximum_height",
                        ServerConfig.settings().maxPileHeight()),
                true);
    }

    /**
     * Places a new block of {@code type} at {@code pos} holding the main-hand item's first deposit.
     * Every check runs before placement, so a refused deposit leaves no empty block: the placement
     * gate, the player's item policy, enablement, column height, admission, a supported cell along
     * the ray, and obstruction by the block's shape once it holds the deposit.
     */
    // A successful placeChecked has set the stack block at pos, which created its block entity.
    @SuppressWarnings("NullAway")
    private static void placeAndDeposit(
            ServerPlayer player, BlockType type, BlockPos pos, Direction face, ViewRay ray) {
        ServerLevel level = player.level();
        ItemStack held = player.getMainHandItem();
        Direction placedAgainst = face.getOpposite();
        if (!WorldEdits.mayPlace(player, level, pos, placedAgainst)
                || ServerConfig.refusesDeposit(held, player)) {
            return;
        }
        if (!type.isEnabled()) {
            player.displayClientMessage(
                    Component.translatable(
                            "somestacks.message.type_disabled", type.getBlock().getName()),
                    true);
            return;
        }
        if (!StackRun.columnHasRoomFor(level, pos, type)) {
            notifyMaximumHeight(player);
            return;
        }
        if (!type.admits(held)) {
            return;
        }

        BlockState state = StackBlock.placementState(type.getBlock(), level, pos);
        VoxelShape finalCollision = type.firstDepositShape(level, pos, state, ray);
        // Captured before the deposit consumes the stack, as vanilla captures the placing item.
        ItemStack originalHeldStack = held.copy();
        if (finalCollision == null
                || !WorldEdits.placeChecked(
                        player, level, pos, state, placedAgainst, finalCollision)) {
            return;
        }

        StackBlockEntity placed = (StackBlockEntity) level.getBlockEntity(pos);
        depositFromHeld(player, hand -> placed.depositFromHand(ray, hand, player));
        playSound(level, pos, type.depositSound());
        CriteriaTriggers.PLACED_BLOCK.trigger(player, pos, originalHeldStack);
    }

    /**
     * Broadcasts a slightly pitch-varied rotation sound if the player's sound pacing permits it.
     */
    private static void playRotation(ServerPlayer player, BlockPos pos, SoundEvent sound) {
        if (!claimRotationSound(player)) {
            return;
        }
        float pitch =
                ROTATION_PITCH_BASE
                        + player.level().getRandom().nextFloat() * ROTATION_PITCH_SPREAD;
        player.level().playSound(null, pos, sound, SoundSource.BLOCKS, SOUND_VOLUME, pitch);
    }

    /** Broadcasts one stack action sound at the block, heard by every nearby player. */
    private static void playSound(Level level, BlockPos pos, SoundEvent sound) {
        level.playSound(null, pos, sound, SoundSource.BLOCKS, SOUND_VOLUME, 1.0f);
    }

    /**
     * Turns the stack block at {@code pos} one quarter turn counterclockwise through the block's
     * own vanilla rotation, the direction in which the grid's quarter turns count. Runs only after
     * {@link StackGesture#classify} accepted a stack block that rotates at {@code pos}.
     */
    private static void rotateBlock(ServerPlayer player, BlockPos pos, BlockType type) {
        Level level = player.level();
        BlockState rotated = level.getBlockState(pos).rotate(Rotation.COUNTERCLOCKWISE_90);
        level.setBlock(pos, rotated, Block.UPDATE_ALL);
        playRotation(player, pos, type.rotateSound());
        emitBlockChange(player, pos, rotated);
        player.displayClientMessage(
                Component.translatable(
                        "somestacks.message.rotation",
                        QuarterTurns.degrees(
                                QuarterTurns.fromDirection(
                                        rotated.getValue(StackBlock.HORIZONTAL_FACING)))),
                true);
    }

    // Runs only after StackGesture.classify accepted the Singles Stack block at pos.
    @SuppressWarnings("NullAway")
    private static void rotateItem(ServerPlayer player, BlockPos pos, ViewRay ray) {
        SinglesStackBE singles = (SinglesStackBE) player.level().getBlockEntity(pos);
        int index = singles.extractionTarget(ray);
        if (index < 0) {
            return;
        }
        int rotation = QuarterTurns.next(singles.getCubeRotation(index));
        singles.setCubeRotation(index, rotation);
        emitBlockChange(player, pos, player.level().getBlockState(pos));
        playRotation(player, pos, CommonRegistry.Sound.SINGLES_ROTATE_ITEM.get());
        player.displayClientMessage(
                Component.translatable(
                        "somestacks.message.item_rotation", QuarterTurns.degrees(rotation)),
                true);
    }

    /**
     * Routes a loader-native right-click on a loader whose event can deny the held item's use-first
     * hook. A client-side firing, whose player is not a {@link ServerPlayer}, passes. Sneaking
     * gestures and clicks that reach a stack through a neighboring block run here through {@link
     * #handleUnroutedClick}. Otherwise, a click on a stack block whose own use applies the gesture
     * the client claims (see {@link #reachesStackGesture}) keeps block use but has item use denied:
     * the loader still calls the block's use methods, which apply the gesture, but skips the held
     * item's use-first hook, which would otherwise run first and could take the click. Any other
     * click the client claims as a gesture, on which an earlier listener denied block or item use,
     * applies nothing but is still claimed, so that both uses are denied: left to pass, the loader
     * would skip only the denied use and run the other, such as the held item's own use, which the
     * client never predicted. The destination probe {@link WorldEdits#mayUseAdjacent} posts is left
     * alone, since it must report only other listeners' verdicts.
     *
     * @param player the clicking player, on either side
     * @param hand the hand the click used
     * @param hit the clicked block, face, and location
     * @param blockAllowed whether earlier listeners allowed using the clicked block
     * @param itemAllowed whether earlier listeners allowed using the held item
     * @return how the listener answers the click
     */
    public static UseFirstRouting routeUseFirstClick(
            Player player,
            InteractionHand hand,
            BlockHitResult hit,
            boolean blockAllowed,
            boolean itemAllowed) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return UseFirstRouting.PASS;
        }
        if (handleUnroutedClick(serverPlayer, hand, hit, blockAllowed, itemAllowed)) {
            return UseFirstRouting.HANDLED;
        }
        BlockPos pos = hit.getBlockPos();
        if (blockAllowed && reachesStackGesture(serverPlayer, hand, pos)) {
            return UseFirstRouting.DENY_ITEM_ONLY;
        }
        return (!blockAllowed || !itemAllowed)
                        && !WorldEdits.isConsultingAdjacent()
                        && claimsBlockClick(serverPlayer, hand, pos)
                ? UseFirstRouting.HANDLED
                : UseFirstRouting.PASS;
    }

    /**
     * Flips the permanence of the Storage pile at {@code pos}; a player who may not build leaves it
     * unchanged.
     */
    // TOGGLE_PERMANENT admits only a Storage Stack clicked on the server, where its pile resolves.
    @SuppressWarnings("NullAway")
    private static void togglePermanent(ServerPlayer player, BlockPos pos) {
        if (!player.mayBuild()) {
            return;
        }
        StoragePile pile = StoragePile.at(player.level(), pos);
        boolean permanent = !pile.isPermanent();
        pile.setPermanent(permanent, player);
        emitBlockChange(player, pos, player.level().getBlockState(pos));
        player.displayClientMessage(
                Component.translatable(
                        "somestacks.message.pile_state",
                        Component.translatable(
                                permanent
                                        ? "somestacks.state.permanent"
                                        : "somestacks.state.temporary")),
                true);
    }
}
