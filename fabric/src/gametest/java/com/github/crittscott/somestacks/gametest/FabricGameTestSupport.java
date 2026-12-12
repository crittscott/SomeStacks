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
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Objects;

import javax.annotation.Nullable;

/**
 * Fabric-native scaffolding for the GameTests: the {@link GameTestCatalog.LoaderHooks} the
 * catalog's tests run with, Transfer API storage access and the shared scenarios' automation view
 * of it, the small transaction helpers used by adapter-specific tests, and the real join and
 * disconnect events. Everything loader-neutral lives in {@link GameTestScaffold}.
 */
public final class FabricGameTestSupport {
    /** What the catalog's tests, and Fabric's own, reach through Fabric. */
    static final GameTestCatalog.LoaderHooks HOOKS =
            new GameTestCatalog.LoaderHooks(
                    GameTestCatalog.Loader.FABRIC,
                    // Fabric's TOML policy file is reread only when the mod reloads it, so a save
                    // has nothing to wait for.
                    (helper, check) -> check.run(),
                    FabricGameTestSupport::automation,
                    (blockEntity, side) -> find(blockEntity, side) != null,
                    FakePlayer::get,
                    FabricGameTestSupport::join,
                    FabricGameTestSupport::logout,
                    new GameTestCatalog.ProtectionHooks(
                            ProtectionGameTests::denyBlockUse,
                            ProtectionGameTests::observeRemoval,
                            ProtectionGameTests::vetoPlacement));

    private FabricGameTestSupport() {}

    /**
     * The {@link GameTestScaffold.Automation} view of {@code blockEntity}'s registered Transfer API
     * storage, as a hopper or pipe reaches it; each call runs in its own outer transaction. A
     * slot-addressed call goes to that slot's view; a stacked insertion is offered to the whole
     * storage.
     *
     * @param blockEntity the stack block entity to reach
     * @return the automation view of its storage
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
     * The test fails when none is registered.
     *
     * @param blockEntity the stack block entity to look up
     * @return the slotted storage registered for it
     */
    public static SlottedStorage<ItemVariant> storage(BlockEntity blockEntity) {
        if (find(blockEntity, null) instanceof SlottedStorage<ItemVariant> slotted) {
            return slotted;
        }
        throw new GameTestAssertException(
                Component.literal("Missing item storage at " + blockEntity.getBlockPos()), 0);
    }

    // Fabric's sided item lookup takes a null side as the unsided query.
    @Nullable
    @SuppressWarnings("NullAway")
    private static Storage<ItemVariant> find(BlockEntity blockEntity, @Nullable Direction side) {
        return ItemStorage.SIDED.find(
                (ServerLevel)
                        Objects.requireNonNull(
                                blockEntity.getLevel(),
                                "Fixture block entity is in the test level"),
                blockEntity.getBlockPos(),
                blockEntity.getBlockState(),
                blockEntity,
                side);
    }

    /**
     * Inserts {@code stack} into {@code slot} in one outer transaction: returns the remainder left
     * over, and a {@code simulate} transaction is opened and never committed.
     *
     * @param storage the slotted storage to insert into
     * @param slot the slot to insert into
     * @param stack the items offered; not changed
     * @param simulate true to roll the insertion back
     * @return what the slot did not take, empty when it took everything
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
     * @param slot the slot to extract from
     * @param amount the most items to extract
     * @param simulate true to roll the extraction back
     * @return the items extracted, empty when none were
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
     * Reads the contents of one slot as a stack.
     *
     * @param storage the slotted storage to read
     * @param slot the slot to read
     * @return the slot's contents, empty when it holds nothing
     */
    public static ItemStack stackAt(SlottedStorage<ItemVariant> storage, int slot) {
        SingleSlotStorage<ItemVariant> slotStorage = storage.getSlot(slot);
        return slotStorage.getResource().toStack((int) slotStorage.getAmount());
    }

    /**
     * Counts the items of {@code item} across every slot of {@code storage}.
     *
     * @param storage the slotted storage to read
     * @param item the item to count
     * @return the total count, zero when no slot holds the item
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
