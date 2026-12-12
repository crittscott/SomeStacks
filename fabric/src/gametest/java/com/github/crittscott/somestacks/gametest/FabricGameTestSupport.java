package com.github.crittscott.somestacks.gametest;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Objects;

import javax.annotation.Nullable;

/**
 * Fabric-native scaffolding for the GameTests: the namespaced template name, Transfer API storage
 * access and the shared scenarios' automation view of it, the small transaction helpers used by
 * adapter-specific tests, the real join and disconnect events, and the hooks through which the
 * {@link GameTestCatalog} tests reach Fabric. Everything loader-neutral lives in {@link
 * GameTestScaffold}.
 */
public final class FabricGameTestSupport {
    /** The hooks through which the {@link GameTestCatalog} tests reach Fabric. */
    static final GameTestCatalog.LoaderHooks HOOKS =
            new GameTestCatalog.LoaderHooks(
                    GameTestCatalog.Loader.FABRIC,
                    // Runs at once: the Fabric config backend has no file watcher.
                    (helper, check) -> check.run(),
                    FabricGameTestSupport::automation,
                    FabricGameTestSupport::exposesItemAccess,
                    FakePlayer::get,
                    null,
                    FabricGameTestSupport::join,
                    FabricGameTestSupport::logout,
                    new GameTestCatalog.ProtectionHooks(
                            ProtectionGameTests::denyBlockUse,
                            ProtectionGameTests::observeRemoval,
                            ProtectionGameTests::vetoPlacement));

    /**
     * The namespaced id of the empty structure template the Fabric-only GameTests name in their
     * {@code @GameTest} annotations.
     */
    public static final String TEMPLATE = "somestacks:somestacks_empty";

    private FabricGameTestSupport() {}

    /**
     * The {@link GameTestScaffold.Automation} view of {@code blockEntity}'s registered Transfer API
     * storage, as a hopper or pipe reaches it; each call runs in its own outer transaction. A
     * slot-addressed call mirrors Forge's {@code IItemHandler}; a stacked insertion is offered to
     * the whole storage.
     *
     * @param blockEntity a stack block entity in a server level
     * @return a view that reads and edits that block entity's storage
     */
    private static GameTestScaffold.Automation automation(BlockEntity blockEntity) {
        SlottedStorage<ItemVariant> storage = storage(blockEntity);
        return new GameTestScaffold.Automation() {
            @Override
            public ItemStack extract(int slot, int amount, boolean simulate) {
                return extractAt(storage, slot, amount, simulate);
            }

            @Override
            public ItemStack insert(int slot, ItemStack stack, boolean simulate) {
                return insertAt(storage, slot, stack, simulate);
            }

            // Offers the whole stack to the whole storage in one committed outer transaction, as a
            // Fabric hopper inserts.
            @Override
            public ItemStack insertStacked(ItemStack stack) {
                long inserted;
                try (Transaction transaction = Transaction.openOuter()) {
                    inserted = storage.insert(ItemVariant.of(stack), stack.getCount(), transaction);
                    transaction.commit();
                }
                return stack.copyWithCount(stack.getCount() - (int) inserted);
            }

            @Override
            public int slots() {
                return storage.getSlotCount();
            }

            @Override
            public ItemStack stackAt(int slot) {
                return FabricGameTestSupport.stackAt(storage, slot);
            }
        };
    }

