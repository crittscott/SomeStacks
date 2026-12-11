package com.github.crittscott.somestacks.gametest;

import com.mojang.authlib.GameProfile;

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
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Function;

import javax.annotation.Nullable;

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
     * slot-addressed call mirrors Forge's {@code IItemHandler}; a stacked insertion is offered to
     * the whole storage.
     *
     * @param blockEntity the placed stack block entity whose storage is wrapped
     * @return the automation view over that block entity's whole-run storage
     * @throws GameTestAssertException when no slotted item storage is registered for it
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
     * The storage {@link ItemStorage#SIDED} finds for {@code blockEntity} from {@code side}, or
     * from no particular side when {@code side} is null; null when none is registered.
     *
     * @param blockEntity the placed block entity to query; it must be in a server level
     * @param side the side the query comes from, or null for no particular side
     * @return the registered storage, or null when none is registered for that query
     */
    // ItemStorage.SIDED takes a null side for a query from no particular side.
    @Nullable
    @SuppressWarnings("NullAway")
    public static Storage<ItemVariant> sidedStorage(
            BlockEntity blockEntity, @Nullable Direction side) {
        return ItemStorage.SIDED.find(
                (ServerLevel)
                        Objects.requireNonNull(
                                blockEntity.getLevel(), "placed block entity's level"),
                blockEntity.getBlockPos(),
                blockEntity.getBlockState(),
                blockEntity,
                side);
    }

    /**
     * The registered whole-run storage for {@code blockEntity}, queried the way an external
     * automation caller would: through {@link ItemStorage#SIDED}, not the block entity directly.
     *
     * @param blockEntity the placed stack block entity to query
     * @return the slotted storage found with no particular side
     * @throws GameTestAssertException when no slotted item storage is registered for it
     */
    public static SlottedStorage<ItemVariant> storage(BlockEntity blockEntity) {
        if (sidedStorage(blockEntity, null) instanceof SlottedStorage<ItemVariant> storage) {
            return storage;
        }
        throw new GameTestAssertException(
                Component.literal("Missing item storage at " + blockEntity.getBlockPos()), 0);
    }

    /**
     * Inserts {@code stack} into {@code slot}, mirroring Forge's {@code
     * IItemHandler.insertItem(slot, stack, simulate)}: returns the remainder left over, and a
     * {@code simulate} transaction is opened and never committed.
     *
     * @param storage the slotted storage to insert into
     * @param slot the zero-based slot index to insert into
     * @param stack the items to insert; it is not modified
     * @param simulate whether to roll back the insertion instead of committing it
     * @return a copy of {@code stack} reduced by the amount inserted; empty when all of it fit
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
     * Extracts up to {@code amount} from {@code slot}, mirroring Forge's {@code
     * IItemHandler.extractItem(slot, amount, simulate)}.
     *
     * @param storage the slotted storage to extract from
     * @param slot the zero-based slot index to extract from
     * @param amount the most items to extract
     * @param simulate whether to roll back the extraction instead of committing it
     * @return the extracted items, of the slot's current resource; empty when nothing was extracted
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
     * Reads one slot of a Transfer API storage as an item stack without changing it.
     *
     * @param storage the slotted storage to read
     * @param slot the zero-based slot index to read
     * @return a new stack of the slot's resource and amount; empty when the slot is empty
     */
    public static ItemStack stackAt(SlottedStorage<ItemVariant> storage, int slot) {
        SingleSlotStorage<ItemVariant> slotStorage = storage.getSlot(slot);
        return slotStorage.getResource().toStack((int) slotStorage.getAmount());
    }

    /**
     * Counts the items of one kind across every slot of a Transfer API storage.
     *
     * @param storage the slotted storage to count in
     * @param item the item to count
     * @return the total count of {@code item} over all slots; zero when none is stored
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
     * @param helper the GameTest helper whose level the players belong to
     * @return a factory that takes the main-hand stack and returns Fabric's shared fake player for
     *     the level, in Survival and holding that stack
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

    /**
     * A factory for checks that observe advancement progress, which Fabric's {@link FakePlayer}
     * does not record. The player is an ordinary unconnected {@link ServerPlayer} with Survival
     * abilities; changing its mode would broadcast through the connection it lacks.
     *
     * @param helper the GameTest helper whose level the players belong to
     * @return a factory that takes the main-hand stack and returns the level's one reused
     *     advancement player, with Survival abilities and holding that stack
     */
    public static Function<ItemStack, ServerPlayer> advancementPlayerFactory(
            GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        return mainHand -> {
            ServerPlayer player =
                    ADVANCEMENT_PLAYERS.computeIfAbsent(
                            level,
                            key ->
                                    new ServerPlayer(
                                            key.getServer(),
                                            key,
                                            ADVANCEMENT_PLAYER_PROFILE,
                                            ClientInformation.createDefault()) {
                                        @Override
                                        public void displayClientMessage(
                                                Component message, boolean actionBar) {
                                            // GameTest players have no network connection.
                                        }
                                    });
            GameType.SURVIVAL.updatePlayerAbilities(player.getAbilities());
            player.setItemInHand(InteractionHand.MAIN_HAND, mainHand);
            return player;
        };
    }

    private static final GameProfile ADVANCEMENT_PLAYER_PROFILE =
            new GameProfile(
                    UUID.nameUUIDFromBytes("somestacks:gametest".getBytes(StandardCharsets.UTF_8)),
                    "[SomeStacksGameTest]");
    private static final Map<ServerLevel, ServerPlayer> ADVANCEMENT_PLAYERS = new WeakHashMap<>();
}
