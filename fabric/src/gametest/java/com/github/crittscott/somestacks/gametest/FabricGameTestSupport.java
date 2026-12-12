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
 * Fabric-native scaffolding for the GameTests: the hooks the shared catalog runs through, Transfer
 * API storage access and the shared scenarios' automation view of it, the small transaction helpers
 * used by adapter-specific tests, and the real join and disconnect events. Everything
 * loader-neutral lives in {@link GameTestScaffold}.
 */
public final class FabricGameTestSupport {
    /** The Fabric implementations the shared GameTest catalog runs its checks through. */
    public static final GameTestCatalog.LoaderHooks HOOKS =
            new GameTestCatalog.LoaderHooks(
                    FabricGameTestSupport::automation,
                    ProtectionGameTests::denyBlockUse,
                    FakePlayer::get,
                    FabricGameTestSupport::itemAccess,
                    FabricGameTestSupport::logout,
                    ProtectionGameTests::observeRemoval,
                    ProtectionGameTests::vetoPlacement);

    private FabricGameTestSupport() {}

    /**
     * The {@link GameTestScaffold.Automation} view of {@code blockEntity}'s registered Transfer API
     * storage, as a hopper or pipe reaches it; each call runs in its own outer transaction. A
     * slot-addressed call goes to that slot's view; a stacked insertion is offered to the whole
     * storage.
     *
     * @param blockEntity the placed stack block entity whose storage the view wraps
     * @return the automation view; it looks the storage up once, failing the test if none exists
     */
    public static GameTestScaffold.Automation automation(BlockEntity blockEntity) {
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
     * The registered whole-run storage for {@code blockEntity}, queried the way an external
     * automation caller would: through {@link ItemStorage#SIDED}, not the block entity directly.
     *
     * @param blockEntity the placed stack block entity to query, which must be in a server level
     * @return the slotted storage registered for the block entity's position; the test fails if
     *     none is registered or it is not slotted
     */
    @SuppressWarnings("unchecked")
    public static SlottedStorage<ItemVariant> storage(BlockEntity blockEntity) {
        ServerLevel level =
                (ServerLevel)
                        Objects.requireNonNull(
                                blockEntity.getLevel(), "Placed block entity has no level");
        // ItemStorage.SIDED declares its Direction context nullable; null is the sideless query.
        @SuppressWarnings("NullAway")
        Storage<ItemVariant> storage =
                ItemStorage.SIDED.find(
                        level,
                        blockEntity.getBlockPos(),
                        blockEntity.getBlockState(),
                        blockEntity,
                        null);
        String missing = "Missing item storage at " + blockEntity.getBlockPos();
        GameTestScaffold.check(storage instanceof SlottedStorage, missing);
        return (SlottedStorage<ItemVariant>) Objects.requireNonNull(storage, missing);
    }

    /**
     * Inserts {@code stack} into {@code slot} in one outer transaction: returns the remainder left
     * over, and a {@code simulate} transaction is opened and never committed.
     *
     * @param storage the slotted storage to insert into
     * @param slot the index of the slot to insert into
     * @param stack the stack to insert; it is not modified
     * @param simulate whether to abandon the transaction instead of committing it
     * @return a copy of {@code stack} reduced by the amount inserted, empty if all of it fit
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
     * Extracts up to {@code amount} from {@code slot} in one outer transaction, committed unless
     * {@code simulate}.
     *
     * @param storage the slotted storage to extract from
     * @param slot the index of the slot to extract from
     * @param amount the most items to extract
     * @param simulate whether to abandon the transaction instead of committing it
     * @return the extracted items as a stack of the slot's resource, empty if nothing was extracted
     */
    public static ItemStack extractAt(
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
     * Reads one slot of a Transfer API storage as an item stack, without a transaction.
     *
     * @param storage the slotted storage to read
     * @param slot the index of the slot to read
     * @return a new stack of the slot's resource and amount, empty if the slot is empty
     */
    public static ItemStack stackAt(SlottedStorage<ItemVariant> storage, int slot) {
        SingleSlotStorage<ItemVariant> slotStorage = storage.getSlot(slot);
        return slotStorage.getResource().toStack((int) slotStorage.getAmount());
    }

    /**
     * Totals how many of {@code item} the storage holds across all of its slots.
     *
     * @param storage the slotted storage to count
     * @param item the item to count
     * @return the summed count of stacks of {@code item}, zero if there are none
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
     * Whether Fabric's sided item lookup finds a storage for {@code blockEntity} from {@code side},
     * queried the way an external automation caller would.
     *
     * @param blockEntity the placed stack block entity to query, which must be in a server level
     * @param side the side to query from, or {@code null} for the sideless query
     * @return whether {@link ItemStorage#SIDED} finds a storage
     */
    static boolean itemAccess(BlockEntity blockEntity, @Nullable Direction side) {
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
        return found != null;
    }

    /**
     * Invokes Fabric's play-join event for {@code player}'s connection, as the server does once a
     * joining player is ready to play, so the mod's own join listener runs.
     *
     * @param player the player who joins
     */
    public static void join(ServerPlayer player) {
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
    public static void logout(ServerPlayer player) {
        ServerPlayConnectionEvents.DISCONNECT
                .invoker()
                .onPlayDisconnect(player.connection, player.level().getServer());
    }
}
