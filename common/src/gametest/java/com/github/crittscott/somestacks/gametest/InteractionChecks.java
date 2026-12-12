package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StackBlock;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.client.ClientGestures;
import com.github.crittscott.somestacks.network.GestureStatePkt;
import com.github.crittscott.somestacks.server.ServerGestureState;
import com.github.crittscott.somestacks.server.StackInteractions;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.StackMode;
import com.github.crittscott.somestacks.util.StorageCubeIdx;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SculkSensorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.SculkSensorPhase;
import net.minecraft.world.level.gameevent.BlockPositionSource;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.GameEventListener;
import net.minecraft.world.level.gameevent.PositionSource;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/** Loader-neutral checks for the state packet and vanilla-interaction gesture service. */
public final class InteractionChecks {
    /** The hand every simulated click uses. */
    public static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    /** The test-relative position of the stack most checks place and click. */
    public static final BlockPos TARGET = new BlockPos(2, 1, 2);

    /**
     * The squared distance within which a recorded sound counts as played at a block's center: one
     * block, wider than the half-block rounding of a sound packet's position far from the origin.
     */
    private static final double SOUND_POSITION_TOLERANCE_SQR = 1.0;

    /** The middle Storage cell, which a click through the center of the block reaches. */
    static final int STORAGE_CENTER =
            StorageCubeIdx.GRID_EDGE * StorageCubeIdx.GRID_EDGE + StorageCubeIdx.GRID_EDGE + 1;

    private InteractionChecks() {}

    /**
     * Makes the loader deny block use at a position, the way a claim or protection mod does; the
     * returned action lifts the denial.
     */
    @FunctionalInterface
    public interface BlockUseDenial {
        /**
         * Denies block use at one position.
         *
         * @param level the level holding the position
         * @param pos the absolute position to protect
         * @return an action that lifts the denial
         */
        Runnable denyAt(ServerLevel level, BlockPos pos);
    }

    /**
     * Every mode round-trips through the gesture-state packet under its fixed wire id with both
     * flags, and an unknown mode id or a missing flag fails during decoding. No in-game
     * reproduction applies: this guards the one client-to-server input and the stability of its
     * wire ids, which a normal client cannot violate.
     *
     * @param helper the GameTest helper running this check
     */
    public static void malformedGestureStateFailsDuringDecoding(GameTestHelper helper) {
        Map<StackMode, Integer> wireIds =
                Map.of(
                        StackMode.STORAGE_STACK, 0,
                        StackMode.SINGLES_STACK, 1,
                        StackMode.BAR_STACK, 2,
                        StackMode.TOGGLE_PERMANENT, 3);
        checkEquals(StackMode.values().length, wireIds.size(), "Wire id table is incomplete");
        ByteBuf buffer = Unpooled.buffer();
        try {
            for (StackMode mode : StackMode.values()) {
                for (boolean modifier : new boolean[] {false, true}) {
                    for (boolean airUse : new boolean[] {false, true}) {
                        buffer.clear();
                        var packet = new GestureStatePkt(mode, modifier, airUse);
                        GestureStatePkt.STREAM_CODEC.encode(buffer, packet);
                        checkEquals(
                                wireIds.get(mode),
                                (int) buffer.getUnsignedByte(0),
                                "Wire id of " + mode);
                        checkEquals(
                                packet,
                                GestureStatePkt.STREAM_CODEC.decode(buffer),
                                "Valid gesture round trip");
                        checkEquals(0, buffer.readableBytes(), "Trailing gesture bytes");
                    }
                }
            }
            for (int id : new int[] {-1, StackMode.values().length, Integer.MAX_VALUE}) {
                buffer.clear();
                ByteBufCodecs.VAR_INT.encode(buffer, id);
                buffer.writeBoolean(false);
                buffer.writeBoolean(false);
                check(
                        decodeGestureFails(buffer),
                        "Invalid stack-mode id " + id + " reached the state handler");
            }
            int storageId =
                    Objects.requireNonNull(
                            wireIds.get(StackMode.STORAGE_STACK), "Storage wire id fixture");
            buffer.clear();
            buffer.writeByte(storageId);
            check(decodeGestureFails(buffer), "Gesture state without a modifier flag decoded");
            buffer.clear();
            buffer.writeByte(storageId);
            buffer.writeBoolean(true);
            check(decodeGestureFails(buffer), "Gesture state without an air-use flag decoded");
        } finally {
            buffer.release();
        }
        helper.succeed();
    }

    private static boolean decodeGestureFails(ByteBuf buffer) {
        try {
            GestureStatePkt.STREAM_CODEC.decode(buffer);
            return false;
        } catch (RuntimeException expected) {
            return true;
        }
    }

