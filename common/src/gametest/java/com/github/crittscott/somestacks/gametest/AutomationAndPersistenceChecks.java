package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.firstBarItem;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeBar;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeSingles;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeStorage;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.setLayoutRotation;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.ShapedStackBlock;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBlock;
import com.github.crittscott.somestacks.block.StackBlock;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.block.StackDataMigration;
import com.github.crittscott.somestacks.block.StoragePile;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.block.StorageStackBlock;
import com.github.crittscott.somestacks.server.ServerGestureState;
import com.github.crittscott.somestacks.server.WorldEdits;
import com.github.crittscott.somestacks.util.QuarterTurns;
import com.github.crittscott.somestacks.util.StackItemStorage;
import com.github.crittscott.somestacks.util.StackMode;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Disk persistence, client render tags, saved-world migration/recovery, and block shape contracts.
 * The automation-surface half (whole-run automation-view presence and headroom) stays in each
 * loader's own {@code AutomationAndPersistenceGameTests}, since it addresses the loader-native
 * storage view directly. Native client ingress is exercised by /ssclienttest on client-attached
 * entities.
 */
public final class AutomationAndPersistenceChecks {
    private AutomationAndPersistenceChecks() {}

    /**
     * Storage disk data from the current format and from an unversioned save preserves items, data
     * components, block-state rotation, and permanence. To reproduce in-game: deposit a
     * component-bearing item, rotate the block, make the pile permanent, then save and restart the
     * world. Verify the item and its components by extraction, the layout by observation, and
     * permanence by emptying the pile and checking that it remains. No in-game form for the last
     * part: it also guards that a stored item which cannot be encoded aborts the whole save with
     * the block's location in the error, rather than writing a partial inventory.
     *
     * @param helper the GameTest helper running this test
     */
    public static void storageDiskSaveRoundTripsItemsRotationAndPermanence(GameTestHelper helper) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        StorageStackBE source = placeStorage(helper, ORIGIN);
        StorageStackBE loaded = placeStorage(helper, ORIGIN.east(3));
        CompoundTag identity = new CompoundTag();
        identity.putString("test", "storage");
        ItemStack stored = new ItemStack(Items.STONE, 23);
        stored.set(DataComponents.CUSTOM_DATA, CustomData.of(identity));
        source.getItems().insertItem(7, stored);
        setLayoutRotation(source, 3);
        StoragePile pile = Objects.requireNonNull(source.pile(), "Storage pile did not resolve");
        pile.setPermanent(true, null);

