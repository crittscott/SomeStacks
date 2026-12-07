package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.droppedInColumn;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.droppedNear;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.firstBarItem;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeBar;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.seedSlot;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.signalAt;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.server.ServerGestureState;
import com.github.crittscott.somestacks.util.BarCubeIdx;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.StackMode;
import com.github.crittscott.somestacks.util.ViewRay;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

/**
 * Bar support and collapse in a live level: item validity, grounding at the bottom of a column,
 * footprint overlap deciding support across the alternating layer orientations, and player
 * extraction dropping what it unsupports. Player scenarios click through the loader; automation
 * scenarios are in {@link AutomationChecks} and protection scenarios in {@link ProtectionChecks}.
 */
public final class BarColumnChecks {
    private BarColumnChecks() {}

    /**
     * Stored Bars survive breaking and cascades with block drops disabled. To reproduce in-game:
     * disable minecraft:block_drops, break a filled Bar column, then extract a support from
     * another. All stored ingots are returned in packed drops.
     *
     * @param helper the GameTest helper running this check
     */
    public static void contentsDropWithBlockDropsDisabled(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var dispatcher = server.getCommands().getDispatcher();
        var source = server.createCommandSourceStack().withSuppressedOutput();
        try {
            int previous = dispatcher.execute("gamerule minecraft:block_drops", source);
            try {
                dispatcher.execute("gamerule minecraft:block_drops false", source);
                breakFullColumnAndCheckDrops(helper);
                // Keep the cascade outside the broken column's drop search area.
                BarStackBE bars = placeBar(helper, ORIGIN.east(6));
                Item item = firstBarItem();
                int upper = firstSupportedBy(0, BarCubeIdx.LAYER_SIZE, 2 * BarCubeIdx.LAYER_SIZE);
                seedSlot(bars.getItems(), 0, new ItemStack(item));
                seedSlot(bars.getItems(), upper, new ItemStack(item));
                int before = droppedNear(helper, bars.getBlockPos(), item);
                ItemStack extracted = bars.extractAt(0, null);
                int after = droppedNear(helper, bars.getBlockPos(), item);
                checkEquals(1, extracted.getCount(), "Extracted support count");
                checkEquals(
                        1, after - before, "Unsupported bar drop count with block drops disabled");
                checkEquals(
                        2,
                        after
                                - before
                                + GameTestScaffold.count(bars.getItems(), item)
                                + extracted.getCount(),
                        "Cascade item conservation with block drops disabled");
            } finally {
                dispatcher.execute("gamerule minecraft:block_drops " + (previous != 0), source);
            }
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException error) {
            throw new IllegalStateException("Cannot configure block-drops regression", error);
        }
        helper.succeed();
    }

    /**
     * Bar accepts configured ingots on its grounded bottom layer and rejects other items or
     * unsupported positions. To reproduce in-game: deposit a configured ingot into a bottom Bar
     * position, then try a non-ingot and a floating position. Only the grounded ingot is stored.
     *
     * @param helper the GameTest helper running this check
     */
    public static void validityAndBottomGroundingAreEnforced(GameTestHelper helper) {
        BarStackBE bars = placeBar(helper, ORIGIN);
        Item barItem = firstBarItem();
        ItemStack accepted = new ItemStack(barItem, 2);

        check(bars.depositAt(0, accepted), "Valid bottom bar was rejected");
        checkEquals(1, accepted.getCount(), "Accepted remainder");

        ItemStack invalid = new ItemStack(Items.STICK);
        check(!bars.depositAt(1, invalid), "Invalid Bar item was accepted");
        checkEquals(1, invalid.getCount(), "Rejected stack changed");
        helper.succeed();
    }

