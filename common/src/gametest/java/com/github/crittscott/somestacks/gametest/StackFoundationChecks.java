package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.firstBarItem;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeBar;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeSingles;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeStorage;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.withPolicy;

import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBlock;
import com.github.crittscott.somestacks.block.StackBlock;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.block.StackRun;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.block.StorageStackBlock;
import com.github.crittscott.somestacks.util.BarCubeIdx;
import com.github.crittscott.somestacks.util.CubeGrid;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;
import com.github.crittscott.somestacks.util.StorageCubeIdx;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Objects;

/** Shared regression checks for local batching, cached run bounds, and persisted fill. */
public final class StackFoundationChecks {
    // Reflective access keeps package-private batch controls outside the separate test mod's
    // package.
    private static final Method BEGIN_BATCH = stackMethod("beginBatch");
    private static final Method END_BATCH = stackMethod("endBatch");
    private static final Method PUBLISH = stackMethod("publishIfPending", ServerLevel.class);

    private StackFoundationChecks() {}

    // A missing batch hook is a broken fixture, reported to the GameTest framework as a failed
    // assertion.
    @SuppressWarnings("RethrowReflectiveOperationExceptionAsLinkageError")
    private static Method stackMethod(String name, Class<?>... parameterTypes) {
        try {
            Method method = StackBlockEntity.class.getDeclaredMethod(name, parameterTypes);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("Cannot access stack test method " + name, exception);
        }
    }

    // An inaccessible batch hook is a broken fixture, reported to the GameTest framework as a
    // failed assertion.
    @SuppressWarnings("RethrowReflectiveOperationExceptionAsLinkageError")
    private static Object invoke(Method method, StackBlockEntity block, Object... arguments) {
        try {
            return method.invoke(block, arguments);
        } catch (InvocationTargetException exception) {
            throw new AssertionError(
                    "Stack test method failed: " + method.getName(), exception.getCause());
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(
                    "Cannot invoke stack test method " + method.getName(), exception);
        }
    }

    /**
     * Internal publication-order check with no direct manual reproduction. Reflection opens two
     * nested batches on each stack type; direct writes fill slots 0 and 1 while local fill updates
     * immediately. Publication is deferred until the outer batch ends, then occurs exactly once.
     * Storage and Singles also assert derived light from glowstone; Bar uses an ordinary accepted
     * ingot. The fixture performs no extraction or collapse.
     *
     * <p>For visible Bar collapse checks, see {@link
     * BarColumnChecks#playerExtractionDropsUnsupportedBars} and {@link
     * BarColumnChecks#playerCascadeConsolidatesAcrossBlocks}.
     *
     * @param helper the GameTest helper running this check
     */
    public static void nestedBatchesPublishOnlyAfterTheOuterBatch(GameTestHelper helper) {
        StorageStackBE storage = placeStorage(helper, ORIGIN);
        SinglesStackBE singles = placeSingles(helper, ORIGIN.east(3));
        BarStackBE bars = placeBar(helper, ORIGIN.east(6));
        checkNestedBatch(helper, storage, new ItemStack(Items.GLOWSTONE));
        checkNestedBatch(helper, singles, new ItemStack(Items.GLOWSTONE));
        checkNestedBatch(helper, bars, new ItemStack(firstBarItem()));
        helper.succeed();
    }

    private static void checkNestedBatch(
            GameTestHelper helper, StackBlockEntity block, ItemStack item) {
        invoke(BEGIN_BATCH, block);
        try {
            invoke(BEGIN_BATCH, block);
            try {
                block.getItems().setStackInSlot(0, item.copy());
                checkLocalFill(block, block.slotLimit() == 1 ? 1.0 : 1.0 / item.getMaxStackSize());
            } finally {
                invoke(END_BATCH, block);
            }
            check(
                    !(boolean) invoke(PUBLISH, block, helper.getLevel()),
                    "Inner batch published contents");
            block.getItems().setStackInSlot(1, item.copy());
            checkLocalFill(block, block.slotLimit() == 1 ? 2.0 : 2.0 / item.getMaxStackSize());
            check(
                    !(boolean) invoke(PUBLISH, block, helper.getLevel()),
                    "Outer batch published before ending");
        } finally {
            invoke(END_BATCH, block);
        }
        check((boolean) invoke(PUBLISH, block, helper.getLevel()), "Outer batch lost its changes");
        check(!(boolean) invoke(PUBLISH, block, helper.getLevel()), "Batch published twice");
        checkEquals(
                2,
                block.getItems().getStackInSlot(0).getCount()
                        + block.getItems().getStackInSlot(1).getCount(),
                "Batch contents");
        if (block instanceof StorageStackBE || block instanceof SinglesStackBE) {
            checkEquals(
                    6,
                    block.getBlockState()
                            .getValue(
                                    block instanceof StorageStackBE
                                            ? StorageStackBlock.LIGHT_LEVEL
                                            : SinglesStackBlock.LIGHT_LEVEL),
                    "Batched light");
        }
    }

