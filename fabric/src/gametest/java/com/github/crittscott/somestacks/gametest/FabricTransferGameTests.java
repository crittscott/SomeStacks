package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.occupied;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeBar;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeSingles;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeStorage;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.Objects;

/** Fabric-native transaction behavior exercised through the complete Transfer API storage. */
public final class FabricTransferGameTests implements FabricGameTest {
    /**
     * No in-game reproduction applies: Fabric automation stages an insertion without publishing it
     * to the block entity, then publishes the complete edit when the transaction commits.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void stagedInsertionIsInvisibleUntilCommit(GameTestHelper helper) {
        StorageStackBE blockEntity = placeStorage(helper, ORIGIN);
        SlottedStorage<ItemVariant> storage = FabricGameTestSupport.capability(blockEntity);
        try (Transaction transaction = Transaction.openOuter()) {
            checkEquals(
                    4L,
                    storage.insert(ItemVariant.of(Items.STONE), 4, transaction),
                    "Staged insertion");
            checkEquals(
                    0,
                    GameTestScaffold.count(blockEntity.getItems(), Items.STONE),
                    "Uncommitted insertion reached the world");
            transaction.commit();
        }
        checkEquals(
                4,
                GameTestScaffold.count(blockEntity.getItems(), Items.STONE),
                "Committed insertion did not reach the world");
        helper.succeed();
    }

    /**
     * To reproduce: on Fabric, point a hopper holding sticks and then one holding an iron ingot
     * into an empty Bar Stack. The sticks stay in their hopper and the Bar Stack stays empty; the
     * ingot moves in. The test offers both through the whole-run storage and through one position's
     * view.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void refusedResourceIsTurnedAwayBeforeAnyPosition(GameTestHelper helper) {
        BarStackBE bars = placeBar(helper, ORIGIN);
        SlottedStorage<ItemVariant> storage = FabricGameTestSupport.capability(bars);
        ItemVariant stick = ItemVariant.of(Items.STICK);
        check(!new ItemStack(Items.STICK).is(BarStackBE.INGOTS), "Test needs a refused item");
        try (Transaction transaction = Transaction.openOuter()) {
            checkEquals(0L, storage.insert(stick, 4, transaction), "Whole-run insertion");
            checkEquals(0L, storage.getSlot(0).insert(stick, 1, transaction), "Slot insertion");
            transaction.commit();
        }
        checkEquals(0, occupied(bars.getItems()), "Refused resource reached the Bar Stack");

        ItemVariant bar = ItemVariant.of(GameTestScaffold.firstBarItem());
        try (Transaction transaction = Transaction.openOuter()) {
            checkEquals(1L, storage.insert(bar, 1, transaction), "Accepted bar insertion");
            transaction.commit();
        }
        checkEquals(1, occupied(bars.getItems()), "Accepted bar did not reach the Bar Stack");
        helper.succeed();
    }

    /**
     * No in-game reproduction applies: this verifies whole-storage Fabric transactions, including
     * nested rollback, commit all mutations together or leave the run unchanged.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void wholeStorageInsertExtractAndNestedRollbackAreAtomic(GameTestHelper helper) {
        StorageStackBE blockEntity = placeStorage(helper, ORIGIN);
        SlottedStorage<ItemVariant> storage = FabricGameTestSupport.capability(blockEntity);
        ItemVariant stone = ItemVariant.of(Items.STONE);
        ItemVariant dirt = ItemVariant.of(Items.DIRT);

        try (Transaction outer = Transaction.openOuter()) {
            checkEquals(12L, storage.insert(stone, 12, outer), "Staged stone insertion");
            try (Transaction nested = Transaction.openNested(outer)) {
                checkEquals(3L, storage.insert(dirt, 3, nested), "Nested dirt insertion");
                nested.commit();
            }
        }
        checkEquals(
                0,
                FabricGameTestSupport.count(storage, Items.STONE),
                "Aborted outer transaction kept stone");
        checkEquals(
                0,
                FabricGameTestSupport.count(storage, Items.DIRT),
                "Aborted outer transaction kept nested dirt");

        try (Transaction outer = Transaction.openOuter()) {
            checkEquals(12L, storage.insert(stone, 12, outer), "Committed stone insertion");
            try (Transaction nested = Transaction.openNested(outer)) {
                checkEquals(3L, storage.insert(dirt, 3, nested), "Aborted nested insertion");
            }
            outer.commit();
        }
        checkEquals(12, FabricGameTestSupport.count(storage, Items.STONE), "Committed stone count");
        checkEquals(
                0, FabricGameTestSupport.count(storage, Items.DIRT), "Aborted nested dirt count");

        try (Transaction transaction = Transaction.openOuter()) {
            checkEquals(5L, storage.extract(stone, 5, transaction), "Whole-storage extraction");
            transaction.commit();
        }
        checkEquals(
                7,
                FabricGameTestSupport.count(storage, Items.STONE),
                "Count after whole-storage extraction");
        helper.succeed();
    }

    /**
     * No in-game reproduction applies: this verifies one Fabric transaction cannot stage structural
     * extraction from two run positions whose simultaneous gravity updates would conflict.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void transactionAllowsOnlyOneStructuralExtractionPosition(GameTestHelper helper) {
        SinglesStackBE singles = placeSingles(helper, ORIGIN);
        int firstSlot = SinglesCubeIdx.indexFromColumn(0, 0);
        int secondSlot = SinglesCubeIdx.indexFromColumn(1, 0);
        singles.getItems().insertItem(firstSlot, new ItemStack(Items.STICK));
        singles.getItems().insertItem(secondSlot, new ItemStack(Items.PAPER));
        SlottedStorage<ItemVariant> storage = FabricGameTestSupport.capability(singles);

        try (Transaction transaction = Transaction.openOuter()) {
            checkEquals(
                    1L,
                    storage.getSlot(firstSlot).extract(ItemVariant.of(Items.STICK), 1, transaction),
                    "First extraction");
            checkEquals(
                    0L,
                    storage.getSlot(secondSlot)
                            .extract(ItemVariant.of(Items.PAPER), 1, transaction),
                    "Second extraction");
            transaction.commit();
        }

        checkEquals(1, occupied(singles.getItems()), "Occupancy after structural extraction");
        checkEquals(
                Items.PAPER,
                singles.getItems().getStackInSlot(secondSlot).getItem(),
                "Refused second position changed");
        helper.succeed();
    }

    /**
     * No in-game reproduction applies: repeated sided lookups and different blocks in a run must
     * observe the same staged contents, including nested rollback and outer abort.
     *
     * @param helper the GameTest helper running this test
     */
    // Each check asserts that a lookup returns the very adapter object retained for the entity.
    @SuppressWarnings("ReferenceEquality")
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void repeatedLookupsShareOneRunLedger(GameTestHelper helper) {
        StorageStackBE base = placeStorage(helper, ORIGIN);
        StorageStackBE top = placeStorage(helper, ORIGIN.above());
        base.getItems().insertItem(0, new ItemStack(Items.STONE, 4));
        SlottedStorage<ItemVariant> first = FabricGameTestSupport.capability(base);
        SlottedStorage<ItemVariant> second =
                (SlottedStorage<ItemVariant>)
                        Objects.requireNonNull(
                                ItemStorage.SIDED.find(
                                        helper.getLevel(),
                                        base.getBlockPos(),
                                        base.getBlockState(),
                                        base,
                                        Direction.DOWN),
                                "Missing item storage on the base's down side");
        SlottedStorage<ItemVariant> above = FabricGameTestSupport.capability(top);
        check(first == second, "Sided lookup did not retain the adapter");
        check(first != above, "Different blocks did not retain their own adapters");
        for (Direction side : Direction.values()) {
            check(
                    first
                            == ItemStorage.SIDED.find(
                                    helper.getLevel(),
                                    base.getBlockPos(),
                                    base.getBlockState(),
                                    base,
                                    side),
                    "Side did not retain Storage adapter");
        }
        ItemVariant stone = ItemVariant.of(Items.STONE);
        try (Transaction outer = Transaction.openOuter()) {
            checkEquals(3L, first.getSlot(0).extract(stone, 3, outer), "First staged extraction");
            checkEquals(1L, above.getSlot(0).getAmount(), "Upper adapter staged amount");
            checkEquals(stone, above.getSlot(0).getResource(), "Upper adapter staged resource");
            checkEquals(
                    4,
                    base.getItems().getStackInSlot(0).getCount(),
                    "Staging edited live contents");
            try (Transaction nested = Transaction.openNested(outer)) {
                checkEquals(1L, above.getSlot(0).extract(stone, 3, nested), "Shared remainder");
            }
            checkEquals(1L, second.getSlot(0).getAmount(), "Nested rollback remainder");
        }
        checkEquals(4L, first.getSlot(0).getAmount(), "Outer abort remainder");
        try (Transaction outer = Transaction.openOuter()) {
            checkEquals(
                    3L, first.getSlot(0).extract(stone, 3, outer), "Committed first extraction");
            checkEquals(
                    1L, above.getSlot(0).extract(stone, 3, outer), "Committed shared remainder");
            outer.commit();
        }
        checkEquals(0L, first.getSlot(0).getAmount(), "Extraction committed twice");
        base.getItems().insertItem(0, new ItemStack(Items.STONE, 60));
        try (Transaction outer = Transaction.openOuter()) {
            checkEquals(3L, second.getSlot(0).insert(stone, 3, outer), "First insertion");
            checkEquals(1L, above.getSlot(0).insert(stone, 3, outer), "Shared remaining capacity");
            outer.commit();
        }
        checkEquals(64L, first.getSlot(0).getAmount(), "Committed insertion count");
        helper.succeed();
    }

