package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.putCowIn;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StackBlock;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.block.StoragePile;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.server.EditAuthority;
import com.github.crittscott.somestacks.server.ServerGestureState;
import com.github.crittscott.somestacks.server.StackInteractions;
import com.github.crittscott.somestacks.server.WorldEdits;
import com.github.crittscott.somestacks.util.BarCubeIdx;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;
import com.github.crittscott.somestacks.util.StackMode;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javax.annotation.Nullable;

/** Loader-neutral placement and player-deposit protection scenarios. */
public final class ProtectionChecks {
    private ProtectionChecks() {}

    /**
     * Adventure players may take the last item out of a stack, but the emptied block stays, since
     * they may not break it; in Survival the same click removes the emptied block. To reproduce
     * in-game: in Adventure mode, plain-click a Singles Stack holding one apple with an empty hand.
     * The apple comes into the hand and the empty block remains. In Survival, the same click on
     * another such Singles Stack takes the apple and the block disappears.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     */
    public static void adventureExtractionKeepsEmptyBlock(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        SinglesStackBE kept = GameTestScaffold.placeSingles(helper, ORIGIN);
        SinglesStackBE removed = GameTestScaffold.placeSingles(helper, ORIGIN.east(3));
        kept.getItems().setStackInSlot(0, new ItemStack(Items.APPLE));
        removed.getItems().setStackInSlot(0, new ItemStack(Items.APPLE));
        BlockPos removedPos = removed.getBlockPos();
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        GameType previous = player.gameMode.getGameModeForPlayer();
        try {
            player.setGameMode(GameType.ADVENTURE);
            InteractionChecks.use(
                    player, InteractionChecks.aim(player, kept.getBlockPos(), 0.125, 0.125, 0.125));
            player.setGameMode(previous);
            checkEquals(Items.APPLE, player.getMainHandItem().getItem(), "Adventure extraction");
            // The same live block entity must remain; an equal replacement would not.
            @SuppressWarnings("ReferenceEquality")
            boolean stayed = helper.getLevel().getBlockEntity(kept.getBlockPos()) == kept;
            check(stayed, "Adventure cleanup removed the emptied block");
            check(kept.isEmpty(), "Adventure extraction left the item behind");

            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            InteractionChecks.use(
                    player, InteractionChecks.aim(player, removedPos, 0.125, 0.125, 0.125));
            checkEquals(Items.APPLE, player.getMainHandItem().getItem(), "Survival extraction");
            check(
                    helper.getLevel().getBlockState(removedPos).isAir(),
                    "Survival extraction kept the emptied block");
        } finally {
            player.setGameMode(previous);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
        helper.succeed();
    }

    /**
     * In Adventure mode the rotation and permanence gestures change nothing, while extraction and
     * deposit still work; in Survival the toggle and the rotations apply. To reproduce in-game: in
     * Adventure mode, beside a Storage Stack holding three stone and a Singles Stack holding one
     * stone, sneak and right-click the Storage Stack with a redstone torch, and sneak and
     * right-click the Singles stone with a soul torch: neither the block nor the stone turns and no
     * rotation message appears. Select Toggle Permanent and, not sneaking, modifier-click the
     * Storage Stack with an empty hand: no Permanent message appears. Release the modifier and
     * plain-click it: the three stone come into the hand. Select Storage and modifier-click it
     * holding a stick: the stick goes in. Back in Survival, the toggle says Permanent and both
     * torches turn their targets.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     */
    public static void adventureModeRefusesRotationAndPermanenceButNotDepositOrExtraction(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, ORIGIN);
        SinglesStackBE singles = GameTestScaffold.placeSingles(helper, ORIGIN.east(3));
        storage.getItems()
                .setStackInSlot(InteractionChecks.STORAGE_CENTER, new ItemStack(Items.STONE, 3));
        singles.getItems().setStackInSlot(0, new ItemStack(Items.STONE));
        BlockPos pile = storage.getBlockPos();
        BlockPos cell = singles.getBlockPos();
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        GameType previous = player.gameMode.getGameModeForPlayer();
        try {
            player.setGameMode(GameType.ADVENTURE);
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.REDSTONE_TORCH));
            InteractionChecks.use(player, InteractionChecks.aim(player, pile, 0.5, 0.5, 0.5));
            checkEquals(0, storage.getRotation(), "Adventure redstone torch rotated the block");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SOUL_TORCH));
            InteractionChecks.use(player, InteractionChecks.aim(player, cell, 0.125, 0.125, 0.125));
            checkEquals(0, singles.getCubeRotation(0), "Adventure soul torch rotated the item");

            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            ServerGestureState.set(player, StackMode.TOGGLE_PERMANENT, true);
            check(
                    InteractionChecks.use(
                            player, InteractionChecks.aim(player, pile, 0.5, 0.5, 0.5)),
                    "Adventure permanence click was not consumed");
            check(!storage.isPermanent(), "Adventure toggle made the pile permanent");

            ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
            InteractionChecks.use(player, InteractionChecks.aim(player, pile, 0.5, 0.5, 0.5));
            checkEquals(Items.STONE, player.getMainHandItem().getItem(), "Adventure extraction");
            checkEquals(3, player.getMainHandItem().getCount(), "Adventure extraction count");

            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
            ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
            InteractionChecks.use(player, InteractionChecks.aim(player, pile, 0.5, 0.5, 0.5));
            checkEquals(
                    1,
                    GameTestScaffold.count(storage.getItems(), Items.STICK),
                    "Adventure deposit refused");
            player.setGameMode(previous);

            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            ServerGestureState.set(player, StackMode.TOGGLE_PERMANENT, true);
            InteractionChecks.use(player, InteractionChecks.aim(player, pile, 0.5, 0.5, 0.5));
            check(storage.isPermanent(), "Survival toggle refused");
            ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.REDSTONE_TORCH));
            InteractionChecks.use(player, InteractionChecks.aim(player, pile, 0.5, 0.5, 0.5));
            checkEquals(1, storage.getRotation(), "Survival block rotation refused");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SOUL_TORCH));
            InteractionChecks.use(player, InteractionChecks.aim(player, cell, 0.125, 0.125, 0.125));
            checkEquals(1, singles.getCubeRotation(0), "Survival item rotation refused");
        } finally {
            player.setGameMode(previous);
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
            StackInteractions.clearRotationSoundPacing(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * Ordinary new placement replaces clicked vegetation instead of floating above it. To reproduce
     * in-game: hold dirt and the modifier in Storage mode and click short grass, thin snow, then
     * full snow from above. Grass and thin snow are replaced; full snow stays below the new stack.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     */
    public static void placementReplacesClickedVegetation(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        var level = helper.getLevel();
        BlockPos target = helper.absolutePos(ORIGIN);
        level.setBlock(target.below(), Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(target, Blocks.SHORT_GRASS.defaultBlockState(), Block.UPDATE_ALL);
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.DIRT));
        ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
        try {
            check(
                    InteractionChecks.use(
                            player, InteractionChecks.aimDown(player, target, 0.5, 0.5)),
                    "Placement gesture was not consumed");
            check(
                    level.getBlockState(target).is(CommonRegistry.storageStackBlock()),
                    "Clicked grass was not replaced");
            check(level.getBlockState(target.above()).isAir(), "Placement floated above the grass");
            check(player.getMainHandItem().isEmpty(), "Successful placement did not consume dirt");
            for (int layers : new int[] {1, 8}) {
                BlockPos snow = target.east(layers == 1 ? 3 : 6);
                level.setBlock(snow.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
                var snowState =
                        Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers);
                level.setBlock(snow, snowState, Block.UPDATE_ALL);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT));
                check(
                        InteractionChecks.use(
                                player, InteractionChecks.aimDown(player, snow, 0.5, 0.5)),
                        "Snow placement gesture was not consumed");
                BlockPos placed = layers == 1 ? snow : snow.above();
                check(
                        level.getBlockState(placed).is(CommonRegistry.storageStackBlock()),
                        "Snow placement chose the wrong destination at " + layers + " layers");
                if (layers == 8)
                    check(level.getBlockState(snow).equals(snowState), "Full snow was overwritten");
            }
        } finally {
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * Every loader attributes automation to the same [SomeStacks] profile. To reproduce in-game:
     * configure a claim or logging mod to report the actor for machine-driven stack growth or
     * cleanup. It reports [SomeStacks] with the shared profile identity.
     *
     * @param helper the GameTest helper running this check
     */
    public static void automationUsesSharedIdentity(GameTestHelper helper) {
        var actual = WorldEdits.automationActor(helper.getLevel()).getGameProfile();
        checkEquals(EditAuthority.AUTOMATION_PROFILE.id(), actual.id(), "Automation UUID");
        checkEquals(EditAuthority.AUTOMATION_PROFILE.name(), actual.name(), "Automation name");
        helper.succeed();
    }

    /**
     * Checked world edits place inside build height and reject positions outside it. To reproduce
     * in-game: grow or place a stack in ordinary space, then attempt the same edit at the world's
     * vertical limit. Only the in-bounds placement succeeds.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     */
    public static void checkedPlacementPlacesInBoundsAndRejectsOutsideBuildHeight(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        BlockPos valid = helper.absolutePos(ORIGIN);
        BlockPos invalid = new BlockPos(valid.getX(), level.getMinY() - 1, valid.getZ());

        check(
                WorldEdits.placeChecked(
                        player,
                        level,
                        valid,
                        Blocks.STONE.defaultBlockState(),
                        Direction.DOWN,
                        Shapes.block()),
                "Valid checked placement was rejected");
        check(
                level.getBlockState(valid).is(Blocks.STONE),
                "Valid checked placement did not change the world");
        check(
                !WorldEdits.placeChecked(
                        player,
                        level,
                        invalid,
                        Blocks.STONE.defaultBlockState(),
                        Direction.DOWN,
                        Shapes.block()),
                "Out-of-height checked placement was accepted");
        helper.succeed();
    }

    /**
     * Stack placement refuses a living entity intersecting its final collision shape. To reproduce
     * in-game: stand or put a mob in the occupied part of a proposed stack and try to place or grow
     * it. No stack block appears.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     */
    public static void checkedPlacementRejectsAnObstructingEntity(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        BlockPos target = helper.absolutePos(ORIGIN);
        putCowIn(helper, ORIGIN);

        check(
                !WorldEdits.placeChecked(
                        player,
                        level,
                        target,
                        Blocks.STONE.defaultBlockState(),
                        Direction.DOWN,
                        Shapes.block()),
                "Entity-obstructed checked placement was accepted");
        helper.assertBlockNotPresent(Blocks.STONE, ORIGIN);
        helper.succeed();
    }

    /**
     * Creative deposits fill a stack without consuming the held items. To reproduce in-game: switch
     * to Creative, hold the modifier, and deposit a full held stack into Storage. Storage receives
     * the items while the hand retains its original count.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     */
    public static void creativeDepositFillsTheStackWithoutSpendingTheHand(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.DIRT, 64));
        BlockPos target = helper.absolutePos(ORIGIN);
        GameTestScaffold.placeStorage(helper, ORIGIN);

        player.getAbilities().instabuild = true;
        ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
        try {
            InteractionChecks.use(player, centerHit(target));
            checkEquals(
                    64,
                    player.getMainHandItem().getCount(),
                    "A creative deposit spent the held stack");
        } finally {
            player.getAbilities().instabuild = false;
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }

        checkEquals(
                64,
                GameTestScaffold.heldAt(helper, target, Items.DIRT),
                "Creative deposit did not reach the stack");
        helper.succeed();
    }

    /**
     * Placing a stack into water waterlogs it instead of removing the fluid. To reproduce in-game:
     * hold the modifier and place a new stack into a water source. The block appears waterlogged
     * and the water remains present.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     */
    public static void placementIntoWaterKeepsTheWater(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.DIRT, 64));
        BlockPos target = helper.absolutePos(ORIGIN);
        level.setBlock(target, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        BlockPos support = target.below();
        level.setBlock(support, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);

        ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
        try {
            InteractionChecks.use(player, InteractionChecks.aimDown(player, support, 0.5, 0.5));
        } finally {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }

        helper.assertBlockPresent(CommonRegistry.storageStackBlock(), ORIGIN);
        check(
                level.getBlockState(target).getValue(StackBlock.WATERLOGGED),
                "A stack placed into water was not waterlogged");
        // Fluids.WATER is the registered singleton every water fluid state reports.
        @SuppressWarnings("ReferenceEquality")
        boolean keptWater = level.getFluidState(target).getType() == Fluids.WATER;
        check(keptWater, "A stack placed into water swallowed the water");
        helper.succeed();
    }

    /**
     * Placing a stack and growing a Storage pile by hand count as placing a block for advancements;
     * automated growth does not. To reproduce in-game: install a data pack with a {@code
     * minecraft:placed_block} advancement for {@code somestacks:storage_stack_block}, then hold the
     * modifier and place a Storage Stack. The advancement is awarded; revoke it, fill the pile and
     * deposit once more, and growing the pile awards it again. A hopper feeding a full pile grows
     * it without awarding anything.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     */
    public static void playerPlacementAndGrowthAwardPlacedBlock(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        ServerLevel level = helper.getLevel();
        AdvancementHolder advancement =
                Objects.requireNonNull(
                        level.getServer()
                                .getAdvancements()
                                .get(
                                        Identifier.fromNamespaceAndPath(
                                                "somestacks_gametest", "placed_storage_stack")),
                        "The placed-block test advancement is not loaded");
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.DIRT, 64));
        PlayerAdvancements advancements = player.getAdvancements();
        BlockPos target = helper.absolutePos(ORIGIN);
        BlockPos support = target.below();
        level.setBlock(support, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);

        advancements.revoke(advancement, "placed");
        ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
        try {
            StackInteractions.handleUnroutedClick(
                    player,
                    InteractionHand.MAIN_HAND,
                    new BlockHitResult(
                            new Vec3(
                                    support.getX() + 0.5,
                                    support.getY() + 1.0,
                                    support.getZ() + 0.5),
                            Direction.UP,
                            support,
                            false),
                    true,
                    true);
        } finally {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }
        helper.assertBlockPresent(CommonRegistry.storageStackBlock(), ORIGIN);
        check(
                advancements.getOrStartProgress(advancement).isDone(),
                "Placing a stack did not trigger the placed-block criterion");

        StorageStackBE base =
                (StorageStackBE)
                        Objects.requireNonNull(
                                level.getBlockEntity(target), "Placed Storage Stack at origin");
        fillStorage(base);
        advancements.revoke(advancement, "placed");
        base.deposit(new ItemStack(Items.DIRT), player);
        helper.assertBlockPresent(CommonRegistry.storageStackBlock(), ORIGIN.above());
        check(
                advancements.getOrStartProgress(advancement).isDone(),
                "Player-driven growth did not trigger the placed-block criterion");

        fillStorage(
                (StorageStackBE)
                        Objects.requireNonNull(
                                level.getBlockEntity(target.above()),
                                "Grown Storage Stack above origin"));
        advancements.revoke(advancement, "placed");
        base.deposit(new ItemStack(Items.DIRT), null);
        helper.assertBlockPresent(CommonRegistry.storageStackBlock(), ORIGIN.above(2));
        check(
                !advancements.getOrStartProgress(advancement).isDone(),
                "Automated growth triggered the player's placed-block criterion");

        advancements.revoke(advancement, "placed");
        helper.succeed();
    }

    private static void fillStorage(StorageStackBE storage) {
        for (int slot = 0; slot < StorageStackBE.SLOTS; slot++) {
            storage.getItems().insertItem(slot, new ItemStack(Items.DIRT, 64));
        }
    }

    /**
     * Exercises neighboring and direct deposits under the loader's destination policy.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     * @param neighborAllowed whether the loader's destination policy is expected to let a click on
     *     a neighboring block deposit into the stack
     */
    public static void checkAdjacentAndDirectDeposits(
            GameTestHelper helper,
            Function<ItemStack, ServerPlayer> playerFactory,
            boolean neighborAllowed) {
        var singles = GameTestScaffold.placeSingles(helper, ORIGIN);
        BlockPos target = singles.getBlockPos();
        BlockPos neighbor = target.west();
        helper.getLevel().setBlock(neighbor, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.STONE, 2));
        player.setPos(
                neighbor.getX() - 2.0,
                target.getY() + 0.125 - player.getEyeHeight(),
                target.getZ() + 0.125);
        ServerGestureState.set(player, StackMode.SINGLES_STACK, true);
        try {
            check(
                    InteractionChecks.use(
                            player,
                            new BlockHitResult(
                                    new Vec3(
                                            target.getX(),
                                            target.getY() + 0.125,
                                            target.getZ() + 0.125),
                                    Direction.EAST,
                                    neighbor,
                                    false)),
                    "Neighbor gesture was not consumed");
            checkEquals(neighborAllowed, !singles.isEmpty(), "Neighbor deposit policy");
            checkEquals(
                    neighborAllowed ? 1 : 2,
                    player.getMainHandItem().getCount(),
                    "Neighbor deposit hand");
            if (neighborAllowed) return;
            helper.getLevel().removeBlock(neighbor, false);
            // The service, not a real click: the loaders' destination observers would see a real
            // click on the stack as a consultation without its guard.
            check(
                    StackInteractions.handleExistingStack(
                            player,
                            InteractionHand.MAIN_HAND,
                            new BlockHitResult(
                                    new Vec3(
                                            target.getX() + 0.125,
                                            target.getY() + 0.125,
                                            target.getZ() + 0.125),
                                    Direction.WEST,
                                    target,
                                    false),
                            BlockType.SINGLES_STACK),
                    "Direct deposit gesture was not consumed");
            check(!singles.isEmpty(), "Direct click failed to deposit");
            checkEquals(1, player.getMainHandItem().getCount(), "Direct deposit hand");
        } finally {
            ServerGestureState.clear(player.getUUID());
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
    }

    /**
     * Empty grounded cells remain depositable beside occupied cells in both stack types. To
     * reproduce in-game: place a Singles or Bar Stack on stone, put an item in one bottom cell,
     * then hold the modifier and aim down through two other empty bottom cells at the stone. Each
     * deposit fills the aimed cell without changing the first item or adding an upper layer.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     */
    public static void adjacentDepositsFillGroundedCells(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        var singles = GameTestScaffold.placeSingles(helper, ORIGIN);
        var bars = GameTestScaffold.placeBar(helper, ORIGIN.east(3));
        ItemStack singleItem = new ItemStack(Items.STONE);
        ItemStack barItem = new ItemStack(GameTestScaffold.firstBarItem());
        for (var be : List.of(singles, bars)) {
            // Tells apart the two live fixture block entities this loop visits.
            @SuppressWarnings("ReferenceEquality")
            boolean isSingles = be == singles;
            ItemStack item = isSingles ? singleItem : barItem;
            be.getItems().setStackInSlot(0, item.copy());
            BlockPos target = be.getBlockPos();
            BlockPos support = target.below();
            helper.getLevel().setBlock(support, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            ServerPlayer player = playerFactory.apply(item.copyWithCount(2));
            ServerGestureState.set(player, StackMode.SINGLES_STACK, true);
            try {
                for (int slot = 1; slot <= 2; slot++) {
                    var box =
                            (isSingles
                                            ? SinglesCubeIdx.GRID.localShape(slot, 0)
                                            : BarCubeIdx.shapeFor(slot))
                                    .bounds();
                    double x = target.getX() + (box.minX + box.maxX) / 2;
                    double z = target.getZ() + (box.minZ + box.maxZ) / 2;
                    player.setPos(x, target.getY() + 2 - player.getEyeHeight(), z);
                    check(
                            InteractionChecks.use(
                                    player,
                                    new BlockHitResult(
                                            new Vec3(x, target.getY(), z),
                                            Direction.UP,
                                            support,
                                            false)),
                            "Grounded deposit was not consumed");
                    check(
                            !be.getItems().getStackInSlot(slot).isEmpty(),
                            "Aimed grounded cell stayed empty");
                    checkEquals(
                            2 - slot, player.getMainHandItem().getCount(), "Grounded deposit hand");
                }
                check(
                        ItemStack.matches(item, be.getItems().getStackInSlot(0)),
                        "Grounded deposits changed the first item");
                checkEquals(
                        3,
                        GameTestScaffold.occupied(be.getItems()),
                        "Grounded deposits filled unintended cells");
            } finally {
                ServerGestureState.clear(player.getUUID());
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            }
        }
        helper.succeed();
    }

    /**
     * Neighbor deposits consult protection at the destination through the loader's block-use event
     * and honor its cancellation or either use denial. To reproduce in-game: hold the modifier and
     * click the support beneath an empty Singles cell; it fills when allowed and preserves the held
     * item when a claim denies use.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     * @param probe listens to the loader's block-use event
     */
    public static void adjacentStackConsultsDestinationProtection(
            GameTestHelper helper,
            Function<ItemStack, ServerPlayer> playerFactory,
            BlockUseProbe probe) {
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        BlockPos target = helper.absolutePos(ORIGIN);
        AtomicInteger clicks = new AtomicInteger();
        AtomicReference<BlockUseRefusal> refusal = new AtomicReference<>(BlockUseRefusal.NONE);
        Runnable unregister =
                probe.probe(
                        helper.getLevel(),
                        target,
                        () -> {
                            clicks.incrementAndGet();
                            check(
                                    WorldEdits.isConsultingAdjacent(),
                                    "Destination consultation lacks its gesture guard");
                            return refusal.get();
                        });
        try {
            check(WorldEdits.mayUseAdjacent(player, target), "Allowed destination was refused");
            checkEquals(1, clicks.get(), "Destination consultation count");
            helper.getLevel().removeBlock(target, false);
            checkAdjacentAndDirectDeposits(helper, playerFactory, true);
            for (BlockUseRefusal reason :
                    List.of(
                            BlockUseRefusal.CANCEL,
                            BlockUseRefusal.DENY_BLOCK_USE,
                            BlockUseRefusal.DENY_ITEM_USE)) {
                refusal.set(reason);
                check(
                        !WorldEdits.mayUseAdjacent(player, target),
                        "Destination denial was ignored: " + reason);
                helper.getLevel().removeBlock(target, false);
                checkAdjacentAndDirectDeposits(helper, playerFactory, false);
            }
            check(!WorldEdits.isConsultingAdjacent(), "Destination consultation guard leaked");
        } finally {
            unregister.run();
        }
        helper.succeed();
    }

    /** How a block-use probe answers a click: let it through, or refuse it one of three ways. */
    public enum BlockUseRefusal {
        /** Lets the click through. */
        NONE,
        /** Cancels the whole block-use event. */
        CANCEL,
        /** Denies block use only. */
        DENY_BLOCK_USE,
        /** Denies item use only. */
        DENY_ITEM_USE
    }

    /** A listener on the loader's block-use event at one position. */
    @FunctionalInterface
    public interface BlockUseProbe {
        /**
         * Listens to the loader's block-use event at {@code pos}, as a claim mod does.
         *
         * @param level the level to listen in
         * @param pos the clicked position, in world coordinates
         * @param onClick runs for each click there and returns how the listener answers it
         * @return an action that unregisters the listener
         */
        Runnable probe(ServerLevel level, BlockPos pos, Supplier<BlockUseRefusal> onClick);
    }

    /** A listener on the loader's neighbor-notification event at one position. */
    @FunctionalInterface
    public interface NeighborObserver {
        /**
         * Listens to the loader's event for the neighbor notifications a change at {@code pos}
         * posts.
         *
         * @param level the level to listen in
         * @param pos the changed position, in world coordinates
         * @param notified runs for each such notification
         * @return an action that unregisters the listener
         */
        Runnable observe(ServerLevel level, BlockPos pos, Runnable notified);
    }

    /** A listener on the loader's place event, which names the block placed against. */
    @FunctionalInterface
    public interface PlacementObserver {
        /**
         * Listens to every placement the loader's place event reports in {@code level}, as a
         * protection or logging mod does.
         *
         * @param level the level to listen in
         * @param listener receives each placement's position, in world coordinates, and the block
         *     it was placed against, and answers whether it may stand; a false answer cancels the
         *     event
         * @return an action that unregisters the listener
         */
        Runnable observe(ServerLevel level, BiPredicate<BlockPos, BlockState> listener);
    }

    /** A loader placement refusal whose returned action lifts it. */
    @FunctionalInterface
    public interface PlacementVeto {
        /**
         * Refuses every placement at {@code pos} through the loader's own placement hook, as a
         * claim or protection mod does.
         *
         * @param level the level the refusal applies in
         * @param pos the refused position, in world coordinates
         * @return an action that lifts the refusal
         */
        Runnable vetoAt(ServerLevel level, BlockPos pos);
    }

    /** Native removal observation whose returned action unregisters the hook. */
    @FunctionalInterface
    public interface RemovalObserver {
        /**
         * Hooks the loader's native block-removal check for one position.
         *
         * @param level the level holding the position
         * @param pos the absolute position whose removal is observed
         * @param observed receives the player each removal attempt is charged to
         * @param allowed decides from that player whether the removal may proceed; the hook cancels
         *     it when this returns false
         * @return an action that unregisters the hook
         */
        Runnable install(
                ServerLevel level,
                BlockPos pos,
                Consumer<Player> observed,
                Predicate<Player> allowed);
    }

    /**
     * The cleanup a player's Bar extraction causes is attributed to that player, not to automation.
     *
     * <p>To reproduce in-game: in a claim that allows you but denies [SomeStacks], plain-click the
     * last bar out of a Bar Stack. Cleanup carries you as the actor and removes the empty block.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     * @param observer installs the loader's native block-removal hook, which reports who removes
     *     the block
     */
    public static void playerBarExtractionUsesPlayerForCleanup(
            GameTestHelper helper,
            Function<ItemStack, ServerPlayer> playerFactory,
            RemovalObserver observer) {
        BarStackBE bars = GameTestScaffold.placeBar(helper, ORIGIN);
        bars.getItems().insertItem(0, new ItemStack(GameTestScaffold.firstBarItem()));
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        AtomicReference<Player> actor = new AtomicReference<>();
        extractFirstCellWatchingCleanup(helper, player, bars, BlockType.BAR_STACK, observer, actor)
                .run();
        check(!player.getMainHandItem().isEmpty(), "Player extraction returned nothing");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        checkCarried(actor, player, "Bar cleanup did not carry the player");
        helper.assertBlockNotPresent(CommonRegistry.barStackBlock(), ORIGIN);
        helper.succeed();
    }

    /**
     * Has {@code player} plain-click the first cell of {@code stack}, a {@code type} block, while
     * {@code observer} records in {@code actor} who removes that block and refuses [SomeStacks].
     * The click's gesture state is cleared afterward; the player's hand is left as the click left
     * it.
     *
     * @return the action that unregisters the observer, which is left installed so a deferred
     *     cleanup is still observed; the observer is unregistered here only when the click fails
     */
    private static Runnable extractFirstCellWatchingCleanup(
            GameTestHelper helper,
            ServerPlayer player,
            StackBlockEntity stack,
            BlockType type,
            RemovalObserver observer,
            AtomicReference<Player> actor) {
        Runnable unregister =
                observer.install(
                        helper.getLevel(),
                        stack.getBlockPos(),
                        actor::set,
                        ProtectionChecks::notAutomation);
        ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
        try {
            InteractionChecks.use(
                    player,
                    InteractionChecks.aimAt(
                            player, stack.getBlockPos(), GameTestScaffold.cellBox(type, 0)));
        } catch (RuntimeException failure) {
            unregister.run();
            throw failure;
        } finally {
            ServerGestureState.clear(player.getUUID());
        }
        return unregister;
    }

    /** Checks that the removal {@code actor} recorded is the very live {@code player}. */
    private static void checkCarried(
            AtomicReference<Player> actor, ServerPlayer player, String message) {
        // The removal event must carry the very player object that acted.
        @SuppressWarnings("ReferenceEquality")
        boolean carriedPlayer = actor.get() == player;
        check(carriedPlayer, message);
    }

    /**
     * When a player and automation both took from a Storage pile before one settle, the settle's
     * cleanup acts as the automation identity, [SomeStacks], rather than as the player.
     *
     * <p>No in-game form: a player cannot make their extraction and a hopper's land in the same
     * tick on purpose. The test does both back to back and then settles, and checks that a claim
     * denying [SomeStacks] but allowing the player keeps the emptied block.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     * @param automation gives the loader's hopper and pipe view of a stack block entity's inventory
     * @param observer installs the loader's native block-removal hook, which reports who removes
     *     the block
     */
    public static void mixedStorageSettlementUsesAutomationForCleanup(
            GameTestHelper helper,
            Function<ItemStack, ServerPlayer> playerFactory,
            Function<BlockEntity, GameTestScaffold.Automation> automation,
            RemovalObserver observer) {
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, ORIGIN);
        storage.getItems().insertItem(0, new ItemStack(Items.STONE, 2));
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.STONE, 63));
        AtomicReference<Player> actor = new AtomicReference<>();
        Runnable unregister =
                extractFirstCellWatchingCleanup(
                        helper, player, storage, BlockType.STORAGE_STACK, observer, actor);
        try {
            checkEquals(64, player.getMainHandItem().getCount(), "Player extraction count");
            checkEquals(
                    1,
                    automation.apply(storage).extract(0, 1, false).getCount(),
                    "Automation extraction count");
            // Settle now, as the tick the two extractions scheduled would, so the observer is still
            // listening when the cleanup runs.
            StoragePile pile = Objects.requireNonNull(storage.pile(), "Pile did not resolve");
            pile.settle();
        } finally {
            unregister.run();
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
        Player cleanupActor =
                Objects.requireNonNull(actor.get(), "Cleanup break event did not fire");
        checkEquals(
                EditAuthority.AUTOMATION_PROFILE.id(),
                cleanupActor.getUUID(),
                "Mixed cleanup actor");
        helper.assertBlockPresent(CommonRegistry.storageStackBlock(), ORIGIN);
        Objects.requireNonNull(storage.pile(), "Storage pile at origin").settle();
        helper.assertBlockNotPresent(CommonRegistry.storageStackBlock(), ORIGIN);
        helper.succeed();
    }

    /**
     * A player's break is charged to that player for the cleanup it causes, and a removal no player
     * made keeps the automation actor. To reproduce in-game: in a claim that allows you but denies
     * [SomeStacks], build a two-block Bar column whose upper bars rest on the lower block and break
     * the lower block. The upper block's bars drop and the emptied block is removed; an explosion
     * doing the same leaves the empty upper block standing. The Storage half has no in-game form,
     * because a settled pile never has an empty top block to trim; it stages a three-block pile
     * with an unsettled empty top, breaks the bottom, and settles the rest.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     * @param observer installs the loader's native block-removal hook, which reports who removes
     *     the block
     */
    public static void breakingAStackChargesItsCleanupToTheBreaker(
            GameTestHelper helper,
            Function<ItemStack, ServerPlayer> playerFactory,
            RemovalObserver observer) {
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        ServerLevel level = helper.getLevel();
        Consumer<BlockPos> playerBreak = pos -> player.gameMode.destroyBlock(pos);
        Consumer<BlockPos> plainBreak = pos -> level.destroyBlock(pos, true);

        checkBreakCleanup(
                helper, observer, barScene(helper, ORIGIN), playerBreak, player, "Player Bar");
        checkBreakCleanup(
                helper, observer, barScene(helper, ORIGIN.east(3)), plainBreak, null, "Plain Bar");
        checkBreakCleanup(
                helper,
                observer,
                storageScene(helper, ORIGIN.south(3)),
                playerBreak,
                player,
                "Player Storage");
        checkBreakCleanup(
                helper,
                observer,
                storageScene(helper, ORIGIN.east(3).south(3)),
                plainBreak,
                null,
                "Plain Storage");
        helper.succeed();
    }

    /** A block to break, the block whose cleanup the break causes, and what completes it. */
    private record BreakScene(BlockPos broken, BlockPos cleaned, Runnable afterBreak) {}

    /** A two-block Bar column whose upper bar rests only on the lower block's top layer. */
    private static BreakScene barScene(GameTestHelper helper, BlockPos relative) {
        BarStackBE lower = GameTestScaffold.placeBar(helper, relative);
        BarStackBE upper = GameTestScaffold.placeBar(helper, relative.above());
        lower.getItems()
                .insertItem(
                        BarColumnChecks.northWestBar(7),
                        new ItemStack(GameTestScaffold.firstBarItem()));
        check(
                upper.depositAt(
                        BarColumnChecks.northWestBar(0),
                        new ItemStack(GameTestScaffold.firstBarItem())),
                "Upper Bar setup deposit failed");
        return new BreakScene(lower.getBlockPos(), upper.getBlockPos(), () -> {});
    }

    /** A three-block Storage pile whose empty top block has not yet been trimmed. */
    private static BreakScene storageScene(GameTestHelper helper, BlockPos relative) {
        StorageStackBE bottom = GameTestScaffold.placeStorage(helper, relative);
        StorageStackBE middle = GameTestScaffold.placeStorage(helper, relative.above());
        StorageStackBE top = GameTestScaffold.placeStorage(helper, relative.above(2));
        bottom.getItems().insertItem(0, new ItemStack(Items.STONE, 2));
        middle.getItems().insertItem(0, new ItemStack(Items.DIRT));
        BlockPos middlePos = middle.getBlockPos();
        return new BreakScene(
                bottom.getBlockPos(),
                top.getBlockPos(),
                () -> {
                    StoragePile upperPile =
                            Objects.requireNonNull(
                                    StoragePile.at(helper.getLevel(), middlePos),
                                    "Upper pile did not resolve");
                    upperPile.settle();
                });
    }

    /**
     * Breaks the scene's block while a removal observer records who removes the cleaned block and
     * refuses [SomeStacks]. A null expected actor means automation, whose removal is refused.
     */
    private static void checkBreakCleanup(
            GameTestHelper helper,
            RemovalObserver observer,
            BreakScene scene,
            Consumer<BlockPos> breaker,
            @Nullable ServerPlayer expected,
            String label) {
        ServerLevel level = helper.getLevel();
        AtomicReference<Player> actor = new AtomicReference<>();
        Runnable unregister =
                observer.install(
                        level, scene.cleaned(), actor::set, ProtectionChecks::notAutomation);
        try {
            breaker.accept(scene.broken());
            check(level.getBlockEntity(scene.broken()) == null, label + ": break did not happen");
            scene.afterBreak().run();
        } finally {
            unregister.run();
        }
        Player cleanupActor =
                Objects.requireNonNull(actor.get(), label + ": cleanup removal was not attempted");
        if (expected != null) {
            // The removal event carries the very live player who broke the block.
            @SuppressWarnings("ReferenceEquality")
            boolean chargedBreaker = cleanupActor == expected;
            check(chargedBreaker, label + ": cleanup was not charged to the breaker");
            check(level.getBlockEntity(scene.cleaned()) == null, label + ": cleanup was refused");
        } else {
            checkEquals(
                    EditAuthority.AUTOMATION_PROFILE.id(),
                    cleanupActor.getUUID(),
                    label + ": cleanup actor");
            check(
                    level.getBlockEntity(scene.cleaned()) != null,
                    label + ": refused cleanup removed the block");
        }
    }

    /**
     * The loader's place event names the block a stack is placed against, so a protection or
     * logging mod judging the support sees the clicked block.
     *
     * <p>To reproduce in-game with a mod that logs the block each placement is against: select
     * Storage and modifier-click the top of a stone block holding dirt; the new stack's entry names
     * the stone. Then modifier-click a Storage Stack filled with full stacks of stone, holding
     * dirt; the pile grows a block and that entry names the Storage Stack below it.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     * @param placements listens to the loader's place event
     */
    public static void placeEventNamesTheBlockPlacedAgainst(
            GameTestHelper helper,
            Function<ItemStack, ServerPlayer> playerFactory,
            PlacementObserver placements) {
        ServerLevel level = helper.getLevel();
        BlockPos support = helper.absolutePos(ORIGIN);
        BlockPos placed = support.above();
        level.setBlock(support, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        StorageStackBE pile = GameTestScaffold.placeStorage(helper, ORIGIN.east(3));
        GameTestScaffold.fill(pile, Items.STONE);
        BlockPos grown = pile.getBlockPos().above();
        Map<BlockPos, BlockState> against = new HashMap<>();
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.DIRT, 2));
        ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
        Runnable unregister =
                placements.observe(
                        level,
                        (pos, placedAgainst) -> {
                            against.put(pos.immutable(), placedAgainst);
                            return true;
                        });
        try {
            GameTestScaffold.withPolicy(
                    Map.of(
                            ServerConfig.Setting.MAX_PILE_HEIGHT,
                            2,
                            ServerConfig.Setting.ENABLE_STORAGE_STACK_BLOCK,
                            true),
                    () -> {
                        InteractionChecks.use(
                                player, InteractionChecks.aimDown(player, support, 0.5, 0.5));
                        check(
                                level.getBlockState(placed).is(CommonRegistry.storageStackBlock()),
                                "Gesture placement was refused");
                        BlockState placedAgainst = against.get(placed);
                        check(
                                placedAgainst != null && placedAgainst.is(Blocks.STONE),
                                "Gesture placement was against " + placedAgainst);
                        player.setItemInHand(
                                InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT, 2));
                        InteractionChecks.use(
                                player,
                                InteractionChecks.aimDown(player, pile.getBlockPos(), 0.5, 0.5));
                        check(
                                level.getBlockState(grown).is(CommonRegistry.storageStackBlock()),
                                "Deposit growth was refused");
                        BlockState grownAgainst = against.get(grown);
                        check(
                                grownAgainst != null
                                        && grownAgainst.is(CommonRegistry.storageStackBlock()),
                                "Deposit growth was against " + grownAgainst);
                    });
        } finally {
            unregister.run();
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * A placement the loader's place event refuses leaves the world as it was and notifies no
     * neighbor; an allowed one notifies neighbors only after the event accepted it.
     *
     * <p>To reproduce in-game: put an observer facing the spot above a stone block. Where a
     * protection mod refuses placement there, select Storage and modifier-click the top of the
     * stone holding dirt: no stack appears and the observer does not pulse. Where placement is
     * allowed, the same click places the stack.
     *
     * <p>Internally it places an empty Storage Stack into air through {@code
     * WorldEdits.placeChecked} under a place-event listener that cancels it, and asserts that no
     * neighbor notification is posted before or after the refusal, the air is restored, and no
     * block snapshot capture state is left behind; with the listener allowing it, the placement
     * notifies neighbors only after the event accepted it.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     * @param placements listens to the loader's place event
     * @param neighbors listens to the loader's neighbor-notification event
     * @param snapshotsIdle whether a level has no block snapshot capture under way or left over
     */
    public static void stackPlacementNotifiesNeighborsOnlyOnceAccepted(
            GameTestHelper helper,
            Function<ItemStack, ServerPlayer> playerFactory,
            PlacementObserver placements,
            NeighborObserver neighbors,
            Predicate<ServerLevel> snapshotsIdle) {
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(ORIGIN);
        BlockState stack = CommonRegistry.storageStackBlock().defaultBlockState();
        AtomicInteger notifications = new AtomicInteger();
        AtomicBoolean deny = new AtomicBoolean(true);
        Runnable stopNeighbors = neighbors.observe(level, target, notifications::incrementAndGet);
        Runnable stopPlacements =
                placements.observe(
                        level,
                        (pos, against) -> {
                            if (!pos.equals(target)) return true;
                            checkEquals(
                                    0,
                                    notifications.get(),
                                    "Placement published before acceptance");
                            return !deny.get();
                        });
        try {
            ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
            check(level.getBlockState(target).isAir(), "Fixture target is not air");
            check(
                    !WorldEdits.placeChecked(
                            player, level, target, stack, Direction.DOWN, Shapes.block()),
                    "Denied placement accepted");
            check(level.getBlockState(target).isAir(), "Denied placement left a block");
            checkEquals(0, notifications.get(), "Denied placement notified neighbors");
            check(snapshotsIdle.test(level), "Snapshot state leaked");
            deny.set(false);
            check(
                    WorldEdits.placeChecked(
                            player, level, target, stack, Direction.DOWN, Shapes.block()),
                    "Accepted placement rejected");
            check(notifications.get() > 0, "Accepted placement never notified neighbors");
            helper.assertBlockPresent(CommonRegistry.storageStackBlock(), ORIGIN);
        } finally {
            stopNeighbors.run();
            stopPlacements.run();
        }
        helper.succeed();
    }

    /**
     * A loader placement veto leaves no trace of the refused block, and an allowed placement still
     * publishes to its neighbors. To reproduce in-game: face an observer toward a position a
     * protection mod denies, and another toward the denied position above a full Storage Stack.
     * Neither a rejected placement nor a rejected growth pulses its observer, and the Storage Stack
     * below keeps its contents; after permitting the placement, its observer pulses.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     * @param veto refuses placement at a position through this loader's placement hook
     */
    public static void placementPublicationAnswersToVeto(
            GameTestHelper helper,
            Function<ItemStack, ServerPlayer> playerFactory,
            PlacementVeto veto) {
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(ORIGIN);
        BlockPos observer = target.west();
        StorageStackBE run = GameTestScaffold.placeStorage(helper, ORIGIN.east(3));
        GameTestScaffold.fill(run, Items.STONE);
        BlockPos grown = run.getBlockPos().above();
        BlockPos growthObserver = grown.west();
        BlockState watchingEast =
                Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.EAST);
        level.setBlock(observer, watchingEast, Block.UPDATE_ALL);
        level.setBlock(growthObserver, watchingEast, Block.UPDATE_ALL);
        CompoundTag runContents = run.saveWithoutMetadata(level.registryAccess());
        helper.runAfterDelay(
                6,
                () -> {
                    Runnable liftPlacement = veto.vetoAt(level, target);
                    Runnable liftGrowth = veto.vetoAt(level, grown);
                    try {
                        check(
                                !WorldEdits.placeChecked(
                                        playerFactory.apply(ItemStack.EMPTY),
                                        level,
                                        target,
                                        CommonRegistry.storageStackBlock().defaultBlockState(),
                                        Direction.DOWN,
                                        Shapes.block()),
                                "Vetoed placement succeeded");
                        check(
                                !WorldEdits.placeChecked(
                                        playerFactory.apply(ItemStack.EMPTY),
                                        level,
                                        grown,
                                        CommonRegistry.storageStackBlock().defaultBlockState(),
                                        Direction.DOWN,
                                        Shapes.block()),
                                "Vetoed growth succeeded");
                    } finally {
                        liftPlacement.run();
                        liftGrowth.run();
                    }
                    helper.runAfterDelay(
                            3,
                            () -> {
                                check(
                                        !level.getBlockState(observer)
                                                .getValue(ObserverBlock.POWERED),
                                        "Denied placement pulsed its observer");
                                check(
                                        !level.getBlockState(growthObserver)
                                                .getValue(ObserverBlock.POWERED),
                                        "Denied growth pulsed its neighbor's observer");
                                check(
                                        level.getBlockState(grown).isAir(),
                                        "Denied growth left a block above the run");
                                checkEquals(
                                        runContents,
                                        run.saveWithoutMetadata(level.registryAccess()),
                                        "Denied growth changed the run below");
                                check(
                                        WorldEdits.placeChecked(
                                                playerFactory.apply(ItemStack.EMPTY),
                                                level,
                                                target,
                                                CommonRegistry.storageStackBlock()
                                                        .defaultBlockState(),
                                                Direction.DOWN,
                                                Shapes.block()),
                                        "Accepted placement failed");
                                ((StorageStackBE)
                                                Objects.requireNonNull(
                                                        level.getBlockEntity(target),
                                                        "Accepted Storage Stack placement"))
                                        .getItems()
                                        .insertItem(0, new ItemStack(Items.STONE));
                                helper.runAfterDelay(
                                        3,
                                        () -> {
                                            check(
                                                    level.getBlockState(observer)
                                                            .getValue(ObserverBlock.POWERED),
                                                    "Accepted placement never published to its observer");
                                            helper.succeed();
                                        });
                            });
                });
    }

    /**
     * A player's placement and growth clicks answer to a protection mod's placement veto: refused,
     * they place nothing and keep the held items; allowed, both work. To reproduce in-game: inside
     * a claim that denies you building, select Storage and modifier-click the top of a stone block
     * holding dirt, then modifier-click a Storage Stack filled with full stacks of stone. No stack
     * appears, the pile does not grow, and you keep all the dirt. Outside the claim, the first
     * click places a Storage Stack holding dirt and the second grows the pile by a block.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     * @param veto refuses placement at a position through this loader's placement hook
     */
    public static void playerPlacementAndGrowthAnswerToLoaderVeto(
            GameTestHelper helper,
            Function<ItemStack, ServerPlayer> playerFactory,
            PlacementVeto veto) {
        ServerLevel level = helper.getLevel();
        BlockPos support = helper.absolutePos(ORIGIN);
        BlockPos placed = support.above();
        level.setBlock(support, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        StorageStackBE pile = GameTestScaffold.placeStorage(helper, ORIGIN.east(3));
        GameTestScaffold.fill(pile, Items.STONE);
        BlockPos grown = pile.getBlockPos().above();
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
        try {
            GameTestScaffold.withPolicy(
                    Map.of(
                            ServerConfig.Setting.MAX_PILE_HEIGHT,
                            2,
                            ServerConfig.Setting.ENABLE_STORAGE_STACK_BLOCK,
                            true),
                    () -> {
                        Runnable liftPlacement = veto.vetoAt(level, placed);
                        Runnable liftGrowth = veto.vetoAt(level, grown);
                        try {
                            player.setItemInHand(
                                    InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT, 2));
                            InteractionChecks.use(
                                    player, InteractionChecks.aimDown(player, support, 0.5, 0.5));
                            check(level.getBlockState(placed).isAir(), "Vetoed placement placed");
                            checkEquals(
                                    2,
                                    player.getMainHandItem().getCount(),
                                    "Vetoed placement spent the hand");
                            InteractionChecks.use(
                                    player,
                                    InteractionChecks.aimDown(
                                            player, pile.getBlockPos(), 0.5, 0.5));
                            check(level.getBlockState(grown).isAir(), "Vetoed growth grew");
                            checkEquals(
                                    2,
                                    player.getMainHandItem().getCount(),
                                    "Vetoed growth spent the hand");
                        } finally {
                            liftPlacement.run();
                            liftGrowth.run();
                        }
                        InteractionChecks.use(
                                player, InteractionChecks.aimDown(player, support, 0.5, 0.5));
                        check(
                                level.getBlockState(placed).is(CommonRegistry.storageStackBlock()),
                                "Allowed placement was refused");
                        player.setItemInHand(
                                InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT, 2));
                        InteractionChecks.use(
                                player,
                                InteractionChecks.aimDown(player, pile.getBlockPos(), 0.5, 0.5));
                        check(
                                level.getBlockState(grown).is(CommonRegistry.storageStackBlock()),
                                "Allowed growth was refused");
                    });
        } finally {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            ServerGestureState.clear(player.getUUID());
        }
        helper.succeed();
    }

    /**
     * A settle whose removal of an empty top block is refused keeps that block in both the world
     * and the run. To reproduce in-game: protect the top block of a two-block temporary Storage
     * pile from [SomeStacks], leave one item in the bottom block, and let it settle. The protected
     * empty top block remains; after allowing [SomeStacks], the next settlement removes it.
     *
     * @param helper the GameTest helper running this check
     * @param observer installs the loader's native block-removal hook, which reports who removes
     *     the block
     */
    public static void settleKeepsAnEmptyTopBlockWhoseRemovalIsRefused(
            GameTestHelper helper, RemovalObserver observer) {
        BlockPos topRelative = ORIGIN.above();
        StorageStackBE base = GameTestScaffold.placeStorage(helper, ORIGIN);
        GameTestScaffold.placeStorage(helper, topRelative);
        base.getItems().insertItem(0, new ItemStack(Items.DIRT));

        Runnable unregister =
                observer.install(
                        helper.getLevel(),
                        helper.absolutePos(topRelative),
                        actor -> {},
                        actor -> false);
        try {
            StoragePile pile = Objects.requireNonNull(base.pile(), "Pile did not resolve");
            pile.settle();
            helper.assertBlockPresent(CommonRegistry.storageStackBlock(), topRelative);
            checkEquals(2, pile.height(), "The pile dropped a block it never removed");
        } finally {
            unregister.run();
        }

        StoragePile pile =
                Objects.requireNonNull(base.pile(), "Pile did not resolve after the refusal");
        pile.settle();
        helper.assertBlockNotPresent(CommonRegistry.storageStackBlock(), topRelative);
        helper.succeed();
    }

    /**
     * The cleanup a player's Singles extraction causes is attributed to that player, not to
     * automation.
     *
     * <p>To reproduce in-game: in a claim that allows you but denies [SomeStacks], plain-click the
     * last item out of a Singles Stack. Its cleanup is charged to you and the empty block is
     * removed.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     * @param observer installs the loader's native block-removal hook, which reports who removes
     *     the block
     */
    public static void playerExtractionUsesPlayerForCleanup(
            GameTestHelper helper,
            Function<ItemStack, ServerPlayer> playerFactory,
            RemovalObserver observer) {
        SinglesStackBE singles = GameTestScaffold.placeSingles(helper, ORIGIN);
        singles.getItems().insertItem(0, new ItemStack(Items.STONE));
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        AtomicReference<Player> actor = new AtomicReference<>();
        extractFirstCellWatchingCleanup(
                        helper, player, singles, BlockType.SINGLES_STACK, observer, actor)
                .run();
        checkEquals(Items.STONE, player.getMainHandItem().getItem(), "Extracted item");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        checkCarried(actor, player, "Cleanup break event did not carry the player");
        helper.assertBlockNotPresent(CommonRegistry.singlesStackBlock(), ORIGIN);
        helper.succeed();
    }

    /**
     * The deferred Storage settle after a player's extraction keeps that player as the cleanup
     * actor.
     *
     * <p>To reproduce in-game: in a claim that allows you but denies [SomeStacks], plain-click the
     * last item out of a Storage Stack and wait a moment. The settlement that follows keeps you as
     * the actor and removes the empty block.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     * @param observer installs the loader's native block-removal hook, which reports who removes
     *     the block
     */
    public static void playerStorageSettlementUsesPlayerForCleanup(
            GameTestHelper helper,
            Function<ItemStack, ServerPlayer> playerFactory,
            RemovalObserver observer) {
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, ORIGIN);
        storage.getItems().insertItem(0, new ItemStack(Items.STONE));
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        AtomicReference<Player> actor = new AtomicReference<>();
        Runnable unregister =
                extractFirstCellWatchingCleanup(
                        helper, player, storage, BlockType.STORAGE_STACK, observer, actor);
        Item extracted = player.getMainHandItem().getItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.runAfterDelay(
                2,
                () -> {
                    unregister.run();
                    checkEquals(Items.STONE, extracted, "Extracted item");
                    checkCarried(actor, player, "Deferred cleanup did not retain the player");
                    helper.assertBlockNotPresent(CommonRegistry.storageStackBlock(), ORIGIN);
                    helper.succeed();
                });
    }

    /**
     * A cascade still brings down the column above an empty Bar block whose removal protection
     * refuses: support depends on the seam's occupancy, which is empty whether or not the block
     * remains, and protection controls only the world edit. To reproduce in-game: build a supported
     * two-block Bar column inside a claim that protects the lower block from removal by anyone, and
     * plain-click its bottom support out. The empty lower block remains, while the unsupported
     * upper block comes down.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     * @param observer installs the loader's native block-removal hook, which reports who removes
     *     the block
     */
    public static void refusedRemovalStillLetsTheBarsAboveComeDown(
            GameTestHelper helper,
            Function<ItemStack, ServerPlayer> playerFactory,
            RemovalObserver observer) {
        BarStackBE lower = GameTestScaffold.placeBar(helper, ORIGIN);
        BarStackBE upper = GameTestScaffold.placeBar(helper, ORIGIN.above());
        Item barItem = GameTestScaffold.firstBarItem();
        BlockPos upperPos = upper.getBlockPos();

        // One bar per layer, each resting on the one below, so slot 0 carries the whole column and
        // the seam the upper block stands on is the top of that chain.
        for (int layer = 0; layer < 8; layer++) {
            GameTestScaffold.seedSlot(
                    lower.getItems(), BarColumnChecks.northWestBar(layer), new ItemStack(barItem));
        }
        GameTestScaffold.seedSlot(
                upper.getItems(), BarColumnChecks.northWestBar(0), new ItemStack(barItem));

        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        Runnable unregister =
                observer.install(
                        helper.getLevel(), lower.getBlockPos(), actor -> {}, actor -> false);
        ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
        try {
            InteractionChecks.use(
                    player,
                    InteractionChecks.aimAt(
                            player,
                            lower.getBlockPos(),
                            GameTestScaffold.cellBox(BlockType.BAR_STACK, 0)));
        } finally {
            unregister.run();
            ServerGestureState.clear(player.getUUID());
        }
        checkEquals(barItem, player.getMainHandItem().getItem(), "Extracted support");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        helper.assertBlockPresent(CommonRegistry.barStackBlock(), ORIGIN);
        check(lower.isEmpty(), "The kept block held on to its bars");
        check(
                helper.getLevel().getBlockEntity(upperPos) == null,
                "The block above a kept block was not brought down");
        helper.succeed();
    }

    // Growth under protection
    //
    // An automation insertion aimed at a slot past what the run holds is the one that grows it,
    // and it checks the position above the run before promising the caller anything, so a
    // simulation and the commit that follows agree about a position growth cannot have. These
    // stage that with the world border. Spawn protection, the other half of the same predicate,
    // cannot be staged here: it is implemented on DedicatedServer, and the server running these
    // tests is not one.

    /**
     * Protection over the space above a full Storage run refuses automation growth both when the
     * insertion is simulated and when it commits.
     *
     * <p>To reproduce in-game: protect the space above a full Storage pile from SomeStacks and
     * insert through item automation; it accepts nothing and creates no block. No in-game form for
     * the simulated refusal.
     *
     * @param helper the GameTest helper running this check
     * @param automation gives the loader's hopper and pipe view of a stack block entity's inventory
     */
    public static void storageGrowthAnswersToProtectionInSimulationAndCommit(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        checkProtectedGrowth(helper, automation, BlockType.STORAGE_STACK, 0);
    }

    /**
     * Protection over the space above a full Singles run refuses automation growth both when the
     * insertion is simulated and when it commits.
     *
     * <p>To reproduce in-game: protect the space above a full Singles column from SomeStacks and
     * insert through item automation; it accepts nothing and creates no block. No in-game form for
     * the simulated refusal.
     *
     * @param helper the GameTest helper running this check
     * @param automation gives the loader's hopper and pipe view of a stack block entity's inventory
     */
    public static void singlesGrowthAnswersToProtectionInSimulationAndCommit(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        // A cell takes one item, so a credited growth leaves three of the four behind.
        checkProtectedGrowth(helper, automation, BlockType.SINGLES_STACK, 3);
    }

    /**
     * Protection over the space above a full Bar run refuses automation growth both when the
     * insertion is simulated and when it commits.
     *
     * <p>To reproduce in-game: protect the space above a full Bar column from SomeStacks and insert
     * through item automation; it accepts nothing and creates no block. No in-game form for the
     * simulated refusal.
     *
     * @param helper the GameTest helper running this check
     * @param automation gives the loader's hopper and pipe view of a stack block entity's inventory
     */
    public static void barGrowthAnswersToProtectionInSimulationAndCommit(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        // A position takes one bar, so a credited growth leaves three of the four behind.
        checkProtectedGrowth(helper, automation, BlockType.BAR_STACK, 3);
    }

    /**
     * An entity in the space above a full Storage run refuses automation growth both when the
     * insertion is simulated and when it commits.
     *
     * <p>To reproduce in-game: stand in the growth space above a full Storage pile and insert
     * through item automation; it accepts nothing and does not grow into the entity. No in-game
     * form for the simulated refusal.
     *
     * @param helper the GameTest helper running this check
     * @param automation gives the loader's hopper and pipe view of a stack block entity's inventory
     */
    public static void storageGrowthRejectsAnObstructingEntityInSimulationAndCommit(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        checkObstructedGrowth(helper, automation, BlockType.STORAGE_STACK);
    }

    /**
     * An entity in the space above a full Singles run refuses automation growth both when the
     * insertion is simulated and when it commits.
     *
     * <p>To reproduce in-game: stand in the growth space above a full Singles column and insert
     * through item automation; it accepts nothing and does not grow into the entity. No in-game
     * form for the simulated refusal.
     *
     * @param helper the GameTest helper running this check
     * @param automation gives the loader's hopper and pipe view of a stack block entity's inventory
     */
    public static void singlesGrowthRejectsAnObstructingEntityInSimulationAndCommit(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        checkObstructedGrowth(helper, automation, BlockType.SINGLES_STACK);
    }

    /**
     * An entity in the space above a full Bar run refuses automation growth both when the insertion
     * is simulated and when it commits.
     *
     * <p>To reproduce in-game: stand in the growth space above a full Bar column and insert through
     * item automation; it accepts nothing and does not grow into the entity. No in-game form for
     * the simulated refusal.
     *
     * @param helper the GameTest helper running this check
     * @param automation gives the loader's hopper and pipe view of a stack block entity's inventory
     */
    public static void barGrowthRejectsAnObstructingEntityInSimulationAndCommit(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        checkObstructedGrowth(helper, automation, BlockType.BAR_STACK);
    }

    /**
     * Fills a one-block run of {@code type}, checks that four items aimed at its headroom are
     * credited growth while the space above is open, then refused in simulation and commit while
     * the space lies outside the world border. The refusal is checked on the next tick, because a
     * run keeps its automation growth answer for the tick it lives.
     */
    private static void checkProtectedGrowth(
            GameTestHelper helper,
            Function<BlockEntity, GameTestScaffold.Automation> automation,
            BlockType type,
            int creditedRemainder) {
        Map<ServerConfig.Setting, Object> policy =
                Map.of(ServerConfig.Setting.MAX_PILE_HEIGHT, 2, enableSetting(type), true);
        StackBlockEntity full = fullBlock(helper, type);
        GameTestScaffold.Automation access = automation.apply(full);
        ItemStack offered = new ItemStack(GameTestScaffold.sampleItem(type), 4);
        int headroom = full.getItems().getSlots();
        GameTestScaffold.withPolicy(
                policy,
                () ->
                        checkEquals(
                                creditedRemainder,
                                access.insert(headroom, offered, true).getCount(),
                                "A full run with free headroom did not credit growth"));
        helper.runAfterDelay(
                1,
                () -> {
                    GameTestScaffold.withPolicy(
                            policy,
                            () ->
                                    GameTestScaffold.outsideWorldBorder(
                                            helper,
                                            ORIGIN.above(),
                                            () -> {
                                                checkEquals(
                                                        4,
                                                        access.insert(headroom, offered, true)
                                                                .getCount(),
                                                        "Simulated remainder");
                                                checkEquals(
                                                        4,
                                                        access.insert(headroom, offered, false)
                                                                .getCount(),
                                                        "Committed remainder");
                                            }));
                    checkEquals(4, offered.getCount(), "Input stack must not be mutated");
                    helper.assertBlockNotPresent(type.getBlock(), ORIGIN.above());
                    helper.succeed();
                });
    }

    /**
     * Fills a one-block run of {@code type}, puts a cow in the space above, and checks that four
     * items aimed at its headroom are refused in simulation and commit.
     */
    private static void checkObstructedGrowth(
            GameTestHelper helper,
            Function<BlockEntity, GameTestScaffold.Automation> automation,
            BlockType type) {
        GameTestScaffold.withPolicy(
                Map.of(ServerConfig.Setting.MAX_PILE_HEIGHT, 2, enableSetting(type), true),
                () -> {
                    StackBlockEntity full = fullBlock(helper, type);
                    GameTestScaffold.Automation access = automation.apply(full);
                    ItemStack offered = new ItemStack(GameTestScaffold.sampleItem(type), 4);
                    int headroom = full.getItems().getSlots();
                    putCowIn(helper, ORIGIN.above());
                    checkEquals(
                            4,
                            access.insert(headroom, offered, true).getCount(),
                            "Simulated remainder");
                    checkEquals(
                            4,
                            access.insert(headroom, offered, false).getCount(),
                            "Committed remainder");
                    checkEquals(4, offered.getCount(), "Input stack must not be mutated");
                    helper.assertBlockNotPresent(type.getBlock(), ORIGIN.above());
                });
        helper.succeed();
    }

    private static ServerConfig.Setting enableSetting(BlockType type) {
        return switch (type) {
            case STORAGE_STACK -> ServerConfig.Setting.ENABLE_STORAGE_STACK_BLOCK;
            case SINGLES_STACK -> ServerConfig.Setting.ENABLE_SINGLES_STACK_BLOCK;
            case BAR_STACK -> ServerConfig.Setting.ENABLE_BAR_STACK_BLOCK;
        };
    }

    private static StackBlockEntity fullBlock(GameTestHelper helper, BlockType type) {
        StackBlockEntity block =
                GameTestScaffold.place(helper, ORIGIN, type.getBlock(), StackBlockEntity.class);
        GameTestScaffold.fill(block, GameTestScaffold.sampleItem(type));
        return block;
    }

    /** Lets every actor but [SomeStacks] remove a block, as a claim trusting only players does. */
    private static boolean notAutomation(Player actor) {
        return !actor.getUUID().equals(EditAuthority.AUTOMATION_PROFILE.id());
    }

    private static BlockHitResult centerHit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
    }
}
