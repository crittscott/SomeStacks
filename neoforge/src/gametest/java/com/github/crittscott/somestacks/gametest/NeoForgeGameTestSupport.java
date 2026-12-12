package com.github.crittscott.somestacks.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.TriState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

import javax.annotation.Nullable;

/**
 * NeoForge-native scaffolding for the GameTests: {@code ResourceHandler} capability access through
 * {@code Capabilities.Item.BLOCK} and the shared scenarios' automation view of it, the level's fake
 * player, the real logout event, and listeners on NeoForge's click, place and break events that act
 * as a claim mod does. {@link #HOOKS} hands these to the {@link GameTestCatalog} tests. Everything
 * loader-neutral lives in {@link GameTestScaffold}.
 */
public final class NeoForgeGameTestSupport {
    /** NeoForge's hooks for the catalog tests and for this loader's own tests. */
    public static final GameTestCatalog.LoaderHooks HOOKS =
            new GameTestCatalog.LoaderHooks(
                    NeoForgeGameTestSupport::automation,
                    NeoForgeGameTestSupport::denyBlockUse,
                    NeoForgeGameTestSupport::fakePlayer,
                    NeoForgeGameTestSupport::capabilityPresent,
                    NeoForgeGameTestSupport::logout,
                    NeoForgeGameTestSupport::observeRemoval,
                    NeoForgeGameTestSupport::vetoPlacement);

    private NeoForgeGameTestSupport() {}

    /**
     * The {@link GameTestScaffold.Automation} view of {@code blockEntity}'s item-resource
     * capability, as a hopper or pipe reaches it; each call runs in its own outer transaction,
     * committed unless it simulates.
     *
     * @param blockEntity a placed stack block entity whose capability the view reaches
     * @return an automation view backed by the block's sideless item-resource capability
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
     * The sideless item-resource capability NeoForge exposes on {@code blockEntity}, failing the
     * test when it is absent.
     *
     * @param blockEntity a placed block entity in a server level
     * @return the block's item-resource handler, never {@code null}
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
     * @param blockEntity a placed block entity in a server level
     * @param side the face to query, or {@code null} for the sideless query
     * @return {@code true} if NeoForge returns an item-resource handler for that side
     */
    public static boolean capabilityPresent(BlockEntity blockEntity, @Nullable Direction side) {
        return handlerOn(blockEntity, side) != null;
    }

    /**
     * {@link GameTestScaffold#count} for a real NeoForge capability, as {@link #capability}
     * returns.
     *
     * @param handler the item-resource handler to read
     * @param item the item to count
     * @return the total count of {@code item} across every slot of {@code handler}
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
     * Denies block use at {@code pos} from a default-priority right-click listener, as a claim mod
     * does.
     *
     * @param level the level the denial covers
     * @param pos the position whose block use is denied
     * @return an action that unregisters the listener
     */
    static Runnable denyBlockUse(ServerLevel level, BlockPos pos) {
        Consumer<PlayerInteractEvent.RightClickBlock> listener =
                event -> {
                    // The denial covers the one live level it was installed for, not an equal one.
                    @SuppressWarnings("ReferenceEquality")
                    boolean deniedLevel = event.getLevel() == level;
                    if (deniedLevel && event.getPos().equals(pos)) {
                        event.setUseBlock(TriState.FALSE);
                    }
                };
        NeoForge.EVENT_BUS.addListener(listener);
        return () -> NeoForge.EVENT_BUS.unregister(listener);
    }

    /**
     * The level's shared fake player, standing in for automation. This is the same actor {@link
     * com.github.crittscott.somestacks.server.NeoForgeEditAuthority} uses, and NeoForge still ships
     * {@code FakePlayerFactory}, so there is nothing to reconstruct by hand.
     *
     * @param level the server level the fake player belongs to
     * @return NeoForge's shared Minecraft fake player for {@code level}
     */
    public static ServerPlayer fakePlayer(ServerLevel level) {
        return FakePlayerFactory.getMinecraft(level);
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
     * Posts NeoForge's player-logout event for {@code player} on the game bus, as the server does
     * when a player leaves, so the mod's own logout listener runs.
     *
     * @param player the player who leaves
     */
    public static void logout(ServerPlayer player) {
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
    }

    /**
     * Observes NeoForge's break event at {@code pos}, as a claim or logging mod does, and cancels
     * it for an actor {@code allowed} refuses.
     *
     * @param level the level to listen in
     * @param pos the position whose removal is observed
     * @param observed receives the player each break event names
     * @param allowed whether that player may remove the block
     * @return an action that unregisters the listener
     */
    static Runnable observeRemoval(
            ServerLevel level, BlockPos pos, Consumer<Player> observed, Predicate<Player> allowed) {
        Consumer<BreakBlockEvent> listener =
                event -> {
                    // The listener matches the fixture's own live level, not an equal one.
                    @SuppressWarnings("ReferenceEquality")
                    boolean observedLevel = event.getLevel() == level;
                    if (observedLevel && event.getPos().equals(pos)) {
                        observed.accept(event.getPlayer());
                        if (!allowed.test(event.getPlayer())) {
                            event.setCanceled(true);
                        }
                    }
                };
        NeoForge.EVENT_BUS.addListener(listener);
        return () -> NeoForge.EVENT_BUS.unregister(listener);
    }

    /**
     * Offers through the native transaction API; an uncommitted offer is rolled back on close.
     *
     * @param handler the item-resource handler to insert into
     * @param slot the slot index to insert at
     * @param stack the stack offered; its full count is offered and the stack is not changed
     * @param commit whether to commit the transaction rather than roll it back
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
     * Cancels NeoForge's place event at {@code pos}, as a claim mod refusing placement does.
     *
     * @param level the level the veto covers
     * @param pos the position whose placement is refused
     * @return an action that unregisters the listener
     */
    static Runnable vetoPlacement(ServerLevel level, BlockPos pos) {
        Consumer<BlockEvent.EntityPlaceEvent> listener =
                event -> {
                    // The veto covers the one live level it was installed for, not an equal one.
                    @SuppressWarnings("ReferenceEquality")
                    boolean vetoedLevel = event.getLevel() == level;
                    if (vetoedLevel && event.getPos().equals(pos)) {
                        event.setCanceled(true);
                    }
                };
        NeoForge.EVENT_BUS.addListener(listener);
        return () -> NeoForge.EVENT_BUS.unregister(listener);
    }
}