    /**
     * Counts one item across every slot of a storage.
     *
     * @param storage the storage to read
     * @param item the item to count
     * @return the total number of {@code item} held, 0 when there is none
     */
    public static int count(SlottedStorage<ItemVariant> storage, Item item) {
        int total = 0;
        for (int slot = 0; slot < storage.getSlotCount(); slot++) {
            ItemStack stack = stackAt(storage, slot);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /**
     * Whether {@code blockEntity} has Transfer API item storage registered for {@code side}, as
     * sided automation finds it.
     *
     * @param blockEntity a block entity in a server level
     * @param side the face to query, or null for the sideless query
     * @return true if item storage is registered there
     */
    static boolean exposesItemAccess(BlockEntity blockEntity, @Nullable Direction side) {
        return ItemStorage.SIDED.find(
                        (ServerLevel)
                                Objects.requireNonNull(
                                        blockEntity.getLevel(), "Stack block entity has no level"),
                        blockEntity.getBlockPos(),
                        blockEntity.getBlockState(),
                        blockEntity,
                        side)
                != null;
    }

    /**
     * Extracts up to {@code amount} from {@code slot}, mirroring Forge's {@code
     * IItemHandler.extractItem(slot, amount, simulate)}.
     *
     * @param storage the storage to extract from
     * @param slot the slot index to extract from
     * @param amount the most items to extract
     * @param simulate true to roll the extraction back instead of committing it
     * @return the extracted items, empty when nothing was extracted
     */
    private static ItemStack extractAt(
            SlottedStorage<ItemVariant> storage, int slot, int amount, boolean simulate) {
        SingleSlotStorage<ItemVariant> slotStorage = storage.getSlot(slot);
        ItemVariant resource = slotStorage.getResource();
        long extracted;
        try (Transaction transaction = Transaction.openOuter()) {
            extracted = slotStorage.extract(resource, amount, transaction);
            if (!simulate) {
                transaction.commit();
            }
        }
        return resource.toStack((int) extracted);
    }

    /**
     * Inserts {@code stack} into {@code slot}, mirroring Forge's {@code
     * IItemHandler.insertItem(slot, stack, simulate)}: returns the remainder left over, and a
     * {@code simulate} transaction is opened and never committed.
     *
     * @param storage the storage to insert into
     * @param slot the slot index to insert at
     * @param stack the stack offered; it is not modified
     * @param simulate true to roll the insertion back instead of committing it
     * @return a new stack holding what was not inserted, empty when all of it was accepted
     */
    public static ItemStack insertAt(
            SlottedStorage<ItemVariant> storage, int slot, ItemStack stack, boolean simulate) {
        long inserted;
        try (Transaction transaction = Transaction.openOuter()) {
            inserted =
                    storage.getSlot(slot)
                            .insert(ItemVariant.of(stack), stack.getCount(), transaction);
            if (!simulate) {
                transaction.commit();
            }
        }
        ItemStack remainder = stack.copy();
        remainder.shrink((int) inserted);
        return remainder;
    }

    /**
     * Invokes Fabric's play-join event for {@code player}'s connection, as the server does once a
     * joining player is ready to play, so the mod's own join listener runs.
     *
     * @param player the player who joins
     */
    private static void join(ServerPlayer player) {
        ServerPlayConnectionEvents.JOIN
                .invoker()
                .onPlayReady(
                        player.connection,
                        ServerPlayNetworking.getSender(player),
                        player.level().getServer());
    }

    /**
     * Invokes Fabric's play-disconnect event for {@code player}'s connection, as the server does
     * when a player leaves, so the mod's own disconnect listener runs.
     *
     * @param player the player who leaves
     */
    private static void logout(ServerPlayer player) {
        ServerPlayConnectionEvents.DISCONNECT
                .invoker()
                .onPlayDisconnect(player.connection, player.level().getServer());
    }

    /**
     * Reads one slot without opening a transaction.
     *
     * @param storage the storage to read
     * @param slot the slot index to read
     * @return a new stack of the slot's resource and amount, empty when the slot is empty
     */
    public static ItemStack stackAt(SlottedStorage<ItemVariant> storage, int slot) {
        SingleSlotStorage<ItemVariant> slotStorage = storage.getSlot(slot);
        return slotStorage.getResource().toStack((int) slotStorage.getAmount());
    }

    /**
     * The registered whole-run storage for {@code blockEntity}, queried the way an external
     * automation caller would: through {@link ItemStorage#SIDED}, not the block entity directly.
     *
     * @param blockEntity a block entity in a server level
     * @return the storage registered for it with no side given; the test fails when there is none
     *     or it is not slotted
     */
    @SuppressWarnings("unchecked")
    public static SlottedStorage<ItemVariant> storage(BlockEntity blockEntity) {
        Storage<ItemVariant> storage =
                ItemStorage.SIDED.find(
                        (ServerLevel) blockEntity.getLevel(),
                        blockEntity.getBlockPos(),
                        blockEntity.getBlockState(),
                        blockEntity,
                        null);
        GameTestScaffold.check(
                storage instanceof SlottedStorage,
                "Missing item storage at " + blockEntity.getBlockPos());
        return (SlottedStorage<ItemVariant>)
                Objects.requireNonNull(
                        storage, "Missing item storage at " + blockEntity.getBlockPos());
    }
}
