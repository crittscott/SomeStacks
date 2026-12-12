package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.droppedNear;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.firstBarItem;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.heldAt;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeBar;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeSingles;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.seedSlot;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.setLayoutRotation;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.signalAt;

import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.server.ServerGestureState;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;
import com.github.crittscott.somestacks.util.StackMode;
import com.github.crittscott.somestacks.util.ViewRay;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Objects;
import java.util.function.Function;

/**
 * Singles support and gravity in a live level: grounding at the bottom of a column, a cell resting
 * on the one below it, visual columns lining up across differently rotated blocks, and extraction
 * shifting a column down while carrying each item's rotation with it. Player scenarios click
 * through the loader; automation scenarios are in {@link AutomationChecks}.
 */
public final class SinglesColumnChecks {
    // Seam cells below are worked out by hand. A block turned r quarter turns counterclockwise,
    // seen from above, shows in visual column (vx, vz) the storage column (x, z) given by:
    //   r = 0: (vx, vz)      r = 1: (3 - vz, vx)
    //   r = 2: (3 - vx, 3 - vz)      r = 3: (vz, 3 - vx)
    // Columns number z * 4 + x, and a cell is layer * 16 + column.

    private SinglesColumnChecks() {}

    /**
     * The stack types whose every place holds one item, with the comparator signals each is
     * expected to give, written out per type rather than read from the run's fill rule.
     */
    private enum OneItemType {
        BAR(3, 64, 1, 8, 15),
        SINGLES(0, 64, 1, 8, 15);

        /** The signal of a full column. */
        private final int full;

        /** The signal of a two-block column whose lower block is full. */
        private final int half;

        /** How far east of {@link GameTestScaffold#ORIGIN} this type's column stands. */
        private final int offset;

        /** The signal of a one-block column holding one item. */
        private final int oneItem;

        /** Places in one block. */
        private final int slots;

        OneItemType(int offset, int slots, int oneItem, int half, int full) {
            this.offset = offset;
            this.slots = slots;
            this.oneItem = oneItem;
            this.half = half;
            this.full = full;
        }

        /** One item this type stores, a fresh stack each call. */
        ItemStack item() {
            return new ItemStack(this == SINGLES ? Items.STONE : firstBarItem());
        }

        /** Places an empty block of this type at the structure-relative {@code relative}. */
        StackBlockEntity place(GameTestHelper helper, BlockPos relative) {
            return this == SINGLES ? placeSingles(helper, relative) : placeBar(helper, relative);
        }
    }

    /**
     * The bottom three cells of one visual column of a Singles Stack.
     *
     * @param bottom the cell on the bottom layer
     * @param middle the cell on the layer above it
     * @param top the cell on the layer above that
     */
    private record ColumnCells(int bottom, int middle, int top) {
        /** The bottom three cells of visual column {@code column}. */
        static ColumnCells of(int column) {
            return new ColumnCells(
                    SinglesCubeIdx.indexFromColumn(column, 0),
                    SinglesCubeIdx.indexFromColumn(column, 1),
                    SinglesCubeIdx.indexFromColumn(column, 2));
        }
    }

    /**
     * The bottom layer stands on the world, while an unsupported higher cell rejects a deposit. To
     * reproduce in-game: aim at an empty bottom cell and deposit, then aim at a higher cell with
     * nothing beneath it. Only the bottom deposit succeeds.
     *
     * @param helper the GameTest helper running this test
     */
    public static void standaloneBottomIsGroundedAndFloatingCellIsRejected(GameTestHelper helper) {
        SinglesStackBE singles = placeSingles(helper, ORIGIN);
        check(
                BlockType.SINGLES_STACK.admits(new ItemStack(Items.STICK)),
                "Stick is not valid for Singles tests");

        ItemStack grounded = new ItemStack(Items.STICK, 2);
        check(singles.depositAt(0, grounded), "Standalone bottom deposit failed");
        checkEquals(1, grounded.getCount(), "Grounded deposit remainder");

        ItemStack floating = new ItemStack(Items.STICK, 1);
        check(!singles.depositAt(16 + 1, floating), "Floating deposit succeeded");
        checkEquals(1, floating.getCount(), "Rejected deposit changed input");
        helper.succeed();
    }

