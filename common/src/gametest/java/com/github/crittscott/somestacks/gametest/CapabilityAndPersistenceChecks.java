package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.firstBarItem;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeBar;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeSingles;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeStorage;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.block.StoragePile;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.util.StackItemStorage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.Objects;

import javax.annotation.Nullable;

/**
 * Automation access from every side, disk persistence, client update tags and their validation,
 * set-aside recovery, structure rotation, and cached-shape invalidation.
 */
public final class CapabilityAndPersistenceChecks {
    private CapabilityAndPersistenceChecks() {}

    /** Whether a loader's automation lookup finds item access at a block from one side. */
    @FunctionalInterface
    public interface SidedItemAccess {
        /**
         * Looks up {@code blockEntity}'s item access as a hopper or pipe on {@code side} would.
         *
         * @param blockEntity the block entity queried
         * @param side the side asked from; {@code null} asks without a side
         * @return whether the lookup found item access
         */
        boolean exposes(BlockEntity blockEntity, @Nullable Direction side);
    }

    /**
     * To reproduce: place a Storage, a Singles, and a Bar Stack, each holding one item it accepts.
     * Hoppers pointing into each from above and from each horizontal side feed it items it accepts,
     * and a hopper under each pulls items out, so every face reaches the stack's items.
     *
     * <p>The check also asks the loader's automation lookup without a side, as mods that do not
     * name a face do.
     *
     * @param helper the GameTest helper running this check
     * @param access the running loader's automation lookup
     */
    public static void itemAccessIsAvailableFromEverySide(
            GameTestHelper helper, SidedItemAccess access) {
        StackBlockEntity[] blocks = {
            placeStorage(helper, ORIGIN),
            placeSingles(helper, ORIGIN.east(3)),
            placeBar(helper, ORIGIN.east(6))
        };
        for (StackBlockEntity block : blocks) {
            String type = block.getBlockState().getBlock().getName().getString();
            for (Direction side : Direction.values()) {
                check(access.exposes(block, side), type + " item access missing on " + side);
            }
            check(access.exposes(block, null), type + " item access missing without a side");
        }
        helper.succeed();
    }

    /**
     * Storage disk data preserves items, tags, block-state rotation, and permanence. To reproduce
     * in-game: deposit tagged stone, rotate the block with a redstone torch, make the pile
     * permanent, then save and restart the world. Verify the stone and its tag by extraction, the
     * layout by observation, and permanence by emptying the pile and checking that it remains.
     *
     * @param helper the GameTest helper running this check
     */
    public static void storageDiskSaveRoundTripsItemsRotationAndPermanence(GameTestHelper helper) {
        StorageStackBE source = placeStorage(helper, ORIGIN);
        StorageStackBE loaded = placeStorage(helper, ORIGIN.east(3));
        CompoundTag identity = new CompoundTag();
        identity.putString("test", "storage");
        ItemStack stored = new ItemStack(Items.STONE, 23);
        stored.setTag(identity);
        source.getItems().insertItem(7, stored);
        source.setRotation(3);
        StoragePile pile = Objects.requireNonNull(source.pile(), "Storage pile did not resolve");
        pile.setPermanent(true, null);

        CompoundTag saved = source.saveWithoutMetadata();
        copyFacing(helper, source, loaded);
        loaded.load(saved);

        ItemStack restored = loaded.getItems().getStackInSlot(7);
        checkEquals(Items.STONE, restored.getItem(), "Restored Storage item");
        checkEquals(23, restored.getCount(), "Restored Storage count");
        checkEquals(identity, restored.getTag(), "Restored Storage tag");
        checkEquals(3, loaded.getRotation(), "Restored Storage rotation");
        check(loaded.isPermanent(), "Restored Storage permanence");
        helper.succeed();
    }