    /**
     * Bar holds brick items on every loader but not blocks built from bricks. To reproduce in-game:
     * deposit a brick, a nether brick, and a resin brick into a Bar Stack, then try a bricks block
     * and brick stairs. Only the three brick items are stored.
     *
     * @param helper the GameTest helper running this check
     */
    public static void bricksAreBarItemsButBrickBlocksAreNot(GameTestHelper helper) {
        for (Item brick : List.of(Items.BRICK, Items.NETHER_BRICK, Items.RESIN_BRICK)) {
            check(BarStackBE.isValidBarItem(new ItemStack(brick)), brick + " is not a Bar item");
        }
        for (Item block : List.of(Items.BRICKS, Items.BRICK_STAIRS, Items.NETHER_BRICKS)) {
            check(!BarStackBE.isValidBarItem(new ItemStack(block)), block + " is a Bar item");
        }

        BarStackBE bars = placeBar(helper, ORIGIN);
        check(
                bars.depositAt(0, new ItemStack(Items.RESIN_BRICK)),
                "Resin brick deposit was rejected");
        check(!bars.depositAt(1, new ItemStack(Items.BRICKS)), "Bricks block deposit was accepted");
        helper.succeed();
    }

    /**
     * A Bar above the bottom layer needs footprint overlap with a Bar beneath it. To reproduce
     * in-game: place one bottom Bar, then try depositing above both an overlapping and a disjoint
     * position. Only the overlapping Bar remains.
     *
     * @param helper the GameTest helper running this check
     */
    public static void upperBarRequiresOverlappingSupport(GameTestHelper helper) {
        BarStackBE bars = placeBar(helper, ORIGIN);
        Item barItem = firstBarItem();
        int upper = firstSupportedBy(0, 8, 16);

        check(!bars.depositAt(upper, new ItemStack(barItem)), "Floating upper bar was accepted");
        check(bars.depositAt(0, new ItemStack(barItem)), "Bottom bar deposit failed");
        check(bars.depositAt(upper, new ItemStack(barItem)), "Supported upper bar was rejected");
        helper.succeed();
    }

    /**
     * Player extraction cascades through Bars that lose support. To reproduce in-game: build a
     * vertical chain of supported Bars and extract its bottom Bar. The unsupported Bars above drop.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory creates the server player that clicks, holding the given stack in its
     *     main hand
     */
    public static void playerExtractionDropsUnsupportedBars(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        BarStackBE bars = placeBar(helper, ORIGIN);
        Item barItem = firstBarItem();
        int upper = firstSupportedBy(0, 8, 16);
        bars.depositAt(0, new ItemStack(barItem));
        bars.depositAt(upper, new ItemStack(barItem));

        ItemStack extracted = extractFirstBar(playerFactory, bars.getBlockPos());

        checkEquals(barItem, extracted.getItem(), "Extracted item");
        checkEquals(1, extracted.getCount(), "Extracted count");
        check(
                helper.getLevel().getBlockEntity(bars.getBlockPos()) == null,
                "Emptied Bar block remained");
        checkEquals(
                1, droppedNear(helper, bars.getBlockPos(), barItem), "Unsupported bar drop count");
        helper.succeed();
    }

    /**
     * A neighboring Bar with another overlapping support survives a player cascade. To reproduce
     * in-game: support an upper Bar with two lower Bars, then extract one lower support. The upper
     * Bar remains on the other.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory creates the server player that clicks, holding the given stack in its
     *     main hand
     */
    public static void supportedNeighborSurvivesPlayerExtraction(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        BarStackBE bars = placeBar(helper, ORIGIN);
        Item barItem = firstBarItem();
        int removedSupport = 0;
        int survivingSupport = 1;
        int upper = firstSupportedBy(survivingSupport, 8, 16);
        bars.depositAt(removedSupport, new ItemStack(barItem));
        bars.depositAt(survivingSupport, new ItemStack(barItem));
        bars.depositAt(upper, new ItemStack(barItem));

        extractFirstBar(playerFactory, bars.getBlockPos());

        checkEquals(
                barItem,
                bars.getItems().getStackInSlot(upper).getItem(),
                "Still-supported upper bar was removed");
        checkEquals(
                0, droppedNear(helper, bars.getBlockPos(), barItem), "A supported bar was dropped");
        helper.succeed();
    }

