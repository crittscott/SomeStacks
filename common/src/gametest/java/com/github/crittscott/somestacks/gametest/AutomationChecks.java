package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.count;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.droppedNear;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.firstBarItem;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.heldAt;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.occupied;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeBar;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeSingles;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeStorage;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.seedSlot;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.withPolicy;

import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StackRun;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import javax.annotation.Nullable;

/**
 * Automation scenarios shared by every loader, each driven through that loader's own automation
 * surface: the {@link GameTestScaffold.Automation} its support class builds over NeoForge's
 * item-handler capability or Fabric's Transfer API storage.
 */
public final class AutomationChecks {
    private AutomationChecks() {}

    /** A loader placement-event refusal that reports each event it refuses. */
    @FunctionalInterface
    public interface CountingPlacementVeto {
        /**
         * Refuses every placement event at {@code pos} through the loader's own placement event, as
         * a protection mod that refuses only there does.
         *
         * @param level the level the refusal applies in
         * @param pos the refused position, in world coordinates
         * @param onRefusal runs once for each placement event refused
         * @return an action that lifts the refusal
         */
        Runnable vetoAt(ServerLevel level, BlockPos pos, Runnable onRefusal);
    }

    /** The loader's automation lookup for a block entity, as a hopper or pipe on a face asks it. */
    @FunctionalInterface
    public interface SidedLookup {
        /**
         * Whether the loader's automation lookup finds the block entity's item access on {@code
         * side}.
         *
         * @param blockEntity the block entity to query, which must be in a server level
         * @param side the face to query, or null for the sideless query
         * @return whether item access is exposed there
         */
        boolean exposes(BlockEntity blockEntity, @Nullable Direction side);
    }

    /**
     * Every face of every stack type, and the sideless query, exposes the whole-run item access.
     *
     * <p>To reproduce in-game: connect sided item automation to each face of every stack type and
     * verify every face exposes the same inventory.
     *
     * @param helper the GameTest helper running this test
     * @param lookup asks the loader's automation lookup for a block entity's item access on a side
     */
    public static void automationIsAvailableFromEverySide(
            GameTestHelper helper, SidedLookup lookup) {
        List<BlockEntity> stacks =
                List.of(
                        placeStorage(helper, ORIGIN),
                        placeSingles(helper, ORIGIN.east(3)),
                        placeBar(helper, ORIGIN.east(6)));
        for (BlockEntity stack : stacks) {
            for (Direction side : Direction.values()) {
                check(
                        lookup.exposes(stack, side),
                        stack.getBlockState().getBlock() + " item access missing on " + side);
            }
            check(
                    lookup.exposes(stack, null),
                    stack.getBlockState().getBlock() + " item access missing on null side");
        }
        helper.succeed();
    }

    /**
     * No in-game form: a simulation has no visible effect. This guards that a simulated automation
     * extraction from a Bar Stack reports the bar without changing the stored contents.
     *
     * @param helper the GameTest helper running this test
     * @param automation returns the loader's automation access to a stack block entity
     */
    public static void barSimulationDoesNotMutateExtraction(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        BarStackBE bars = placeBar(helper, ORIGIN);
        Item barItem = firstBarItem();
        check(bars.depositAt(0, new ItemStack(barItem)), "Bar fixture deposit failed");

        ItemStack simulated = automation.apply(bars).extract(0, 64, true);

        checkEquals(barItem, simulated.getItem(), "Simulated item");
        checkEquals(1, simulated.getCount(), "Simulated count");
        checkEquals(
                barItem,
                bars.getItems().getStackInSlot(0).getItem(),
                "Simulation mutated contents");
        helper.succeed();
    }