    /**
     * A Singles item is supported by the cell directly beneath it. To reproduce in-game: deposit
     * into a bottom cell, then the same visual column one layer higher. Both items remain stacked.
     *
     * @param helper the GameTest helper running this test
     */
    public static void upperCellUsesTheCellImmediatelyBelow(GameTestHelper helper) {
        SinglesStackBE singles = placeSingles(helper, ORIGIN);
        int column = 5;
        int bottom = SinglesCubeIdx.indexFromColumn(column, 0);
        int secondLayer = SinglesCubeIdx.indexFromColumn(column, 1);

        check(singles.depositAt(bottom, new ItemStack(Items.STICK)), "Bottom deposit failed");
        check(
                singles.depositAt(secondLayer, new ItemStack(Items.PAPER)),
                "Supported upper deposit failed");
        helper.succeed();
    }

    /**
     * Support across a block seam follows visual columns despite different block rotations. To
     * reproduce in-game: rotate two stacked Singles blocks differently, fill a top cell of the
     * lower block, then deposit into the visually aligned bottom cell above. The deposit succeeds.
     *
     * @param helper the GameTest helper running this test
     */
    public static void differentlyRotatedBlocksShareVisualSeamColumns(GameTestHelper helper) {
        SinglesStackBE lower = placeSingles(helper, ORIGIN);
        SinglesStackBE upper = placeSingles(helper, ORIGIN.above());
        setLayoutRotation(lower, 1);
        setLayoutRotation(upper, 3);
        // Visual column 6 is (vx 2, vz 1): storage column (2, 2), number 10, under one quarter
        // turn, and (1, 1), number 5, under three.
        int lowerTop = 3 * 16 + 10;
        int upperBottom = 5;

        lower.getItems().insertItem(lowerTop, new ItemStack(Items.STICK));
        ItemStack offered = new ItemStack(Items.PAPER);

        check(upper.depositAt(upperBottom, offered), "Visual seam did not support the upper block");
        checkEquals(0, offered.getCount(), "Upper deposit remainder");
        helper.succeed();
    }

    /**
     * Extraction shifts only the aimed visual column down one layer and carries item rotations. To
     * reproduce in-game: make a three-item vertical Singles column, rotate the upper two items, and
     * extract the bottom item. The other two descend with their orientations unchanged.
     *
     * @param helper the GameTest helper running this test
     * @param playerFactory supplies the Survival player each step acts as, holding the given stack
     *     in its main hand
     */
    public static void extractionShiftsOneColumnAndCarriesItemRotation(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        ColumnCells cells = ColumnCells.of(3);
        SinglesStackBE singles = seededColumn(helper, cells, Items.STICK, Items.PAPER, Items.APPLE);
        int bottom = cells.bottom();
        int middle = cells.middle();
        int top = cells.top();
        singles.setCubeRotation(middle, 1);
        singles.setCubeRotation(top, 3);

        ItemStack extracted = extractCell(playerFactory, singles, bottom);

        checkEquals(Items.STICK, extracted.getItem(), "Extracted item");
        checkEquals(
                Items.PAPER,
                singles.getItems().getStackInSlot(bottom).getItem(),
                "Middle item did not shift to bottom");
        checkEquals(1, singles.getCubeRotation(bottom), "Middle item rotation did not move");
        checkEquals(
                Items.APPLE,
                singles.getItems().getStackInSlot(middle).getItem(),
                "Top item did not shift to middle");
        checkEquals(3, singles.getCubeRotation(middle), "Top item rotation did not move");
        check(
                singles.getItems().getStackInSlot(top).isEmpty(),
                "Top source cell remained occupied");
        checkEquals(0, singles.getCubeRotation(top), "Vacated cell retained a rotation");
        helper.succeed();
    }