    /**
     * Plain-clicks bar position 0 of the Bar Stack at {@code pos} from the west with an empty hand
     * and returns what the hand took.
     */
    private static ItemStack extractFirstBar(
            Function<ItemStack, ServerPlayer> playerFactory, BlockPos pos) {
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
        try {
            InteractionChecks.use(
                    player,
                    InteractionChecks.aimAt(
                            player, pos, GameTestScaffold.cellBox(BlockType.BAR_STACK, 0)));
            return player.getMainHandItem().copy();
        } finally {
            ServerGestureState.clear(player.getUUID());
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
    }

    /**
     * Bar support across a block seam follows cuboid footprint overlap between alternating layers.
     * To reproduce in-game: fill a top-layer Bar below, then deposit into an overlapping bottom
     * position of the Bar block above. The cross-oriented overlap supports it.
     *
     * @param helper the GameTest helper running this check
     */
    public static void differentlyOrientedSeamUsesFootprintOverlap(GameTestHelper helper) {
        BarStackBE lower = placeBar(helper, ORIGIN);
        BarStackBE upper = placeBar(helper, ORIGIN.above());
        Item barItem = firstBarItem();
        int lowerTop = 56;
        int upperBottom = firstSeamSupportedBy(0);
        lower.getItems().insertItem(lowerTop, new ItemStack(barItem));

        check(
                upper.depositAt(upperBottom, new ItemStack(barItem)),
                "Cross-block footprint support was rejected");
        helper.succeed();
    }

    /**
     * A Bar deposit ray selects the last empty bar before the first occupied bar. To reproduce
     * in-game: place a Bar in the farther position of a bottom-layer row and aim through the empty
     * nearer position. The new Bar occupies the nearer position rather than passing through it.
     *
     * @param helper the GameTest helper running this check
     */
    public static void depositTraceStopsAtLastEmptyBeforeOccupiedBar(GameTestHelper helper) {
        BarStackBE bars = placeBar(helper, ORIGIN);
        Item barItem = firstBarItem();
        bars.getItems().insertItem(1, new ItemStack(barItem));
        BlockPos pos = bars.getBlockPos();
        double y = pos.getY() + 1.0 / 16.0;
        double z = pos.getZ() + 2.0 / 16.0;
        ViewRay ray =
                new ViewRay(new Vec3(pos.getX() - 1.0, y, z), new Vec3(pos.getX() + 2.0, y, z));

        checkEquals(0, bars.depositTarget(ray), "Bar trace deposit index");
        helper.succeed();
    }

    /**
     * Breaking a lower Bar block collapses Bars in the block above that depended on its seam. To
     * reproduce in-game: build supported Bars across a two-block seam and break the lower block.
     * The upper dependent Bars drop and its empty block disappears.
     *
     * @param helper the GameTest helper running this check
     */
    public static void breakingLowerBlockCollapsesDependentUpperBlock(GameTestHelper helper) {
        BarStackBE lower = placeBar(helper, ORIGIN);
        BarStackBE upper = placeBar(helper, ORIGIN.above());
        Item barItem = firstBarItem();
        int upperBottom = firstSeamSupportedBy(0);
        lower.getItems().insertItem(56, new ItemStack(barItem));
        upper.depositAt(upperBottom, new ItemStack(barItem));

        helper.getLevel()
                .setBlock(lower.getBlockPos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);

        check(
                helper.getLevel().getBlockEntity(upper.getBlockPos()) == null,
                "Dependent upper Bar block remained");
        checkEquals(
                2, droppedNear(helper, lower.getBlockPos(), barItem), "Break/collapse drop count");
        helper.succeed();
    }

    /**
     * Breaking a full Bar column drops all contents without spawning one entity per Bar. To
     * reproduce in-game: fill three stacked Bar blocks with one ingot type and break the bottom
     * block. Every ingot is returned once in consolidated dropped stacks.
     *
     * @param helper the GameTest helper running this check
     */
    public static void breakingFullColumnConsolidatesDrops(GameTestHelper helper) {
        breakFullColumnAndCheckDrops(helper);
        helper.succeed();
    }

    private static void breakFullColumnAndCheckDrops(GameTestHelper helper) {
        BarStackBE lower = placeBar(helper, ORIGIN);
        BarStackBE upper = placeBar(helper, ORIGIN.above());
        BarStackBE top = placeBar(helper, ORIGIN.above(2));
        Item barItem = firstBarItem();
        BlockPos lowerPos = lower.getBlockPos();
        BlockPos upperPos = upper.getBlockPos();
        BlockPos topPos = top.getBlockPos();

        for (int slot = 0; slot < BarStackBE.SLOTS; slot++) {
            seedSlot(lower.getItems(), slot, new ItemStack(barItem));
            seedSlot(upper.getItems(), slot, new ItemStack(barItem));
            seedSlot(top.getItems(), slot, new ItemStack(barItem));
        }

        GameTestScaffold.checkStateUpdatesPreserveContents(helper, lower);
        checkEquals(
                64,
                GameTestScaffold.count(upper.getItems(), barItem),
                "State update collapsed the middle Bar block");
        checkEquals(
                64,
                GameTestScaffold.count(top.getItems(), barItem),
                "State update collapsed the top Bar block");

        helper.getLevel().setBlock(lowerPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);

        check(
                helper.getLevel().getBlockEntity(lowerPos) == null,
                "Broken lower Bar block remained");
        check(
                helper.getLevel().getBlockEntity(upperPos) == null,
                "Collapsed upper Bar block remained");
        check(helper.getLevel().getBlockEntity(topPos) == null, "Collapsed top Bar block remained");

        List<ItemEntity> drops =
                droppedInColumn(helper, lowerPos, topPos).stream()
                        .filter(entity -> entity.getItem().is(barItem))
                        .toList();
        checkEquals(3, drops.size(), "Consolidated item-entity count");
        checkEquals(
                192,
                drops.stream().mapToInt(entity -> entity.getItem().getCount()).sum(),
                "Consolidated item count");
        check(
                drops.stream().allMatch(entity -> entity.getItem().getCount() == 64),
                "A full block's bars were not packed into one full stack");
    }

    /**
     * A player-triggered cascade consolidates matching drops across block boundaries. To reproduce
     * in-game: build a dense supported Bar column spanning two blocks and remove its lowest
     * support. All unsupported Bars are returned in consolidated item entities.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory creates the server player that clicks, holding the given stack in its
     *     main hand
     */
    public static void playerCascadeConsolidatesAcrossBlocks(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        BarStackBE lower = placeBar(helper, ORIGIN);
        BarStackBE upper = placeBar(helper, ORIGIN.above());
        Item barItem = firstBarItem();
        BlockPos lowerPos = lower.getBlockPos();
        BlockPos upperPos = upper.getBlockPos();

        int slot = 0;
        seedSlot(lower.getItems(), slot, new ItemStack(barItem));
        for (int layer = 1; layer < 8; layer++) {
            slot = firstSupportedBy(slot, layer * 8, (layer + 1) * 8);
            seedSlot(lower.getItems(), slot, new ItemStack(barItem));
        }

        slot = firstSeamSupportedBy(slot - 56);
        seedSlot(upper.getItems(), slot, new ItemStack(barItem));
        for (int layer = 1; layer < 8; layer++) {
            slot = firstSupportedBy(slot, layer * 8, (layer + 1) * 8);
            seedSlot(upper.getItems(), slot, new ItemStack(barItem));
        }

        ItemStack extracted = extractFirstBar(playerFactory, lowerPos);

        checkEquals(barItem, extracted.getItem(), "Extracted support item");
        checkEquals(1, extracted.getCount(), "Extracted support count");
        check(
                helper.getLevel().getBlockEntity(lowerPos) == null,
                "Emptied lower Bar block remained");
        check(
                helper.getLevel().getBlockEntity(upperPos) == null,
                "Emptied upper Bar block remained");

        List<ItemEntity> drops =
                droppedInColumn(helper, lowerPos, upperPos).stream()
                        .filter(entity -> entity.getItem().is(barItem))
                        .toList();
        checkEquals(2, drops.size(), "Cross-block cascade item-entity count");
        checkEquals(
                15,
                drops.stream().mapToInt(entity -> entity.getItem().getCount()).sum(),
                "Cross-block cascade item count");
        int[] counts =
                drops.stream().mapToInt(entity -> entity.getItem().getCount()).sorted().toArray();
        check(
                Arrays.equals(new int[] {7, 8}, counts),
                "Drops were not packed at their originating blocks: " + Arrays.toString(counts));
        helper.succeed();
    }

    /**
     * A Bar collapse never merges stacks with different data components. To reproduce in-game:
     * build a supported Bar chain from otherwise identical items carrying distinct components, then
     * remove the support. Each component identity remains a separate drop.
     *
     * @param helper the GameTest helper running this check
     * @param playerFactory creates the server player that clicks, holding the given stack in its
     *     main hand
     */
    public static void collapseDoesNotMergeDifferentComponents(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        BarStackBE bars = placeBar(helper, ORIGIN);
        Item barItem = firstBarItem();
        BlockPos pos = bars.getBlockPos();
        int[] upper = supportedBy(0, 8, 16);
        checkEquals(2, upper.length, "Test support fan-out");

        ItemStack first = new ItemStack(barItem);
        CustomData.update(
                DataComponents.CUSTOM_DATA, first, t -> t.putInt("somestacks_test_variant", 1));
        ItemStack second = new ItemStack(barItem);
        CustomData.update(
                DataComponents.CUSTOM_DATA, second, t -> t.putInt("somestacks_test_variant", 2));
        seedSlot(bars.getItems(), 0, new ItemStack(barItem));
        seedSlot(bars.getItems(), upper[0], first);
        seedSlot(bars.getItems(), upper[1], second);

        extractFirstBar(playerFactory, pos);

        List<ItemEntity> drops =
                droppedInColumn(helper, pos, pos).stream()
                        .filter(entity -> entity.getItem().is(barItem))
                        .toList();
        checkEquals(2, drops.size(), "Component-distinct item-entity count");
        checkEquals(
                2,
                drops.stream().mapToInt(entity -> entity.getItem().getCount()).sum(),
                "Component-distinct item count");
        int[] variants = drops.stream().mapToInt(BarColumnChecks::testVariant).sorted().toArray();
        check(
                Arrays.equals(new int[] {1, 2}, variants),
                "Different components were merged or changed: " + Arrays.toString(variants));
        helper.succeed();
    }

    /**
     * The comparator range reserves 0 for an empty column, as a vanilla container's does, and a
     * position holds one bar, so full means every position of every block occupied.
     *
     * <p>To reproduce in-game: compare an empty Bar column, the same column with one Bar, and a
     * full column. Their comparator outputs are 0, at least 1, and 15 respectively.
     *
     * @param helper the GameTest helper running this check
     */
    public static void comparatorReservesZeroForAnEmptyColumn(GameTestHelper helper) {
        BarStackBE bars = placeBar(helper, ORIGIN);
        Item barItem = firstBarItem();

        checkEquals(0, signalAt(helper, ORIGIN), "Empty column signal");

        bars.getItems().insertItem(0, new ItemStack(barItem, 1));
        checkEquals(1, signalAt(helper, ORIGIN), "Signal for a single bar in a whole column");

        for (int slot = 0; slot < BarStackBE.SLOTS; slot++) {
            bars.getItems().insertItem(slot, new ItemStack(barItem, 1));
        }
        checkEquals(15, signalAt(helper, ORIGIN), "Full column signal");
        helper.succeed();
    }

    /**
     * Every block in a Bar column reports the same whole-column fill. To reproduce in-game: make a
     * two-block column with one block full and the other empty, then place comparators against
     * both. Their outputs match.
     *
     * @param helper the GameTest helper running this check
     */
    public static void comparatorReadsTheWholeColumnFromEveryBlock(GameTestHelper helper) {
        BarStackBE lower = placeBar(helper, ORIGIN);
        placeBar(helper, ORIGIN.above());
        Item barItem = firstBarItem();
        for (int slot = 0; slot < BarStackBE.SLOTS; slot++) {
            lower.getItems().insertItem(slot, new ItemStack(barItem, 1));
        }

        // Half the column's positions are occupied, and both blocks report that rather than their
        // own.
        checkEquals(8, signalAt(helper, ORIGIN), "Lower block signal");
        checkEquals(8, signalAt(helper, ORIGIN.above()), "Upper block signal");
        helper.succeed();
    }

    /**
     * The fill is measured against the column's current height, so a run that loses a block reports
     * the same contents as a larger share of a smaller column.
     *
     * <p>To reproduce in-game: fill the lower half of a two-block Bar column, read its comparator,
     * then remove the empty upper block. The lower block's output rises from half full to full.
     *
     * @param helper the GameTest helper running this check
     */
    public static void comparatorFollowsAColumnLosingABlock(GameTestHelper helper) {
        BarStackBE lower = placeBar(helper, ORIGIN);
        placeBar(helper, ORIGIN.above());
        Item barItem = firstBarItem();
        for (int slot = 0; slot < BarStackBE.SLOTS; slot++) {
            lower.getItems().insertItem(slot, new ItemStack(barItem, 1));
        }
        checkEquals(8, signalAt(helper, ORIGIN), "Signal before the block was lost");

        helper.setBlock(ORIGIN.above(), Blocks.AIR);

        checkEquals(15, signalAt(helper, ORIGIN), "Signal after the block was lost");
        helper.succeed();
    }

    /**
     * Finds the first slot in a range that would be supported when only one other slot of a lone
     * Bar block is occupied.
     *
     * @param lowerIndex the block-local slot index taken as the only occupied slot
     * @param from the first block-local slot index to consider, inclusive
     * @param to the block-local slot index to stop at, exclusive
     * @return the lowest index in {@code [from, to)} that {@code lowerIndex} supports
     * @throws AssertionError if no index in the range is supported
     */
    public static int firstSupportedBy(int lowerIndex, int from, int to) {
        int[] supported = supportedBy(lowerIndex, from, to);
        if (supported.length > 0) {
            return supported[0];
        }
        throw new AssertionError("No supported upper bar");
    }

    /**
     * Lists the slots in a range that would be supported when only one other slot of a lone Bar
     * block is occupied. With no Bar block below, every bottom-layer slot counts as supported.
     *
     * @param lowerIndex the block-local slot index taken as the only occupied slot
     * @param from the first block-local slot index to consider, inclusive
     * @param to the block-local slot index to stop at, exclusive
     * @return the supported indices in {@code [from, to)} in ascending order; empty if none
     */
    public static int[] supportedBy(int lowerIndex, int from, int to) {
        boolean[] occupancy = new boolean[64];
        occupancy[lowerIndex] = true;
        int[] supported = new int[to - from];
        int count = 0;
        for (int index = from; index < to; index++) {
            if (BarCubeIdx.isGrounded(index, slot -> occupancy[slot], null)) {
                supported[count++] = index;
            }
        }
        return Arrays.copyOf(supported, count);
    }

    /**
     * Finds the first bottom-layer slot of a Bar block that one occupied top-layer position of the
     * Bar block below supports across the seam.
     *
     * @param seamIndex the occupied position within the lower block's top layer, 0 to 7
     * @return the lowest bottom-layer index, 0 to 7, that the seam position supports
     * @throws AssertionError if no bottom-layer index is supported
     */
    public static int firstSeamSupportedBy(int seamIndex) {
        boolean[] seam = new boolean[8];
        seam[seamIndex] = true;
        for (int index = 0; index < 8; index++) {
            if (BarCubeIdx.isSupported(index, slot -> false, slot -> seam[slot])) {
                return index;
            }
        }
        throw new AssertionError("No seam-supported bottom bar");
    }

    private static int testVariant(ItemEntity entity) {
        CustomData data = entity.getItem().get(DataComponents.CUSTOM_DATA);
        return data == null ? -1 : data.copyTag().getIntOr("somestacks_test_variant", -1);
    }
}