    /**
     * Singles disk data preserves contents plus block-state and per-item rotations. To reproduce
     * in-game: build a supported apple cell, rotate the block twice with a redstone torch and the
     * apple three times with a soul torch, then save and restart the world. Both orientations and
     * the item remain unchanged.
     *
     * @param helper the GameTest helper running this check
     */
    public static void singlesDiskSaveRoundTripsItemsAndBothRotations(GameTestHelper helper) {
        SinglesStackBE source = placeSingles(helper, ORIGIN);
        SinglesStackBE loaded = placeSingles(helper, ORIGIN.east(3));
        source.getItems().insertItem(21, new ItemStack(Items.APPLE));
        source.setRotation(2);
        source.setCubeRotation(21, 3);

        CompoundTag saved = source.saveWithoutMetadata();
        copyFacing(helper, source, loaded);
        loaded.load(saved);

        checkEquals(
                Items.APPLE,
                loaded.getItems().getStackInSlot(21).getItem(),
                "Restored Singles item");
        checkEquals(2, loaded.getRotation(), "Restored Singles block rotation");
        checkEquals(3, loaded.getCubeRotation(21), "Restored Singles item rotation");
        helper.succeed();
    }

    /**
     * Bar disk data preserves the item in each position. To reproduce in-game: deposit Bars, save
     * and restart the world, and verify the same Bar positions remain occupied.
     *
     * @param helper the GameTest helper running this check
     */
    public static void barDiskSaveRoundTripsItems(GameTestHelper helper) {
        BarStackBE source = placeBar(helper, ORIGIN);
        BarStackBE loaded = placeBar(helper, ORIGIN.east(3));
        Item barItem = firstBarItem();
        source.getItems().insertItem(37, new ItemStack(barItem));

        loaded.load(source.saveWithoutMetadata());

        checkEquals(barItem, loaded.getItems().getStackInSlot(37).getItem(), "Restored Bar item");
        checkEquals(1, loaded.getItems().getStackInSlot(37).getCount(), "Restored Bar count");
        helper.succeed();
    }

    /**
     * A Storage block entity saved by the previous release loads its contents, item tags, and
     * permanence. The fixture is written from string-literal keys in the released layout ({@code
     * Items} holding an {@code Items} list of {@code Slot}/{@code id}/{@code Count}/{@code tag}
     * entries, plus {@code Permanent}), not from the current save code. No in-game form beyond
     * opening a world from the previous release: its Storage Stacks keep their items, and an
     * emptied permanent pile stays.
     *
     * @param helper the GameTest helper running this check
     */
    public static void releasedStorageFormatLoads(GameTestHelper helper) {
        StorageStackBE loaded = placeStorage(helper, ORIGIN);
        CompoundTag identity = new CompoundTag();
        identity.putString("test", "released");
        CompoundTag tagged = releasedEntry(7, "minecraft:stone", 23);
        tagged.put("tag", identity.copy());
        CompoundTag saved = releasedInventory(tagged, releasedEntry(0, "minecraft:dirt", 64));
        saved.putBoolean("Permanent", true);

        loaded.load(saved);

        checkEquals(Items.DIRT, loaded.getItems().getStackInSlot(0).getItem(), "Released dirt");
        checkEquals(64, loaded.getItems().getStackInSlot(0).getCount(), "Released dirt count");
        ItemStack stone = loaded.getItems().getStackInSlot(7);
        checkEquals(Items.STONE, stone.getItem(), "Released stone");
        checkEquals(23, stone.getCount(), "Released stone count");
        checkEquals(identity, stone.getTag(), "Released stone tag");
        checkEquals(2, GameTestScaffold.occupied(loaded.getItems()), "Released occupied slots");
        check(loaded.isPermanent(), "Released permanence was lost");
        helper.succeed();
    }

    /**
     * A Singles block entity saved by the previous release loads its items and their per-item
     * rotations. The fixture is written from string-literal keys in the released layout ({@code
     * Items} holding an {@code Items} list, plus a 64-entry {@code CubeRotations} int array), not
     * from the current save code. No in-game form beyond opening a world from the previous release:
     * its Singles Stacks keep their items, each turned as it was.
     *
     * @param helper the GameTest helper running this check
     */
    public static void releasedSinglesFormatLoads(GameTestHelper helper) {
        SinglesStackBE loaded = placeSingles(helper, ORIGIN);
        CompoundTag saved =
                releasedInventory(
                        releasedEntry(0, "minecraft:apple", 1),
                        releasedEntry(21, "minecraft:stick", 1));
        int[] rotations = new int[64];
        rotations[0] = 1;
        rotations[21] = 3;
        saved.putIntArray("CubeRotations", rotations);

        loaded.load(saved);

        checkEquals(Items.APPLE, loaded.getItems().getStackInSlot(0).getItem(), "Released apple");
        checkEquals(Items.STICK, loaded.getItems().getStackInSlot(21).getItem(), "Released stick");
        checkEquals(2, GameTestScaffold.occupied(loaded.getItems()), "Released occupied cells");
        checkEquals(1, loaded.getCubeRotation(0), "Released apple rotation");
        checkEquals(3, loaded.getCubeRotation(21), "Released stick rotation");
        checkEquals(0, loaded.getCubeRotation(1), "Released unrotated cell");
        helper.succeed();
    }