    /**
     * To reproduce in-game: deposit a full stack of glowstone into one Storage Stack slot; the
     * block gives off light level 3, the same as a single glowstone would. Deposit one each of sea
     * lantern, jack o'lantern, lantern, shroomlight, and beacon, so six slots hold different
     * full-brightness blocks; the light reaches 15, not 18.
     *
     * <p>The contents are written straight to the slots; the light comes from the publication those
     * writes schedule. The six items differ so settlement cannot merge them into fewer slots.
     *
     * @param helper the GameTest helper running this check
     */
    public static void storedLightIsPerOccupiedSlotAndCapped(GameTestHelper helper) {
        StorageStackBE storage = placeStorage(helper, ORIGIN);
        storage.getItems().setStackInSlot(0, new ItemStack(Items.GLOWSTONE, 64));
        helper.runAfterDelay(
                2,
                () -> {
                    checkEquals(
                            3,
                            storage.getBlockState().getValue(StackBlock.LIGHT_LEVEL),
                            "Light of one full glowstone slot");
                    Item[] bright = {
                        Items.SEA_LANTERN,
                        Items.JACK_O_LANTERN,
                        Items.LANTERN,
                        Items.SHROOMLIGHT,
                        Items.BEACON
                    };
                    for (int i = 0; i < bright.length; i++) {
                        storage.getItems().setStackInSlot(i + 1, new ItemStack(bright[i]));
                    }
                    helper.runAfterDelay(
                            2,
                            () -> {
                                checkEquals(
                                        15,
                                        storage.getBlockState().getValue(StackBlock.LIGHT_LEVEL),
                                        "Light of six glowstone slots");
                                helper.succeed();
                            });
                });
    }

    /**
     * To reproduce in-game: put one cobblestone in a Storage Stack. Beside it on the west, place a
     * piston facing west, and put a redstone block diagonally above the piston on its far side, so
     * the piston is powered only by quasi-connectivity and stays retracted until a neighbor update
     * reaches it (a block update detector). Hopper one glowstone into the stack from above: the
     * stack and the block beside it light up, and the piston stays retracted, because a light
     * change updates only players' views.
     *
     * <p>The check builds the same layout, placing the redstone block last with a client-only
     * update so the piston has not yet been told of it, then feeds the glowstone from a real
     * hopper.
     *
     * @param helper the GameTest helper running this check
     */
    public static void lightChangeLeavesNeighborsUnnotified(GameTestHelper helper) {
        StorageStackBE storage = placeStorage(helper, ORIGIN);
        storage.getItems().setStackInSlot(0, new ItemStack(Items.COBBLESTONE));
        ServerLevel level = helper.getLevel();
        BlockPos stackPos = storage.getBlockPos();
        BlockPos pistonPos = stackPos.west();
        helper.runAfterDelay(
                2,
                () -> {
                    level.setBlock(
                            pistonPos,
                            Blocks.PISTON
                                    .defaultBlockState()
                                    .setValue(PistonBaseBlock.FACING, Direction.WEST),
                            Block.UPDATE_ALL);
                    // A hopper's default state faces down, into the stack.
                    HopperBlockEntity hopper =
                            GameTestScaffold.place(
                                    helper, ORIGIN.above(), Blocks.HOPPER, HopperBlockEntity.class);
                    // Client-only, so the piston beside its quasi-connected spot is not updated.
                    level.setBlock(
                            pistonPos.above().west(),
                            Blocks.REDSTONE_BLOCK.defaultBlockState(),
                            Block.UPDATE_CLIENTS);
                    hopper.setItem(0, new ItemStack(Items.GLOWSTONE));
                    helper.succeedWhen(() -> {
                        checkEquals(
                                3,
                                storage.getBlockState().getValue(StackBlock.LIGHT_LEVEL),
                                "Stack light after the glowstone arrived");
                        check(
                                level.getBrightness(LightLayer.BLOCK, stackPos.east()) > 0,
                                "Neighbor did not receive the stack's light");
                        check(
                                level.getBlockState(pistonPos).is(Blocks.PISTON)
                                        && !level.getBlockState(pistonPos)
                                                .getValue(PistonBaseBlock.EXTENDED),
                                "The light change updated the piston beside the stack");
                    });
                });
    }