        CompoundTag saved = source.saveWithoutMetadata(registries);
        check(!saved.contains("Rotation"), "Storage saved legacy block-entity rotation");
        copyFacing(helper, source, loaded);
        for (CompoundTag input : savedForms(saved)) {
            loaded.loadWithComponents(input, registries);

            ItemStack restored = loaded.getItems().getStackInSlot(7);
            checkEquals(Items.STONE, restored.getItem(), "Restored Storage item");
            checkEquals(23, restored.getCount(), "Restored Storage count");
            checkEquals(
                    CustomData.of(identity),
                    restored.get(DataComponents.CUSTOM_DATA),
                    "Restored Storage custom data");
            checkEquals(3, loaded.getRotation(), "Restored Storage rotation");
            check(loaded.isPermanent(), "Restored Storage permanence");
            CompoundTag persisted = loaded.saveWithoutMetadata(registries);
            checkEquals(
                    SharedConstants.getCurrentVersion().getDataVersion().getVersion(),
                    persisted.getInt("DataVersion"),
                    "Saved data version");
        }
        checkFailedItemEncoding(helper, loaded);
        helper.succeed();
    }

    /**
     * Invalid item counts are test-only: encoding must fail before returning a partial inventory.
     */
    private static void checkFailedItemEncoding(GameTestHelper helper, StorageStackBE loaded) {
        var registries = helper.getLevel().registryAccess();
        ItemStack original = loaded.getItems().getStackInSlot(7).copy();
        ItemStack invalid = original.copy();
        invalid.setCount(Integer.MAX_VALUE);
        loaded.getItems().setStackInSlot(7, invalid);
        boolean failed = false;
        try {
            loaded.saveWithoutMetadata(registries);
        } catch (IllegalStateException expected) {
            failed = true;
            String message = expected.getMessage();
            check(
                    message != null && message.contains(loaded.getBlockPos().toString()),
                    "Encoding failure omitted the block location");
        } finally {
            loaded.getItems().setStackInSlot(7, original);
        }
        check(failed, "Failed item encoding returned a partial saved inventory");
        checkEquals(
                original.getCount(),
                loaded.getItems().getStackInSlot(7).getCount(),
                "Failed save consumed live contents");
    }

    /**
     * Singles disk data from the current format and from an unversioned save preserves contents
     * plus block-state and per-item rotations. To reproduce in-game: deposit an item, rotate its
     * block and the item itself, then unload and revisit the chunk after it has saved and unloaded,
     * or restart the world. Both orientations and the item remain unchanged.
     *
     * @param helper the GameTest helper running this test
     */
    public static void singlesDiskSaveRoundTripsItemsAndBothRotations(GameTestHelper helper) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        SinglesStackBE source = placeSingles(helper, ORIGIN);
        SinglesStackBE loaded = placeSingles(helper, ORIGIN.east(3));
        source.getItems().insertItem(21, new ItemStack(Items.APPLE));
        setLayoutRotation(source, 2);
        source.setCubeRotation(21, 3);

        CompoundTag saved = source.saveWithoutMetadata(registries);
        check(!saved.contains("Rotation"), "Singles saved legacy block-entity rotation");
        copyFacing(helper, source, loaded);
        for (CompoundTag input : savedForms(saved)) {
            loaded.loadWithComponents(input, registries);

            checkEquals(
                    Items.APPLE,
                    loaded.getItems().getStackInSlot(21).getItem(),
                    "Restored Singles item");
            checkEquals(2, loaded.getRotation(), "Restored Singles block rotation");
            checkEquals(3, loaded.getCubeRotation(21), "Restored Singles item rotation");
            CompoundTag persisted = loaded.saveWithoutMetadata(registries);
            checkEquals(
                    SharedConstants.getCurrentVersion().getDataVersion().getVersion(),
                    persisted.getInt("DataVersion"),
                    "Saved data version");
        }
        helper.succeed();
    }

    /**
     * Bar disk data from the current format and from an unversioned save preserves the item in each
     * position. To reproduce in-game: deposit Bars, save and restart the world, and verify the same
     * Bar positions remain occupied.
     *
     * @param helper the GameTest helper running this test
     */
    public static void barDiskSaveRoundTripsItems(GameTestHelper helper) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        BarStackBE source = placeBar(helper, ORIGIN);
        BarStackBE loaded = placeBar(helper, ORIGIN.east(3));
        Item barItem = firstBarItem();
        source.getItems().insertItem(37, new ItemStack(barItem));

        CompoundTag saved = source.saveWithoutMetadata(registries);
        for (CompoundTag input : savedForms(saved)) {
            loaded.loadWithComponents(input, registries);

            checkEquals(
                    barItem, loaded.getItems().getStackInSlot(37).getItem(), "Restored Bar item");
            checkEquals(1, loaded.getItems().getStackInSlot(37).getCount(), "Restored Bar count");
            CompoundTag persisted = loaded.saveWithoutMetadata(registries);
            checkEquals(
                    SharedConstants.getCurrentVersion().getDataVersion().getVersion(),
                    persisted.getInt("DataVersion"),
                    "Saved data version");
        }
        helper.succeed();
    }

    /**
     * Client update tags carry every field the renderers need while omitting server-only state. To
     * reproduce the visible portion in-game: deposit into all three types, rotate Storage and
     * Singles, and join with another client. Contents and rotations appear. Verifying omission of
     * Permanent and Items.SetAside requires inspecting the update tags; no purely in-game
     * reproduction proves those fields are absent.
     *
     * @param helper the GameTest helper running this test
     */
    public static void updateTagsCarryRenderStateAndOmitServerOnlyData(GameTestHelper helper) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        StorageStackBE storage = placeStorage(helper, ORIGIN);
        SinglesStackBE singles = placeSingles(helper, ORIGIN.east(3));
        BarStackBE bars = placeBar(helper, ORIGIN.east(6));
        Item barItem = firstBarItem();
        storage.getItems().insertItem(4, new ItemStack(Items.STONE, 3));
        setLayoutRotation(storage, 2);
        Objects.requireNonNull(storage.pile(), "Storage pile did not resolve")
                .setPermanent(true, null);
        singles.getItems().insertItem(5, new ItemStack(Items.APPLE));
        setLayoutRotation(singles, 1);
        singles.setCubeRotation(5, 3);
        bars.getItems().insertItem(6, new ItemStack(barItem));

        StorageStackBE storageClient = placeStorage(helper, ORIGIN.south(3));
        SinglesStackBE singlesClient = placeSingles(helper, ORIGIN.east(3).south(3));
        BarStackBE barsClient = placeBar(helper, ORIGIN.east(6).south(3));
        CompoundTag storageTag = storage.getUpdateTag(registries);
        CompoundTag singlesTag = singles.getUpdateTag(registries);
        CompoundTag barTag = bars.getUpdateTag(registries);
        check(!storageTag.contains("Rotation"), "Storage update tag carried block-state rotation");
        check(!singlesTag.contains("Rotation"), "Singles update tag carried block-state rotation");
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
        check(
                storageClient.loadClientUpdate(storageTag, registries),
                "Valid storageClient snapshot rejected");
        check(
                singlesClient.loadClientUpdate(singlesTag, registries),
                "Valid singlesClient snapshot rejected");
        check(
                barsClient.loadClientUpdate(barTag, registries),
                "Valid barsClient snapshot rejected");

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
     * A stack's update to nearby clients leaves out the contents of container items and book pages,
     * which no renderer draws, while the stored stacks and the saved block keep them, and a client
     * still accepts the update. To reproduce in-game: put a shulker box holding diamonds, a book
     * and quill with writing, and a bundle holding sticks in a Storage Stack, walk out of range and
     * back: all three still render. Save, reopen the world, and take them out: the box still holds
     * its diamonds and the book its page. What the update omits is visible only in network traffic.
     *
     * @param helper the GameTest helper running this test
     */
    public static void updateTagOmitsContainerContentsAndBookPages(GameTestHelper helper) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        StorageStackBE storage = placeStorage(helper, ORIGIN);
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(
                DataComponents.CONTAINER,
                ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 5))));
        ItemStack book = new ItemStack(Items.WRITABLE_BOOK);
        book.set(
                DataComponents.WRITABLE_BOOK_CONTENT,
                new WritableBookContent(List.of(Filterable.passThrough("page"))));
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(
                DataComponents.BUNDLE_CONTENTS,
                new BundleContents(List.of(new ItemStack(Items.STICK, 3))));
        GameTestScaffold.seedSlot(storage.getItems(), 0, box);
        GameTestScaffold.seedSlot(storage.getItems(), 1, book);
        GameTestScaffold.seedSlot(storage.getItems(), 2, bundle);

        CompoundTag update = storage.getUpdateTag(registries);
        check(
                !componentsAt(update, 0).contains("minecraft:container"),
                "Update carried shulker box contents");
        check(
                !componentsAt(update, 1).contains("minecraft:writable_book_content"),
                "Update carried book pages");
        check(
                componentsAt(update, 2).contains("minecraft:bundle_contents"),
                "Update dropped the bundle contents its model draws");

        check(
                storage.getItems().getStackInSlot(0).has(DataComponents.CONTAINER),
                "Building the update changed the stored box");
        check(
                storage.getItems().getStackInSlot(1).has(DataComponents.WRITABLE_BOOK_CONTENT),
                "Building the update changed the stored book");
        CompoundTag saved = storage.saveWithoutMetadata(registries);
        check(
                componentsAt(saved, 0).contains("minecraft:container"),
                "Saved block lost the box contents");
        check(
                componentsAt(saved, 1).contains("minecraft:writable_book_content"),
                "Saved block lost the book pages");

        StorageStackBE client = placeStorage(helper, ORIGIN.east(3));
        check(client.loadClientUpdate(update, registries), "Client refused the update");
        checkEquals(
                Items.SHULKER_BOX,
                client.getItems().getStackInSlot(0).getItem(),
                "Client box item");
        checkEquals(
                Items.WRITABLE_BOOK,
                client.getItems().getStackInSlot(1).getItem(),
                "Client book item");
        check(
                client.getItems().getStackInSlot(2).has(DataComponents.BUNDLE_CONTENTS),
                "Client bundle lost its contents");
        helper.succeed();
    }

    /** The {@code components} of the saved item entry for {@code slot} in a block tag. */
    private static CompoundTag componentsAt(CompoundTag blockTag, int slot) {
        ListTag entries = blockTag.getCompound("Items").getList("Items", Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            CompoundTag entry = entries.getCompound(i);
            if (entry.getInt("Slot") == slot) {
                return entry.getCompound("components");
            }
        }
        throw new GameTestAssertException("No item entry for slot " + slot);
    }

    /**
     * Unreadable and unplaceable saved entries remain byte-for-byte in disk data and never enter a
     * live slot, and the load result names the kept item ids for the server log's warning. To
     * reproduce in-game: remove an item-providing mod, open and save the world, and see the warning
     * name the missing item's id; then restore the mod. Its stored item returns instead of having
     * been discarded.
     *
     * @param helper the GameTest helper running this test
     */
    public static void unreadableSavedItemsAreKeptAsideOnDisk(GameTestHelper helper) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        StorageStackBE loaded = placeStorage(helper, ORIGIN);

        CompoundTag unknown = new CompoundTag();
        unknown.putString("id", "examplemod:gone");
        unknown.putInt("count", 2);
        unknown.putInt("Slot", 4);
        CompoundTag outsideRange =
                (CompoundTag)
                        ItemStack.CODEC
                                .encodeStart(
                                        RegistryOps.create(NbtOps.INSTANCE, registries),
                                        new ItemStack(Items.STONE, 5))
                                .getOrThrow();
        outsideRange.putInt("Slot", StorageStackBE.SLOTS + 10);
        ListTag entries = new ListTag();
        entries.add(unknown.copy());
        entries.add(outsideRange.copy());
        CompoundTag missingSlot = outsideRange.copy();
        missingSlot.remove("Slot");
        entries.add(missingSlot.copy());
        CompoundTag storage = new CompoundTag();
        storage.put("Items", entries);
        CompoundTag saved = new CompoundTag();
        saved.put("Items", storage);
        NbtUtils.addCurrentDataVersion(saved);

        loaded.loadWithComponents(saved, registries);
        checkEquals(
                0,
                GameTestScaffold.occupied(loaded.getItems()),
                "Unreadable entries reached live slots");

        var probe = new StackItemStorage(StorageStackBE.SLOTS);
        checkEquals(
                new StackDataMigration.LoadResult(
                        3, 0, List.of("examplemod:gone", "minecraft:stone"), 0, null),
                probe.load(registries, storage),
                "New retention diagnostic counts");
        checkEquals(
                new StackDataMigration.LoadResult(
                        0, 3, List.of("examplemod:gone", "minecraft:stone"), 0, null),
                probe.load(registries, probe.save(registries)),
                "Persisted retry diagnostic counts");

        CompoundTag persisted = loaded.saveWithoutMetadata(registries);
        ListTag setAside = persisted.getCompound("Items").getList("SetAside", Tag.TAG_COMPOUND);
        checkEquals(3, setAside.size(), "Persisted set-aside entry count");
        checkEquals(unknown, setAside.getCompound(0), "Unknown item tag changed");
        checkEquals(outsideRange, setAside.getCompound(1), "Out-of-range item tag changed");
        checkEquals(missingSlot, setAside.get(2), "Missing-slot item tag changed");
        check(
                !loaded.getUpdateTag(registries).getCompound("Items").contains("SetAside"),
                "Client update tag exposed set-aside entries");
        helper.succeed();
    }

    /**
     * Set-aside entries in versioned data recover only into free valid slots and disappear from
     * retained disk data. To reproduce recovery in-game: save a stack holding a mod item, reopen
     * and save the world with that item mod absent, then restore the mod and reopen the world. The
     * item returns. Occupied-slot and invalid-slot retention require inspecting the saved tag.
     *
     * @param helper the GameTest helper running this test
     */
    public static void setAsideItemsRecoverIntoFreeSlots(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        StorageStackBE loaded = placeStorage(helper, ORIGIN);
        var storage = new StackItemStorage(StorageStackBE.SLOTS);
        storage.setStackInSlot(0, new ItemStack(Items.STONE, 3));
        CompoundTag inventory = storage.save(registries);
        ListTag retries = new ListTag();
        for (int slot : new int[] {1, 0, StorageStackBE.SLOTS}) {
            CompoundTag entry =
                    (CompoundTag)
                            ItemStack.CODEC
                                    .encodeStart(
                                            RegistryOps.create(NbtOps.INSTANCE, registries),
                                            new ItemStack(Items.DIAMOND, 2))
                                    .getOrThrow();
            entry.putInt("Slot", slot);
            retries.add(entry);
        }
        inventory.put("SetAside", retries.copy());
        checkEquals(
                new StackDataMigration.LoadResult(0, 2, List.of("minecraft:diamond"), 0, null),
                storage.load(registries, inventory),
                "Recovery counted a restored entry as a failed retry");
        CompoundTag saved = new CompoundTag();
        NbtUtils.addCurrentDataVersion(saved);
        saved.put("Items", inventory);
        loaded.loadWithComponents(saved, registries);
        checkEquals(
                Items.STONE,
                loaded.getItems().getStackInSlot(0).getItem(),
                "Occupied slot replaced");
        checkEquals(
                Items.DIAMOND,
                loaded.getItems().getStackInSlot(1).getItem(),
                "Retry did not recover");
        checkEquals(2, loaded.getItems().getStackInSlot(1).getCount(), "Recovered count");
        CompoundTag persisted = loaded.saveWithoutMetadata(registries);
        ListTag remaining = persisted.getCompound("Items").getList("SetAside", Tag.TAG_COMPOUND);
        checkEquals(2, remaining.size(), "Recovered retry remained set aside");
        checkEquals(retries.getCompound(1), remaining.getCompound(0), "Occupied retry changed");
        checkEquals(retries.getCompound(2), remaining.getCompound(1), "Out-of-range retry changed");
        loaded.loadWithComponents(persisted, registries);
        checkEquals(
                2,
                GameTestScaffold.count(loaded.getItems(), Items.DIAMOND),
                "Reload duplicated recovered item");
        helper.succeed();
    }

    /**
     * Unversioned component-format data retains its items and migrates layout rotation into block
     * state, also when it loads before the block entity is attached. To reproduce in-game: deposit
     * a fire-resistant item in the preceding release, rotate the Storage Stack, save, and reopen
     * the world with this version; extract the same item and verify the layout still faces the same
     * direction.
     *
     * @param helper the GameTest helper running this test
     */
    public static void unversionedSaveUpgradesItemsOnLoad(GameTestHelper helper) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        StorageStackBE loaded = placeStorage(helper, ORIGIN);

        CompoundTag components = new CompoundTag();
        components.put("minecraft:fire_resistant", new CompoundTag());
        CompoundTag item = new CompoundTag();
        item.putString("id", "minecraft:stone");
        item.putInt("count", 5);
        item.put("components", components);
        item.putInt("Slot", 4);
        ListTag list = new ListTag();
        list.add(item);
        CompoundTag storage = new CompoundTag();
        storage.put("Items", list);
        CompoundTag saved = new CompoundTag();
        saved.put("Items", storage);
        saved.putInt("Rotation", 3);
        saved.putBoolean("Permanent", false);

        ChunkAccess chunk = helper.getLevel().getChunk(loaded.getBlockPos());
        chunk.setUnsaved(false);
        // Loading upgrades the tag it is given in place; each load gets its own copy of the
        // fixture.
        loaded.loadCustomOnly(saved.copy(), registries);

        ItemStack restored = loaded.getItems().getStackInSlot(4);
        checkEquals(Items.STONE, restored.getItem(), "Upgraded Storage item");
        checkEquals(5, restored.getCount(), "Upgraded Storage count");
        check(
                restored.has(DataComponents.FIRE_RESISTANT),
                "The saved fire_resistant component was not preserved");
        checkEquals(3, loaded.getRotation(), "Migrated Storage block-state rotation");
        check(
                !loaded.saveWithoutMetadata(registries).contains("Rotation"),
                "Migrated Storage rewrote legacy Rotation");
        check(chunk.isUnsaved(), "Upgrading saved contents did not mark the block for saving");

        // Load without a level, as chunk deserialization may do before attachment.
        BlockState unrotated = loaded.getBlockState().getBlock().defaultBlockState();
        helper.getLevel().setBlock(loaded.getBlockPos(), unrotated, Block.UPDATE_ALL);
        StorageStackBE detached = new StorageStackBE(loaded.getBlockPos(), unrotated);
        detached.loadWithComponents(saved.copy(), registries);
        chunk.setUnsaved(false);
        detached.setLevel(helper.getLevel());
        helper.getLevel().setBlockEntity(detached);
        check(detached.finishPendingMigration(), "Attached migration did not finish");
        check(
                chunk.isUnsaved(),
                "Deferred migration did not mark the chunk for saving on attachment");
        checkEquals(
                5,
                detached.getItems().getStackInSlot(4).getCount(),
                "Deferred migration lost items");
        checkEquals(3, detached.getRotation(), "Deferred migration lost block rotation");
        helper.succeed();
    }

    /**
     * Saved rotation waits until chunk attachment before changing the world. To reproduce in-game:
     * reopen a preceding-release world containing rotated Storage Stacks; world startup completes
     * and the stacks retain their facing. This check models loading before chunk registration.
     *
     * @param helper the GameTest helper running this test
     */
    public static void migrationDefersUntilChunkAttachment(GameTestHelper helper) {
        var level = helper.getLevel();
        var registries = level.registryAccess();
        StorageStackBE existing = placeStorage(helper, ORIGIN);
        BlockPos pos = existing.getBlockPos();
        BlockState original = level.getBlockState(pos);
        int rotation = (existing.getRotation() + 1) % 4;
        CompoundTag saved = existing.saveWithoutMetadata(registries);
        saved.putInt("Rotation", rotation);
        StorageStackBE loading = new StorageStackBE(pos, original);
        loading.loadCustomOnly(saved, registries);
        loading.setLevel(level);
        // Block states are interned per state definition, so identity names the unchanged state.
        @SuppressWarnings("ReferenceEquality")
        boolean stateKept = level.getBlockState(pos) == original;
        check(stateKept, "Unattached migration edited the world");
        // The same live block entity must remain; an equal replacement would not.
        @SuppressWarnings("ReferenceEquality")
        boolean entityKept = level.getBlockEntity(pos) == existing;
        check(entityKept, "Unattached migration replaced the live block entity");
        checkEquals(rotation, loading.getRotation(), "Pending migration rotation");
        level.setBlockEntity(loading);
        check(loading.finishPendingMigration(), "Attached migration did not finish");
        checkEquals(
                rotation,
                QuarterTurns.fromDirection(
                        level.getBlockState(pos).getValue(StackBlock.HORIZONTAL_FACING)),
                "Attached migration block-state rotation");
        helper.succeed();
    }

    /**
     * Mixed unversioned NBT and component-format items upgrade without losing contents, custom
     * data, rotation, or permanence. To reproduce in-game: open a copy of a preceding-release
     * 1.20.1 world in 1.21.1, extract a tagged item from a rotated permanent Storage Stack, and
     * save/reopen it; the tagged item and the pile's orientation and permanence must survive.
     *
     * @param helper the GameTest helper running this test
     */
    public static void legacyNbtAndComponentItemsMigrateTogether(GameTestHelper helper) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        StorageStackBE loaded = placeStorage(helper, ORIGIN);
        CompoundTag legacy = new CompoundTag();
        legacy.putString("id", "minecraft:stone");
        legacy.putByte("Count", (byte) 7);
        legacy.putInt("Slot", 0);
        CompoundTag custom = new CompoundTag();
        custom.putBoolean("alignment_marker", true);
        legacy.put("tag", custom);
        CompoundTag current =
                (CompoundTag)
                        ItemStack.CODEC
                                .encodeStart(
                                        RegistryOps.create(NbtOps.INSTANCE, registries),
                                        new ItemStack(Items.APPLE, 3))
                                .getOrThrow();
        current.putInt("Slot", 1);
        CompoundTag missing = legacy.copy();
        missing.putString("id", "examplemod:missing_legacy_item");
        missing.putInt("Slot", 2);
        ListTag entries = new ListTag();
        entries.add(legacy);
        entries.add(current);
        entries.add(missing.copy());
        CompoundTag inventory = new CompoundTag();
        inventory.put("Items", entries);
        CompoundTag saved = new CompoundTag();
        saved.put("Items", inventory);
        saved.putInt("Rotation", 2);
        saved.putBoolean("Permanent", true);
        loaded.loadWithComponents(saved, registries);
        ItemStack restored = loaded.getItems().getStackInSlot(0);
        checkEquals(Items.STONE, restored.getItem(), "Migrated NBT item");
        checkEquals(7, restored.getCount(), "Migrated NBT item count");
        CustomData legacyData = restored.get(DataComponents.CUSTOM_DATA);
        check(
                legacyData != null && legacyData.copyTag().getBoolean("alignment_marker"),
                "Legacy custom data was lost");
        checkEquals(3, loaded.getItems().getStackInSlot(1).getCount(), "Component item count");
        checkEquals(2, loaded.getRotation(), "Migrated layout rotation");
        check(loaded.isPermanent(), "Migration lost permanence");
        CompoundTag rewritten = loaded.saveWithoutMetadata(registries);
        check(rewritten.contains("DataVersion", Tag.TAG_INT), "Save has no data version");
        check(!rewritten.contains("Rotation"), "Save retained legacy layout rotation");
        checkEquals(
                missing,
                rewritten.getCompound("Items").getList("SetAside", Tag.TAG_COMPOUND).getCompound(0),
                "Unreadable legacy item was changed or discarded");
        check(
                !WorldEdits.removeChecked(null, helper.getLevel(), loaded.getBlockPos()),
                "Cleanup removed retained recovery data");
        loaded.loadWithComponents(rewritten, registries);
        checkEquals(7, loaded.getItems().getStackInSlot(0).getCount(), "Reopened item count");
        check(loaded.isPermanent(), "Reopening lost permanence");
        helper.succeed();
    }

    /**
     * A Singles block entity saved by the preceding release (1.20.1) loads its items, item data,
     * per-item rotations, and layout rotation. The fixture is written from string-literal keys in
     * that release's layout ({@code Items} holding an {@code Items} list of {@code Slot}/{@code
     * id}/byte {@code Count}/{@code tag} entries, a 64-entry {@code CubeRotations} int array, and a
     * block-entity {@code Rotation}), not from the current save code. To reproduce in-game: in
     * 1.20.1, deposit an apple and a renamed stick into a Singles Stack, turn the block and each
     * item, and save; open a copy of that world in this version. Both items are still in their
     * cells, the stick keeps its name, and the block and each item face as before.
     *
     * @param helper the GameTest helper running this test
     */
    public static void releasedSinglesFormatLoads(GameTestHelper helper) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        SinglesStackBE loaded = placeSingles(helper, ORIGIN);
        CompoundTag marker = new CompoundTag();
        marker.putBoolean("released_marker", true);
        CompoundTag stick = releasedEntry(21, "minecraft:stick", 1);
        stick.put("tag", marker);
        CompoundTag saved = releasedInventory(releasedEntry(0, "minecraft:apple", 1), stick);
        int[] rotations = new int[64];
        rotations[0] = 1;
        rotations[21] = 3;
        saved.putIntArray("CubeRotations", rotations);
        saved.putInt("Rotation", 2);

        loaded.loadWithComponents(saved, registries);

        checkEquals(Items.APPLE, loaded.getItems().getStackInSlot(0).getItem(), "Released apple");
        ItemStack restored = loaded.getItems().getStackInSlot(21);
        checkEquals(Items.STICK, restored.getItem(), "Released stick");
        CustomData releasedData = restored.get(DataComponents.CUSTOM_DATA);
        check(
                releasedData != null && releasedData.copyTag().getBoolean("released_marker"),
                "Released item data was lost");
        checkEquals(2, GameTestScaffold.occupied(loaded.getItems()), "Released occupied cells");
        checkEquals(1, loaded.getCubeRotation(0), "Released apple rotation");
        checkEquals(3, loaded.getCubeRotation(21), "Released stick rotation");
        checkEquals(2, loaded.getRotation(), "Released layout rotation");
        helper.succeed();
    }

    /**
     * A Bar block entity saved by the preceding release (1.20.1) loads the ingot in each position.
     * The fixture is written from string-literal keys in that release's layout ({@code Items}
     * holding an {@code Items} list of {@code Slot}/{@code id}/byte {@code Count} entries), not
     * from the current save code. To reproduce in-game: in 1.20.1, deposit an iron ingot and a gold
     * ingot into a Bar Stack and save; open a copy of that world in this version. The same two
     * positions hold the same ingots.
     *
     * @param helper the GameTest helper running this test
     */
    public static void releasedBarFormatLoads(GameTestHelper helper) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        BarStackBE loaded = placeBar(helper, ORIGIN);
        CompoundTag saved =
                releasedInventory(
                        releasedEntry(0, "minecraft:iron_ingot", 1),
                        releasedEntry(37, "minecraft:gold_ingot", 1));

        loaded.loadWithComponents(saved, registries);

        checkEquals(
                Items.IRON_INGOT, loaded.getItems().getStackInSlot(0).getItem(), "Released iron");
        checkEquals(
                Items.GOLD_INGOT, loaded.getItems().getStackInSlot(37).getItem(), "Released gold");
        checkEquals(1, loaded.getItems().getStackInSlot(37).getCount(), "Released gold count");
        checkEquals(2, GameTestScaffold.occupied(loaded.getItems()), "Released occupied positions");
        helper.succeed();
    }

    /** One item entry in the preceding release's (1.20.1) layout, written key by key. */
    private static CompoundTag releasedEntry(int slot, String id, int count) {
        CompoundTag entry = new CompoundTag();
        entry.putInt("Slot", slot);
        entry.putString("id", id);
        entry.putByte("Count", (byte) count);
        return entry;
    }

    /**
     * A block-entity tag in the preceding release's (1.20.1) layout whose inventory holds {@code
     * entries}. It carries no {@code DataVersion}; migration recognizes the item format by its byte
     * {@code Count}.
     */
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
     * {@code saved} in each form a load may meet: as this version writes it, and in the same
     * component format without a {@code DataVersion}, which migration reads as Minecraft 1.21.1's.
     */
    private static List<CompoundTag> savedForms(CompoundTag saved) {
        CompoundTag released = saved.copy();
        released.remove("DataVersion");
        return List.of(saved.copy(), released);
    }

    /**
     * Structure rotation transforms the outer facing of Storage and Singles while leaving their
     * internal slot identities intact. To reproduce in-game: save either block in a structure and
     * place the structure with a clockwise quarter turn; the visible grid turns with the build.
     *
     * @param helper the GameTest helper running this test
     */
    public static void structureRotationTransformsRotatableStackFacing(GameTestHelper helper) {
        StorageStackBlock storageBlock = (StorageStackBlock) CommonRegistry.storageStackBlock();
        SinglesStackBlock singlesBlock = (SinglesStackBlock) CommonRegistry.singlesStackBlock();
        BlockState storageState =
                storageBlock.rotate(storageBlock.defaultBlockState(), Rotation.CLOCKWISE_90);
        BlockState singlesState =
                singlesBlock.rotate(singlesBlock.defaultBlockState(), Rotation.CLOCKWISE_90);

        checkEquals(
                Direction.EAST,
                storageState.getValue(StackBlock.HORIZONTAL_FACING),
                "Rotated Storage facing");
        checkEquals(
                Direction.EAST,
                singlesState.getValue(StackBlock.HORIZONTAL_FACING),
                "Rotated Singles facing");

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
     * Singles and Bar targeting, outlines, and collision follow occupied contents. To reproduce
     * in-game: use /setblock to place an empty Singles or Bar block, then deposit and extract items
     * in different bottom-layer positions. The outline follows the occupied positions; aim through
     * empty space at an occupied cell in another stack behind it to target that stack. Empty blocks
     * have no outline, collision, or camera fog. Mobs avoid both types. Exact shape and path-type
     * assertions require the GameTest.
     *
     * @param helper the GameTest helper running this test
     * @param playerFactory makes this loader's fake player holding the given stack in its main hand
     */
    public static void cachedShapesInvalidateWhenContentsChange(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        SinglesStackBE singles = placeSingles(helper, ORIGIN);
        BarStackBE bar = placeBar(helper, ORIGIN.east(3));
        Item barItem = firstBarItem();

        for (StackBlockEntity be : List.of(singles, bar)) {
            assertBlockShapes(helper, be, Shapes.empty());
            ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
            boolean originalShift = player.isShiftKeyDown();
            player.setShiftKeyDown(false);
            ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
            try {
                var block = (ShapedStackBlock) be.getBlockState().getBlock();
                BlockHitResult hit =
                        new BlockHitResult(
                                Vec3.atCenterOf(be.getBlockPos()),
                                Direction.UP,
                                be.getBlockPos(),
                                false);
                checkEquals(
                        InteractionResult.CONSUME,
                        block.useWithoutItem(
                                be.getBlockState(),
                                helper.getLevel(),
                                be.getBlockPos(),
                                player,
                                hit),
                        "Empty block-use was not consumed");
                check(player.getMainHandItem().isEmpty(), "Empty block extracted an item");
            } finally {
                player.setShiftKeyDown(originalShift);
                ServerGestureState.clear(player.getUUID());
            }
        }
        singles.getItems().insertItem(0, new ItemStack(Items.APPLE));
        bar.getItems().insertItem(0, new ItemStack(barItem));

        check(!singles.getCachedShape().isEmpty(), "Singles shape cache did not reflect insertion");
        check(!bar.getCachedShape().isEmpty(), "Bar shape cache did not reflect insertion");
        assertBlockShapes(helper, singles, singles.getCachedShape());
        assertBlockShapes(helper, bar, bar.getCachedShape());
        singles.getItems().extractItem(0, 1);
        bar.getItems().extractItem(0, 1);
        check(singles.getCachedShape().isEmpty(), "Singles shape cache did not reflect extraction");
        check(bar.getCachedShape().isEmpty(), "Bar shape cache did not reflect extraction");
        assertBlockShapes(helper, singles, Shapes.empty());
        assertBlockShapes(helper, bar, Shapes.empty());
        helper.succeed();
    }

    private static void assertBlockShapes(
            GameTestHelper helper, StackBlockEntity be, VoxelShape occupied) {
        var block = (ShapedStackBlock) be.getBlockState().getBlock();
        BlockState state = be.getBlockState();
        BlockPos pos = be.getBlockPos();
        var level = helper.getLevel();
        var context = CollisionContext.empty();
        check(
                !Shapes.joinIsNotEmpty(
                        occupied, block.getShape(state, level, pos, context), BooleanOp.NOT_SAME),
                "Block targeting differs from occupied shape");
        check(
                !Shapes.joinIsNotEmpty(
                        occupied,
                        block.getCollisionShape(state, level, pos, context),
                        BooleanOp.NOT_SAME),
                "Block collision differs from occupied shape");
        check(
                !Shapes.joinIsNotEmpty(
                        Shapes.block(),
                        block.getInteractionShape(state, level, pos),
                        BooleanOp.NOT_SAME),
                "Interaction shape is not a full block");
        check(
                block.getVisualShape(state, level, pos, context).isEmpty(),
                "Visual shape is not empty");
        for (PathComputationType type : PathComputationType.values()) {
            check(!block.isPathfindable(state, type), "Stack permits pathfinding: " + type);
        }
    }

    private static void copyFacing(
            GameTestHelper helper, StackBlockEntity source, StackBlockEntity target) {
        BlockState targetState =
                target.getBlockState()
                        .setValue(
                                StackBlock.HORIZONTAL_FACING,
                                source.getBlockState().getValue(StackBlock.HORIZONTAL_FACING));
        check(
                helper.getLevel().setBlock(target.getBlockPos(), targetState, Block.UPDATE_ALL),
                "Could not copy stack facing");
    }
}