    /**
     * A Bar block entity saved by the previous release loads the ingot in each position. The
     * fixture is written from string-literal keys in the released layout ({@code Items} holding an
     * {@code Items} list), not from the current save code. No in-game form beyond opening a world
     * from the previous release: its Bar Stacks keep the same positions occupied.
     *
     * @param helper the GameTest helper running this check
     */
    public static void releasedBarFormatLoads(GameTestHelper helper) {
        BarStackBE loaded = placeBar(helper, ORIGIN);
        CompoundTag saved =
                releasedInventory(
                        releasedEntry(0, "minecraft:iron_ingot", 1),
                        releasedEntry(37, "minecraft:gold_ingot", 1));

        loaded.load(saved);

        checkEquals(
                Items.IRON_INGOT, loaded.getItems().getStackInSlot(0).getItem(), "Released iron");
        checkEquals(
                Items.GOLD_INGOT, loaded.getItems().getStackInSlot(37).getItem(), "Released gold");
        checkEquals(1, loaded.getItems().getStackInSlot(37).getCount(), "Released gold count");
        checkEquals(2, GameTestScaffold.occupied(loaded.getItems()), "Released occupied positions");
        helper.succeed();
    }

    /** One released-format item entry, written key by key. */
    private static CompoundTag releasedEntry(int slot, String id, int count) {
        CompoundTag entry = new CompoundTag();
        entry.putInt("Slot", slot);
        entry.putString("id", id);
        entry.putByte("Count", (byte) count);
        return entry;
    }

    /** A released-format block-entity tag whose inventory holds {@code entries}. */
    private static CompoundTag releasedInventory(CompoundTag... entries) {
        ListTag list = new ListTag();
        for (CompoundTag entry : entries) {
            list.add(entry);
        }
        CompoundTag inventory = new CompoundTag();
        inventory.put("Items", list);
        CompoundTag saved = new CompoundTag();
        saved.put("Items", inventory);
        return saved;
    }

    /**
     * Client update tags carry every field the renderers need while omitting server-only state. To
     * reproduce the visible portion in-game: deposit into all three types, rotate Storage and
     * Singles, and join with another client. Contents and rotations appear. Verifying omission of
     * Permanent and Items.SetAside requires inspecting the update tags; no purely in-game
     * reproduction proves those fields are absent.
     *
     * @param helper the GameTest helper running this check
     */
    public static void updateTagsCarryRenderStateAndOmitServerOnlyData(GameTestHelper helper) {
        StorageStackBE storage = placeStorage(helper, ORIGIN);
        SinglesStackBE singles = placeSingles(helper, ORIGIN.east(3));
        BarStackBE bars = placeBar(helper, ORIGIN.east(6));
        Item barItem = firstBarItem();
        storage.getItems().insertItem(4, new ItemStack(Items.STONE, 3));
        storage.setRotation(2);
        Objects.requireNonNull(storage.pile(), "Storage fixture has no pile")
                .setPermanent(true, null);
        singles.getItems().insertItem(5, new ItemStack(Items.APPLE));
        singles.setRotation(1);
        singles.setCubeRotation(5, 3);
        bars.getItems().insertItem(6, new ItemStack(barItem));

        StorageStackBE storageClient = placeStorage(helper, ORIGIN.south(3));
        SinglesStackBE singlesClient = placeSingles(helper, ORIGIN.east(3).south(3));
        BarStackBE barsClient = placeBar(helper, ORIGIN.east(6).south(3));
        CompoundTag storageTag = storage.getUpdateTag();
        CompoundTag singlesTag = singles.getUpdateTag();
        CompoundTag barTag = bars.getUpdateTag();
        check(
                !storageTag.getCompound("Items").contains("SetAside"),
                "Storage update tag exposed set-aside data");
        check(
                !singlesTag.getCompound("Items").contains("SetAside"),
                "Singles update tag exposed set-aside data");
        check(
                !barTag.getCompound("Items").contains("SetAside"),
                "Bar update tag exposed set-aside data");
        check(!storageTag.contains("Permanent"), "Storage update tag exposed permanence");
        copyFacing(helper, storage, storageClient);
        copyFacing(helper, singles, singlesClient);
        check(storageClient.loadClientUpdate(storageTag), "Storage update rejected");
        check(singlesClient.loadClientUpdate(singlesTag), "Singles update rejected");
        check(barsClient.loadClientUpdate(barTag), "Bar update rejected");

        checkEquals(
                3,
                storageClient.getItems().getStackInSlot(4).getCount(),
                "Storage client item count");
        checkEquals(2, storageClient.getRotation(), "Storage client rotation");
        check(!storageClient.isPermanent(), "Storage client received permanence");
        checkEquals(
                Items.APPLE,
                singlesClient.getItems().getStackInSlot(5).getItem(),
                "Singles client item");
        checkEquals(1, singlesClient.getRotation(), "Singles client block rotation");
        checkEquals(3, singlesClient.getCubeRotation(5), "Singles client item rotation");
        checkEquals(barItem, barsClient.getItems().getStackInSlot(6).getItem(), "Bar client item");
        helper.succeed();
    }

