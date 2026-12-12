package com.github.crittscott.somestacks.gametest;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;
import java.util.Objects;

/**
 * Fabric-native scaffolding for the GameTests: the hooks through which the {@link GameTestCatalog}
 * tests reach Fabric (its fake players, disconnect event, and Transfer API lookup), and Transfer
 * API storage access: per-slot insert/extract shims with Forge's {@code IItemHandler} call surface,
 * and the whole-storage insertion a Fabric hopper or pipe makes. Everything loader-neutral lives in
 * {@link GameTestScaffold}.
 */
public final class FabricGameTestSupport {
    /** The structure every Fabric GameTest in this source set runs in, the catalog's. */
    public static final String TEMPLATE = GameTestCatalog.TEMPLATE;

    /** The hooks through which the {@link GameTestCatalog} tests reach Fabric. */
    static final GameTestCatalog.LoaderHooks HOOKS =
            new GameTestCatalog.LoaderHooks(
                    FabricGameTestSupport::automation,
                    (blockEntity, side) ->
                            ItemStorage.SIDED.find(
                                            (ServerLevel) blockEntity.getLevel(),
                                            blockEntity.getBlockPos(),
                                            blockEntity.getBlockState(),
                                            blockEntity,
                                            side)
                                    != null,
                    FakePlayer::get,
                    FabricGameTestSupport::messagePlayer,
                    FabricGameTestSupport::logout,
                    ProtectionGameTests::withBlockUseVeto,
                    ProtectionGameTests::withRemovalVeto,
                    null);

    private FabricGameTestSupport() {}

    /**
     * The {@link GameTestScaffold.Automation} view of {@code blockEntity}'s registered Transfer API
     * storage, as a hopper or pipe reaches it; each call runs in its own outer transaction.
     *
     * @param blockEntity a placed stack block entity whose storage is looked up through {@link
     *     ItemStorage#SIDED}
     * @return the automation view over that block's storage
     */
    public static GameTestScaffold.Automation automation(BlockEntity blockEntity) {
        SlottedStorage<ItemVariant> storage = capability(blockEntity);
        return new GameTestScaffold.Automation() {
            @Override
            public ItemStack extract(int slot, int amount, boolean simulate) {
                return extractAt(storage, slot, amount, simulate);
            }

            @Override
            public ItemStack insert(int slot, ItemStack stack, boolean simulate) {
                return insertAt(storage, slot, stack, simulate);
            }

            @Override
            public ItemStack insertStacked(ItemStack stack, boolean simulate) {
                return insertWhole(storage, stack, simulate);
            }

            @Override
            public int slotLimit(int slot) {
                return FabricGameTestSupport.slotLimit(storage, slot);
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
     * Invokes Fabric's play-disconnect event for {@code player}'s connection, as the server does
     * when a player leaves, so the mod's own disconnect listener runs.
     *
     * @param player the player whose disconnect is reported
     */
    public static void logout(ServerPlayer player) {
        ServerPlayConnectionEvents.DISCONNECT
                .invoker()
                .onPlayDisconnect(player.connection, player.serverLevel().getServer());
    }

    /**
     * A Fabric fake player in {@code level} that adds each hotbar and chat message the mod shows it
     * to {@code messages}.
     *
     * @param level the level the player belongs to
     * @param messages the list each message is added to
     * @return a new fake player with {@link GameTestCatalog#MESSAGE_PROFILE}
     */
    static ServerPlayer messagePlayer(ServerLevel level, List<Component> messages) {
        return new FakePlayer(level, GameTestCatalog.MESSAGE_PROFILE) {
            @Override
            public void displayClientMessage(Component message, boolean overlay) {
                messages.add(message);
            }
        };
    }

    /**
     * The registered whole-run storage for {@code blockEntity}, queried the way an external
     * automation caller would: through {@link ItemStorage#SIDED}, not the block entity directly.
     * Fails the test when no storage is registered there or it is not slotted.
     *
     * @param blockEntity a placed block entity in a server level
     * @return the slotted storage registered at that block
     */
    @SuppressWarnings("unchecked")
    public static SlottedStorage<ItemVariant> capability(BlockEntity blockEntity) {
        Storage<ItemVariant> storage =
                Objects.requireNonNull(
                        ItemStorage.SIDED.find(
                                (ServerLevel) blockEntity.getLevel(),
                                blockEntity.getBlockPos(),
                                blockEntity.getBlockState(),
                                blockEntity,
                                null),
                        "Missing item storage at " + blockEntity.getBlockPos());
        GameTestScaffold.check(
                storage instanceof SlottedStorage,
                "Item storage at " + blockEntity.getBlockPos() + " is not slotted");
        return (SlottedStorage<ItemVariant>) storage;
    }

    /**
     * Inserts {@code stack} into {@code slot}, mirroring Forge's {@code
     * IItemHandler.insertItem(slot, stack, simulate)}: returns the remainder left over, and a
     * {@code simulate} transaction is opened and never committed.
     *
     * @param storage the slotted storage to insert into
     * @param slot the slot index within {@code storage}
     * @param stack the stack to insert; it is not modified
     * @param simulate whether to roll the insertion back instead of committing it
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
     * Inserts {@code stack} into the whole storage in one outer transaction, as a Fabric hopper or
     * pipe does through {@code StorageUtil.move}, committing unless {@code simulate}. Returns the
     * remainder left over.
     *
     * @param storage the storage to insert into
     * @param stack the stack to insert; it is not modified
     * @param simulate whether to roll the insertion back instead of committing it
     * @return a copy of {@code stack} reduced by the amount inserted, empty if all of it fit
     */
    public static ItemStack insertWhole(
            SlottedStorage<ItemVariant> storage, ItemStack stack, boolean simulate) {
        long inserted;
        try (Transaction transaction = Transaction.openOuter()) {
            inserted = storage.insert(ItemVariant.of(stack), stack.getCount(), transaction);
            if (!simulate) {
                transaction.commit();
            }
        }
        ItemStack remainder = stack.copy();
        remainder.shrink((int) inserted);
        return remainder;
    }

    /**
     * Extracts up to {@code amount} from {@code slot}, mirroring Forge's {@code
     * IItemHandler.extractItem(slot, amount, simulate)}.
     *
     * @param storage the slotted storage to extract from
     * @param slot the slot index within {@code storage}
     * @param amount the most items to extract
     * @param simulate whether to roll the extraction back instead of committing it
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
     * Reads a slot's current contents as a stack.
     *
     * @param storage the slotted storage to read
     * @param slot the slot index within {@code storage}
     * @return a new stack of the slot's resource and amount, empty if the slot is empty
     */
    public static ItemStack stackAt(SlottedStorage<ItemVariant> storage, int slot) {
        SingleSlotStorage<ItemVariant> slotStorage = storage.getSlot(slot);
        return slotStorage.getResource().toStack((int) slotStorage.getAmount());
    }

    /**
     * Reads a slot's capacity for its current resource.
     *
     * @param storage the slotted storage to read
     * @param slot the slot index within {@code storage}
     * @return the slot's capacity, in items
     */
    public static int slotLimit(SlottedStorage<ItemVariant> storage, int slot) {
        return (int) storage.getSlot(slot).getCapacity();
    }

    /**
     * Totals the items of one kind across every slot of a storage.
     *
     * @param storage the slotted storage to read
     * @param item the item to count
     * @return the summed count of {@code item} in all slots, 0 if there is none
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
}