    /**
     * Validity gates insertion only, so an item stored before the rule narrowed under it has to
     * survive the shift that closes the gap beneath it. An ingot stands in for such an item: a
     * Singles Stack refuses one from a deposit, because Bar accepts it, but may be holding one that
     * predates a data pack reload.
     *
     * <p>To reproduce in-game: store an item in Singles, change the ingot list so Singles would now
     * reject it, place another item below it, and extract the lower item. The newly rejected stored
     * item moves down rather than being lost.
     *
     * @param helper the GameTest helper running this test
     * @param playerFactory supplies the Survival player each step acts as, holding the given stack
     *     in its main hand
     */
    public static void shiftKeepsAnItemItWouldNoLongerAccept(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        SinglesStackBE singles = placeSingles(helper, ORIGIN);
        BlockPos pos = singles.getBlockPos();
        Item legacy = firstBarItem();
        check(
                !BlockType.SINGLES_STACK.admits(new ItemStack(legacy)),
                "Test needs an item a Singles Stack refuses");
        int bottom = SinglesCubeIdx.indexFromColumn(0, 0);
        int second = SinglesCubeIdx.indexFromColumn(0, 1);
        singles.getItems().insertItem(bottom, new ItemStack(Items.APPLE));
        seedSlot(singles.getItems(), second, new ItemStack(legacy));

        ItemStack extracted = extractCell(playerFactory, singles, bottom);

        checkEquals(Items.APPLE, extracted.getItem(), "Extracted item");
        int accounted = heldAt(helper, pos, legacy) + droppedNear(helper, pos, legacy);
        checkEquals(1, accounted, "Refused item after the shift that moved it");
        helper.succeed();
    }

    /**
     * The same conservation across a block boundary: the item handed down from the block above is
     * one the receiving block would refuse from a deposit.
     *
     * <p>To reproduce in-game: store an item in the bottom cell of an upper Singles block, change
     * the ingot list so Singles rejects it, and extract the aligned top item below. The stored item
     * crosses the seam rather than being lost.
     *
     * @param helper the GameTest helper running this test
     * @param playerFactory supplies the Survival player each step acts as, holding the given stack
     *     in its main hand
     */
    public static void drawDownKeepsAnItemItWouldNoLongerAccept(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        SinglesStackBE lower = placeSingles(helper, ORIGIN);
        SinglesStackBE upper = placeSingles(helper, ORIGIN.above());
        BlockPos lowerPos = lower.getBlockPos();
        BlockPos upperPos = upper.getBlockPos();
        Item legacy = firstBarItem();
        check(
                !BlockType.SINGLES_STACK.admits(new ItemStack(legacy)),
                "Test needs an item a Singles Stack refuses");
        int bottom = SinglesCubeIdx.indexFromColumn(0, 0);
        lower.getItems().insertItem(bottom, new ItemStack(Items.APPLE));
        seedSlot(upper.getItems(), bottom, new ItemStack(legacy));

        ItemStack extracted = extractCell(playerFactory, lower, bottom);

        checkEquals(Items.APPLE, extracted.getItem(), "Extracted item");
        int accounted =
                heldAt(helper, lowerPos, legacy)
                        + heldAt(helper, upperPos, legacy)
                        + droppedNear(helper, lowerPos, legacy);
        checkEquals(1, accounted, "Refused item after being drawn down across the seam");
        helper.succeed();
    }

    /**
     * Singles gravity shifts occupied cells exactly one layer and does not compact a preexisting
     * gap. To reproduce in-game: use automation to leave a gap between two items in one column,
     * then extract the bottom item. The gap remains and the upper item descends only one layer.
     *
     * @param helper the GameTest helper running this test
     * @param playerFactory supplies the Survival player each step acts as, holding the given stack
     *     in its main hand
     */
    public static void extractionPreservesAnExistingGap(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        ColumnCells cells = ColumnCells.of(2);
        SinglesStackBE singles = seededColumn(helper, cells, Items.STICK, Items.AIR, Items.PAPER);

        extractCell(playerFactory, singles, cells.bottom());

        check(
                singles.getItems().getStackInSlot(cells.bottom()).isEmpty(),
                "Existing gap was compacted away");
        checkEquals(
                Items.PAPER,
                singles.getItems().getStackInSlot(cells.middle()).getItem(),
                "Upper item did not shift exactly one layer");
        helper.succeed();
    }