    /**
     * Unreadable and unplaceable saved entries remain unchanged in disk data and never enter a live
     * slot. To reproduce in-game: deposit an item from another mod, quit, remove that mod, open and
     * save the world, then restore the mod and open the world again. The item returns instead of
     * having been discarded, and while the mod is absent the server log names the stack's position.
     *
     * @param helper the GameTest helper running this check
     */
    public static void unreadableSavedItemsAreKeptAsideOnDisk(GameTestHelper helper) {
        StorageStackBE loaded = placeStorage(helper, ORIGIN);

        CompoundTag unknown = new CompoundTag();
        unknown.putString("id", "examplemod:gone");
        unknown.putByte("Count", (byte) 2);
        unknown.putInt("Slot", 4);
        CompoundTag malformed = new CompoundTag();
        malformed.putString("id", "Not An Id!");
        malformed.putByte("Count", (byte) 1);
        malformed.putInt("Slot", 5);
        CompoundTag outsideRange = new ItemStack(Items.STONE, 5).save(new CompoundTag());
        outsideRange.putInt("Slot", StorageStackBE.SLOTS + 10);
        ListTag entries = new ListTag();
        entries.add(unknown.copy());
        entries.add(malformed.copy());
        entries.add(outsideRange.copy());
        CompoundTag storage = new CompoundTag();
        storage.put("Items", entries);
        CompoundTag saved = new CompoundTag();
        saved.put("Items", storage);
        NbtUtils.addCurrentDataVersion(saved);

        loaded.load(saved);
        checkEquals(
                0,
                GameTestScaffold.occupied(loaded.getItems()),
                "Unreadable entries reached live slots");

        StackItemStorage probe = new StackItemStorage(StorageStackBE.SLOTS);
        checkEquals(
                new StackItemStorage.LoadResult(3, 0),
                probe.deserializeNBT(storage, false),
                "New retention diagnostic counts");
        checkEquals(
                new StackItemStorage.LoadResult(0, 3),
                probe.deserializeNBT(probe.serializeNBT(), false),
                "Persisted retry diagnostic counts");

        CompoundTag persisted = loaded.saveWithoutMetadata();
        ListTag setAside = persisted.getCompound("Items").getList("SetAside", Tag.TAG_COMPOUND);
        checkEquals(3, setAside.size(), "Persisted set-aside entry count");
        checkEquals(unknown, setAside.getCompound(0), "Unknown item tag changed");
        checkEquals(malformed, setAside.getCompound(1), "Malformed item tag changed");
        checkEquals(outsideRange, setAside.getCompound(2), "Out-of-range item tag changed");
        check(
                !loaded.getUpdateTag().getCompound("Items").contains("SetAside"),
                "Client update tag exposed set-aside entries");
        helper.succeed();
    }