    /**
     * Automation extraction from a Bar column moves the topmost bar into the hole instead of
     * dropping what the taken bar held up.
     *
     * <p>To reproduce in-game: feed ten {@code somestacks:ingots} items through a hopper into a
     * one-block Bar Stack, then let a hopper beneath it pull one bar. The top bar fills the hole at
     * the bottom and no item entity drops.
     *
     * @param helper the GameTest helper running this test
     * @param automation returns the loader's automation access to a stack block entity
     */
    public static void barAutomationBackfillsWithoutDropping(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        BarStackBE bars = placeBar(helper, ORIGIN);
        Item barItem = firstBarItem();
        GameTestScaffold.Automation access = automation.apply(bars);
        check(access.insertStacked(new ItemStack(barItem, 10)).isEmpty(), "Bars were refused");

        ItemStack extracted = access.extract(0, 64, false);
        checkEquals(1, extracted.getCount(), "Automated extracted count");
        checkEquals(9, count(bars.getItems(), barItem), "Count after extraction");
        checkEquals(barItem, bars.getItems().getStackInSlot(0).getItem(), "Backfilled item");
        checkEquals(0, droppedNear(helper, bars.getBlockPos(), barItem), "Dropped bar count");
        helper.succeed();
    }

    /**
     * Bar backfill moves a stored bar a data pack reload has since dropped from the ingot tag, so
     * no stored item is lost.
     *
     * <p>To reproduce in-game: with a data pack that adds {@code minecraft:stick} to the {@code
     * somestacks:ingots} item tag, place a Bar Stack with an iron ingot and deposit a stick beside
     * it in the bottom layer. Remove the stick from the tag and run {@code /reload}, then put a
     * hopper under the Bar Stack. The hopper pulls the ingot; the stick is afterwards either still
     * in the Bar Stack or lying on the ground beside it, and never disappears.
     *
     * @param helper the GameTest helper running this test
     * @param automation returns the loader's automation access to a stack block entity
     */
    public static void barBackfillKeepsAStoredItemNoLongerAccepted(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        BarStackBE bars = placeBar(helper, ORIGIN);
        Item barItem = firstBarItem();
        BlockPos pos = bars.getBlockPos();
        check(
                !BlockType.BAR_STACK.admits(new ItemStack(Items.STICK)),
                "Test needs an item Bar refuses");
        bars.getItems().insertItem(0, new ItemStack(barItem));
        seedSlot(bars.getItems(), 1, new ItemStack(Items.STICK));

        ItemStack extracted = automation.apply(bars).extract(0, 64, false);
        checkEquals(barItem, extracted.getItem(), "Automated extracted item");
        checkEquals(1, extracted.getCount(), "Automated extracted count");
        int accounted = heldAt(helper, pos, Items.STICK) + droppedNear(helper, pos, Items.STICK);
        checkEquals(1, accounted, "Stored item after backfill");
        helper.succeed();
    }

    /**
     * No in-game form: a vanilla hopper cannot choose the position it inserts into. This guards
     * position-addressed insertion through the loader's automation view: an unsupported position
     * refuses the bars, simulated or committed; a grounded empty position takes exactly one; and
     * the caller's offered stack is left untouched.
     *
     * @param helper the GameTest helper running this test
     * @param automation returns the loader's automation access to a stack block entity
     */
    public static void barInsertionAnswersForThePositionItIsGiven(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        BarStackBE bars = placeBar(helper, ORIGIN);
        ItemStack offered = new ItemStack(firstBarItem(), 4);
        GameTestScaffold.Automation access = automation.apply(bars);

        checkEquals(4, access.insert(8, offered, true).getCount(), "Simulated unsupported");
        checkEquals(4, access.insert(8, offered, false).getCount(), "Committed unsupported");
        checkEquals(0, occupied(bars.getItems()), "Unsupported position stored a bar");
        checkEquals(3, access.insert(0, offered, true).getCount(), "Simulated grounded");
        checkEquals(3, access.insert(0, offered, false).getCount(), "Committed grounded");
        checkEquals(4, offered.getCount(), "Automation mutated caller input");
        checkEquals(1, occupied(bars.getItems()), "Occupied position count");
        helper.succeed();
    }

    /**
     * No in-game form: an ordinary player cannot make automation re-enter a run's handler. This
     * guards the refusal of an automation insertion that arrives while another structural edit is
     * still running (as a neighbor woken by that edit could send), and that the next insertion
     * succeeds once the edit ends.
     *
     * @param helper the GameTest helper running this test
     * @param automation returns the loader's automation access to a stack block entity
     */
    public static void reentrantStructuralEditIsRefused(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        GameTestScaffold.Automation access = automation.apply(placeSingles(helper, ORIGIN));
        ItemStack offered = new ItemStack(Items.STICK);
        boolean claimed = StackRun.beginAutomationEdit();
        try {
            check(claimed, "Structural edit guard was already claimed");
            checkEquals(
                    1,
                    access.insert(0, offered, false).getCount(),
                    "Reentrant insertion accepted an item");
        } finally {
            if (claimed) {
                StackRun.endAutomationEdit();
            }
        }
        check(access.insert(0, offered, false).isEmpty(), "Released guard still refused insertion");
        helper.succeed();
    }