    /**
     * No in-game form: a player cannot tell a run's bounds refreshed within the tick of a
     * structural edit from bounds refreshed on the next tick. It guards the per-tick run cache:
     * placing, removing, and splitting stack blocks drops every affected cached run at once,
     * members of one run share one resolution, and the cache still expires with the tick.
     *
     * @param helper the GameTest helper running this check
     */
    public static void structuralEditsInvalidateRunBoundsWithinTheTick(GameTestHelper helper) {
        StackBlockEntity[] blocks = {
            placeStorage(helper, ORIGIN),
            placeSingles(helper, ORIGIN.east(3)),
            placeBar(helper, ORIGIN.east(6))
        };
        StackRun<?>[] runs = new StackRun<?>[blocks.length];
        // A three-block limit gives a two-block run one block of advertised headroom.
        withPolicy(
                Map.of(ServerConfig.Setting.MAX_PILE_HEIGHT, 3),
                () -> {
                    for (int i = 0; i < blocks.length; i++) {
                        checkBounds(helper, blocks[i], ORIGIN.east(i * 3));
                        runs[i] = blocks[i].itemRun();
                    }
                });
        helper.runAfterDelay(
                2,
                () -> {
                    for (int i = 0; i < blocks.length; i++) {
                        StackRun<?> fresh =
                                Objects.requireNonNull(
                                        blocks[i].itemRun(), "Fixture stack has no server run");
                        // A fresh resolution is a new run object; the cached one from the earlier
                        // tick may compare equal.
                        @SuppressWarnings("ReferenceEquality")
                        boolean refreshed = fresh != runs[i];
                        check(refreshed, "Run cache did not expire with the tick");
                        checkEquals(1, fresh.height(), "Expired run bounds");
                    }
                    helper.succeed();
                });
    }