    /**
     * Set-aside entries recover only into free valid slots and then leave the retained disk data.
     * To reproduce recovery in-game: deposit an item from another mod, quit, open and save the
     * world with that mod absent, then restore the mod and open the world. The item returns.
     * Occupied-slot and invalid-slot retention require inspecting the saved tag.
     *
     * @param helper the GameTest helper running this check
     */
    public static void setAsideItemsRecoverIntoFreeSlots(GameTestHelper helper) {
        StorageStackBE loaded = placeStorage(helper, ORIGIN);
        StackItemStorage storage = new StackItemStorage(StorageStackBE.SLOTS);
        storage.setStackInSlot(0, new ItemStack(Items.STONE, 3));
        CompoundTag inventory = storage.serializeNBT();
        ListTag retries = new ListTag();
        for (int slot : new int[] {1, 0, StorageStackBE.SLOTS}) {
            CompoundTag entry = new ItemStack(Items.DIAMOND, 2).save(new CompoundTag());
            entry.putInt("Slot", slot);
            retries.add(entry);
        }
        inventory.put("SetAside", retries.copy());
        checkEquals(
                new StackItemStorage.LoadResult(0, 2),
                storage.deserializeNBT(inventory, false),
                "Recovery counted a restored entry as a failed retry");
        CompoundTag saved = new CompoundTag();
        NbtUtils.addCurrentDataVersion(saved);
        saved.put("Items", inventory);
        loaded.load(saved);
        checkEquals(
                Items.STONE,
                loaded.getItems().getStackInSlot(0).getItem(),
                "Occupied slot replaced");
        checkEquals(
                Items.DIAMOND,
                loaded.getItems().getStackInSlot(1).getItem(),
                "Retry did not recover");
        checkEquals(2, loaded.getItems().getStackInSlot(1).getCount(), "Recovered count");
        CompoundTag persisted = loaded.saveWithoutMetadata();
        ListTag remaining = persisted.getCompound("Items").getList("SetAside", Tag.TAG_COMPOUND);
        checkEquals(2, remaining.size(), "Recovered retry remained set aside");
        checkEquals(retries.getCompound(1), remaining.getCompound(0), "Occupied retry changed");
        checkEquals(retries.getCompound(2), remaining.getCompound(1), "Out-of-range retry changed");
        loaded.load(persisted);
        checkEquals(
                2,
                GameTestScaffold.count(loaded.getItems(), Items.DIAMOND),
                "Reload duplicated recovered item");
        helper.succeed();
    }

    /**
     * A saved Storage entry above the 64-item slot limit, as the preceding release could save, is
     * split when it loads: one full stack stays in its own slot, the rest moves into the first free
     * slots, and when none is free the remainder is kept aside with the original slot rather than
     * lost. To reproduce in-game: in the preceding release, fill a Storage Stack with an item whose
     * stack limit exceeds 64 (a mod's), then open the world in this release; each slot shows at
     * most 64 and the total is unchanged.
     *
     * @param helper the GameTest helper running this check
     */
    public static void releasedStorageOverCapEntriesSplitOnLoad(GameTestHelper helper) {
        StorageStackBE loaded = placeStorage(helper, ORIGIN);
        int oversized = StackItemStorage.STORAGE_SLOT_LIMIT + 36;

        ListTag sparse = new ListTag();
        sparse.add(savedEntry(new ItemStack(Items.DIAMOND, oversized), 0));
        sparse.add(savedEntry(new ItemStack(Items.STONE, 5), 1));
        loaded.load(savedInventory(sparse));
        checkEquals(
                StackItemStorage.STORAGE_SLOT_LIMIT,
                loaded.getItems().getStackInSlot(0).getCount(),
                "Over-cap slot kept more than the limit");
        checkEquals(5, loaded.getItems().getStackInSlot(1).getCount(), "Occupied slot changed");
        checkEquals(
                Items.DIAMOND,
                loaded.getItems().getStackInSlot(2).getItem(),
                "Overflow skipped the first free slot");
        checkEquals(
                oversized,
                GameTestScaffold.count(loaded.getItems(), Items.DIAMOND),
                "Split changed the total");

        ListTag dense = new ListTag();
        dense.add(savedEntry(new ItemStack(Items.DIAMOND, oversized), 0));
        for (int slot = 1; slot < StorageStackBE.SLOTS; slot++) {
            dense.add(savedEntry(new ItemStack(Items.STONE, 1), slot));
        }
        loaded.load(savedInventory(dense));
        checkEquals(
                StackItemStorage.STORAGE_SLOT_LIMIT,
                GameTestScaffold.count(loaded.getItems(), Items.DIAMOND),
                "Full inventory took overflow into a slot");
        ListTag kept =
                loaded.saveWithoutMetadata()
                        .getCompound(StackItemStorage.TAG_ITEMS)
                        .getList(StackItemStorage.TAG_SET_ASIDE, Tag.TAG_COMPOUND);
        checkEquals(1, kept.size(), "Overflow was not kept aside");
        checkEquals(0, kept.getCompound(0).getInt(StackItemStorage.TAG_SLOT), "Retry slot");
        checkEquals(
                oversized - StackItemStorage.STORAGE_SLOT_LIMIT,
                ItemStack.of(kept.getCompound(0)).getCount(),
                "Kept-aside overflow count");
        helper.succeed();
    }