    /**
     * The server records the client's selected mode and current modifier state. To reproduce
     * in-game: cycle to Bar mode, hold the modifier, and right-click an eligible item against a
     * block. The server performs the Bar placement rather than another mode or an ordinary use.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the Survival fake player holding the given main-hand stack
     */
    public static void gestureStateTracksModeAndModifier(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        try {
            GestureStatePkt.handleServer(new GestureStatePkt(StackMode.BAR_STACK, true), player);
            ServerGestureState.State state = ServerGestureState.get(player);
            checkEquals(StackMode.BAR_STACK, state.mode(), "Server gesture mode");
            check(state.modifierDown(), "Server lost the gesture modifier state");
        } finally {
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * A held-item air click the client claimed as a mode cycle spends nothing on the server: the
     * claim its state report carries cancels the one main-hand item use that follows it, an
     * off-hand use neither spends the claim nor is stopped by it, and any later state report drops
     * it. To reproduce in-game: hold snowballs, hold the Stack Modifier, and right-click open air.
     * The mode changes, and no snowball is thrown or spent. Release the modifier and right-click
     * open air again: a snowball is thrown.
     *
     * <p>NeoForge only, whose client still sends the server the item use its listener canceled;
     * Fabric's client sends none. The item use runs through {@code ServerPlayerGameMode.useItem},
     * where the loader posts its server-side item-click event.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     */
    public static void claimedAirCycleSpendsNoHeldItem(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.SNOWBALL, 4));
        Vec3 standing = Vec3.atBottomCenterOf(helper.absolutePos(TARGET));
        player.setPos(standing.x, standing.y, standing.z);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SNOWBALL, 4));
        check(!player.hasInfiniteMaterials(), "The test player does not spend thrown items");
        try {
            GestureStatePkt.handleServer(
                    new GestureStatePkt(StackMode.SINGLES_STACK, true, true), player);
            useItem(player, InteractionHand.OFF_HAND);
            checkEquals(3, player.getOffhandItem().getCount(), "Claim stopped an off-hand use");
            useItem(player, HAND);
            checkEquals(4, player.getMainHandItem().getCount(), "Claimed air cycle used the item");
            useItem(player, HAND);
            checkEquals(3, player.getMainHandItem().getCount(), "Claim outlived its one use");

            GestureStatePkt.handleServer(
                    new GestureStatePkt(StackMode.BAR_STACK, true, true), player);
            GestureStatePkt.handleServer(new GestureStatePkt(StackMode.BAR_STACK, false), player);
            useItem(player, HAND);
            checkEquals(
                    2, player.getMainHandItem().getCount(), "A later state report kept a claim");
        } finally {
            player.setItemInHand(HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * Runs vanilla's server item use for {@code hand}, the path a player's right-click with an item
     * at open air takes; NeoForge posts its server-side item-click event in it.
     */
    private static void useItem(ServerPlayer player, InteractionHand hand) {
        player.gameMode.useItem(player, player.level(), player.getItemInHand(hand), hand);
    }

    /**
     * Stack gestures act only from the main hand. To reproduce in-game: leave the main hand empty,
     * hold a depositable item in the off hand, hold the modifier, and right-click a stack. The
     * off-hand item is not deposited. Modified empty-hand clicks and Toggle Permanent with an
     * occupied hand retain ordinary use; plain extraction consumes even an empty target.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the Survival fake player holding the given main-hand stack
     */
    public static void interactionReadsOnlyTheMainHand(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, TARGET);
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.DIRT, 4));
        ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
        try {
            check(
                    !StackInteractions.handleExistingStack(
                            player,
                            InteractionHand.OFF_HAND,
                            aim(player, storage.getBlockPos(), 0.5, 0.5, 0.5),
                            BlockType.STORAGE_STACK),
                    "Off-hand interaction was consumed");
            checkEquals(
                    0,
                    GameTestScaffold.count(storage.getItems(), Items.DIRT),
                    "Off-hand item was deposited");
            StackBlock block = (StackBlock) storage.getBlockState().getBlock();
            var state = storage.getBlockState();
            var pos = storage.getBlockPos();
            var hit = aim(player, pos, 0.5, 0.5, 0.5);
            checkEquals(
                    InteractionResult.PASS,
                    block.useItemOn(
                            player.getOffhandItem(),
                            state,
                            helper.getLevel(),
                            pos,
                            player,
                            InteractionHand.OFF_HAND,
                            hit),
                    "Off-hand native use was consumed");
            checkEquals(
                    InteractionResult.PASS,
                    block.useWithoutItem(state, helper.getLevel(), pos, player, hit),
                    "Unhandled modified empty-hand use was consumed");
            ServerGestureState.set(player, StackMode.TOGGLE_PERMANENT, true);
            player.setItemInHand(HAND, new ItemStack(Items.APPLE));
            checkEquals(
                    InteractionResult.PASS,
                    block.useItemOn(
                            player.getMainHandItem(),
                            state,
                            helper.getLevel(),
                            pos,
                            player,
                            HAND,
                            hit),
                    "Occupied permanence gesture was consumed");
            player.setItemInHand(HAND, ItemStack.EMPTY);
            ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
            checkEquals(
                    InteractionResult.CONSUME,
                    block.useWithoutItem(state, helper.getLevel(), pos, player, hit),
                    "Empty extraction attempt passed through");
        } finally {
            player.setItemInHand(HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * Redstone torches rotate Storage and Singles blocks, soul torches rotate Singles items, and
     * Bar blocks do not rotate. To reproduce in-game: Shift-right-click each type with those
     * torches and observe that only the matching gestures change orientation.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the Survival fake player holding the given main-hand stack
     */
    public static void rotationValidatesHeldItemAndBlockType(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, TARGET);
        SinglesStackBE singles = GameTestScaffold.placeSingles(helper, TARGET.east(3));
        var bars = GameTestScaffold.placeBar(helper, TARGET.east(6));
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.REDSTONE_TORCH));
        player.setShiftKeyDown(true);
        try {
            click(player, storage.getBlockPos(), 0.5, 0.5, 0.5);
            checkEquals(1, storage.getRotation(), "Storage rotation");

            player.setItemInHand(HAND, new ItemStack(Items.SOUL_TORCH));
            click(player, singles.getBlockPos(), 0.125, 0.125, 0.125);
            checkEquals(0, singles.getRotation(), "Wrong torch rotated Singles");

            player.setItemInHand(HAND, new ItemStack(Items.REDSTONE_TORCH));
            click(player, singles.getBlockPos(), 0.125, 0.125, 0.125);
            checkEquals(1, singles.getRotation(), "Singles rotation");

            click(player, bars.getBlockPos(), 0.25, 0.0625, 0.125);
            // The same live block entity must remain; an equal replacement would not.
            @SuppressWarnings("ReferenceEquality")
            boolean sameBars = helper.getLevel().getBlockEntity(bars.getBlockPos()) == bars;
            check(sameBars, "Rotate-block gesture changed a Bar Stack");
        } finally {
            player.setShiftKeyDown(false);
            player.setItemInHand(HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
            StackInteractions.clearRotationSoundPacing(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * Vanilla block-use interactions reach deposit, extraction, and adjacent placement. To
     * reproduce in-game: modifier-click an existing Storage pile with an item, plain-click it with
     * an empty hand, then modifier-click the top of an ordinary block. The item deposits, extracts,
     * and creates a new Storage stack in the three cases.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the Survival fake player holding the given main-hand stack
     */
    public static void vanillaInteractionReachesDepositExtractAndPlacement(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        StorageStackBE depositTarget = GameTestScaffold.placeStorage(helper, TARGET);
        StorageStackBE extractTarget = GameTestScaffold.placeStorage(helper, TARGET.east(3));
        extractTarget.getItems().insertItem(STORAGE_CENTER, new ItemStack(Items.STICK, 3));
        BlockPos support = helper.absolutePos(TARGET.east(6));
        helper.getLevel().setBlock(support, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.DIRT, 4));

        try {
            ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
            click(player, depositTarget.getBlockPos(), 0.5, 0.5, 0.5);
            checkEquals(
                    4,
                    GameTestScaffold.count(depositTarget.getItems(), Items.DIRT),
                    "Deposit contents");

            player.setItemInHand(HAND, ItemStack.EMPTY);
            ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
            click(player, extractTarget.getBlockPos(), 0.5, 0.5, 0.5);
            checkEquals(Items.STICK, player.getMainHandItem().getItem(), "Extracted item");
            checkEquals(3, player.getMainHandItem().getCount(), "Extracted count");

            player.setItemInHand(HAND, new ItemStack(Items.DIRT, 2));
            ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
            BlockPos destination = support.above();
            use(
                    player,
                    new BlockHitResult(
                            new Vec3(
                                    support.getX() + 0.5,
                                    support.getY() + 1.0,
                                    support.getZ() + 0.5),
                            Direction.UP,
                            support,
                            false));
            check(
                    helper.getLevel()
                            .getBlockState(destination)
                            .is(CommonRegistry.storageStackBlock()),
                    "Vanilla interaction did not place Storage");
            checkEquals(
                    2,
                    GameTestScaffold.heldAt(helper, destination, Items.DIRT),
                    "Placed stack contents");
        } finally {
            player.setItemInHand(HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * Item rotation affects only the occupied Singles cell on the view ray. To reproduce in-game:
     * Shift-right-click an occupied cell with a soul torch, then an empty cell beside it. The first
     * item rotates once and the empty-cell click changes nothing.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the Survival fake player holding the given main-hand stack
     */
    public static void itemRotationTargetsOnlyAnOccupiedCell(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        SinglesStackBE singles = GameTestScaffold.placeSingles(helper, TARGET);
        int occupied = 0;
        check(
                singles.depositAt(occupied, new ItemStack(Items.STICK)),
                "Singles fixture deposit failed");
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.SOUL_TORCH));
        player.setShiftKeyDown(true);
        try {
            click(player, singles.getBlockPos(), 0.125, 0.125, 0.125);
            checkEquals(1, singles.getCubeRotation(occupied), "Occupied item rotation");

            int unobstructedEmpty = 4;
            click(player, singles.getBlockPos(), 0.125, 0.125, 0.375);
            checkEquals(
                    0, singles.getCubeRotation(unobstructedEmpty), "Empty cell retained rotation");
            checkEquals(
                    1,
                    singles.getCubeRotation(occupied),
                    "Clicking an empty cell rotated another item");
        } finally {
            player.setShiftKeyDown(false);
            player.setItemInHand(HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
            StackInteractions.clearRotationSoundPacing(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * Permanence requires an empty main hand. To reproduce in-game: select Toggle Permanent and
     * modifier-click a Storage Stack holding a stone: the pile's state does not change and no
     * message appears. With an empty hand, the same click makes the action bar say the pile is now
     * Permanent.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the Survival fake player holding the given main-hand stack
     */
    public static void permanenceRequiresAnEmptyHand(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, TARGET);
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.STONE));
        ServerGestureState.set(player, StackMode.TOGGLE_PERMANENT, true);
        try {
            click(player, storage.getBlockPos(), 0.5, 0.5, 0.5);
            check(
                    !Objects.requireNonNull(storage.pile(), "Storage fixture pile").isPermanent(),
                    "Occupied hand toggled permanence");

            player.setItemInHand(HAND, ItemStack.EMPTY);
            click(player, storage.getBlockPos(), 0.5, 0.5, 0.5);
            check(
                    Objects.requireNonNull(storage.pile(), "Storage fixture pile").isPermanent(),
                    "Empty hand did not toggle permanence");
        } finally {
            player.setItemInHand(HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * Extraction refuses an incompatible held item, the same item with different data components,
     * or a compatible stack with no room, and a compatible partial stack takes only what fits. To
     * reproduce in-game: store 8 stone, then plain-click it while holding dirt, while holding
     * renamed stone, and while holding a full stack of plain stone; the Storage contents and held
     * stacks remain unchanged. Then plain-click it holding 60 plain stone: the hand reaches 64 and
     * 4 stone stay stored, so none were taken out only to be dropped.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the Survival fake player holding the given main-hand stack
     */
    public static void extractionRefusesIncompatibleOrFullHands(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, TARGET);
        int center = STORAGE_CENTER;
        storage.getItems().insertItem(center, new ItemStack(Items.STONE, 8));
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.DIRT));
        try {
            ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
            click(player, storage.getBlockPos(), 0.5, 0.5, 0.5);
            checkEquals(Items.DIRT, player.getMainHandItem().getItem(), "Held item was replaced");
            checkEquals(
                    8,
                    storage.getItems().getStackInSlot(center).getCount(),
                    "Incompatible hand extracted items");

            ItemStack full = new ItemStack(Items.STONE);
            full.setCount(full.getMaxStackSize());
            player.setItemInHand(HAND, full);
            click(player, storage.getBlockPos(), 0.5, 0.5, 0.5);
            checkEquals(
                    full.getMaxStackSize(),
                    player.getMainHandItem().getCount(),
                    "Full hand grew past its maximum");
            checkEquals(
                    8,
                    storage.getItems().getStackInSlot(center).getCount(),
                    "Full hand extracted items");

            CompoundTag variant = new CompoundTag();
            variant.putInt("variant", 1);
            ItemStack componentHand = new ItemStack(Items.STONE);
            componentHand.set(DataComponents.CUSTOM_DATA, CustomData.of(variant));
            player.setItemInHand(HAND, componentHand);
            click(player, storage.getBlockPos(), 0.5, 0.5, 0.5);
            checkEquals(1, player.getMainHandItem().getCount(), "Component-distinct hand changed");
            checkEquals(
                    CustomData.of(variant),
                    player.getMainHandItem().get(DataComponents.CUSTOM_DATA),
                    "Component-distinct hand lost its data");
            checkEquals(
                    8,
                    storage.getItems().getStackInSlot(center).getCount(),
                    "Component-distinct hand extracted items");

            player.setItemInHand(HAND, new ItemStack(Items.STONE, 60));
            click(player, storage.getBlockPos(), 0.5, 0.5, 0.5);
            checkEquals(64, player.getMainHandItem().getCount(), "Partial hand did not fill");
            checkEquals(
                    4,
                    GameTestScaffold.count(storage.getItems(), Items.STONE),
                    "Partial hand took more than fits");
        } finally {
            player.setItemInHand(HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * A deposit click on a full block's top face places a new stack of the selected type above it
     * rather than depositing.
     *
     * <p>To reproduce in-game: fill a Singles block, select Storage mode, hold an item, and
     * modifier-click its top face. A Storage Stack appears above and receives the held items.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the Survival fake player holding the given main-hand stack
     */
    public static void fullTopFacePlacesTheSelectedStackType(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        SinglesStackBE singles = GameTestScaffold.placeSingles(helper, TARGET);
        for (int slot = 0; slot < SinglesStackBE.SLOTS; slot++) {
            singles.getItems().insertItem(slot, new ItemStack(Items.DIRT));
        }
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.STONE, 2));
        ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
        BlockPos destination = singles.getBlockPos().above();
        try {
            use(
                    player,
                    new BlockHitResult(
                            new Vec3(
                                    singles.getBlockPos().getX() + 0.5,
                                    singles.getBlockPos().getY() + 1.0,
                                    singles.getBlockPos().getZ() + 0.5),
                            Direction.UP,
                            singles.getBlockPos(),
                            false));
            check(
                    helper.getLevel()
                            .getBlockState(destination)
                            .is(CommonRegistry.storageStackBlock()),
                    "Top-face placement ignored the selected type");
            checkEquals(
                    2,
                    GameTestScaffold.heldAt(helper, destination, Items.STONE),
                    "Placed Storage contents");
            check(player.getMainHandItem().isEmpty(), "Successful placement did not spend hand");
        } finally {
            player.setItemInHand(HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * The empty-main-hand air gesture counts whatever the off hand holds. This checks the predicate
     * Fabric's {@code MinecraftMixin} consults; the mixin itself injects into vanilla's private
     * {@code startUseItem}, which no callback can drive, so its firing stays a manual check.
     *
     * <p>To reproduce in-game on Fabric: leave the main hand empty, hold a shield in the off hand,
     * and right-click open air; the Some Stacks interaction mode still changes.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     */
    public static void emptyMainHandAirClickIgnoresOccupiedOffhand(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        try {
            BlockHitResult miss = BlockHitResult.miss(Vec3.ZERO, Direction.NORTH, BlockPos.ZERO);
            check(
                    ClientGestures.isEmptyMainHandAirClick(player, miss),
                    "Occupied offhand blocked empty-main-hand mode cycling");
        } finally {
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        }
        helper.succeed();
    }

    /**
     * No stack block can be moved by a piston.
     *
     * <p>To reproduce in-game: extend a piston into each SomeStacks block type. Storage, Singles,
     * and Bar blocks remain in place and the piston cannot push them.
     *
     * @param helper the GameTest helper running this check
     */
    public static void everyStackTypeBlocksPistons(GameTestHelper helper) {
        checkEquals(
                PushReaction.IMMOVEABLE,
                CommonRegistry.storageStackBlock().defaultBlockState().getPistonPushReaction(),
                "Storage piston reaction");
        checkEquals(
                PushReaction.IMMOVEABLE,
                CommonRegistry.singlesStackBlock().defaultBlockState().getPistonPushReaction(),
                "Singles piston reaction");
        checkEquals(
                PushReaction.IMMOVEABLE,
                CommonRegistry.barStackBlock().defaultBlockState().getPistonPushReaction(),
                "Bar piston reaction");
        helper.succeed();
    }

    /**
     * Rotation sound pacing lets one of a player's rotations sound within its throttle window, and
     * a player leaving the server forgets both that pacing and the player's reported mode and
     * modifier. Two rotations in one tick turn the block twice and play one sound; after the
     * player's logout, a rotation in that same tick sounds again. To reproduce in-game: rotate a
     * stack twice faster than the throttle interval and only the first rotation sounds. Leaving
     * cannot be seen directly: any reconnect outlasts the throttle window, and the client keeps its
     * selected mode and re-sends it with the first click after reconnecting. {@code logout} fires
     * the loader's own player-logout event, so this fails if that loader's logout listener is
     * missing.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the Survival fake player holding the given main-hand stack
     * @param logout fires the loader's own player-logout event for the given player
     */
    public static void logoutResetsGestureStateAndSoundPacing(
            GameTestHelper helper,
            Function<ItemStack, ServerPlayer> playerFactory,
            Consumer<ServerPlayer> logout) {
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, TARGET);
        BlockPos pos = storage.getBlockPos();
        List<Packet<?>> sent = new ArrayList<>();
        ServerPlayer listener = addSoundListener(helper, pos, sent);
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.REDSTONE_TORCH));
        StackInteractions.clearRotationSoundPacing(player.getUUID());
        try {
            ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
            player.setShiftKeyDown(true);
            click(player, pos, 0.5, 0.5, 0.5);
            click(player, pos, 0.5, 0.5, 0.5);
            checkEquals(2, storage.getRotation(), "Rotations in one tick");
            checkEquals(1, soundsAt(sent, pos).size(), "Sounds for two rotations in one tick");

            GestureStatePkt.handleServer(new GestureStatePkt(StackMode.BAR_STACK, true), player);
            checkEquals(
                    new ServerGestureState.State(StackMode.BAR_STACK, true),
                    ServerGestureState.get(player),
                    "Reported gesture state");
            logout.accept(player);
            checkEquals(
                    new ServerGestureState.State(StackMode.STORAGE_STACK, false),
                    ServerGestureState.get(player),
                    "Gesture state after logout");
            click(player, pos, 0.5, 0.5, 0.5);
            checkEquals(3, storage.getRotation(), "Rotation after logout");
            checkEquals(1, soundsAt(sent, pos).size(), "Logout kept sound pacing");
        } finally {
            removeSoundListener(helper, listener);
            player.setShiftKeyDown(false);
            player.setItemInHand(HAND, ItemStack.EMPTY);
            StackInteractions.clearRotationSoundPacing(player.getUUID());
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * Each stack type plays its own sound for a deposit, an extraction, and each rotation it
     * supports, heard by a player standing at the stack. To reproduce in-game: with a resource pack
     * that gives each Some Stacks sound a distinct sound, deposit into, extract from, and rotate a
     * Storage, a Singles and a Bar Stack (Singles also by item, with a soul torch). Each action
     * plays the sound named for that type and action once.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     */
    public static void stackActionsPlayTheirTypesSounds(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, TARGET);
        SinglesStackBE singles = GameTestScaffold.placeSingles(helper, TARGET.east(3));
        BarStackBE bars = GameTestScaffold.placeBar(helper, TARGET.east(6));
        Item barItem = GameTestScaffold.firstBarItem();
        storage.getItems().insertItem(STORAGE_CENTER, new ItemStack(Items.STONE, 8));
        // A second item off each click's ray keeps the Singles and Bar blocks in place once the
        // clicked item is taken out.
        GameTestScaffold.seedSlot(singles.getItems(), 15, new ItemStack(Items.STICK));
        GameTestScaffold.seedSlot(bars.getItems(), 2, new ItemStack(barItem));
        BlockPos storagePos = storage.getBlockPos();
        BlockPos singlesPos = singles.getBlockPos();
        BlockPos barPos = bars.getBlockPos();
        List<Packet<?>> sent = new ArrayList<>();
        ServerPlayer listener = addSoundListener(helper, singlesPos, sent);
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        StackInteractions.clearRotationSoundPacing(player.getUUID());
        try {
            ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
            player.setItemInHand(HAND, new ItemStack(Items.DIRT));
            click(player, storagePos, 0.5, 0.5, 0.5);
            checkSound(sent, storagePos, CommonRegistry.Sound.STORAGE_DEPOSIT, "Storage deposit");
            player.setItemInHand(HAND, new ItemStack(Items.STICK));
            click(player, singlesPos, 0.125, 0.125, 0.125);
            checkSound(sent, singlesPos, CommonRegistry.Sound.SINGLES_DEPOSIT, "Singles deposit");
            player.setItemInHand(HAND, new ItemStack(barItem));
            click(player, barPos, 0.0625, 0.0625, 0.125);
            checkSound(sent, barPos, CommonRegistry.Sound.BAR_DEPOSIT, "Bar deposit");

            ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
            player.setShiftKeyDown(true);
            player.setItemInHand(HAND, new ItemStack(Items.SOUL_TORCH));
            click(player, singlesPos, 0.125, 0.125, 0.125);
            checkSound(
                    sent,
                    singlesPos,
                    CommonRegistry.Sound.SINGLES_ROTATE_ITEM,
                    "Singles item rotation");
            StackInteractions.clearRotationSoundPacing(player.getUUID());
            player.setItemInHand(HAND, new ItemStack(Items.REDSTONE_TORCH));
            click(player, storagePos, 0.5, 0.5, 0.5);
            checkSound(sent, storagePos, CommonRegistry.Sound.STORAGE_ROTATE, "Storage rotation");
            player.setShiftKeyDown(false);

            player.setItemInHand(HAND, ItemStack.EMPTY);
            click(player, storagePos, 0.5, 0.5, 0.5);
            checkSound(
                    sent, storagePos, CommonRegistry.Sound.STORAGE_EXTRACT, "Storage extraction");
            player.setItemInHand(HAND, ItemStack.EMPTY);
            click(player, singlesPos, 0.125, 0.125, 0.125);
            checkSound(
                    sent, singlesPos, CommonRegistry.Sound.SINGLES_EXTRACT, "Singles extraction");
            player.setItemInHand(HAND, ItemStack.EMPTY);
            click(player, barPos, 0.0625, 0.0625, 0.125);
            checkSound(sent, barPos, CommonRegistry.Sound.BAR_EXTRACT, "Bar extraction");

            StackInteractions.clearRotationSoundPacing(player.getUUID());
            player.setShiftKeyDown(true);
            player.setItemInHand(HAND, new ItemStack(Items.REDSTONE_TORCH));
            click(player, singlesPos, 0.5, 0.5, 0.5);
            checkSound(sent, singlesPos, CommonRegistry.Sound.SINGLES_ROTATE, "Singles rotation");
        } finally {
            removeSoundListener(helper, listener);
            player.setShiftKeyDown(false);
            player.setItemInHand(HAND, ItemStack.EMPTY);
            StackInteractions.clearRotationSoundPacing(player.getUUID());
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * Puts a {@link GameTestScaffold#recordingPlayer} standing at {@code pos} on the server's
     * player list, where a block sound played nearby reaches it; {@link #removeSoundListener} takes
     * it off again.
     */
    private static ServerPlayer addSoundListener(
            GameTestHelper helper, BlockPos pos, List<Packet<?>> sent) {
        ServerLevel level = helper.getLevel();
        ServerPlayer listener = GameTestScaffold.recordingPlayer(level, sent);
        Vec3 center = Vec3.atCenterOf(pos);
        listener.setPos(center.x, center.y, center.z);
        GameTestScaffold.playerListBacking(level.getServer().getPlayerList()).add(listener);
        return listener;
    }

    /** Takes a listener {@link #addSoundListener} added off the server's player list. */
    private static void removeSoundListener(GameTestHelper helper, ServerPlayer listener) {
        GameTestScaffold.playerListBacking(helper.getLevel().getServer().getPlayerList())
                .remove(listener);
    }

    /**
     * The sounds recorded as played at the center of {@code pos}, which also forgets everything
     * recorded so far. Other tests in the batch may play sounds elsewhere in range. A sound
     * packet's position is accurate only to within half a block at the coordinates GameTests run
     * at, because it is read back in single precision, so a sound counts as at {@code pos} within
     * {@link #SOUND_POSITION_TOLERANCE_SQR}; the clicked blocks stand three blocks apart.
     */
    private static List<SoundEvent> soundsAt(List<Packet<?>> sent, BlockPos pos) {
        Vec3 center = Vec3.atCenterOf(pos);
        List<SoundEvent> heard = new ArrayList<>();
        for (Packet<?> packet : sent) {
            if (packet instanceof ClientboundSoundPacket sound
                    && center.distanceToSqr(sound.getX(), sound.getY(), sound.getZ())
                            < SOUND_POSITION_TOLERANCE_SQR) {
                heard.add(sound.getSound().value());
            }
        }
        sent.clear();
        return heard;
    }

    /** Checks that exactly {@code expected} was heard at {@code pos} since the last check. */
    private static void checkSound(
            List<Packet<?>> sent, BlockPos pos, CommonRegistry.Sound expected, String action) {
        checkEquals(List.of(expected.get()), soundsAt(sent, pos), action + " sounds");
    }

    /**
     * A successful mutation inside a stack emits one block-change game event. To reproduce in-game:
     * put a sculk sensor beside a Storage Stack and deposit an item; the sensor activates.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the Survival fake player holding the given main-hand stack
     */
    public static void playerMutationEmitsBlockChange(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, TARGET);
        BlockPos sensorPos = helper.absolutePos(TARGET.east(2));
        check(
                helper.getLevel()
                        .setBlock(
                                sensorPos,
                                Blocks.SCULK_SENSOR.defaultBlockState(),
                                Block.UPDATE_ALL),
                "Could not place sculk sensor");
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.DIRT));
        ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
        try {
            check(
                    click(player, storage.getBlockPos(), 0.5, 0.5, 0.5),
                    "Storage deposit interaction was not consumed");
        } finally {
            ServerGestureState.clear(player.getUUID());
        }

        helper.runAfterDelay(
                5,
                () -> {
                    checkEquals(
                            SculkSensorPhase.ACTIVE,
                            helper.getLevel()
                                    .getBlockState(sensorPos)
                                    .getValue(SculkSensorBlock.PHASE),
                            "Sculk sensor phase after stack mutation");
                    helper.succeed();
                });
    }

    /**
     * A player's extraction emits a block-change event while the stack survives and only a
     * block-destroy event when it empties the block away.
     *
     * <p>To reproduce in-game: place a Singles or Bar Stack holding two items beside a sculk
     * sensor, with a comparator reading the sensor. Extract one item, wait for the sensor to reset,
     * then extract the last. The comparator shows the vibration's frequency, which tells the two
     * apart: vanilla's table gives a block change 11 and a block destroy 12. Expect 11 for the
     * first extraction and 12 for the second.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the Survival fake player holding the given main-hand stack
     */
    public static void extractionEventsFollowBlockSurvival(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        for (boolean bar : new boolean[] {false, true}) {
            var be =
                    bar
                            ? GameTestScaffold.placeBar(helper, TARGET)
                            : GameTestScaffold.placeSingles(helper, TARGET);
            var item = bar ? GameTestScaffold.firstBarItem() : Items.STONE;
            be.getItems().insertItem(0, new ItemStack(item));
            be.getItems().insertItem(1, new ItemStack(item));
            ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
            ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
            try {
                double y = bar ? 0.0625 : 0.125;
                List<Holder<GameEvent>> first =
                        observeGameEvents(
                                helper.getLevel(),
                                be.getBlockPos(),
                                () -> click(player, be.getBlockPos(), 0.125, y, 0.125));
                checkEquals(List.of(GameEvent.BLOCK_CHANGE), first, "Surviving extraction events");
                List<Holder<GameEvent>> last =
                        observeGameEvents(
                                helper.getLevel(),
                                be.getBlockPos(),
                                () ->
                                        click(
                                                player,
                                                be.getBlockPos(),
                                                bar ? 0.75 : 0.375,
                                                y,
                                                0.125));
                checkEquals(List.of(GameEvent.BLOCK_DESTROY), last, "Last extraction events");
                check(
                        helper.getLevel().getBlockEntity(be.getBlockPos()) == null,
                        "Last extraction did not remove the block");
            } finally {
                ServerGestureState.clear(player.getUUID());
                player.setItemInHand(HAND, ItemStack.EMPTY);
            }
        }
        helper.succeed();
    }

    /**
     * When protection refuses to remove a block a player's extraction emptied, the empty block
     * stays and the extraction emits only a block-change event.
     *
     * <p>To reproduce in-game: inside a claim that lets you use blocks but denies you block
     * removal, extract the last item from a Singles or Bar Stack beside a sculk sensor with a
     * comparator reading it. The empty block stays, and the comparator shows the block-change
     * frequency (11 in vanilla's table), not the block-destroy frequency (12).
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the Survival fake player holding the given main-hand stack
     * @param observer installs the loader's removal hook; its returned action removes the hook
     */
    public static void deniedCleanupEmitsOnlyBlockChange(
            GameTestHelper helper,
            Function<ItemStack, ServerPlayer> playerFactory,
            ProtectionChecks.RemovalObserver observer) {
        for (boolean bar : new boolean[] {false, true}) {
            var be =
                    bar
                            ? GameTestScaffold.placeBar(helper, TARGET)
                            : GameTestScaffold.placeSingles(helper, TARGET);
            be.getItems()
                    .insertItem(
                            0, new ItemStack(bar ? GameTestScaffold.firstBarItem() : Items.STONE));
            ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
            Runnable unregister =
                    observer.install(
                            helper.getLevel(), be.getBlockPos(), actor -> {}, actor -> false);
            ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
            try {
                List<Holder<GameEvent>> events =
                        observeGameEvents(
                                helper.getLevel(),
                                be.getBlockPos(),
                                () ->
                                        click(
                                                player,
                                                be.getBlockPos(),
                                                0.125,
                                                bar ? 0.0625 : 0.125,
                                                0.125));
                checkEquals(List.of(GameEvent.BLOCK_CHANGE), events, "Denied-cleanup events");
                // The same live block entity must remain; an equal replacement would not.
                @SuppressWarnings("ReferenceEquality")
                boolean sameBlock = helper.getLevel().getBlockEntity(be.getBlockPos()) == be;
                check(sameBlock && be.isEmpty(), "Denied cleanup did not leave the empty block");
            } finally {
                unregister.run();
                ServerGestureState.clear(player.getUUID());
                player.setItemInHand(HAND, ItemStack.EMPTY);
            }
        }
        helper.succeed();
    }

    private static List<Holder<GameEvent>> observeGameEvents(
            ServerLevel level, BlockPos pos, Runnable mutation) {
        var events = new ArrayList<Holder<GameEvent>>();
        GameEventListener listener =
                new GameEventListener() {
                    @Override
                    public PositionSource getListenerSource() {
                        return new BlockPositionSource(pos);
                    }

                    @Override
                    public int getListenerRadius() {
                        return 16;
                    }

                    @Override
                    public boolean handleGameEvent(
                            ServerLevel sourceLevel,
                            Holder<GameEvent> event,
                            GameEvent.Context context,
                            Vec3 source) {
                        if (BlockPos.containing(source).equals(pos)
                                && (event.equals(GameEvent.BLOCK_CHANGE)
                                        || event.equals(GameEvent.BLOCK_DESTROY))) {
                            events.add(event);
                        }
                        return true;
                    }
                };
        var registry =
                level.getChunkAt(pos)
                        .getListenerRegistry(SectionPos.blockToSectionCoord(pos.getY()));
        registry.register(listener);
        try {
            mutation.run();
        } finally {
            registry.unregister(listener);
        }
        return events;
    }

    /**
     * Creating a stack counts as placing that block for advancements, judged against the item the
     * player offered before the first deposit spent it. To reproduce in-game with the test mod:
     * revoke {@code somestacks_gametest:placed_storage_stack}, hold exactly two Dirt, and create a
     * Storage Stack. The advancement is awarded even though the deposit empties the hand. A blocked
     * destination awards nothing. Revoke it again and deposit two Dirt into a full pile: growth
     * awards nothing.
     *
     * @param helper the GameTest helper running this check
     */
    public static void playerPlacementAwardsCriterionAfterDeposit(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // Automation fake players can suppress advancement tracking. This check needs a regular
        // player's tracker, with no connection because the fixture has no display or rewards.
        ServerPlayer player =
                new ServerPlayer(
                        level.getServer(),
                        level,
                        new GameProfile(UUID.randomUUID(), "[SSCriterion]"),
                        ClientInformation.createDefault()) {
                    @Override
                    public void sendOverlayMessage(Component message) {
                        // Action-bar output is not observed by this server-side check.
                    }
                };
        // Survival spending; setGameMode would broadcast through the connection this player lacks.
        GameType.SURVIVAL.updatePlayerAbilities(player.getAbilities());
        player.setItemInHand(HAND, new ItemStack(Items.DIRT, 2));
        AdvancementHolder advancement =
                Objects.requireNonNull(
                        level.getServer()
                                .getAdvancements()
                                .get(
                                        Identifier.fromNamespaceAndPath(
                                                "somestacks_gametest", "placed_storage_stack")),
                        "Missing placement advancement fixture");
        PlayerAdvancements progress = player.getAdvancements();
        BlockPos support = helper.absolutePos(TARGET.east());
        BlockPos destination = support.west();
        level.setBlock(support, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
        try {
            level.setBlock(
                    destination,
                    CommonRegistry.storageStackBlock().defaultBlockState(),
                    Block.UPDATE_ALL);
            CriteriaTriggers.PLACED_BLOCK.trigger(
                    player, destination, new ItemStack(Items.DIRT, 2));
            check(
                    progress.getOrStartProgress(advancement).isDone(),
                    "Placement advancement fixture did not respond to the control trigger");
            progress.revoke(advancement, "placed");

            level.setBlock(destination, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            BlockHitResult hit = aim(player, support, 0.0, 0.5, 0.5);
            StackInteractions.handleUnroutedClick(player, HAND, hit, true, true);
            check(
                    !progress.getOrStartProgress(advancement).isDone(),
                    "Denied placement awarded criterion");
            checkEquals(2, player.getMainHandItem().getCount(), "Denied placement spent the offer");

            level.setBlock(destination, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            StackInteractions.handleUnroutedClick(player, HAND, hit, true, true);
            check(
                    level.getBlockEntity(destination) instanceof StorageStackBE,
                    "Player placement failed");
            check(player.getMainHandItem().isEmpty(), "First deposit did not empty the hand");
            check(
                    progress.getOrStartProgress(advancement).isDone(),
                    "Player placement did not award the original-offer criterion");

            progress.revoke(advancement, "placed");
            StorageStackBE storage =
                    (StorageStackBE)
                            Objects.requireNonNull(
                                    level.getBlockEntity(destination), "Placed Storage Stack");
            for (int slot = 0; slot < StorageStackBE.SLOTS; slot++) {
                storage.getItems().setStackInSlot(slot, new ItemStack(Items.DIRT, 64));
            }
            ItemStack offer = new ItemStack(Items.DIRT, 2);
            player.setItemInHand(HAND, offer);
            checkEquals(2, storage.deposit(offer, player), "Growth deposit count");
            check(
                    level.getBlockState(destination.above()).is(CommonRegistry.storageStackBlock()),
                    "Full pile did not grow");
            check(
                    !progress.getOrStartProgress(advancement).isDone(),
                    "Pile growth awarded criterion");
        } finally {
            player.setItemInHand(HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * A type the server has disabled starts no new block and never grows, while blocks of it that
     * already exist keep taking deposits and giving them back. To reproduce in-game: build an empty
     * Storage, Singles, and Bar Stack and fill two more of each completely; set every {@code
     * enable_*_stack_block} option to false and run /ss reload. Selecting each type and
     * modifier-clicking the top of a stone block places nothing, keeps the held items, and the
     * action bar says that type's placement is disabled. Modifier-clicking the top of the empty
     * block deposits one item and a plain click takes it back. Modifier-clicking the top of a full
     * block, or a hopper feeding the other full block, adds no block above it. Set the options back
     * to true and reload: the stone click places a block of the type, the modifier-click grows the
     * first full block, and the hopper grows the second.
     *
     * @param helper the GameTest helper running this check
     * @param automation gives the loader's automation view of a stack block entity
     */
    public static void disabledTypesRefuseNewBlocksButKeepExistingOnes(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        ServerLevel level = helper.getLevel();
        List<Component> messages = new ArrayList<>();
        ServerPlayer player = messageRecorder(helper, messages);
        try {
            for (BlockType type : BlockType.values()) {
                // Spaces each type's fixture column by declaration order; nothing is saved or sent.
                @SuppressWarnings("EnumOrdinal")
                BlockPos column = TARGET.east(3 * type.ordinal());
                Item item = GameTestScaffold.sampleItem(type);
                Vec3 cell = GameTestScaffold.cellBox(type, 0).getCenter();
                StackMode mode = StackMode.valueOf(type.name());
                BlockPos support = helper.absolutePos(column.north(2));
                level.setBlock(support, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
                BlockPos existing = placeType(helper, type, column).getBlockPos();
                StackBlockEntity clicked = placeType(helper, type, column.south());
                StackBlockEntity automated = placeType(helper, type, column.south(3));
                GameTestScaffold.fill(clicked, item);
                GameTestScaffold.fill(automated, item);
                BlockPos clickedTop = clicked.getBlockPos();
                BlockPos automatedTop = automated.getBlockPos();
                int headroom = automated.getItems().getSlots();
                ServerGestureState.set(player, mode, true);
                messages.clear();
                GameTestScaffold.withPolicy(
                        Map.of(enableSetting(type), false, ServerConfig.Setting.MAX_PILE_HEIGHT, 2),
                        () -> {
                            player.setItemInHand(HAND, new ItemStack(item, 2));
                            use(player, aimDown(player, support, cell.x, cell.z));
                            check(level.getBlockState(support.above()).isAir(), type + " placed");
                            checkEquals(
                                    2,
                                    player.getMainHandItem().getCount(),
                                    type + ": refused placement spent the hand");
                            checkEquals(
                                    List.of("somestacks.message.type_disabled"),
                                    translationKeys(messages),
                                    type + ": placement refusal message");

                            player.setItemInHand(HAND, new ItemStack(item));
                            use(player, aimDown(player, existing, cell.x, cell.z));
                            check(
                                    player.getMainHandItem().isEmpty(),
                                    type + ": existing block refused a deposit");
                            ServerGestureState.set(player, mode, false);
                            use(player, aimDown(player, existing, cell.x, cell.z));
                            checkEquals(
                                    item,
                                    player.getMainHandItem().getItem(),
                                    type + ": existing block kept its item");
                            ServerGestureState.set(player, mode, true);

                            player.setItemInHand(HAND, new ItemStack(item));
                            use(player, aimDown(player, clickedTop, cell.x, cell.z));
                            check(
                                    level.getBlockState(clickedTop.above()).isAir(),
                                    type + ": modifier-click grew a disabled type");
                            checkEquals(
                                    1,
                                    player.getMainHandItem().getCount(),
                                    type + ": refused growth spent the hand");

                            GameTestScaffold.Automation access = automation.apply(automated);
                            ItemStack offered = new ItemStack(item);
                            checkEquals(
                                    1,
                                    access.insert(headroom, offered, true).getCount(),
                                    type + ": simulated automation growth remainder");
                            checkEquals(
                                    1,
                                    access.insert(headroom, offered, false).getCount(),
                                    type + ": automation growth remainder");
                            check(
                                    level.getBlockState(automatedTop.above()).isAir(),
                                    type + ": automation grew a disabled type");
                        });
                GameTestScaffold.withPolicy(
                        Map.of(enableSetting(type), true, ServerConfig.Setting.MAX_PILE_HEIGHT, 2),
                        () -> {
                            player.setItemInHand(HAND, new ItemStack(item, 2));
                            use(player, aimDown(player, support, cell.x, cell.z));
                            check(
                                    level.getBlockState(support.above()).is(type.getBlock()),
                                    type + ": enabled type was not placed");

                            player.setItemInHand(HAND, new ItemStack(item));
                            use(player, aimDown(player, clickedTop, cell.x, cell.z));
                            check(
                                    level.getBlockState(clickedTop.above()).is(type.getBlock()),
                                    type + ": enabled type did not grow by modifier-click");

                            checkEquals(
                                    0,
                                    automation
                                            .apply(automated)
                                            .insert(headroom, new ItemStack(item), false)
                                            .getCount(),
                                    type + ": enabled automation growth remainder");
                            check(
                                    level.getBlockState(automatedTop.above()).is(type.getBlock()),
                                    type + ": enabled type did not grow by automation");
                        });
            }
        } finally {
            player.setItemInHand(HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * At the configured maximum height a full run takes nothing more and offers automation no
     * headroom, while one more block of allowed height lets automation grow it. To reproduce
     * in-game: set {@code max_pile_height} to 1, run /ss reload, and fill a one-block Storage,
     * Singles, and Bar Stack. A hopper feeding each adds nothing, a modifier-click on its top adds
     * no block above, and the action bar says the stack is at its maximum height; after one stack
     * is taken out of the Storage Stack's top block, the same click deposits with no message. With
     * 2 and a full two-block run of each, the same holds. Raising the limit by one lets the hopper
     * grow each run by one block.
     *
     * @param helper the GameTest helper running this check
     * @param automation gives the loader's automation view of a stack block entity
     */
    public static void maximumHeightRefusesGrowthAndHidesHeadroom(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        ServerLevel level = helper.getLevel();
        List<Component> messages = new ArrayList<>();
        ServerPlayer player = messageRecorder(helper, messages);
        try {
            for (BlockType type : BlockType.values()) {
                Item item = GameTestScaffold.sampleItem(type);
                Vec3 cell = GameTestScaffold.cellBox(type, 0).getCenter();
                // A Storage block has 3 x 3 x 3 cells; Singles has 4 x 4 x 4 and Bar 8 layers of 8.
                int perBlock = type == BlockType.STORAGE_STACK ? 27 : 64;
                ServerGestureState.set(player, StackMode.valueOf(type.name()), true);
                for (int height = 1; height <= 2; height++) {
                    // Spaces each type's fixture column by declaration order; nothing is saved or
                    // sent.
                    @SuppressWarnings("EnumOrdinal")
                    BlockPos base = TARGET.east(3 * type.ordinal()).south(3 * (height - 1));
                    StackBlockEntity bottom = placeType(helper, type, base);
                    GameTestScaffold.fill(bottom, item);
                    StackBlockEntity top = bottom;
                    for (int above = 1; above < height; above++) {
                        top = placeType(helper, type, base.above(above));
                        GameTestScaffold.fill(top, item);
                    }
                    StackBlockEntity topBlock = top;
                    BlockPos topPos = top.getBlockPos();
                    int pinned = height;
                    String label = type + " at height " + pinned;
                    GameTestScaffold.Automation access = automation.apply(bottom);
                    GameTestScaffold.withPolicy(
                            Map.of(
                                    ServerConfig.Setting.MAX_PILE_HEIGHT,
                                    pinned,
                                    enableSetting(type),
                                    true),
                            () -> {
                                checkEquals(
                                        perBlock * pinned,
                                        access.slots(),
                                        label + ": advertised slots");
                                checkEquals(
                                        1,
                                        access.insertStacked(new ItemStack(item)).getCount(),
                                        label + ": full run took an automation insertion");
                                messages.clear();
                                player.setItemInHand(HAND, new ItemStack(item));
                                use(player, aimDown(player, topPos, cell.x, cell.z));
                                checkEquals(
                                        1,
                                        player.getMainHandItem().getCount(),
                                        label + ": full run took a deposit");
                                checkEquals(
                                        List.of("somestacks.message.maximum_height"),
                                        translationKeys(messages),
                                        label + ": refusal message");
                                check(
                                        level.getBlockState(topPos.above()).isAir(),
                                        label + ": run grew past its maximum");
                                if (type == BlockType.STORAGE_STACK) {
                                    ItemStack full = topBlock.getItems().getStackInSlot(0).copy();
                                    GameTestScaffold.seedSlot(
                                            topBlock.getItems(), 0, ItemStack.EMPTY);
                                    use(player, aimDown(player, topPos, cell.x, cell.z));
                                    check(
                                            player.getMainHandItem().isEmpty(),
                                            label + ": run with a free slot refused the deposit");
                                    checkEquals(
                                            1,
                                            messages.size(),
                                            label + ": accepted deposit sent a refusal message");
                                    GameTestScaffold.seedSlot(topBlock.getItems(), 0, full);
                                }
                            });
                    GameTestScaffold.withPolicy(
                            Map.of(
                                    ServerConfig.Setting.MAX_PILE_HEIGHT,
                                    pinned + 1,
                                    enableSetting(type),
                                    true),
                            () -> {
                                checkEquals(
                                        perBlock * (pinned + 1),
                                        access.slots(),
                                        label + ": advertised slots one below the maximum");
                                checkEquals(
                                        0,
                                        access.insert(perBlock * pinned, new ItemStack(item), false)
                                                .getCount(),
                                        label + ": automation growth remainder");
                                check(
                                        level.getBlockState(topPos.above()).is(type.getBlock()),
                                        label + ": run did not grow below its maximum");
                            });
                }
            }
        } finally {
            player.setItemInHand(HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * An item on {@code disable_items} is refused from players only, while a namespace on {@code
     * disable_mods} is refused from players and automation, and neither stops a player taking
     * stored contents out. To reproduce in-game: add {@code minecraft:dirt} to {@code
     * disable_items} and run /ss reload. Modifier-clicking a Storage Stack holding dirt, or the top
     * of a stone block, deposits and places nothing, keeps the dirt, and the action bar says dirt
     * is disabled; stone still deposits, and a hopper still feeds dirt in. Replace the entry with
     * {@code minecraft} on {@code disable_mods} and reload: the dirt click is refused with a
     * message naming the mod, the hopper stops, a hopper below still pulls stone out, and a plain
     * click still takes stone out. Clear both lists and reload: the dirt deposits.
     *
     * @param helper the GameTest helper running this check
     * @param automation gives the loader's automation view of a stack block entity
     */
    public static void deniedItemsRefuseDepositsAndOnlyModDenialStopsAutomation(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        ServerLevel level = helper.getLevel();
        List<Component> messages = new ArrayList<>();
        ServerPlayer player = messageRecorder(helper, messages);
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, TARGET);
        BlockPos pos = storage.getBlockPos();
        storage.getItems().insertItem(STORAGE_CENTER, new ItemStack(Items.STONE, 8));
        BlockPos support = helper.absolutePos(TARGET.east(3));
        level.setBlock(support, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        GameTestScaffold.Automation access = automation.apply(storage);
        ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
        try {
            GameTestScaffold.withPolicy(
                    Map.of(
                            ServerConfig.Setting.DISABLE_ITEMS,
                            List.of("minecraft:dirt"),
                            ServerConfig.Setting.DISABLE_MODS,
                            List.of()),
                    () -> {
                        player.setItemInHand(HAND, new ItemStack(Items.DIRT, 2));
                        click(player, pos, 0.5, 0.5, 0.5);
                        checkEquals(
                                0,
                                GameTestScaffold.count(storage.getItems(), Items.DIRT),
                                "Denied item was deposited");
                        use(player, aimDown(player, support, 0.5, 0.5));
                        check(
                                level.getBlockState(support.above()).isAir(),
                                "Denied item started a stack");
                        checkEquals(
                                2, player.getMainHandItem().getCount(), "Denial spent the hand");
                        checkEquals(
                                List.of(
                                        "somestacks.message.disabled_item",
                                        "somestacks.message.disabled_item"),
                                translationKeys(messages),
                                "Denied item messages");

                        player.setItemInHand(HAND, new ItemStack(Items.STONE, 2));
                        click(player, pos, 0.5, 0.5, 0.5);
                        check(
                                player.getMainHandItem().isEmpty(),
                                "Item denial refused a different item");
                        check(
                                access.insertStacked(new ItemStack(Items.DIRT, 3)).isEmpty(),
                                "Item denial reached automation");
                    });
            messages.clear();
            GameTestScaffold.withPolicy(
                    Map.of(
                            ServerConfig.Setting.DISABLE_ITEMS,
                            List.of(),
                            ServerConfig.Setting.DISABLE_MODS,
                            List.of("minecraft")),
                    () -> {
                        player.setItemInHand(HAND, new ItemStack(Items.DIRT, 2));
                        click(player, pos, 0.5, 0.5, 0.5);
                        checkEquals(
                                2,
                                player.getMainHandItem().getCount(),
                                "Mod denial spent the hand");
                        checkEquals(
                                List.of("somestacks.message.disabled_mod"),
                                translationKeys(messages),
                                "Denied mod message");
                        checkEquals(
                                1,
                                access.insertStacked(new ItemStack(Items.DIRT)).getCount(),
                                "Mod denial did not reach automation");
                        ItemStack pulled = access.extract(STORAGE_CENTER, 1, false);
                        check(
                                pulled.is(Items.STONE) && pulled.getCount() == 1,
                                "Mod denial stopped automation extraction");

                        player.setItemInHand(HAND, ItemStack.EMPTY);
                        ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
                        click(player, pos, 0.5, 0.5, 0.5);
                        checkEquals(
                                Items.STONE,
                                player.getMainHandItem().getItem(),
                                "Mod denial stopped extraction");
                        ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
                    });
            GameTestScaffold.withPolicy(
                    Map.of(
                            ServerConfig.Setting.DISABLE_ITEMS,
                            List.of(),
                            ServerConfig.Setting.DISABLE_MODS,
                            List.of()),
                    () -> {
                        int before = GameTestScaffold.count(storage.getItems(), Items.DIRT);
                        player.setItemInHand(HAND, new ItemStack(Items.DIRT, 2));
                        click(player, pos, 0.5, 0.5, 0.5);
                        checkEquals(
                                before + 2,
                                GameTestScaffold.count(storage.getItems(), Items.DIRT),
                                "Allowed dirt was refused");
                    });
        } finally {
            player.setItemInHand(HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * A loader's block-use denial, and Spectator mode, stop every gesture on an existing stack;
     * with neither, every gesture applies. To reproduce in-game: inside a claim that denies you
     * block use, modifier-click a Storage Stack holding dirt, plain-click it empty-handed, toggle
     * its permanence in Toggle Permanent mode, Shift-right-click it with a redstone torch, and
     * Shift-right-click a stored Singles item with a soul torch. Nothing changes and you keep the
     * dirt. Repeat in Spectator mode outside the claim: nothing changes. In Survival outside the
     * claim, the dirt goes in, the plain click takes stone out, the pile becomes permanent, the
     * block turns, and the item turns.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the Survival fake player holding the given main-hand stack
     * @param denial the loader's way of denying block use at a position
     */
    public static void blockUseDenialFreezesStackGestures(
            GameTestHelper helper,
            Function<ItemStack, ServerPlayer> playerFactory,
            BlockUseDenial denial) {
        ServerLevel level = helper.getLevel();
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, TARGET);
        SinglesStackBE singles = GameTestScaffold.placeSingles(helper, TARGET.east(3));
        storage.getItems().insertItem(STORAGE_CENTER, new ItemStack(Items.STONE, 8));
        check(singles.depositAt(0, new ItemStack(Items.STICK)), "Singles fixture deposit failed");
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        try {
            Runnable liftStorage = denial.denyAt(level, storage.getBlockPos());
            Runnable liftSingles = denial.denyAt(level, singles.getBlockPos());
            try {
                checkGesturesRefused(player, storage, singles, "Denied block use");
            } finally {
                liftStorage.run();
                liftSingles.run();
            }

            GameType before = player.gameMode.getGameModeForPlayer();
            player.setGameMode(GameType.SPECTATOR);
            try {
                checkGesturesRefused(player, storage, singles, "Spectator");
            } finally {
                player.setGameMode(before);
            }

            BlockPos pos = storage.getBlockPos();
            ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
            player.setItemInHand(HAND, new ItemStack(Items.DIRT, 4));
            click(player, pos, 0.5, 0.5, 0.5);
            checkEquals(
                    4, GameTestScaffold.count(storage.getItems(), Items.DIRT), "Allowed deposit");

            ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
            player.setItemInHand(HAND, ItemStack.EMPTY);
            click(player, pos, 0.5, 0.5, 0.5);
            checkEquals(8, player.getMainHandItem().getCount(), "Allowed extraction");

            ServerGestureState.set(player, StackMode.TOGGLE_PERMANENT, true);
            player.setItemInHand(HAND, ItemStack.EMPTY);
            click(player, pos, 0.5, 0.5, 0.5);
            check(
                    Objects.requireNonNull(storage.pile(), "Storage fixture pile").isPermanent(),
                    "Allowed permanence toggle");

            ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
            player.setShiftKeyDown(true);
            player.setItemInHand(HAND, new ItemStack(Items.REDSTONE_TORCH));
            click(player, pos, 0.5, 0.5, 0.5);
            checkEquals(1, storage.getRotation(), "Allowed block rotation");
            player.setItemInHand(HAND, new ItemStack(Items.SOUL_TORCH));
            click(player, singles.getBlockPos(), 0.125, 0.125, 0.125);
            checkEquals(1, singles.getCubeRotation(0), "Allowed item rotation");
        } finally {
            player.setShiftKeyDown(false);
            player.setItemInHand(HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
            StackInteractions.clearRotationSoundPacing(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * Drives the five stack gestures and checks that none of them changed anything. Every click
     * lands on a west face with open air beyond it, so a refused gesture whose held dirt or torch
     * vanilla still used would place it there and spend the hand.
     */
    private static void checkGesturesRefused(
            ServerPlayer player, StorageStackBE storage, SinglesStackBE singles, String label) {
        BlockPos pos = storage.getBlockPos();
        ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
        player.setItemInHand(HAND, new ItemStack(Items.DIRT, 4));
        click(player, pos, 0.5, 0.5, 0.5);
        checkEquals(4, player.getMainHandItem().getCount(), label + ": deposit spent the hand");
        checkEquals(
                0,
                GameTestScaffold.count(storage.getItems(), Items.DIRT),
                label + ": deposit reached the stack");

        ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
        player.setItemInHand(HAND, ItemStack.EMPTY);
        click(player, pos, 0.5, 0.5, 0.5);
        check(player.getMainHandItem().isEmpty(), label + ": extraction filled the hand");
        checkEquals(
                8,
                GameTestScaffold.count(storage.getItems(), Items.STONE),
                label + ": extraction took stored items");

        ServerGestureState.set(player, StackMode.TOGGLE_PERMANENT, true);
        click(player, pos, 0.5, 0.5, 0.5);
        check(
                !Objects.requireNonNull(storage.pile(), "Storage fixture pile").isPermanent(),
                label + ": permanence changed");

        ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
        player.setShiftKeyDown(true);
        try {
            player.setItemInHand(HAND, new ItemStack(Items.REDSTONE_TORCH));
            click(player, pos, 0.5, 0.5, 0.5);
            checkEquals(0, storage.getRotation(), label + ": block rotated");
            checkEquals(1, player.getMainHandItem().getCount(), label + ": torch was placed");
            player.setItemInHand(HAND, new ItemStack(Items.SOUL_TORCH));
            click(player, singles.getBlockPos(), 0.125, 0.125, 0.125);
            checkEquals(0, singles.getCubeRotation(0), label + ": item rotated");
            checkEquals(1, player.getMainHandItem().getCount(), label + ": soul torch was placed");
        } finally {
            player.setShiftKeyDown(false);
            player.setItemInHand(HAND, ItemStack.EMPTY);
        }
    }

    /**
     * A sneaking permanence toggle applies whatever the off hand holds, and once per click. To
     * reproduce in-game: select Toggle Permanent mode, hold a torch in the off hand and nothing in
     * the main hand, and Shift-right-click a Storage Stack while holding the Stack Modifier. The
     * pile becomes permanent and the torch stays in the hand. Empty the off hand and repeat: the
     * pile becomes temporary again.
     *
     * <p>Vanilla skips the block's own use for a sneaking player holding anything in either hand,
     * so the off-hand torch sends the first click past the block, and the gesture must apply from
     * the loader's click hook. With both hands empty the block's use runs as well, and the second
     * click guards against the toggle applying in both places.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     */
    public static void sneakingPermanenceToggleIgnoresTheOffHand(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, TARGET);
        storage.getItems().insertItem(STORAGE_CENTER, new ItemStack(Items.STONE, 8));
        BlockPos pos = storage.getBlockPos();
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        ServerGestureState.set(player, StackMode.TOGGLE_PERMANENT, true);
        player.setShiftKeyDown(true);
        try {
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH));
            check(click(player, pos, 0.5, 0.5, 0.5), "Off-hand torch toggle was not consumed");
            check(
                    Objects.requireNonNull(storage.pile(), "Storage pile did not resolve")
                            .isPermanent(),
                    "Toggle with an off-hand torch did not make the pile permanent");
            checkEquals(1, player.getOffhandItem().getCount(), "Off-hand torch was used");

            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            check(click(player, pos, 0.5, 0.5, 0.5), "Empty-handed toggle was not consumed");
            check(
                    !Objects.requireNonNull(storage.pile(), "Storage pile did not resolve")
                            .isPermanent(),
                    "Empty-handed toggle did not toggle exactly once");
        } finally {
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    private static ServerConfig.Setting enableSetting(BlockType type) {
        return switch (type) {
            case STORAGE_STACK -> ServerConfig.Setting.ENABLE_STORAGE_STACK_BLOCK;
            case SINGLES_STACK -> ServerConfig.Setting.ENABLE_SINGLES_STACK_BLOCK;
            case BAR_STACK -> ServerConfig.Setting.ENABLE_BAR_STACK_BLOCK;
        };
    }

    private static StackBlockEntity placeType(
            GameTestHelper helper, BlockType type, BlockPos relative) {
        return GameTestScaffold.place(helper, relative, type.getBlock(), StackBlockEntity.class);
    }

    /**
     * In Adventure mode, placing a stack and growing a Storage pile answer to the same build check.
     * To reproduce in-game: in Adventure mode, select Storage and modifier-click the top of a stone
     * block holding plain dirt: nothing is placed. Hold dirt whose {@code can_place_on} names stone
     * and Storage Stack, and the same click places a Storage Stack holding it. Fill that stack with
     * full stacks of stone and modifier-click it holding plain dirt: it does not grow. Holding the
     * {@code can_place_on} dirt, the same click grows a block above holding that dirt.
     *
     * @param helper the GameTest helper running this check
     */
    public static void adventurePlacementAndGrowthShareTheBuildCheck(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = messageRecorder(helper, new ArrayList<>());
        player.getAbilities().mayBuild = false;
        BlockPos support = helper.absolutePos(TARGET.east());
        BlockPos base = support.above();
        BlockPos grown = base.above();
        level.setBlock(support, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        BlockHitResult top =
                new BlockHitResult(
                        Vec3.atCenterOf(support).add(0, 0.5, 0), Direction.UP, support, false);
        ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
        try {
            GameTestScaffold.withPolicy(
                    Map.of(
                            ServerConfig.Setting.MAX_PILE_HEIGHT,
                            2,
                            ServerConfig.Setting.ENABLE_STORAGE_STACK_BLOCK,
                            true),
                    () -> {
                        player.setItemInHand(HAND, new ItemStack(Items.DIRT, 2));
                        use(player, top);
                        check(level.getBlockState(base).isAir(), "Placed without can_place_on");
                        checkEquals(
                                2, player.getMainHandItem().getCount(), "Refusal spent the hand");

                        player.setItemInHand(HAND, placeableDirt(level, 2));
                        use(player, top);
                        check(
                                level.getBlockEntity(base) instanceof StorageStackBE,
                                "can_place_on placement was refused");

                        StorageStackBE storage =
                                (StorageStackBE)
                                        Objects.requireNonNull(
                                                level.getBlockEntity(base), "Placed Storage Stack");
                        for (int slot = 0; slot < StorageStackBE.SLOTS; slot++) {
                            storage.getItems().setStackInSlot(slot, new ItemStack(Items.STONE, 64));
                        }
                        player.setItemInHand(HAND, new ItemStack(Items.DIRT, 2));
                        click(player, base, 0.5, 0.5, 0.5);
                        check(level.getBlockState(grown).isAir(), "Grew without can_place_on");
                        checkEquals(
                                2,
                                player.getMainHandItem().getCount(),
                                "Refused growth spent the hand");

                        player.setItemInHand(HAND, placeableDirt(level, 2));
                        click(player, base, 0.5, 0.5, 0.5);
                        check(
                                level.getBlockEntity(grown) instanceof StorageStackBE,
                                "can_place_on growth was refused");
                        checkEquals(
                                2,
                                GameTestScaffold.heldAt(helper, grown, Items.DIRT),
                                "Grown block contents");
                    });
        } finally {
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * Dirt an Adventure mode player may place against stone and against a Storage Stack, decoded
     * from the same {@code can_place_on} data a {@code /give} command carries.
     */
    private static ItemStack placeableDirt(ServerLevel level, int count) {
        JsonArray blocks = new JsonArray();
        blocks.add(BuiltInRegistries.BLOCK.getKey(Blocks.STONE).toString());
        blocks.add(BuiltInRegistries.BLOCK.getKey(CommonRegistry.storageStackBlock()).toString());
        JsonObject predicate = new JsonObject();
        predicate.add("blocks", blocks);
        ItemStack stack = new ItemStack(Items.DIRT, count);
        stack.set(
                DataComponents.CAN_PLACE_ON,
                DataComponents.CAN_PLACE_ON
                        .codecOrThrow()
                        .parse(
                                RegistryOps.create(JsonOps.INSTANCE, level.registryAccess()),
                                predicate)
                        .getOrThrow());
        return stack;
    }

    /**
     * Bar admits only ingots through a gesture deposit, including the first one that would start a
     * Bar Stack. To reproduce in-game: select Bar and modifier-click the side of an empty Bar Stack
     * holding dirt, then the top of a stone block. Nothing moves, no Bar Stack appears, and the
     * hand keeps the dirt; the side click holding an ingot deposits one.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the Survival fake player holding the given main-hand stack
     */
    public static void barGestureDepositRefusesNonIngots(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        ServerLevel level = helper.getLevel();
        BarStackBE bars = GameTestScaffold.placeBar(helper, TARGET);
        BlockPos support = helper.absolutePos(TARGET.east(3));
        level.setBlock(support, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.DIRT, 2));
        ServerGestureState.set(player, StackMode.BAR_STACK, true);
        try {
            click(player, bars.getBlockPos(), 0.0625, 0.0625, 0.125);
            checkEquals(0, GameTestScaffold.occupied(bars.getItems()), "Bar took a non-ingot");
            checkEquals(2, player.getMainHandItem().getCount(), "Refused deposit spent the hand");
            use(player, aimDown(player, support, 0.5, 0.5));
            check(level.getBlockState(support.above()).isAir(), "A non-ingot started a Bar Stack");
            checkEquals(2, player.getMainHandItem().getCount(), "Refused placement spent the hand");

            player.setItemInHand(HAND, new ItemStack(GameTestScaffold.firstBarItem(), 2));
            click(player, bars.getBlockPos(), 0.0625, 0.0625, 0.125);
            checkEquals(1, GameTestScaffold.occupied(bars.getItems()), "Bar refused an ingot");
            checkEquals(1, player.getMainHandItem().getCount(), "Deposit did not spend one ingot");
        } finally {
            player.setItemInHand(HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /** A player outside the level that records its action-bar and chat messages. */
    private static ServerPlayer messageRecorder(GameTestHelper helper, List<Component> messages) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player =
                new ServerPlayer(
                        level.getServer(),
                        level,
                        new GameProfile(UUID.randomUUID(), "[SSMessages]"),
                        ClientInformation.createDefault()) {
                    @Override
                    public void sendOverlayMessage(Component message) {
                        messages.add(message);
                    }
                };
        // A new player takes the GameTest world's Creative abilities, and Creative use leaves the
        // hand unspent. setGameMode would send through the connection this player lacks.
        GameType.SURVIVAL.updatePlayerAbilities(player.getAbilities());
        return player;
    }

    private static List<String> translationKeys(List<Component> messages) {
        List<String> keys = new ArrayList<>();
        for (Component message : messages) {
            keys.add(
                    message.getContents() instanceof TranslatableContents translatable
                            ? translatable.getKey()
                            : message.getString());
        }
        return keys;
    }

    /**
     * A click on the west side of {@code pos} through the block-local point, with the player's eye
     * two blocks west at the point's height and depth, so the view ray runs east through the point.
     *
     * @param player the clicking player, moved into position
     * @param pos the absolute position of the clicked block
     * @param localX the block-local x of the clicked point
     * @param localY the block-local y of the clicked point
     * @param localZ the block-local z of the clicked point
     * @return the hit to pass to {@link #use}
     */
    public static BlockHitResult aim(
            ServerPlayer player, BlockPos pos, double localX, double localY, double localZ) {
        Vec3 point = new Vec3(pos.getX() + localX, pos.getY() + localY, pos.getZ() + localZ);
        player.setPos(pos.getX() - 2.0, point.y - player.getEyeHeight(), point.z);
        return new BlockHitResult(point, Direction.WEST, pos, false);
    }

    /**
     * {@link #aim} through the center of a block-local box, such as one stack cell.
     *
     * @param player the clicking player, moved into position
     * @param pos the absolute position of the clicked block
     * @param localBox the block-local box to click through
     * @return the hit to pass to {@link #use}
     */
    public static BlockHitResult aimAt(ServerPlayer player, BlockPos pos, AABB localBox) {
        Vec3 center = localBox.getCenter();
        return aim(player, pos, center.x, center.y, center.z);
    }

    /**
     * A click on the top face of {@code pos} at the block-local column, with the player's eye one
     * block above that face, so the view ray runs straight down through the column.
     *
     * @param player the clicking player, moved into position
     * @param pos the absolute position of the clicked block
     * @param localX the block-local x of the column
     * @param localZ the block-local z of the column
     * @return the hit to pass to {@link #use}
     */
    public static BlockHitResult aimDown(
            ServerPlayer player, BlockPos pos, double localX, double localZ) {
        Vec3 point = new Vec3(pos.getX() + localX, pos.getY() + 1.0, pos.getZ() + localZ);
        player.setPos(point.x, point.y + 1.0 - player.getEyeHeight(), point.z);
        return new BlockHitResult(point, Direction.UP, pos, false);
    }

    private static boolean click(
            ServerPlayer player, BlockPos pos, double localX, double localY, double localZ) {
        return use(player, aim(player, pos, localX, localY, localZ));
    }

    /**
     * Runs vanilla's server block use with the main hand, the path a player's right-click on a
     * block takes: NeoForge posts {@code RightClickBlock} and Fabric invokes {@code
     * UseBlockCallback} first, then the clicked block's own use runs unless a listener stopped it.
     * Returns whether the click was consumed.
     *
     * @param player the clicking player
     * @param hit the click's hit
     * @return whether the click was consumed
     */
    public static boolean use(ServerPlayer player, BlockHitResult hit) {
        return player.gameMode
                .useItemOn(player, player.level(), player.getMainHandItem(), HAND, hit)
                .consumesAction();
    }
}