    /**
     * Automation extraction from a Singles column shifts the cells above down exactly as a player's
     * extraction does.
     *
     * <p>To reproduce in-game: place a Singles Stack with a stick in a bottom-layer cell and paper
     * on top of it, then put a hopper beneath the block. The hopper pulls the stick and the paper
     * drops into the stick's cell. No in-game form for choosing which cell automation takes from: a
     * vanilla hopper pulls whatever position it reaches first.
     *
     * @param helper the GameTest helper running this test
     * @param automation returns the loader's automation access to a stack block entity
     */
    public static void singlesExtractionUsesThePlayerGravityPath(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        SinglesStackBE singles = placeSingles(helper, ORIGIN);
        int bottom = SinglesCubeIdx.indexFromColumn(0, 0);
        int above = SinglesCubeIdx.indexFromColumn(0, 1);
        singles.getItems().insertItem(bottom, new ItemStack(Items.STICK));
        singles.getItems().insertItem(above, new ItemStack(Items.PAPER));
        GameTestScaffold.Automation access = automation.apply(singles);

        ItemStack simulated = access.extract(bottom, 64, true);
        checkEquals(Items.STICK, simulated.getItem(), "Simulated extracted item");
        checkEquals(
                Items.STICK,
                singles.getItems().getStackInSlot(bottom).getItem(),
                "Simulation mutated contents");
        ItemStack extracted = access.extract(bottom, 64, false);
        checkEquals(1, extracted.getCount(), "Extracted count");
        checkEquals(
                Items.PAPER,
                singles.getItems().getStackInSlot(bottom).getItem(),
                "Column did not shift");
        helper.succeed();
    }

    /**
     * No in-game form: a vanilla hopper cannot choose the cell it inserts into. This guards
     * cell-addressed insertion through the loader's automation view: an unsupported cell refuses
     * the item, simulated or committed; a grounded empty cell takes exactly one; and the caller's
     * offered stack is left untouched.
     *
     * @param helper the GameTest helper running this test
     * @param automation returns the loader's automation access to a stack block entity
     */
    public static void singlesInsertionAnswersForTheCellItIsGiven(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        SinglesStackBE singles = placeSingles(helper, ORIGIN);
        GameTestScaffold.Automation access = automation.apply(singles);
        ItemStack offered = new ItemStack(Items.STICK, 3);

        checkEquals(3, access.insert(63, offered, true).getCount(), "Simulated unsupported");
        checkEquals(3, access.insert(63, offered, false).getCount(), "Committed unsupported");
        checkEquals(0, occupied(singles.getItems()), "Unsupported cell stored an item");
        checkEquals(2, access.insert(0, offered, true).getCount(), "Simulated grounded");
        checkEquals(0, occupied(singles.getItems()), "Simulation changed occupancy");
        checkEquals(2, access.insert(0, offered, false).getCount(), "Committed grounded");
        checkEquals(3, offered.getCount(), "Automation mutated caller input");
        checkEquals(Items.STICK, singles.getItems().getStackInSlot(0).getItem(), "Named cell item");
        helper.succeed();
    }

    /**
     * Automation walking a Singles column's positions in order fills only supported cells, so it
     * fills from the bottom layer up.
     *
     * <p>To reproduce in-game: place a Singles Stack with one item in a bottom-layer cell, then
     * place a hopper holding three sticks on top of it. The hopper empties, and the sticks fill
     * empty cells of the bottom layer, never a cell above it. Internal guard with no in-game form:
     * the automation view leaves the caller's offered stack untouched.
     *
     * @param helper the GameTest helper running this test
     * @param automation returns the loader's automation access to a stack block entity
     */
    public static void singlesWalkFillsFromTheBottom(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        SinglesStackBE singles = placeSingles(helper, ORIGIN);
        ItemStack offered = new ItemStack(Items.STICK, 3);

        check(automation.apply(singles).insertStacked(offered).isEmpty(), "Sticks were refused");
        checkEquals(3, offered.getCount(), "Automation mutated caller input");
        for (int cell = 0; cell < 3; cell++) {
            checkEquals(
                    Items.STICK,
                    singles.getItems().getStackInSlot(cell).getItem(),
                    "Lowest cell " + cell);
        }
        helper.succeed();
    }

