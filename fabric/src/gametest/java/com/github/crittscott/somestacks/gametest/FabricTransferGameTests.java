package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.firstBarItem;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.occupied;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeBar;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeSingles;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeStorage;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.Objects;

import javax.annotation.Nullable;

/**
 * Fabric-native Transfer API behavior: the whole-run storage each stack type registers on every
 * side, and the transactions, rollback, and protected growth exercised through it.
 */
public final class FabricTransferGameTests {
    /**
     * Creates the holder Fabric GameTest instantiates from the {@code fabric-gametest} entrypoint.
     */
    public FabricTransferGameTests() {}

    /**
     * No in-game reproduction applies: Fabric automation stages an insertion without publishing it
     * to the block entity, then publishes the complete edit when the transaction commits.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = GameTestCatalog.TEMPLATE, maxTicks = 100)
    public void stagedInsertionIsInvisibleUntilCommit(GameTestHelper helper) {
        StorageStackBE blockEntity = placeStorage(helper, ORIGIN);
        SlottedStorage<ItemVariant> storage = FabricGameTestSupport.storage(blockEntity);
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
     * No in-game reproduction applies: this verifies whole-storage Fabric transactions, including
     * nested rollback, commit all mutations together or leave the run unchanged.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = GameTestCatalog.TEMPLATE, maxTicks = 100)
    public void wholeStorageInsertExtractAndNestedRollbackAreAtomic(GameTestHelper helper) {
        StorageStackBE blockEntity = placeStorage(helper, ORIGIN);
        SlottedStorage<ItemVariant> storage = FabricGameTestSupport.storage(blockEntity);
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
     * Fabric's generic Transfer API movement takes items from a chest into a stack run in one
     * transaction.
     *
     * <p>To reproduce in-game: connect Fabric Transfer API automation between a chest and a
     * SomeStacks run; moving an item removes it from the chest and inserts it into the run.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = GameTestCatalog.TEMPLATE, maxTicks = 100)
    public void storageUtilMovesItemsFromChestIntoRun(GameTestHelper helper) {
        StorageStackBE blockEntity = placeStorage(helper, ORIGIN);
        SlottedStorage<ItemVariant> destination = FabricGameTestSupport.storage(blockEntity);
        BlockPos chestPos = helper.absolutePos(ORIGIN.east(3));
        ServerLevel level = helper.getLevel();
        level.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
        ChestBlockEntity chest =
                (ChestBlockEntity)
                        Objects.requireNonNull(
                                level.getBlockEntity(chestPos),
                                "Chest block entity was not created");
        chest.setItem(0, new ItemStack(Items.APPLE, 6));
        Storage<ItemVariant> source =
                ItemStorage.SIDED.find(level, chestPos, chest.getBlockState(), chest, Direction.UP);
        check(source != null, "Chest storage was not exposed");

        try (Transaction transaction = Transaction.openOuter()) {
            long moved =
                    StorageUtil.move(
                            source,
                            destination,
                            variant -> variant.isOf(Items.APPLE),
                            4,
                            transaction);
            checkEquals(4L, moved, "Moved apple count");
            transaction.commit();
        }

        checkEquals(2, chest.getItem(0).getCount(), "Apples left in chest");
        checkEquals(
                4, FabricGameTestSupport.count(destination, Items.APPLE), "Apples moved into run");
        helper.succeed();
    }

    /**
     * No in-game reproduction applies: this verifies one Fabric transaction cannot stage structural
     * extraction from two run positions whose simultaneous gravity updates would conflict.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = GameTestCatalog.TEMPLATE, maxTicks = 100)
    public void transactionAllowsOnlyOneStructuralExtractionPosition(GameTestHelper helper) {
        SinglesStackBE singles = placeSingles(helper, ORIGIN);
        int firstSlot = SinglesCubeIdx.indexFromColumn(0, 0);
        int secondSlot = SinglesCubeIdx.indexFromColumn(1, 0);
        singles.getItems().insertItem(firstSlot, new ItemStack(Items.STICK));
        singles.getItems().insertItem(secondSlot, new ItemStack(Items.PAPER));
        SlottedStorage<ItemVariant> storage = FabricGameTestSupport.storage(singles);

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
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = GameTestCatalog.TEMPLATE, maxTicks = 100)
    public void repeatedLookupsShareOneRunLedger(GameTestHelper helper) {
        StorageStackBE base = placeStorage(helper, ORIGIN);
        StorageStackBE top = placeStorage(helper, ORIGIN.above());
        base.getItems().insertItem(0, new ItemStack(Items.STONE, 4));
        SlottedStorage<ItemVariant> first = FabricGameTestSupport.storage(base);
        SlottedStorage<ItemVariant> second =
                (SlottedStorage<ItemVariant>)
                        Objects.requireNonNull(
                                ItemStorage.SIDED.find(
                                        helper.getLevel(),
                                        base.getBlockPos(),
                                        base.getBlockState(),
                                        base,
                                        Direction.DOWN),
                                "Sided lookup found no storage");
        SlottedStorage<ItemVariant> above = FabricGameTestSupport.storage(top);
        // Every side must hand out the one live adapter that holds the run's transaction ledger.
        @SuppressWarnings("ReferenceEquality")
        boolean sameAdapter = first == second;
        check(sameAdapter, "Sided lookup did not retain the adapter");
        ItemVariant stone = ItemVariant.of(Items.STONE);
        try (Transaction outer = Transaction.openOuter()) {
            checkEquals(3L, first.getSlot(0).extract(stone, 3, outer), "First staged extraction");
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
     * To reproduce in-game: pump into the headroom of each stack type in water. A successful
     * transfer grows a waterlogged block; an aborted machine transfer leaves the water intact.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = GameTestCatalog.TEMPLATE, maxTicks = 100)
    public void headroomRollbackRestoresWaterAndCommitGrowsEachType(GameTestHelper helper) {
        StackBlockEntity[] bases = {
            placeStorage(helper, ORIGIN),
            placeSingles(helper, ORIGIN.east(3)),
            placeBar(helper, ORIGIN.east(6))
        };
        for (StackBlockEntity base : bases) {
            ItemVariant resource =
                    ItemVariant.of(base instanceof BarStackBE ? firstBarItem() : Items.STONE);
            for (int slot = 0; slot < base.getItems().getSlots(); slot++) {
                base.getItems().insertItem(slot, resource.toStack(base.slotLimit()));
            }
            BlockPos above = base.getBlockPos().above();
            helper.getLevel().setBlock(above, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
            SlottedStorage<ItemVariant> storage = FabricGameTestSupport.storage(base);
            int headroom = base.getItems().getSlots();
            var saved = base.saveWithoutMetadata(helper.getLevel().registryAccess());
            try (Transaction outer = Transaction.openOuter()) {
                try (Transaction nested = Transaction.openNested(outer)) {
                    checkEquals(
                            1L,
                            storage.getSlot(headroom).insert(resource, 1, nested),
                            "Nested headroom offer");
                }
                checkEquals(
                        0L,
                        storage.getSlot(headroom).getAmount(),
                        "Nested abort kept headroom items");
                checkEquals(
                        1L,
                        storage.getSlot(headroom).insert(resource, 1, outer),
                        "Outer headroom offer");
                check(
                        helper.getLevel().getBlockState(above).is(Blocks.WATER),
                        "Offer placed a block");
                checkEquals(
                        saved,
                        base.saveWithoutMetadata(helper.getLevel().registryAccess()),
                        "Offer mutated saved inventory");
            }
            check(helper.getLevel().getBlockState(above).is(Blocks.WATER), "Abort replaced water");
            check(helper.getLevel().getBlockEntity(above) == null, "Abort left a block entity");
            try (Transaction outer = Transaction.openOuter()) {
                checkEquals(
                        1L,
                        storage.getSlot(headroom).insert(resource, 1, outer),
                        "Committed headroom offer");
                outer.commit();
            }
            StackBlockEntity grown =
                    (StackBlockEntity)
                            Objects.requireNonNull(
                                    helper.getLevel().getBlockEntity(above),
                                    "Commit did not grow the run");
            checkEquals(
                    base.getBlockState().getBlock(),
                    grown.getBlockState().getBlock(),
                    "Grown type");
            check(
                    grown.getBlockState().getValue(BlockStateProperties.WATERLOGGED),
                    "Growth did not retain water");
            checkEquals(1, grown.getItems().getStackInSlot(0).getCount(), "Grown inventory");
        }
        helper.succeed();
    }

    /**
     * To reproduce in-game: fill Singles and Bar columns through automation. One transfer can fill
     * supporting cells and then insert above them, including across the new block's seam.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = GameTestCatalog.TEMPLATE, maxTicks = 100)
    public void stagedSupportFillsCellsAndHeadroomBottomUp(GameTestHelper helper) {
        StackBlockEntity[] bases = {placeSingles(helper, ORIGIN), placeBar(helper, ORIGIN.east(3))};
        for (StackBlockEntity base : bases) {
            ItemVariant resource =
                    ItemVariant.of(base instanceof BarStackBE ? firstBarItem() : Items.STONE);
            SlottedStorage<ItemVariant> storage = FabricGameTestSupport.storage(base);
            try (Transaction transaction = Transaction.openOuter()) {
                checkEquals(66L, storage.insert(resource, 66, transaction), "Bottom-up insertion");
                checkEquals(0, occupied(base.getItems()), "Staged support changed live contents");
                transaction.commit();
            }
            checkEquals(64, occupied(base.getItems()), "Committed base occupancy");
            StackBlockEntity grown =
                    (StackBlockEntity)
                            Objects.requireNonNull(
                                    helper.getLevel().getBlockEntity(base.getBlockPos().above()),
                                    "Bottom-up insertion did not grow");
            checkEquals(2, occupied(grown.getItems()), "Committed headroom occupancy");
        }
        helper.succeed();
    }

    /**
     * No in-game reproduction applies: aborting extraction preserves Singles rotations and Bar
     * positions; committing invokes the common gravity or backfill path exactly once.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = GameTestCatalog.TEMPLATE, maxTicks = 100)
    public void positionalExtractionRollsBackAndCommitsMovement(GameTestHelper helper) {
        SinglesStackBE singles = placeSingles(helper, ORIGIN);
        int aboveSlot = SinglesCubeIdx.indexFromColumn(0, 1);
        singles.getItems().insertItem(0, new ItemStack(Items.STICK));
        singles.getItems().insertItem(aboveSlot, new ItemStack(Items.PAPER));
        singles.setCubeRotation(aboveSlot, 2);
        BarStackBE bars = placeBar(helper, ORIGIN.east(3));
        ItemVariant bar = ItemVariant.of(firstBarItem());
        for (int slot = 0; slot < BarStackBE.SLOTS; slot++)
            bars.getItems().insertItem(slot, bar.toStack());
        for (StackBlockEntity base : new StackBlockEntity[] {singles, bars}) {
            SlottedStorage<ItemVariant> storage = FabricGameTestSupport.storage(base);
            ItemVariant resource = storage.getSlot(0).getResource();
            var saved = base.saveWithoutMetadata(helper.getLevel().registryAccess());
            try (Transaction transaction = Transaction.openOuter()) {
                checkEquals(
                        1L,
                        storage.getSlot(0).extract(resource, 1, transaction),
                        "Staged positional extraction");
                checkEquals(
                        0L,
                        storage.getSlot(0).extract(resource, 1, transaction),
                        "Position extracted twice");
                checkEquals(
                        0L,
                        storage.getSlot(aboveSlot).insert(resource, 1, transaction),
                        "Insertion accepted during structural extraction");
                checkEquals(
                        saved,
                        base.saveWithoutMetadata(helper.getLevel().registryAccess()),
                        "Extraction changed live data");
            }
            checkEquals(
                    saved,
                    base.saveWithoutMetadata(helper.getLevel().registryAccess()),
                    "Abort changed saved data");
            try (Transaction transaction = Transaction.openOuter()) {
                checkEquals(
                        1L,
                        storage.getSlot(0).extract(resource, 1, transaction),
                        "Committed positional extraction");
                transaction.commit();
            }
        }
        checkEquals(Items.PAPER, singles.getItems().getStackInSlot(0).getItem(), "Singles gravity");
        checkEquals(2, singles.getCubeRotation(0), "Gravity lost item rotation");
        checkEquals(63, occupied(bars.getItems()), "Bar extraction collapsed contents");
        check(!bars.getItems().getStackInSlot(0).isEmpty(), "Bar extraction did not backfill");
        helper.succeed();
    }

    /**
     * No in-game reproduction applies: one transaction can replace a Storage slot's identity.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = GameTestCatalog.TEMPLATE, maxTicks = 100)
    public void storageSlotReplacementUsesStagedCapacity(GameTestHelper helper) {
        StorageStackBE base = placeStorage(helper, ORIGIN);
        base.getItems().insertItem(0, new ItemStack(Items.STONE, 64));
        SlottedStorage<ItemVariant> storage = FabricGameTestSupport.storage(base);
        try (Transaction transaction = Transaction.openOuter()) {
            checkEquals(
                    64L,
                    storage.getSlot(0).extract(ItemVariant.of(Items.STONE), 64, transaction),
                    "Extract original");
            checkEquals(
                    8L,
                    storage.getSlot(0).insert(ItemVariant.of(Items.DIRT), 8, transaction),
                    "Insert replacement");
            transaction.commit();
        }
        checkEquals(
                Items.DIRT, base.getItems().getStackInSlot(0).getItem(), "Replacement identity");
        checkEquals(8, base.getItems().getStackInSlot(0).getCount(), "Replacement amount");
        helper.succeed();
    }

    /**
     * A Bar run turns away an item outside the ingot tag before offering any position, while an
     * ingot is accepted.
     *
     * <p>To reproduce in-game: point a hopper holding sticks into a Bar Stack. Nothing moves and
     * the stack stays empty; a hopper holding an ingot fills the first bottom position.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = GameTestCatalog.TEMPLATE, maxTicks = 100)
    public void refusedResourceIsTurnedAwayBeforeAnyPosition(GameTestHelper helper) {
        BarStackBE bars = placeBar(helper, ORIGIN);
        SlottedStorage<ItemVariant> storage = FabricGameTestSupport.storage(bars);
        ItemVariant stick = ItemVariant.of(Items.STICK);
        try (Transaction transaction = Transaction.openOuter()) {
            checkEquals(0L, storage.insert(stick, 1, transaction), "Whole-run stick insertion");
            checkEquals(
                    0L, storage.getSlot(0).insert(stick, 1, transaction), "Slot stick insertion");
            transaction.commit();
        }
        check(bars.isEmpty(), "A refused resource reached the Bar Stack");
        try (Transaction transaction = Transaction.openOuter()) {
            checkEquals(
                    1L,
                    storage.insert(ItemVariant.of(firstBarItem()), 1, transaction),
                    "Ingot control insertion");
            transaction.commit();
        }
        checkEquals(1, occupied(bars.getItems()), "Ingot control did not reach the Bar Stack");
        helper.succeed();
    }

    /**
     * Every face of every stack type exposes the same whole-run Transfer API storage.
     *
     * <p>To reproduce in-game: connect sided item automation to each face of every stack type and
     * verify every face exposes the same inventory.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = GameTestCatalog.TEMPLATE, maxTicks = 100)
    public void itemAccessIsAvailableFromEverySide(GameTestHelper helper) {
        StorageStackBE storage = placeStorage(helper, ORIGIN);
        SinglesStackBE singles = placeSingles(helper, ORIGIN.east(3));
        BarStackBE bar = placeBar(helper, ORIGIN.east(6));

        for (Direction side : Direction.values()) {
            check(sidedStorage(storage, side) != null, "Storage storage missing on " + side);
            check(sidedStorage(singles, side) != null, "Singles storage missing on " + side);
            check(sidedStorage(bar, side) != null, "Bar storage missing on " + side);
        }
        check(sidedStorage(storage, null) != null, "Storage storage missing on null side");
        check(sidedStorage(singles, null) != null, "Singles storage missing on null side");
        check(sidedStorage(bar, null) != null, "Bar storage missing on null side");
        helper.succeed();
    }

    @Nullable
    private static Storage<ItemVariant> sidedStorage(
            BlockEntity blockEntity, @Nullable Direction side) {
        ServerLevel level =
                (ServerLevel)
                        Objects.requireNonNull(
                                blockEntity.getLevel(), "Placed block entity has no level");
        // ItemStorage.SIDED declares its Direction context nullable; null is the sideless query.
        @SuppressWarnings("NullAway")
        Storage<ItemVariant> found =
                ItemStorage.SIDED.find(
                        level,
                        blockEntity.getBlockPos(),
                        blockEntity.getBlockState(),
                        blockEntity,
                        side);
        return found;
    }
}
