package com.github.crittscott.somestacks.gametest;

import com.mojang.authlib.GameProfile;

import net.minecraft.core.Direction;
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
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Function;

import javax.annotation.Nullable;

/**
 * NeoForge-native scaffolding for the GameTests: {@code ResourceHandler} capability access through
 * {@code Capabilities.Item.BLOCK} and the shared scenarios' automation view of it, the level's fake
 * player, and the real login and logout events. Everything loader-neutral lives in {@link
 * GameTestScaffold}.
 */
public final class NeoForgeGameTestSupport {
    private NeoForgeGameTestSupport() {}

    /**
     * The {@link GameTestScaffold.Automation} view of {@code blockEntity}'s item-resource
     * capability, as a hopper or pipe reaches it; each call runs in its own outer transaction,
     * committed unless it simulates.
     *
     * @param blockEntity the stack block entity whose capability is wrapped; it must be in a level
     *     and expose the item-resource capability
     * @return an automation view that extracts, inserts, and reads slots through that capability
     */
    public static GameTestScaffold.Automation automation(BlockEntity blockEntity) {
        ResourceHandler<ItemResource> handler = capability(blockEntity);
        return new GameTestScaffold.Automation() {
            @Override
            public ItemStack extract(int slot, int amount, boolean simulate) {
                ItemResource resource = handler.getResource(slot);
                if (resource.isEmpty()) return ItemStack.EMPTY;
                try (Transaction transaction = Transaction.open(null)) {
                    int extracted = handler.extract(slot, resource, amount, transaction);
                    if (!simulate) transaction.commit();
                    return resource.toStack(extracted);
                }
            }

            @Override
            public ItemStack insert(int slot, ItemStack stack, boolean simulate) {
                if (stack.isEmpty()) return ItemStack.EMPTY;
                try (Transaction transaction = Transaction.open(null)) {
                    int accepted =
                            handler.insert(
                                    slot, ItemResource.of(stack), stack.getCount(), transaction);
                    if (!simulate) transaction.commit();
                    return stack.copyWithCount(stack.getCount() - accepted);
                }
            }

            @Override
            public int slots() {
                return handler.size();
            }

            @Override
            public ItemStack stackAt(int slot) {
                return handler.getResource(slot).toStack(handler.getAmountAsInt(slot));
            }
        };
    }

    /**
     * The sideless item-resource capability of {@code blockEntity}, failing the test if it is
     * missing.
     *
     * @param blockEntity the block entity to query; it must be in a level
     * @return the unsided item handler; never null
     * @throws NullPointerException if the block entity exposes no item-resource capability
     */
    public static ResourceHandler<ItemResource> capability(BlockEntity blockEntity) {
        return Objects.requireNonNull(
                handlerOn(blockEntity, null),
                "Missing item-resource capability at " + blockEntity.getBlockPos());
    }

    /**
     * Whether the whole-run item handler is exposed on {@code side}; {@code null} is the sideless
     * query.
     *
     * @param blockEntity the block entity to query; it must be in a level
     * @param side the face to query, or {@code null} for the sideless query
     * @return true if the capability is present on that side
     */
    public static boolean capabilityPresent(BlockEntity blockEntity, @Nullable Direction side) {
        return handlerOn(blockEntity, side) != null;
    }

    // A null side asks NeoForge for the unsided item handler, which the block capability supports;
    // its generic context parameter carries no nullability NullAway can read.
    @Nullable
    @SuppressWarnings("NullAway")
    private static ResourceHandler<ItemResource> handlerOn(
            BlockEntity blockEntity, @Nullable Direction side) {
        return Objects.requireNonNull(
                        (ServerLevel) blockEntity.getLevel(),
                        "Fixture block entity is not in a level")
                .getCapability(
                        Capabilities.Item.BLOCK,
                        blockEntity.getBlockPos(),
                        blockEntity.getBlockState(),
                        blockEntity,
                        side);
    }

    /**
     * {@link GameTestScaffold#count} for a real NeoForge capability, as {@link #capability}
     * returns.
     *
     * @param handler the capability to read
     * @param item the item to count
     * @return the total number of {@code item} across every slot, or 0 if none is held
     */
    public static int count(ResourceHandler<ItemResource> handler, Item item) {
        int total = 0;
        for (int slot = 0; slot < handler.size(); slot++) {
            ItemStack stack = handler.getResource(slot).toStack(handler.getAmountAsInt(slot));
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /**
     * Offers through the native transaction API; an uncommitted offer is rolled back on close.
     *
     * @param handler the capability to insert into
     * @param slot the slot index to insert at
     * @param stack the items offered; not modified
     * @param commit true to commit the insertion, false to roll it back
     * @return how many items the handler accepted, whether or not they were committed
     */
    public static int offer(
            ResourceHandler<ItemResource> handler, int slot, ItemStack stack, boolean commit) {
        try (Transaction transaction = Transaction.open(null)) {
            int accepted =
                    handler.insert(slot, ItemResource.of(stack), stack.getCount(), transaction);
            if (commit) transaction.commit();
            return accepted;
        }
    }

    /**
     * The level's shared fake player, standing in for automation. This is the same actor {@link
     * com.github.crittscott.somestacks.server.NeoForgeEditAuthority} uses, and NeoForge still ships
     * {@code FakePlayerFactory}, so there is nothing to reconstruct by hand.
     *
     * @param level the level whose fake player is wanted
     * @return that level's shared fake player
     */
    public static ServerPlayer fakePlayer(ServerLevel level) {
        return FakePlayerFactory.getMinecraft(level);
    }

    /**
     * Posts NeoForge's player-login event for {@code player} on the game bus, as the server does
     * once a joining player is on the player list, so the mod's own login listener runs.
     *
     * @param player the player who joins
     */
    public static void join(ServerPlayer player) {
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
    }

    /**
     * Posts NeoForge's player-logout event for {@code player} on the game bus, as the server does
     * when a player leaves, so the mod's own logout listener runs.
     *
     * @param player the player who leaves
     */
    public static void logout(ServerPlayer player) {
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
    }

    /**
     * A fake-player factory that puts the player in Survival and resets the main hand for each
     * shared check.
     *
     * @param helper the GameTest helper whose level supplies the fake player
     * @return a factory that returns the level's fake player holding the given main-hand stack
     */
    public static Function<ItemStack, ServerPlayer> playerFactory(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        return mainHand -> {
            ServerPlayer player = fakePlayer(level);
            // Checks expect Survival spending; the shared fake player keeps whatever mode it last
            // had.
            player.setGameMode(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, mainHand);
            return player;
        };
    }

    /**
     * A factory for checks that observe advancement progress, which NeoForge's fake player does not
     * record. The player is an ordinary unconnected {@link ServerPlayer} with Survival abilities;
     * changing its mode would broadcast through the connection it lacks.
     *
     * @param helper the GameTest helper whose level owns the player
     * @return a factory that returns the level's advancement-recording player, created once per
     *     level, holding the given main-hand stack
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