    /**
     * Automation reaching any block of a Storage pile addresses the whole pile, not that block
     * alone.
     *
     * <p>To reproduce in-game: build a two-block Storage pile holding a little stone, and point a
     * hopper holding more stone into the side of the upper block. The stone it feeds joins the
     * stack in the base block. No in-game form for comparing the two views' slot counts directly.
     *
     * @param helper the GameTest helper running this test
     * @param automation returns the loader's automation access to a stack block entity
     */
    public static void storageFromEveryBlockAddressesTheSamePile(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        StorageStackBE lower = placeStorage(helper, ORIGIN);
        StorageStackBE upper = placeStorage(helper, ORIGIN.above());
        lower.getItems().insertItem(0, new ItemStack(Items.STONE, 12));
        GameTestScaffold.Automation lowerAccess = automation.apply(lower);
        GameTestScaffold.Automation upperAccess = automation.apply(upper);

        checkEquals(12, lowerAccess.stackAt(0).getCount(), "Lower block count");
        checkEquals(12, upperAccess.stackAt(0).getCount(), "Upper block count");
        checkEquals(lowerAccess.slots(), upperAccess.slots(), "Advertised shape");
        helper.succeed();
    }

    /**
     * A Storage insertion answers for the slot it names, accepting a compatible stack there and
     * refusing an incompatible one, and the next settle packs the stack toward the base.
     *
     * <p>No in-game form for the slot choice: a vanilla hopper cannot choose the slot it inserts
     * into. To see the settle in-game: feed stone into a Storage Stack from a hopper; it gathers in
     * the base block's first slot.
     *
     * @param helper the GameTest helper running this test
     * @param automation returns the loader's automation access to a stack block entity
     */
    public static void storageInsertionAnswersForTheSlotItIsGiven(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        StorageStackBE storage = placeStorage(helper, ORIGIN);
        GameTestScaffold.Automation access = automation.apply(storage);
        ItemStack offered = new ItemStack(Items.STONE, 8);

        check(access.insert(20, offered, true).isEmpty(), "Simulated insertion was refused");
        check(access.insert(20, offered, false).isEmpty(), "Committed insertion was refused");
        checkEquals(8, offered.getCount(), "Automation mutated caller input");
        checkEquals(8, storage.getItems().getStackInSlot(20).getCount(), "Named slot count");
        checkEquals(
                8,
                access.insert(20, new ItemStack(Items.DIRT, 8), true).getCount(),
                "Incompatible insertion");

        // The insertion scheduled the settlement that packs the stack down; wait for it.
        helper.runAfterDelay(
                2,
                () -> {
                    checkEquals(8, storage.getItems().getStackInSlot(0).getCount(), "Settled base");
                    check(storage.getItems().getStackInSlot(20).isEmpty(), "Stack did not move");
                    checkEquals(0, count(storage.getItems(), Items.DIRT), "Refused dirt stored");
                    helper.succeed();
                });
    }