    /**
     * Extraction draws from the visually aligned column across a differently rotated block seam. To
     * reproduce in-game: rotate two stacked Singles blocks differently, put items across one visual
     * seam column, rotate the upper item, and extract the lower item. The upper item crosses the
     * seam with its item rotation intact and its emptied block disappears.
     *
     * @param helper the GameTest helper running this test
     * @param playerFactory supplies the Survival player each step acts as, holding the given stack
     *     in its main hand
     */
    public static void extractionDrawsAcrossDifferentlyRotatedBlockBoundary(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        SinglesStackBE lower = placeSingles(helper, ORIGIN);
        SinglesStackBE upper = placeSingles(helper, ORIGIN.above());
        setLayoutRotation(lower, 1);
        setLayoutRotation(upper, 2);
        // Visual column 9 is (vx 1, vz 2): storage column (1, 1), number 5, under one quarter
        // turn, and (2, 1), number 6, under two.
        int lowerTop = 3 * 16 + 5;
        int upperBottom = 6;
        lower.getItems().insertItem(lowerTop, new ItemStack(Items.STICK));
        upper.getItems().insertItem(upperBottom, new ItemStack(Items.PAPER));
        upper.setCubeRotation(upperBottom, 3);

        extractCell(playerFactory, lower, lowerTop);

        checkEquals(
                Items.PAPER,
                lower.getItems().getStackInSlot(lowerTop).getItem(),
                "Item did not cross the visual block seam");
        checkEquals(3, lower.getCubeRotation(lowerTop), "Cross-seam item rotation changed");
        check(
                helper.getLevel().getBlockEntity(upper.getBlockPos()) == null,
                "Emptied top block remained");
        helper.succeed();
    }

