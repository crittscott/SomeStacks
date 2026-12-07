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
import com.github.crittscott.somestacks.util.StackMode;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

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
     * Interprets a click on an existing stack: permanence toggle, deposit into it or placement
     * against it, or extraction. Recognized gestures consume the click even when refused; a player
     * who may not build leaves permanence unchanged.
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
            if (player.mayBuild()) {
                togglePermanent(player, pos);
            }
            return true;
        }

        if (intent == StackGesture.DEPOSIT) {
            if (face != Direction.UP
                    || ((StackBlockEntity) player.level().getBlockEntity(pos))
                            .acceptsDepositAlong(ray)) {
                deposit(player, pos, type, ray);
            } else {
                BlockPos destination = pos.relative(face);
                placeAndDeposit(player, gesture.mode().toBlockType(), destination, face, ray);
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
    public static boolean claimRotationSound(ServerPlayer player) {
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
    // Every caller passes the position of an existing stack block or of a Singles or Bar Stack.
    @SuppressWarnings("NullAway")
    private static void deposit(ServerPlayer player, BlockPos pos, BlockType type, ViewRay ray) {
        Level level = player.level();
        boolean creative = player.getAbilities().instabuild;
        ItemStack held = player.getMainHandItem();
        ItemStack handStack = creative ? held.copy() : held;
        if (ItemOps.checkDisabledModAndNotify(handStack, player)
                || ItemOps.checkDisabledItemAndNotify(handStack, player)) {
            return;
        }

        StackBlockEntity stack = (StackBlockEntity) level.getBlockEntity(pos);
        if (stack.depositFromHand(ray, handStack, player) > 0) {
            returnToHand(player, creative, handStack);
            playSound(level, pos, type.depositSound());
            emitBlockChange(player, pos, level.getBlockState(pos));
        } else if (stack instanceof StorageStackBE storage && type.admits(handStack)) {
            StoragePile pile = storage.pile();
            if (pile != null && pile.height() >= ServerConfig.settings().maxPileHeight()) {
                notifyMaximumHeight(player);
            }
        }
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
        BlockPos destination = clickedPos.relative(hit.getDirection());
        BlockType destinationType = BlockType.of(level.getBlockState(destination).getBlock());
        if (destinationType == BlockType.SINGLES_STACK || destinationType == BlockType.BAR_STACK) {
            if (!WorldEdits.mayUseAdjacent(player, destination)) {
                return true;
            }
            deposit(player, destination, destinationType, ray);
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
     * Applies a sneaking torch rotation to the clicked stack. A rotation is an in-place build edit,
     * so a player who may not build (Adventure mode) is refused and the click goes on to vanilla,
     * which also refuses that player's torch placement. Returns true when a rotation was applied
     * and the click is consumed.
     */
    private static boolean handleSneakingRotation(ServerPlayer player, BlockHitResult hit) {
        if (!player.isShiftKeyDown()) {
            return false;
        }

        BlockPos pos = hit.getBlockPos();
        BlockType type = BlockType.of(player.level().getBlockState(pos).getBlock());
        if (type == null) {
            return false;
        }

        StackGesture intent =
                StackGesture.classify(
                        type,
                        StackMode.STORAGE_STACK,
                        false,
                        true,
                        player.getMainHandItem(),
                        true,
                        InteractionHand.MAIN_HAND);
        if ((intent != StackGesture.ROTATE_BLOCK && intent != StackGesture.ROTATE_ITEM)
                || !player.mayBuild()) {
            return false;
        }
        if (intent == StackGesture.ROTATE_BLOCK) {
            rotateBlock(player, pos, type);
        } else {
            rotateItem(player, pos, ViewRay.through(player, hit.getLocation()));
        }
        return true;
    }

    /**
     * Handles a loader-native server right-click that vanilla never routes to a stack block's use
     * methods: a sneaking torch rotation on a stack, which vanilla sends to the held item instead,
     * or a modified click on a neighboring block when the selected stack belongs in the adjacent
     * position. Rotation is tried first. The loader events fire before vanilla's own spectator
     * gate, so it and world border and spawn protection are checked here.
     *
     * @param player the clicking player
     * @param hand the hand the click used; only the main hand is handled
     * @param hit the clicked block, face, and location
     * @param blockAllowed whether earlier listeners allowed using the clicked block; false refuses
     * @param itemAllowed whether earlier listeners allowed using the held item; false refuses
     * @return true when a gesture claimed the click, which is then consumed; false when it is left
     *     to vanilla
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
        return handleSneakingRotation(player, hit) || handleAdjacentClick(player, hit);
    }

    /**
     * Whether a click at {@code pos} is a stack gesture, by the rule the client claims it with
     * applied to the player's reported gesture state, that the stack block's own use applies. Only
     * a nonsneaking click on a stack block qualifies. A sneaking click skips the block's use when
     * the player holds anything, so its gestures, the torch rotations, run from {@link
     * #handleUnroutedClick}; one that declines leaves the torch its own use. A modified click on
     * another block is either applied there or refused, and denying the item would change a click
     * the mod does not act on. The destination probe {@link WorldEdits#mayUseAdjacent} posts never
     * qualifies, since it must report only other listeners' verdicts.
     *
     * @param player the clicking player
     * @param hand the hand the click used
     * @param pos the clicked block
     * @return true when the stack block's use will apply a gesture for this click
     */
    public static boolean reachesStackGesture(
            ServerPlayer player, InteractionHand hand, BlockPos pos) {
        if (WorldEdits.isConsultingAdjacent() || player.isShiftKeyDown()) {
            return false;
        }
        BlockType clicked = BlockType.of(player.level().getBlockState(pos).getBlock());
        if (clicked == null) {
            return false;
        }
        ServerGestureState.State gesture = ServerGestureState.get(player);
        return StackGesture.claimsBlockClick(
                clicked,
                gesture.mode(),
                gesture.modifierDown(),
                false,
                player.getMainHandItem(),
                hand);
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
        boolean creative = player.getAbilities().instabuild;
        ItemStack held = player.getMainHandItem();
        ItemStack handStack = creative ? held.copy() : held;
        Direction placedAgainst = face.getOpposite();
        if (!WorldEdits.mayPlace(player, level, pos, placedAgainst)
                || ItemOps.checkDisabledModAndNotify(handStack, player)
                || ItemOps.checkDisabledItemAndNotify(handStack, player)) {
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
        if (!type.admits(handStack)) {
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

        ((StackBlockEntity) level.getBlockEntity(pos)).depositFromHand(ray, handStack, player);
        playSound(level, pos, type.depositSound());
        returnToHand(player, creative, handStack);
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

    private static void returnToHand(ServerPlayer player, boolean creative, ItemStack handStack) {
        if (!creative) {
            player.setItemInHand(InteractionHand.MAIN_HAND, handStack);
        }
    }

    // Runs only after StackGesture.classify accepted the Storage or Singles Stack block at pos.
    @SuppressWarnings("NullAway")
    private static void rotateBlock(ServerPlayer player, BlockPos pos, BlockType type) {
        BlockEntity edited = player.level().getBlockEntity(pos);
        int rotation;
        if (type == BlockType.SINGLES_STACK) {
            SinglesStackBE singles = (SinglesStackBE) edited;
            rotation = QuarterTurns.next(singles.getRotation());
            singles.setRotation(rotation);
        } else {
            StorageStackBE storage = (StorageStackBE) edited;
            rotation = QuarterTurns.next(storage.getRotation());
            storage.setRotation(rotation);
        }
        playRotation(player, pos, type.rotateSound());
        emitBlockChange(player, pos, player.level().getBlockState(pos));
        player.displayClientMessage(
                Component.translatable(
                        "somestacks.message.rotation", QuarterTurns.degrees(rotation)),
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

    // TOGGLE_PERMANENT admits only a Storage Stack clicked on the server, where its pile resolves.
    @SuppressWarnings("NullAway")
    private static void togglePermanent(ServerPlayer player, BlockPos pos) {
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