    /**
     * A full Storage pile with a block in the space above it does not grow, and automation is told
     * there is no room.
     *
     * <p>To reproduce in-game: fill a Storage Stack, place stone on top of it, and feed it from a
     * hopper at its side. The hopper keeps its items and the stone stays. No in-game form for the
     * simulated insertion, which reports the same refusal.
     *
     * @param helper the GameTest helper running this test
     * @param automation returns the loader's automation access to a stack block entity
     */
    public static void storageObstructionPreventsGrowthAndSimulationReportsNoRoom(
            GameTestHelper helper, Function<BlockEntity, GameTestScaffold.Automation> automation) {
        StorageStackBE storage = placeStorage(helper, ORIGIN);
        for (int slot = 0; slot < StorageStackBE.SLOTS; slot++) {
            storage.getItems().insertItem(slot, new ItemStack(Items.DIRT, 64));
        }
        BlockPos above = helper.absolutePos(ORIGIN.above());
        helper.getLevel().setBlock(above, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        ItemStack offered = new ItemStack(Items.STONE, 4);
        int headroom = StorageStackBE.SLOTS;
        withPolicy(
                Map.of(
                        ServerConfig.Setting.MAX_PILE_HEIGHT,
                        2,
                        ServerConfig.Setting.ENABLE_STORAGE_STACK_BLOCK,
                        true),
                () -> {
                    GameTestScaffold.Automation access = automation.apply(storage);
                    checkEquals(
                            4,
                            access.insert(headroom, offered, true).getCount(),
                            "Simulated remainder");
                    checkEquals(
                            4,
                            access.insert(headroom, offered, false).getCount(),
                            "Committed remainder");
                });
        checkEquals(4, offered.getCount(), "Automation mutated caller input");
        check(helper.getLevel().getBlockState(above).is(Blocks.STONE), "Obstruction changed");
        helper.succeed();
    }

    /**
     * Automation growth refused only by a loader placement event is remembered for the rest of the
     * tick, so the claim is asked once per tick, not once per offered position.
     *
     * <p>To reproduce in-game: on NeoForge, fill a Storage Stack and claim the space above it with
     * a protection mod that refuses only through the placement event, then feed it from a hopper.
     * The pile does not grow, the hopper keeps its items, and the claim sees one refused placement
     * a tick rather than one per offered slot.
     *
     * <p>The loader's transaction places the grown block tentatively, so the tick's first simulated
     * offer already fires the placement event and finds the refusal. That one event is the tick's
     * only one: for the rest of that tick the pile stops offering that growth, and on the next tick
     * it asks again.
     *
     * @param helper the GameTest helper running this check
     * @param automation gives the loader's hopper and pipe view of a stack block entity's inventory
     * @param veto refuses, and reports, every placement event at a position through the loader's
     *     own placement event
     */
    public static void vetoedAutomationGrowthIsRememberedForTheTick(
            GameTestHelper helper,
            Function<BlockEntity, GameTestScaffold.Automation> automation,
            CountingPlacementVeto veto) {
        StorageStackBE storage = placeStorage(helper, ORIGIN);
        for (int slot = 0; slot < StorageStackBE.SLOTS; slot++) {
            storage.getItems().insertItem(slot, new ItemStack(Items.DIRT, 64));
        }
        BlockPos above = helper.absolutePos(ORIGIN.above());
        ItemStack offered = new ItemStack(Items.STONE, 4);
        int headroom = StorageStackBE.SLOTS;
        Map<ServerConfig.Setting, ?> policy =
                Map.of(
                        ServerConfig.Setting.MAX_PILE_HEIGHT,
                        2,
                        ServerConfig.Setting.ENABLE_STORAGE_STACK_BLOCK,
                        true);
        AtomicInteger refusedPlacements = new AtomicInteger();
        Runnable removeVeto =
                veto.vetoAt(helper.getLevel(), above, refusedPlacements::incrementAndGet);
        try {
            withPolicy(
                    policy,
                    () -> {
                        GameTestScaffold.Automation access = automation.apply(storage);
                        checkEquals(
                                4,
                                access.insert(headroom, offered, true).getCount(),
                                "Simulated remainder of the tick's first offer");
                        checkEquals(
                                4,
                                access.insert(headroom, offered, false).getCount(),
                                "Committed remainder under the refusal");
                        checkEquals(
                                4,
                                access.insert(headroom, offered, true).getCount(),
                                "Simulated remainder later in the refused tick");
                        checkEquals(
                                1, refusedPlacements.get(), "Placement events refused in one tick");
                    });
        } finally {
            removeVeto.run();
        }
        check(helper.getLevel().getBlockState(above).isAir(), "Refused growth placed a block");
        helper.runAfterDelay(
                1,
                () ->
                        withPolicy(
                                policy,
                                () -> {
                                    checkEquals(
                                            0,
                                            automation
                                                    .apply(storage)
                                                    .insert(headroom, offered, true)
                                                    .getCount(),
                                            "Simulated remainder on the next tick");
                                    helper.succeed();
                                }));
    }
}
