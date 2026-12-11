package com.github.crittscott.somestacks.gametest;

import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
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

import java.util.Objects;
import java.util.function.Function;

import javax.annotation.Nullable;

/**
 * NeoForge-native scaffolding for the GameTests: {@code ResourceHandler} capability access through
 * {@code Capabilities.Item.BLOCK} and the shared scenarios' automation view of it, the level's fake
 * player, and the real logout event. Everything loader-neutral lives in {@link GameTestScaffold}.
 */
public final class NeoForgeGameTestSupport {
    private NeoForgeGameTestSupport() {}

    /**
     * The {@link GameTestScaffold.Automation} view of {@code blockEntity}'s item-resource
     * capability, as a hopper or pipe reaches it; each call runs in its own outer transaction,
     * committed unless it simulates.
     *
     * @param blockEntity the stack block entity to reach
     * @return automation access through the block entity's sideless capability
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
     * The block entity's sideless item-resource capability, failing the test when it is missing.
     *
     * @param blockEntity the stack block entity to query
     * @return the whole-run item handler
     */
    public static ResourceHandler<ItemResource> capability(BlockEntity blockEntity) {
        ResourceHandler<ItemResource> handler = handlerOn(blockEntity, null);
        String missing = "Missing item-resource capability at " + blockEntity.getBlockPos();
        GameTestScaffold.check(handler != null, missing);
        return Objects.requireNonNull(handler, missing);
    }

    /**
     * Whether the whole-run item handler is exposed on {@code side}; {@code null} is the sideless
     * query.
     *
     * @param blockEntity the stack block entity to query
     * @param side the queried side, or null for the sideless query
     * @return whether the capability is present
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
        return ((ServerLevel)
                        Objects.requireNonNull(
                                blockEntity.getLevel(), "Placed block entity has no level"))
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
     * @param handler the item handler to count
     * @param item the item to count
     * @return the total amount of {@code item} across the handler's slots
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
     * @param handler the item handler to insert into
     * @param slot the slot to insert into
     * @param stack the items offered; not changed
     * @param commit whether to commit the transaction
     * @return how many items the handler accepted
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
     * NeoForge's shared Minecraft fake player for the level, which checks use as their test player.
     * NeoForge ships {@code FakePlayerFactory}, so there is nothing to reconstruct by hand. It is
     * not the automation actor {@link
     * com.github.crittscott.somestacks.server.NeoForgeEditAuthority} uses, which has its own
     * profile.
     *
     * @param level the level the fake player belongs to
     * @return NeoForge's shared fake player for that level
     */
    public static ServerPlayer fakePlayer(ServerLevel level) {
        return FakePlayerFactory.getMinecraft(level);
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
     * @param helper the GameTest helper running the check
     * @return a factory that returns the Survival fake player holding the given main-hand stack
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
}