    /**
     * No in-game reproduction applies: every side retains its block entity's adapter, and
     * Singles/Bar extraction restrictions and nested rollback are shared across run blocks.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void structuralRestrictionsAreSharedAcrossBlocksAndRollBack(GameTestHelper helper) {
        checkStructuralLedger(
                helper,
                placeSingles(helper, ORIGIN),
                placeSingles(helper, ORIGIN.above()),
                Items.STICK);
        checkStructuralLedger(
                helper,
                placeBar(helper, ORIGIN.east(3)),
                placeBar(helper, ORIGIN.east(3).above()),
                Items.IRON_INGOT);
        helper.succeed();
    }

    /**
     * To reproduce with automation: leave empty lower slots and a compatible partial stack in an
     * upper Storage block. A whole-run insertion fills that partial before using an empty slot.
     * Transaction-visible reads through both block adapters must agree before commit.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void wholeRunInsertionFillsUpperPartialsBeforeLowerEmpties(GameTestHelper helper) {
        StorageStackBE base = placeStorage(helper, ORIGIN);
        StorageStackBE top = placeStorage(helper, ORIGIN.above());
        top.getItems().setStackInSlot(0, new ItemStack(Items.STONE, 60));
        SlottedStorage<ItemVariant> below = FabricGameTestSupport.capability(base);
        SlottedStorage<ItemVariant> above = FabricGameTestSupport.capability(top);
        try (Transaction transaction = Transaction.openOuter()) {
            checkEquals(
                    5L,
                    above.insert(ItemVariant.of(Items.STONE), 5, transaction),
                    "Whole-run insertion");
            checkEquals(
                    64L,
                    below.getSlot(StorageStackBE.SLOTS).getAmount(),
                    "Upper partial was not filled first");
            checkEquals(
                    1L, below.getSlot(0).getAmount(), "Remainder did not use first empty position");
            checkEquals(
                    60,
                    top.getItems().getStackInSlot(0).getCount(),
                    "Staging mutated live partial");
            transaction.commit();
        }
        checkEquals(64, top.getItems().getStackInSlot(0).getCount(), "Committed upper stack");
        checkEquals(1, base.getItems().getStackInSlot(0).getCount(), "Committed lower remainder");
        helper.succeed();
    }

    /**
     * No direct player reproduction applies to retained Transfer API views. Acquire an upper
     * block's slot view, remove the base, then use the same view; it must address the upper block's
     * new run and ledger rather than the removed base's inventory.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void retainedSlotViewResolvesTheNewBaseAfterRemoval(GameTestHelper helper) {
        StorageStackBE base = placeStorage(helper, ORIGIN);
        StorageStackBE top = placeStorage(helper, ORIGIN.above());
        base.getItems().setStackInSlot(0, new ItemStack(Items.STONE, 4));
        top.getItems().setStackInSlot(0, new ItemStack(Items.DIRT, 3));
        var view = FabricGameTestSupport.capability(top).getSlot(0);
        checkEquals(ItemVariant.of(Items.STONE), view.getResource(), "Initial base resource");
        helper.getLevel()
                .setBlock(base.getBlockPos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        checkEquals(
                ItemVariant.of(Items.DIRT), view.getResource(), "Retained view kept removed base");
        checkEquals(3L, view.getAmount(), "Retained view amount after split");
        try (Transaction transaction = Transaction.openOuter()) {
            checkEquals(
                    1L,
                    view.extract(ItemVariant.of(Items.DIRT), 1, transaction),
                    "Retained view extraction");
            transaction.commit();
        }
        checkEquals(2, top.getItems().getStackInSlot(0).getCount(), "Extraction used wrong ledger");
        helper.succeed();
    }

    /**
     * To reproduce: fill a Storage block and let a machine insert into it; it grows. Put a block on
     * top of a full one and the machine stops at once, without growing it into the block; clear the
     * space and it grows again a moment later.
     *
     * <p>The fixture makes three whole-run Transfer calls on one run: a sweep with the space open
     * promises growth and is aborted; the space is blocked within the same tick and the next sweep
     * refuses; the space is cleared, and on the next tick a sweep grows the pile and commits.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void wholeRunGrowthRefreshesBetweenCallsInTheSameTick(GameTestHelper helper) {
        StorageStackBE base = placeStorage(helper, ORIGIN);
        for (int slot = 0; slot < StorageStackBE.SLOTS; slot++) {
            base.getItems().setStackInSlot(slot, new ItemStack(Items.STONE, 64));
        }
        SlottedStorage<ItemVariant> storage = FabricGameTestSupport.capability(base);
        BlockPos above = base.getBlockPos().above();
        try (Transaction transaction = Transaction.openOuter()) {
            checkEquals(
                    1L,
                    storage.insert(ItemVariant.of(Items.STONE), 1, transaction),
                    "Open sweep refused growth");
        }
        helper.getLevel().setBlock(above, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        try (Transaction transaction = Transaction.openOuter()) {
            checkEquals(
                    0L,
                    storage.insert(ItemVariant.of(Items.STONE), 1, transaction),
                    "Sweep missed a block placed this tick");
        }
        check(
                helper.getLevel().getBlockState(above).is(Blocks.STONE),
                "Refused growth replaced the block");
        helper.getLevel().setBlock(above, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        helper.runAfterDelay(
                1,
                () -> {
                    try (Transaction transaction = Transaction.openOuter()) {
                        checkEquals(
                                1L,
                                storage.insert(ItemVariant.of(Items.STONE), 1, transaction),
                                "Cleared sweep refused growth");
                        transaction.commit();
                    }
                    checkEquals(
                            1,
                            Objects.requireNonNull(base.itemRun(), "Base lost its run")
                                    .getSlot(StorageStackBE.SLOTS)
                                    .getCount(),
                            "Growth did not commit");
                    helper.succeed();
                });
    }

    // Each check asserts that a lookup returns the very adapter object retained for the entity.
    @SuppressWarnings("ReferenceEquality")
    private static void checkStructuralLedger(
            GameTestHelper helper, StackBlockEntity base, StackBlockEntity top, Item item) {
        base.getItems().insertItem(0, new ItemStack(item));
        base.getItems().insertItem(1, new ItemStack(item));
        SlottedStorage<ItemVariant> first = FabricGameTestSupport.capability(base);
        SlottedStorage<ItemVariant> above = FabricGameTestSupport.capability(top);
        for (Direction side : Direction.values()) {
            check(
                    first
                            == ItemStorage.SIDED.find(
                                    helper.getLevel(),
                                    base.getBlockPos(),
                                    base.getBlockState(),
                                    base,
                                    side),
                    "Side did not retain structural adapter");
        }
        ItemVariant resource = ItemVariant.of(item);
        try (Transaction outer = Transaction.openOuter()) {
            try (Transaction nested = Transaction.openNested(outer)) {
                checkEquals(
                        1L,
                        above.getSlot(0).extract(resource, 1, nested),
                        "Nested structural extraction");
                checkEquals(
                        0L,
                        first.getSlot(1).extract(resource, 1, nested),
                        "Second structural position accepted through base");
                checkEquals(0L, first.getSlot(0).getAmount(), "Base did not see staged extraction");
            }
            checkEquals(1L, first.getSlot(0).getAmount(), "Nested abort did not restore item");
            checkEquals(
                    1L,
                    first.getSlot(1).extract(resource, 1, outer),
                    "Nested abort did not release structural restriction");
            checkEquals(
                    0L,
                    above.getSlot(0).extract(resource, 1, outer),
                    "Second structural position accepted through top");
        }
        checkEquals(2, occupied(base.getItems()), "Outer abort changed live structural contents");
        try (Transaction outer = Transaction.openOuter()) {
            try (Transaction nested = Transaction.openNested(outer)) {
                checkEquals(
                        1L,
                        above.getSlot(0).extract(resource, 1, nested),
                        "Nested committed structural extraction");
                nested.commit();
            }
            checkEquals(
                    0L,
                    first.getSlot(1).extract(resource, 1, outer),
                    "Nested commit lost structural restriction");
        }
        checkEquals(
                2, occupied(base.getItems()), "Outer abort retained nested committed extraction");
        try (Transaction outer = Transaction.openOuter()) {
            checkEquals(
                    1L,
                    first.getSlot(1).extract(resource, 1, outer),
                    "Outer abort did not release structural restriction");
            outer.commit();
        }
        checkEquals(1, occupied(base.getItems()), "Structural extraction did not commit once");
        checkEquals(item, base.getItems().getStackInSlot(0).getItem(), "Other position changed");
    }
}