    /** A saved item entry for local slot {@code slot}. */
    private static CompoundTag savedEntry(ItemStack stack, int slot) {
        CompoundTag entry = stack.save(new CompoundTag());
        entry.putInt(StackItemStorage.TAG_SLOT, slot);
        return entry;
    }

    /** A current-version block-entity save holding {@code entries} as its inventory. */
    private static CompoundTag savedInventory(ListTag entries) {
        CompoundTag inventory = new CompoundTag();
        inventory.put(StackItemStorage.TAG_ITEMS, entries);
        CompoundTag saved = new CompoundTag();
        NbtUtils.addCurrentDataVersion(saved);
        saved.put(StackItemStorage.TAG_ITEMS, inventory);
        return saved;
    }

    /**
     * A client update replaces local contents only when the whole tag is valid. No in-game
     * reproduction applies: a well-behaved server never sends a malformed update.
     *
     * @param helper the GameTest helper running this check
     */
    public static void clientUpdatesRejectMalformedDataAtomically(GameTestHelper helper) {
        StackBlockEntity[] blocks = {
            placeStorage(helper, ORIGIN),
            placeSingles(helper, ORIGIN.east(3)),
            placeBar(helper, ORIGIN.east(6))
        };
        for (StackBlockEntity be : blocks) {
            boolean bar = be instanceof BarStackBE;
            ItemStack seed = bar ? new ItemStack(firstBarItem()) : new ItemStack(Items.STONE);
            be.getItems().setStackInSlot(0, seed);
            CompoundTag valid = be.getUpdateTag();
            CompoundTag item =
                    valid.getCompound("Items").getList("Items", Tag.TAG_COMPOUND).getCompound(0);

            CompoundTag oversized = valid.copy();
            ListTag tooMany = new ListTag();
            for (int i = 0; i <= be.getItems().getSlots(); i++) tooMany.add(item.copy());
            oversized.getCompound("Items").put("Items", tooMany);
            rejectedUpdate(be, oversized, seed);

            CompoundTag duplicate = valid.copy();
            duplicate.getCompound("Items").getList("Items", Tag.TAG_COMPOUND).add(item.copy());
            rejectedUpdate(be, duplicate, seed);
            for (int slot : new int[] {-1, be.getItems().getSlots()}) {
                CompoundTag outOfRange = valid.copy();
                outOfRange
                        .getCompound("Items")
                        .getList("Items", Tag.TAG_COMPOUND)
                        .getCompound(0)
                        .putInt("Slot", slot);
                rejectedUpdate(be, outOfRange, seed);
            }
            CompoundTag missingSlot = valid.copy();
            missingSlot
                    .getCompound("Items")
                    .getList("Items", Tag.TAG_COMPOUND)
                    .getCompound(0)
                    .remove("Slot");
            rejectedUpdate(be, missingSlot, seed);
            CompoundTag invalidItem = valid.copy();
            invalidItem
                    .getCompound("Items")
                    .getList("Items", Tag.TAG_COMPOUND)
                    .getCompound(0)
                    .putString("id", "somestacks:nonexistent_item");
            rejectedUpdate(be, invalidItem, seed);
            CompoundTag setAside = valid.copy();
            setAside.getCompound("Items").put(StackItemStorage.TAG_SET_ASIDE, new ListTag());
            rejectedUpdate(be, setAside, seed);
            CompoundTag wrongType = valid.copy();
            wrongType.getCompound("Items").putString("Items", "not a list");
            rejectedUpdate(be, wrongType, seed);
            CompoundTag noVersion = valid.copy();
            noVersion.remove("DataVersion");
            rejectedUpdate(be, noVersion, seed);
            CompoundTag permanent = valid.copy();
            permanent.putBoolean("Permanent", true);
            if (be instanceof StorageStackBE storage) {
                rejectedUpdate(be, permanent, seed);
                check(!storage.isPermanent(), "Rejected update changed Storage permanence");
            } else {
                check(be.loadClientUpdate(permanent), "Unrelated Storage metadata rejected");
            }

            CompoundTag replacement = valid.copy();
            StackItemStorage source = new StackItemStorage(be.getItems().getSlots());
            ItemStack replacementItem =
                    bar ? new ItemStack(firstBarItem()) : new ItemStack(Items.DIAMOND);
            source.setStackInSlot(1, replacementItem);
            replacement.put("Items", source.serializeNBT());
            replacement.putString("UnrelatedMetadata", "ignored");
            check(be.loadClientUpdate(replacement), "Valid update rejected");
            check(
                    be.getItems().getStackInSlot(0).isEmpty(),
                    "Old client slot survived replacement");
            checkEquals(
                    replacementItem.getItem(),
                    be.getItems().getStackInSlot(1).getItem(),
                    "Replacement client item");
        }
        helper.succeed();
    }

