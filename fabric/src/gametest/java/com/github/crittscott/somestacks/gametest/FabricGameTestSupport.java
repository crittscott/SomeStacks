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
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Objects;
import java.util.function.Function;

/**
 * Fabric-native scaffolding for the GameTests: the namespaced template name, Transfer API storage
 * access and the shared scenarios' automation view of it, the small transaction helpers used by
 * adapter-specific tests, and the real join and disconnect events. Everything loader-neutral lives
 * in {@link GameTestScaffold}.
 */
public final class FabricGameTestSupport {
    /** The namespaced name of the empty structure template every Fabric GameTest runs in. */
    public static final String TEMPLATE = "somestacks:somestacks_empty";

    private FabricGameTestSupport() {}

    /**
     * The {@link GameTestScaffold.Automation} view of {@code blockEntity}'s registered Transfer API
     * storage, as a hopper or pipe reaches it; each call runs in its own outer transaction. A
     * slot-addressed call goes to that slot's view; a stacked insertion is offered to the whole
     * storage.
     *
     * @param blockEntity the stack block entity whose registered storage the view wraps
     * @return an automation view that inserts, extracts and reads through the storage's slots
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
     * @param blockEntity the stack block entity to look up; it must be placed in a server level
     * @return the slotted storage found by the sideless lookup; the check fails the test when the
     *     lookup finds no storage or a storage without slots
     */
    @SuppressWarnings("unchecked")
    public static SlottedStorage<ItemVariant> storage(BlockEntity blockEntity) {
        // ItemStorage.SIDED declares its Direction context @Nullable, null being the sideless
        // query; NullAway does not read nullability from the lookup's type argument.
        @SuppressWarnings("NullAway")
        Storage<ItemVariant> storage =
                ItemStorage.SIDED.find(
                        (ServerLevel)
                                Objects.requireNonNull(
                                        blockEntity.getLevel(),
                                        "Storage block entity has no level"),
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

    /**
     * Inserts {@code stack} into {@code slot} in one outer transaction: returns the remainder left
     * over, and a {@code simulate} transaction is opened and never committed.
     *
     * @param storage the storage to insert into
     * @param slot the slot index within {@code storage}
     * @param stack the items to insert; it is not modified
     * @param simulate whether to roll the insertion back instead of committing it
     * @return a copy of {@code stack} reduced by the amount inserted, empty when all of it fit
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
     * @param storage the storage to extract from
     * @param slot the slot index within {@code storage}
     * @param amount the most items to extract
     * @param simulate whether to roll the extraction back instead of committing it
     * @return the items extracted, of the slot's resource; empty when nothing was extracted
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
     * Reads one slot's contents without a transaction.
     *
     * @param storage the storage to read
     * @param slot the slot index within {@code storage}
     * @return a new stack of the slot's resource and amount; empty when the slot is empty
     */
    public static ItemStack stackAt(SlottedStorage<ItemVariant> storage, int slot) {
        SingleSlotStorage<ItemVariant> slotStorage = storage.getSlot(slot);
        return slotStorage.getResource().toStack((int) slotStorage.getAmount());
    }

    /**
     * Totals how many of {@code item} the storage holds across all its slots, whatever their
     * components.
     *
     * @param storage the storage to count
     * @param item the item to count
     * @return the total count of {@code item}; zero when none is stored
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

    /**
     * A fake-player factory that puts the player in Survival and resets the main hand for each
     * shared check.
     *
     * @param helper the GameTest helper whose level supplies the fake player
     * @return a function that takes the main-hand stack and returns the level's Fabric fake player
     *     holding it, in Survival
     */
    public static Function<ItemStack, ServerPlayer> playerFactory(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        return mainHand -> {
            ServerPlayer player = FakePlayer.get(level);
            // Checks expect Survival spending; the shared fake player keeps whatever mode it last
            // had.
            player.setGameMode(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, mainHand);
            return player;
        };
    }
}