    /**
     * A modified click aimed down through an empty column of an upper Singles block, onto the full
     * block below it, deposits into the upper block's bottom cell of that column. To reproduce
     * in-game: stack two Singles blocks, fill the lower one, and put one item in a corner column of
     * the upper one. Holding an item and the Stack Modifier, look straight down through another
     * empty column of the upper block and right-click: the item lands in the upper block's bottom
     * cell of that column.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory makes the loader's test player, holding the given stack in its main hand
     */
    public static void depositDownThroughAnUpperBlockFillsItsBottomCell(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        SinglesStackBE lower = placeSingles(helper, ORIGIN);
        SinglesStackBE upper = placeSingles(helper, ORIGIN.above());
        GameTestScaffold.fill(lower, Items.STONE);
        // The south-east corner column, cell 15; the click goes down the north-west column, 0.
        seedSlot(upper.getItems(), 15, new ItemStack(Items.APPLE));
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.STICK, 2));
        ServerGestureState.set(player, StackMode.SINGLES_STACK, true);
        try {
            InteractionChecks.use(
                    player, InteractionChecks.aimDown(player, lower.getBlockPos(), 0.125, 0.125));
            checkEquals(
                    Items.STICK,
                    upper.getItems().getStackInSlot(0).getItem(),
                    "Upper bottom cell after a deposit through it");
            checkEquals(1, player.getMainHandItem().getCount(), "Deposit did not spend one item");
            checkEquals(
                    0,
                    GameTestScaffold.count(lower.getItems(), Items.STICK),
                    "Lower block took the deposit");
        } finally {
            ServerGestureState.clear(player.getUUID());
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
        helper.succeed();
    }

    /**
     * Places a two-block column of {@code type} at its offset whose lower block is full and whose
     * upper block is empty.
     *
     * @return the structure-relative position of the lower block
     */
    private static BlockPos placeHalfFullColumn(GameTestHelper helper, OneItemType type) {
        BlockPos base = ORIGIN.east(type.offset);
        StackBlockEntity lower = type.place(helper, base);
        type.place(helper, base.above());
        for (int slot = 0; slot < type.slots; slot++) {
            lower.getItems().insertItem(slot, type.item());
        }
        return base;
    }

    /**
     * Places a Singles Stack at {@link GameTestScaffold#ORIGIN} holding one of each given item in
     * {@code cells}, bottom first; {@link Items#AIR} leaves its cell empty.
     */
    private static SinglesStackBE seededColumn(
            GameTestHelper helper, ColumnCells cells, Item bottom, Item middle, Item top) {
        SinglesStackBE singles = placeSingles(helper, ORIGIN);
        int[] slots = {cells.bottom(), cells.middle(), cells.top()};
        Item[] items = {bottom, middle, top};
        for (int layer = 0; layer < slots.length; layer++) {
            ItemStack stack = new ItemStack(items[layer]);
            if (!stack.isEmpty()) singles.getItems().insertItem(slots[layer], stack);
        }
        return singles;
    }

    /**
     * Plain-clicks cell {@code index} of {@code singles} from the west with an empty hand, aiming
     * through the cell where the block's rotation puts it, and returns what the hand took.
     */
    private static ItemStack extractCell(
            Function<ItemStack, ServerPlayer> playerFactory, SinglesStackBE singles, int index) {
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
        try {
            InteractionChecks.use(
                    player,
                    InteractionChecks.aimAt(
                            player,
                            singles.getBlockPos(),
                            SinglesCubeIdx.GRID.localBox(index, singles.getRotation())));
            return player.getMainHandItem().copy();
        } finally {
            ServerGestureState.clear(player.getUUID());
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
    }

    /**
     * A deposit ray stops at the last empty cell before an occupied cell. To reproduce in-game:
     * place an item deeper in a Singles row and aim through the empty cells toward it. The new item
     * occupies the empty cell immediately in front of the stored item.
     *
     * @param helper the GameTest helper running this test
     */
    public static void depositTraceStopsAtLastEmptyBeforeOccupiedCell(GameTestHelper helper) {
        SinglesStackBE singles = placeSingles(helper, ORIGIN);
        singles.getItems().insertItem(8, new ItemStack(Items.STICK));
        BlockPos blockPos = singles.getBlockPos();

        int result = singles.depositTarget(traceThroughBlock(blockPos));

        checkEquals(4, result, "Trace deposit index");
        helper.succeed();
    }

    /**
     * An unobstructed deposit ray selects its farthest supported cell. To reproduce in-game: aim
     * through an entirely empty supported Singles row and deposit. The item appears in the farthest
     * cell on that ray.
     *
     * @param helper the GameTest helper running this test
     */
    public static void depositTraceUsesFarthestCellWhenNothingIsOccupied(GameTestHelper helper) {
        SinglesStackBE singles = placeSingles(helper, ORIGIN);
        BlockPos blockPos = singles.getBlockPos();

        int result = singles.depositTarget(traceThroughBlock(blockPos));

        checkEquals(12, result, "Trace deposit index");
        helper.succeed();
    }

    /**
     * Breaking the middle Singles block drops only its local items and does not pull the upper
     * block through the new gap. To reproduce in-game: put one distinct item in the same column of
     * each block in a three-block Singles run and break the middle block. Its item drops and the
     * upper item stays in the upper block.
     *
     * @param helper the GameTest helper running this test
     */
    public static void breakingMiddleBlockDropsItsContentsWithoutClosingTheGap(
            GameTestHelper helper) {
        SinglesStackBE lower = placeSingles(helper, ORIGIN);
        SinglesStackBE middle = placeSingles(helper, ORIGIN.above());
        SinglesStackBE upper = placeSingles(helper, ORIGIN.above(2));
        lower.getItems().insertItem(0, new ItemStack(Items.STONE));
        middle.getItems().insertItem(0, new ItemStack(Items.DIRT));
        upper.getItems().insertItem(0, new ItemStack(Items.APPLE));

        GameTestScaffold.checkStateUpdatesPreserveContents(helper, middle);

        helper.setBlock(ORIGIN.above(), Blocks.AIR);

        checkEquals(
                1,
                GameTestScaffold.droppedNear(helper, middle.getBlockPos(), Items.DIRT),
                "Dropped middle contents");
        checkEquals(
                1,
                GameTestScaffold.heldAt(helper, lower.getBlockPos(), Items.STONE),
                "Lower contents");
        checkEquals(
                1,
                GameTestScaffold.heldAt(helper, upper.getBlockPos(), Items.APPLE),
                "Upper contents");
        check(
                helper.getLevel().getBlockEntity(upper.getBlockPos()) instanceof SinglesStackBE,
                "Upper block moved into the gap");
        checkEquals(
                Items.APPLE,
                upper.getItems().getStackInSlot(0).getItem(),
                "Upper item moved out of its block");
        helper.succeed();
    }

    /**
     * A ray entering the block's lowest north-west cell head on and running clear through it, so
     * the cells it meets are the column the trace is being asked about.
     */
    private static ViewRay traceThroughBlock(BlockPos blockPos) {
        double x = blockPos.getX() + 0.125;
        double y = blockPos.getY() + 0.125;
        return new ViewRay(
                new Vec3(x, y, blockPos.getZ() - 1.0), new Vec3(x, y, blockPos.getZ() + 2.0));
    }

    /**
     * The comparator range reserves 0 for an empty column, as a vanilla container's does, and a
     * Singles cell or Bar position holds one item, so full means every place in every block
     * occupied.
     *
     * <p>To reproduce in-game: compare an empty Singles column, the same column with one item, and
     * a full column, then the same with a Bar column and ingots. Their comparator outputs are 0, at
     * least 1, and 15 respectively.
     *
     * @param helper the GameTest helper running this test
     */
    public static void comparatorReservesZeroForAnEmptyColumn(GameTestHelper helper) {
        for (OneItemType type : OneItemType.values()) {
            BlockPos base = ORIGIN.east(type.offset);
            StackBlockEntity stack = type.place(helper, base);

            checkEquals(0, signalAt(helper, base), type + " empty column signal");

            stack.getItems().insertItem(0, type.item());
            checkEquals(type.oneItem, signalAt(helper, base), type + " single-item signal");

            for (int slot = 0; slot < type.slots; slot++) {
                stack.getItems().insertItem(slot, type.item());
            }
            checkEquals(type.full, signalAt(helper, base), type + " full column signal");
        }
        helper.succeed();
    }

    /**
     * Every block in a Singles or Bar column reports the same whole-column fill. To reproduce
     * in-game: make a two-block column of each type with one block full and the other empty, then
     * place comparators against both blocks. Both report the half-full value.
     *
     * @param helper the GameTest helper running this test
     */
    public static void comparatorReadsTheWholeColumnFromEveryBlock(GameTestHelper helper) {
        for (OneItemType type : OneItemType.values()) {
            BlockPos base = placeHalfFullColumn(helper, type);

            // Half the column is occupied, and both blocks report that rather than their own.
            checkEquals(type.half, signalAt(helper, base), type + " lower block signal");
            checkEquals(type.half, signalAt(helper, base.above()), type + " upper block signal");
        }
        helper.succeed();
    }

    /**
     * The fill is measured against the column's current height, so a run that loses a block reports
     * the same contents as a larger share of a smaller column.
     *
     * <p>To reproduce in-game: fill the lower half of a two-block Singles column, read its
     * comparator, then remove the empty upper block, and repeat with a Bar column. The lower
     * block's output rises from half full to full.
     *
     * @param helper the GameTest helper running this test
     */
    public static void comparatorFollowsAColumnLosingABlock(GameTestHelper helper) {
        for (OneItemType type : OneItemType.values()) {
            BlockPos base = placeHalfFullColumn(helper, type);
            checkEquals(type.half, signalAt(helper, base), type + " signal before the loss");

            helper.setBlock(base.above(), Blocks.AIR);

            checkEquals(type.full, signalAt(helper, base), type + " signal after the loss");
        }
        helper.succeed();
    }

    /**
     * Joining two columns refreshes the comparators beside every block of the joined column, even
     * when the joined fill reads the same as the lower column did alone.
     *
     * <p>To reproduce in-game: put one item in a Singles block, leave a gap above it, place an
     * empty Singles block above the gap with a comparator against it, then fill the gap with
     * another Singles block. The comparator turns on, reading the joined column's fill.
     *
     * @param helper the GameTest helper running this check
     */
    public static void comparatorFollowsJoinedColumns(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos topRelative = ORIGIN.above(2);
        BlockPos comparatorPos = helper.absolutePos(topRelative).east();
        SinglesStackBE lower = placeSingles(helper, ORIGIN);
        placeSingles(helper, topRelative);
        check(
                level.setBlock(
                        comparatorPos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL),
                "Could not place comparator support");
        check(
                level.setBlock(
                        comparatorPos,
                        Blocks.COMPARATOR
                                .defaultBlockState()
                                .setValue(HorizontalDirectionalBlock.FACING, Direction.WEST),
                        Block.UPDATE_ALL),
                "Could not place comparator");
        lower.getItems().insertItem(0, new ItemStack(Items.STONE, 1));

        helper.runAfterDelay(
                3,
                () -> {
                    checkEquals(1, signalAt(helper, ORIGIN), "Lower column signal");
                    checkEquals(0, comparatorOutput(level, comparatorPos), "Upper comparator");

                    placeSingles(helper, ORIGIN.above());

                    helper.runAfterDelay(
                            4,
                            () -> {
                                // One item still reads 1 across three blocks, the same value the
                                // lower column published alone.
                                checkEquals(1, signalAt(helper, topRelative), "Joined signal");
                                checkEquals(
                                        1,
                                        comparatorOutput(level, comparatorPos),
                                        "Upper comparator after joining");
                                helper.succeed();
                            });
                });
    }

    private static int comparatorOutput(Level level, BlockPos comparatorPos) {
        ComparatorBlockEntity comparator =
                (ComparatorBlockEntity)
                        Objects.requireNonNull(
                                level.getBlockEntity(comparatorPos),
                                "Comparator block entity was missing");
        return comparator.getOutputSignal();
    }
}