    /**
     * Malformed Singles item-rotation metadata invalidates the entire update. No in-game
     * reproduction applies: a well-behaved server never sends one.
     *
     * @param helper the GameTest helper running this check
     */
    public static void clientSinglesUpdatesValidateRotationBeforeInventory(GameTestHelper helper) {
        SinglesStackBE be = placeSingles(helper, ORIGIN);
        ItemStack seed = new ItemStack(Items.STONE);
        be.getItems().setStackInSlot(0, seed);
        CompoundTag valid = be.getUpdateTag();
        StackItemStorage replacement = new StackItemStorage(SinglesStackBE.SLOTS);
        replacement.setStackInSlot(1, new ItemStack(Items.DIAMOND));
        CompoundTag changedItems = replacement.serializeNBT();
        for (int[] rotations : new int[][] {new int[1], new int[SinglesStackBE.SLOTS + 1]}) {
            CompoundTag invalid = valid.copy();
            invalid.put("Items", changedItems.copy());
            invalid.putIntArray("CubeRotations", rotations);
            rejectedUpdate(be, invalid, seed);
        }
        for (int rotation : new int[] {-1, 4}) {
            CompoundTag invalid = valid.copy();
            int[] rotations = new int[SinglesStackBE.SLOTS];
            rotations[0] = rotation;
            invalid.put("Items", changedItems.copy());
            invalid.putIntArray("CubeRotations", rotations);
            rejectedUpdate(be, invalid, seed);
        }
        check(be.loadClientUpdate(valid), "Valid rotations rejected");
        helper.succeed();
    }

    private static void rejectedUpdate(StackBlockEntity be, CompoundTag tag, ItemStack seed) {
        check(!be.loadClientUpdate(tag), "Malformed update accepted");
        checkEquals(
                seed.getItem(),
                be.getItems().getStackInSlot(0).getItem(),
                "Rejected update changed slot 0");
        check(
                be.getItems().getStackInSlot(1).isEmpty(),
                "Rejected update partially changed inventory");
        check(
                !be.getItems().serializeNBT().contains("SetAside"),
                "Client retained rejected entries for recovery");
    }