    // Each comparison asks whether the per-tick cache returned the same resolved run object.
    @SuppressWarnings("ReferenceEquality")
    private static void checkBounds(
            GameTestHelper helper, StackBlockEntity bottom, BlockPos relative) {
        StackRun<?> initial = (StackRun<?>) bottom.itemRun();
        int localSlots = bottom.getItems().getSlots();
        bottom.getItems().setStackInSlot(0, new ItemStack(Items.PAPER));
        check(initial == bottom.itemRun(), "Run cache missed within the same tick");
        BlockPos topPos = helper.absolutePos(relative.above());
        helper.getLevel().setBlock(topPos, bottom.getBlockState(), Block.UPDATE_ALL);
        StackBlockEntity top =
                (StackBlockEntity)
                        Objects.requireNonNull(
                                helper.getLevel().getBlockEntity(topPos),
                                "Placed top has no stack");
        top.getItems().setStackInSlot(0, new ItemStack(Items.PAPER));
        StackRun<?> joined =
                Objects.requireNonNull(bottom.itemRun(), "Joined stack has no server run");
        check(joined != initial, "Placement retained stale run bounds");
        checkEquals(2, joined.height(), "Joined height");
        checkEquals(Items.PAPER, joined.getSlot(localSlots).getItem(), "Flat slot mapping");
        checkEquals(localSlots * 3, joined.advertisedSlots(), "Joined headroom");
        check(joined == top.itemRun(), "Members did not share the resolved run");
        helper.getLevel().setBlock(topPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        StackRun<?> remaining =
                Objects.requireNonNull(bottom.itemRun(), "Remaining stack has no server run");
        check(remaining != joined, "Removal retained stale run bounds");
        checkEquals(1, remaining.height(), "Remaining height");
        check(remaining.getSlot(localSlots).isEmpty(), "Removed block remained in flat slots");
        if (!(bottom instanceof BarStackBE)) {
            helper.getLevel().setBlock(topPos, bottom.getBlockState(), Block.UPDATE_ALL);
            BlockPos upperPos = topPos.above();
            helper.getLevel().setBlock(upperPos, bottom.getBlockState(), Block.UPDATE_ALL);
            StackBlockEntity upper =
                    (StackBlockEntity)
                            Objects.requireNonNull(
                                    helper.getLevel().getBlockEntity(upperPos),
                                    "Placed upper has no stack");
            upper.getItems().setStackInSlot(0, new ItemStack(Items.PAPER));
            StackRun<?> whole =
                    Objects.requireNonNull(upper.itemRun(), "Three-block stack has no server run");
            checkEquals(3, whole.height(), "Three-block run");
            check(whole == bottom.itemRun(), "Upper resolution was not shared with the base");
            helper.getLevel().setBlock(topPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            checkEquals(
                    1,
                    Objects.requireNonNull(bottom.itemRun(), "Split lower has no server run")
                            .height(),
                    "Split lower bounds");
            checkEquals(
                    1,
                    Objects.requireNonNull(upper.itemRun(), "Split upper has no server run")
                            .height(),
                    "Split upper bounds");
            check(bottom.itemRun() != upper.itemRun(), "Split runs shared a stale cache");
        }
    }

    /**
     * To reproduce in-game: automate insertion and extraction in each type. Storage accepts normal
     * stacks and settles; Singles shifts the selected column; Bar backfills from its top position.
     * A full stack under clear space grows when automation inserts into it; with a block in that
     * space it does not.
     *
     * <p>The fixture blocks the space within the tick of a successful simulation: the commit and
     * every later simulation in that tick are refused. It clears the space again, and on the next
     * tick a simulation and its commit grow the run; a refused growth holds for the rest of its
     * tick, which {@link StoragePileChecks#growthRefusalHoldsForTheTick} covers.
     *
     * @param helper the GameTest helper running this check
     */
    public static void runContractPreservesTypeSpecificMutations(GameTestHelper helper) {
        StorageStackBE storage = placeStorage(helper, ORIGIN);
        ItemStack offered = new ItemStack(Items.STONE, 8);
        StackRun<?> run = Objects.requireNonNull(storage.itemRun(), "Storage has no server run");
        checkEquals(8, run.insertAt(20, offered, true), "Storage simulated insertion");
        check(storage.isEmpty(), "Storage simulation stored contents");
        checkEquals(8, run.insertAt(20, offered, false), "Storage insertion");
        checkEquals(8, offered.getCount(), "Storage mutated offered stack");
        checkEquals(0, run.insertAt(20, new ItemStack(Items.DIRT), true), "Incompatible insertion");
        checkEquals(3, run.extract(20, 3, true).getCount(), "Storage simulated extraction");
        checkEquals(8, run.getSlot(20).getCount(), "Extraction simulation changed contents");
        checkEquals(3, run.extract(20, 3, false).getCount(), "Storage extraction");
        Objects.requireNonNull(storage.pile(), "Storage fixture has no pile").settle();
        checkEquals(5, storage.getItems().getStackInSlot(0).getCount(), "Storage settlement");

        SinglesStackBE singles = placeSingles(helper, ORIGIN.east(3));
        run = Objects.requireNonNull(singles.itemRun(), "Singles has no server run");
        offered = new ItemStack(Items.STICK, 3);
        checkEquals(0, run.insertAt(63, offered, true), "Unsupported Singles insertion");
        checkEquals(1, run.insertAt(0, offered, true), "Singles simulated insertion");
        check(singles.isEmpty(), "Singles simulation stored contents");
        checkEquals(1, run.insertAt(0, offered, false), "Singles insertion");
        checkEquals(3, offered.getCount(), "Singles mutated offered stack");
        int above = SinglesCubeIdx.indexFromColumn(0, 1);
        checkEquals(
                1, run.insertAt(above, new ItemStack(Items.PAPER), false), "Supported insertion");
        checkEquals(
                Items.STICK, run.extract(0, 64, true).getItem(), "Singles simulated extraction");
        checkEquals(Items.STICK, run.getSlot(0).getItem(), "Singles simulation changed contents");
        checkEquals(1, run.extract(0, 64, false).getCount(), "Singles extraction count");
        checkEquals(Items.PAPER, singles.getItems().getStackInSlot(0).getItem(), "Singles gravity");

        BarStackBE bars = placeBar(helper, ORIGIN.east(6));
        run = Objects.requireNonNull(bars.itemRun(), "Bar has no server run");
        offered = new ItemStack(firstBarItem(), 4);
        checkEquals(0, run.insertAt(8, offered, true), "Unsupported Bar insertion");
        checkEquals(1, run.insertAt(0, offered, true), "Bar simulated insertion");
        check(bars.isEmpty(), "Bar simulation stored contents");
        checkEquals(1, run.insertAt(0, offered, false), "Bar insertion");
        checkEquals(1, run.insertAt(1, offered, false), "Second Bar insertion");
        checkEquals(4, offered.getCount(), "Bar mutated offered stack");
        checkEquals(1, run.extract(0, 64, true).getCount(), "Bar simulated extraction");
        checkEquals(1, run.extract(0, 64, false).getCount(), "Bar extraction");
        check(!bars.getItems().getStackInSlot(0).isEmpty(), "Bar backfill left a hole");
        check(bars.getItems().getStackInSlot(1).isEmpty(), "Topmost Bar did not move");
        ItemStack stone = new ItemStack(Items.STONE);
        ItemStack stick = new ItemStack(Items.STICK);
        ItemStack bar = new ItemStack(firstBarItem());
        checkBlockedGrowth(helper, storage, stone);
        checkBlockedGrowth(helper, singles, stick);
        checkBlockedGrowth(helper, bars, bar);
        helper.runAfterDelay(
                1,
                () -> {
                    checkGrowth(helper, storage, stone);
                    checkGrowth(helper, singles, stick);
                    checkGrowth(helper, bars, bar);
                    helper.succeed();
                });
    }

    /**
     * Fills {@code bottom} and, within one tick, blocks the space above it after a successful
     * simulation: the commit and later simulations are refused, then the space is cleared.
     */
    private static void checkBlockedGrowth(
            GameTestHelper helper, StackBlockEntity bottom, ItemStack item) {
        int slots = bottom.getItems().getSlots();
        if (bottom.slotLimit() == 1) {
            for (int slot = 0; slot < slots; slot++) {
                bottom.getItems().setStackInSlot(slot, item.copy());
            }
        }
        StackRun<?> run =
                Objects.requireNonNull(bottom.itemRun(), "Growth fixture has no server run");
        BlockPos above = bottom.getBlockPos().above();
        checkEquals(1, run.insertAt(slots, item, true), "Clear growth simulation");
        helper.getLevel().setBlock(above, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        checkEquals(
                0, run.insertAt(slots, item, false), "Commit reused a successful growth preview");
        checkEquals(
                0, run.insertAt(slots, item, true), "Simulation missed a block placed this tick");
        checkEquals(0, run.insertAt(slots + 1, item, true), "Second blocked headroom position");
        check(
                helper.getLevel().getBlockState(above).is(Blocks.STONE),
                "Refused growth replaced the block");
        helper.getLevel().setBlock(above, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }

    /**
     * Grows {@code bottom}, full and with clear space above, by one block through a simulation and
     * its commit, and checks that the grown run shares one cache.
     */
    // The grown members must share one cached run object, not merely equal runs.
    @SuppressWarnings("ReferenceEquality")
    private static void checkGrowth(
            GameTestHelper helper, StackBlockEntity bottom, ItemStack item) {
        int slots = bottom.getItems().getSlots();
        StackRun<?> initial =
                Objects.requireNonNull(bottom.itemRun(), "Growth fixture has no server run");
        checkEquals(1, initial.insertAt(slots, item, true), "Simulated growth insertion");
        checkEquals(1, initial.height(), "Simulation grew the run");
        checkEquals(1, initial.insertAt(slots, item, false), "Growth insertion");
        StackBlockEntity top =
                (StackBlockEntity)
                        Objects.requireNonNull(
                                helper.getLevel().getBlockEntity(bottom.getBlockPos().above()),
                                "Growth placed no stack above");
        StackRun<?> grown = Objects.requireNonNull(top.itemRun(), "Grown stack has no server run");
        checkEquals(2, grown.height(), "Grown run bounds");
        check(grown == bottom.itemRun(), "Growth members did not share their cache");
        checkEquals(item.getItem(), grown.getSlot(slots).getItem(), "Grown contents");
    }

    /**
     * To reproduce: fill Singles and Bar blocks completely, then leave only alternating positions.
     * Their occupied collision/outline regions stay aligned with the visible items at every Singles
     * block rotation. The fixture compares these unions with individually optimized shape merges
     * and checks fixed bounds in both orientations of the Bar layout. Negative and full turns also
     * preserve cell bounds and visual-column round trips. To check the visible facing cycle,
     * Shift-click Storage and Singles with a redstone torch four times: the layouts turn north,
     * west, south, east, then return to north. Negative turns are synthetic setter inputs; normal
     * gestures supply normalized rotations.
     *
     * @param helper the GameTest helper running this check
     */
    public static void cachedGeometryPreservesOccupiedUnions(GameTestHelper helper) {
        checkEquals(
                new AABB(1.0 / 16, 0, 0.5 / 16, 7.0 / 16, 2.0 / 16, 3.5 / 16),
                BarCubeIdx.localBox(0),
                "Bottom east-west bar bounds");
        checkEquals(
                new AABB(0.5 / 16, 2.0 / 16, 1.0 / 16, 3.5 / 16, 4.0 / 16, 7.0 / 16),
                BarCubeIdx.localBox(8),
                "First north-south bar bounds");
        checkEquals(
                new AABB(12.5 / 16, 14.0 / 16, 9.0 / 16, 15.5 / 16, 1, 15.0 / 16),
                BarCubeIdx.localBox(63),
                "Last bar bounds");
        BarStackBE bars = placeBar(helper, ORIGIN);
        SinglesStackBE singles = placeSingles(helper, ORIGIN.east(3));
        var barItem = firstBarItem();
        for (CubeGrid grid : new CubeGrid[] {StorageCubeIdx.GRID, SinglesCubeIdx.GRID}) {
            for (int turn = 0; turn < CubeGrid.ROTATIONS; turn++) {
                checkEquals(
                        grid.localBox(0, turn),
                        grid.localBox(0, turn - CubeGrid.ROTATIONS),
                        "Negative turn changed cell bounds");
                checkEquals(
                        grid.localBox(0, turn),
                        grid.localBox(0, turn + CubeGrid.ROTATIONS),
                        "Full turn changed cell bounds");
            }
        }
        for (int turn = -CubeGrid.ROTATIONS; turn <= CubeGrid.ROTATIONS; turn++) {
            for (int column = 0; column < SinglesCubeIdx.LAYER_SIZE; column++) {
                int visual = SinglesCubeIdx.visualColumnFromStorage(column, turn);
                checkEquals(
                        column,
                        SinglesCubeIdx.storageColumnFromVisual(visual, turn),
                        "Visual/storage column round trip");
            }
        }
        singles.setCubeRotation(0, -1);
        checkEquals(3, singles.getCubeRotation(0), "Negative item rotation");
        singles.setCubeRotation(0, CubeGrid.ROTATIONS);
        checkEquals(0, singles.getCubeRotation(0), "Full item rotation");
        Direction[] facings = {Direction.NORTH, Direction.WEST, Direction.SOUTH, Direction.EAST};
        StorageStackBE storage = placeStorage(helper, ORIGIN.east(6));
        for (int turn = 0; turn < facings.length; turn++) {
            storage.setRotation(turn - CubeGrid.ROTATIONS);
            singles.setRotation(turn - CubeGrid.ROTATIONS);
            checkEquals(
                    facings[turn],
                    storage.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING),
                    "Storage facing order");
            checkEquals(
                    facings[turn],
                    singles.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING),
                    "Singles facing order");
            checkEquals(turn, storage.getRotation(), "Storage facing inverse");
            checkEquals(turn, singles.getRotation(), "Singles facing inverse");
        }
        for (int stride : new int[] {1, 2}) {
            VoxelShape expectedBars = Shapes.empty();
            for (int slot = 0; slot < BarStackBE.SLOTS; slot++) {
                boolean occupied = slot % stride == 0;
                bars.getItems()
                        .setStackInSlot(slot, occupied ? new ItemStack(barItem) : ItemStack.EMPTY);
                singles.getItems()
                        .setStackInSlot(
                                slot, occupied ? new ItemStack(Items.STICK) : ItemStack.EMPTY);
                if (occupied) expectedBars = Shapes.or(expectedBars, BarCubeIdx.shapeFor(slot));
            }
            check(
                    !Shapes.joinIsNotEmpty(expectedBars, bars.getCachedShape(), BooleanOp.NOT_SAME),
                    "Bar union changed occupied regions");
            for (int rotation = 0; rotation < 4; rotation++) {
                singles.setRotation(rotation);
                VoxelShape expectedSingles = Shapes.empty();
                for (int slot = 0; slot < SinglesStackBE.SLOTS; slot += stride) {
                    expectedSingles =
                            Shapes.or(
                                    expectedSingles,
                                    SinglesCubeIdx.GRID.localShape(slot, rotation));
                }
                check(
                        !Shapes.joinIsNotEmpty(
                                expectedSingles, singles.getCachedShape(), BooleanOp.NOT_SAME),
                        "Singles union changed occupied regions at rotation " + rotation);
            }
        }
        helper.succeed();
    }

    private static void checkLocalFill(StackBlockEntity block, double expected) {
        StackRun<?> run =
                Objects.requireNonNull(block.itemRun(), "Fixture stack has no server run");
        check(
                Math.abs(run.fillLevel() - expected / block.getItems().getSlots()) < 1.0e-12,
                "Local fill changed inside a batch or after a load");
    }

    /**
     * To reproduce in-game: save and reload partly filled stacks, including an unstackable Storage
     * item. Comparators retain their whole-run fill; loading empty contents clears shapes and fill.
     * Fill and empty the blocks repeatedly: full reads 15 and empty reads 0 after every cycle.
     *
     * @param helper the GameTest helper running this check
     */
    public static void loadedContentsRefreshComparatorFillAndShapes(GameTestHelper helper) {
        StorageStackBE storage = placeStorage(helper, ORIGIN);
        SinglesStackBE singles = placeSingles(helper, ORIGIN.east(3));
        BarStackBE bars = placeBar(helper, ORIGIN.east(6));
        storage.getItems().setStackInSlot(0, new ItemStack(Items.STONE, 32));
        storage.getItems().setStackInSlot(1, new ItemStack(Items.WOODEN_SWORD));
        singles.getItems().setStackInSlot(0, new ItemStack(Items.PAPER));
        bars.getItems().setStackInSlot(0, new ItemStack(firstBarItem()));
        var pile = Objects.requireNonNull(storage.pile(), "Storage fixture has no pile");
        check(
                Math.abs(pile.fillLevel() - 1.5 / StorageStackBE.SLOTS) < 1.0e-12,
                "Storage fill ignored legal stack sizes");
        checkEquals(1, pile.comparatorSignal(), "Storage comparator");
        checkEquals(
                1,
                Objects.requireNonNull(singles.column(), "Singles fixture has no column")
                        .comparatorSignal(),
                "Singles comparator");
        checkEquals(
                1,
                Objects.requireNonNull(bars.column(), "Bar fixture has no column")
                        .comparatorSignal(),
                "Bar comparator");

        check(!singles.getCachedShape().isEmpty(), "Singles shape missing before load");
        check(!bars.getCachedShape().isEmpty(), "Bar shape missing before load");
        for (StackBlockEntity block : new StackBlockEntity[] {storage, singles, bars}) {
            CompoundTag saved = block.saveWithoutMetadata();
            block.load(saved);
            checkEquals(
                    1,
                    Objects.requireNonNull(block.itemRun(), "Loaded stack has no server run")
                            .comparatorSignal(),
                    "Loaded comparator");
            CompoundTag empty = saved.copy();
            empty.put("Items", new CompoundTag());
            block.load(empty);
            checkEquals(
                    0,
                    Objects.requireNonNull(block.itemRun(), "Emptied stack has no server run")
                            .comparatorSignal(),
                    "Empty loaded comparator");
        }
        check(singles.getCachedShape().isEmpty(), "Singles load retained cached shape");
        check(bars.getCachedShape().isEmpty(), "Bar load retained cached shape");
        checkComparatorMutations(storage, new ItemStack(Items.STONE, 64));
        checkComparatorMutations(singles, new ItemStack(Items.PAPER));
        checkComparatorMutations(bars, new ItemStack(firstBarItem()));
        helper.succeed();
    }

    private static void checkComparatorMutations(StackBlockEntity block, ItemStack fullSlot) {
        int slots = block.getItems().getSlots();
        invoke(BEGIN_BATCH, block);
        try {
            for (int cycle = 0; cycle < 32; cycle++) {
                ItemStack partial =
                        block.slotLimit() == 1 ? fullSlot.copy() : new ItemStack(Items.ENDER_PEARL);
                block.getItems().setStackInSlot(0, partial);
                checkLocalFill(
                        block, block.slotLimit() == 1 ? 1.0 : 1.0 / partial.getMaxStackSize());
                block.getItems().setStackInSlot(0, ItemStack.EMPTY);
                checkEquals(
                        0,
                        Objects.requireNonNull(block.itemRun(), "Fixture stack has no server run")
                                .comparatorSignal(),
                        "Empty endpoint");
            }
            for (int slot = 0; slot < slots; slot++) {
                ItemStack full = fullSlot.copy();
                if (block instanceof StorageStackBE) {
                    full =
                            switch (slot % 3) {
                                case 0 -> new ItemStack(Items.STONE, 64);
                                case 1 -> new ItemStack(Items.ENDER_PEARL, 16);
                                default -> new ItemStack(Items.WOODEN_SWORD);
                            };
                }
                block.getItems().setStackInSlot(slot, full);
                checkLocalFill(block, slot + 1.0);
            }
            checkEquals(
                    15,
                    Objects.requireNonNull(block.itemRun(), "Fixture stack has no server run")
                            .comparatorSignal(),
                    "Full endpoint");
            block.load(block.saveWithoutMetadata());
            checkLocalFill(block, slots);
            for (int slot = 0; slot < slots; slot++) {
                block.getItems().extractItem(slot, 64, false);
                checkLocalFill(block, slots - slot - 1.0);
            }
            checkEquals(
                    0,
                    Objects.requireNonNull(block.itemRun(), "Fixture stack has no server run")
                            .comparatorSignal(),
                    "Empty after loaded mutations");
        } finally {
            invoke(END_BATCH, block);
        }
    }

    /**
     * To reproduce: put a comparator beside a permanent Storage, a Singles, and a Bar Stack, each
     * facing away from its stack on a solid block, then let a hopper add one item to each stack (an
     * ingot from the {@code somestacks:ingots} tag for the Bar Stack). Each comparator lights at
     * strength 1 within a few ticks.
     *
     * <p>The fixture writes the item straight into each block's storage, so the comparator can
     * learn of it only through the run's own next-tick publication.
     *
     * @param helper the GameTest helper running this check
     */
    public static void contentChangeReachesTheComparator(GameTestHelper helper) {
        StackBlockEntity[] stacks = {
            placeStorage(helper, ORIGIN),
            placeSingles(helper, ORIGIN.east(3)),
            placeBar(helper, ORIGIN.east(6))
        };
        ItemStack[] items = {
            new ItemStack(Items.STONE), new ItemStack(Items.STICK), new ItemStack(firstBarItem())
        };
        // An empty temporary Storage pile removes itself on its first settle.
        Objects.requireNonNull(((StorageStackBE) stacks[0]).pile(), "Storage fixture has no pile")
                .setPermanent(true, null);
        BlockPos[] comparators = new BlockPos[stacks.length];
        for (int i = 0; i < stacks.length; i++) {
            comparators[i] = GameTestScaffold.placeComparator(helper, ORIGIN.east(3 * i));
        }
        helper.runAfterDelay(
                4,
                () -> {
                    for (int i = 0; i < stacks.length; i++) {
                        checkEquals(
                                0,
                                GameTestScaffold.comparatorOutput(helper, comparators[i]),
                                "Comparator lit before any change");
                        stacks[i].getItems().setStackInSlot(0, items[i].copy());
                    }
                    // The run publishes on its next tick and each comparator then waits out its
                    // own delay, so the check repeats each tick until it holds or the test times
                    // out.
                    helper.succeedWhen(() -> {
                        for (int i = 0; i < stacks.length; i++) {
                            checkEquals(
                                    1,
                                    GameTestScaffold.comparatorOutput(helper, comparators[i]),
                                    "Comparator output after one item in "
                                            + stacks[i].getBlockState().getBlock());
                        }
                    });
                });
    }

    /**
     * To reproduce the piston half: put a piston facing a Storage, a Singles, and a Bar Stack, each
     * holding an item, and power each piston with a redstone block. No piston extends, and each
     * stack stays where it was with its item.
     *
     * <p>The pathfinding half has no in-game form a test can control, since a mob's wandering
     * decides whether it ever tries the block. It guards the land pathfinding query vanilla's path
     * search makes: an empty or occupied Singles or Bar Stack answers that a mob cannot walk
     * through it, although its collision covers only its occupied cells.
     *
     * @param helper the GameTest helper running this check
     */
    public static void stacksRefusePistonsAndPathfinding(GameTestHelper helper) {
        StackBlockEntity[] stacks = {
            placeStorage(helper, ORIGIN.south(2)),
            placeSingles(helper, ORIGIN.east(3).south(2)),
            placeBar(helper, ORIGIN.east(6).south(2))
        };
        ItemStack[] items = {
            new ItemStack(Items.STONE), new ItemStack(Items.STICK), new ItemStack(firstBarItem())
        };
        BlockPos[] pistons = new BlockPos[stacks.length];
        for (int i = 0; i < stacks.length; i++) {
            stacks[i].getItems().setStackInSlot(0, items[i].copy());
            pistons[i] = helper.absolutePos(ORIGIN.east(3 * i).south());
            helper.getLevel()
                    .setBlock(
                            pistons[i],
                            Blocks.PISTON
                                    .defaultBlockState()
                                    .setValue(PistonBaseBlock.FACING, Direction.SOUTH),
                            Block.UPDATE_ALL);
            helper.getLevel()
                    .setBlock(
                            pistons[i].north(),
                            Blocks.REDSTONE_BLOCK.defaultBlockState(),
                            Block.UPDATE_ALL);
        }

        ServerLevel level = helper.getLevel();
        for (StackBlockEntity stack : new StackBlockEntity[] {stacks[1], stacks[2]}) {
            BlockPos pos = stack.getBlockPos();
            BlockPos emptyPos = pos.east();
            level.setBlock(emptyPos, stack.getBlockState(), Block.UPDATE_ALL);
            check(
                    !stack.getBlockState().isPathfindable(level, pos, PathComputationType.LAND),
                    "Occupied stack was pathfindable");
            check(
                    !level.getBlockState(emptyPos)
                            .isPathfindable(level, emptyPos, PathComputationType.LAND),
                    "Empty stack was pathfindable");
        }

        helper.runAfterDelay(
                4,
                () -> {
                    for (int i = 0; i < stacks.length; i++) {
                        check(
                                !helper.getLevel()
                                        .getBlockState(pistons[i])
                                        .getValue(PistonBaseBlock.EXTENDED),
                                "Piston extended into a stack");
                        BlockEntity atStack =
                                helper.getLevel().getBlockEntity(stacks[i].getBlockPos());
                        // The same live block entity must remain; an equal replacement would not.
                        @SuppressWarnings("ReferenceEquality")
                        boolean unmoved = atStack == stacks[i];
                        check(unmoved, "Piston moved a stack");
                        checkEquals(
                                items[i].getItem(),
                                stacks[i].getItems().getStackInSlot(0).getItem(),
                                "Piston changed stack contents");
                    }
                    helper.succeed();
                });
    }
}