    /**
     * Structure rotation and mirroring transform the facing of Storage and Singles, and the layout
     * follows the facing. To reproduce in-game: save a Storage or Singles Stack holding several
     * items in a structure block, then load the structure with a clockwise quarter turn or a
     * mirror; the visible grid turns with the build.
     *
     * @param helper the GameTest helper running this check
     */
    public static void structureRotationTransformsRotatableStackFacing(GameTestHelper helper) {
        Block storageBlock = CommonRegistry.STORAGE_STACK_BLOCK.get();
        Block singlesBlock = CommonRegistry.SINGLES_STACK_BLOCK.get();
        // 1.20.1 structure placement applies the deprecated BlockStateBase.rotate(Rotation).
        @SuppressWarnings("deprecation")
        BlockState storageState = storageBlock.defaultBlockState().rotate(Rotation.CLOCKWISE_90);
        // 1.20.1 structure placement applies the deprecated BlockStateBase.rotate(Rotation).
        @SuppressWarnings("deprecation")
        BlockState singlesState = singlesBlock.defaultBlockState().rotate(Rotation.CLOCKWISE_90);

        checkEquals(
                Direction.EAST,
                storageState.getValue(BlockStateProperties.HORIZONTAL_FACING),
                "Rotated Storage facing");
        checkEquals(
                Direction.EAST,
                singlesState.getValue(BlockStateProperties.HORIZONTAL_FACING),
                "Rotated Singles facing");
        checkEquals(
                Direction.SOUTH,
                storageBlock
                        .defaultBlockState()
                        .mirror(Mirror.LEFT_RIGHT)
                        .getValue(BlockStateProperties.HORIZONTAL_FACING),
                "Mirrored Storage facing");

        BlockPos storagePos = helper.absolutePos(ORIGIN);
        BlockPos singlesPos = helper.absolutePos(ORIGIN.east(3));
        check(
                helper.getLevel().setBlock(storagePos, storageState, Block.UPDATE_ALL),
                "Could not place rotated Storage");
        check(
                helper.getLevel().setBlock(singlesPos, singlesState, Block.UPDATE_ALL),
                "Could not place rotated Singles");
        StorageStackBE storage = (StorageStackBE) helper.getLevel().getBlockEntity(storagePos);
        SinglesStackBE singles = (SinglesStackBE) helper.getLevel().getBlockEntity(singlesPos);
        check(
                storage != null && storage.getRotation() == 3,
                "Storage geometry did not read the rotated facing");
        check(
                singles != null && singles.getRotation() == 3,
                "Singles geometry did not read the rotated facing");
        helper.succeed();
    }

    /**
     * Internal cache check: query empty Singles and Bar shapes, directly insert into bottom slot 0,
     * then extract again. Cached shapes become occupied and empty immediately.
     *
     * <p>Nearest manual check: create each type with one item and check collision around its
     * occupied position; after extraction no stale occupied collision should remain. Empty blocks
     * may be removed, so direct cache identity is not observable.
     *
     * @param helper the GameTest helper running this check
     */
    public static void cachedShapesInvalidateWhenContentsChange(GameTestHelper helper) {
        SinglesStackBE singles = placeSingles(helper, ORIGIN);
        BarStackBE bar = placeBar(helper, ORIGIN.east(3));
        Item barItem = firstBarItem();

        check(singles.getCachedShape().isEmpty(), "Empty Singles shape was not empty");
        check(bar.getCachedShape().isEmpty(), "Empty Bar shape was not empty");
        singles.getItems().insertItem(0, new ItemStack(Items.APPLE));
        bar.getItems().insertItem(0, new ItemStack(barItem));

        check(!singles.getCachedShape().isEmpty(), "Singles shape cache did not reflect insertion");
        check(!bar.getCachedShape().isEmpty(), "Bar shape cache did not reflect insertion");
        singles.getItems().extractItem(0, 1, false);
        bar.getItems().extractItem(0, 1, false);
        check(singles.getCachedShape().isEmpty(), "Singles shape cache did not reflect extraction");
        check(bar.getCachedShape().isEmpty(), "Bar shape cache did not reflect extraction");
        helper.succeed();
    }

    private static void copyFacing(
            GameTestHelper helper, StackBlockEntity source, StackBlockEntity target) {
        BlockState targetState =
                target.getBlockState()
                        .setValue(
                                BlockStateProperties.HORIZONTAL_FACING,
                                source.getBlockState()
                                        .getValue(BlockStateProperties.HORIZONTAL_FACING));
        check(
                helper.getLevel().setBlock(target.getBlockPos(), targetState, Block.UPDATE_ALL),
                "Could not copy stack facing");
    }
}
