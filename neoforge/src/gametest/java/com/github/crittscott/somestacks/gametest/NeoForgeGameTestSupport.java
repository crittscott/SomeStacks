package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;

import com.github.crittscott.somestacks.NeoForgeServerConfig;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.server.WorldEdits;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.TriState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.loading.FMLPaths;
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

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

import javax.annotation.Nullable;

/**
 * NeoForge-native scaffolding for the GameTests: the {@link GameTestCatalog.LoaderHooks} the
 * catalog's tests reach NeoForge through, {@code ResourceHandler} capability access through {@code
 * Capabilities.Item.BLOCK} and the shared scenarios' automation view of it, and the event listeners
 * through which a check acts as a protection mod does. Everything loader-neutral lives in {@link
 * GameTestScaffold}.
 */
public final class NeoForgeGameTestSupport {
    private NeoForgeGameTestSupport() {}

    /**
     * The {@link GameTestScaffold.Automation} view of {@code blockEntity}'s item-resource
     * capability, as a hopper or pipe reaches it; each call runs in its own outer transaction,
     * committed unless it simulates.
     *
     * @param blockEntity the stack block entity whose capability to wrap
     * @return an automation view backed by that block entity's capability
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
     * The unsided item-resource capability of {@code blockEntity}, as NeoForge's block capability
     * lookup returns it; a missing capability fails the running test.
     *
     * @param blockEntity the block entity to query, which must be in a server level
     * @return the item-resource handler exposed for that block entity, never null
     */
    public static ResourceHandler<ItemResource> capability(BlockEntity blockEntity) {
        return Objects.requireNonNull(
                handlerOn(blockEntity, null),
                "Missing item-resource capability at " + blockEntity.getBlockPos());
    }

    /**
     * {@link GameTestScaffold#count} for a real NeoForge capability, as {@link #capability}
     * returns.
     *
     * @param handler the capability to read
     * @param item the item to count
     * @return the total count of {@code item} across all of the handler's slots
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
     * Applies {@code denial} to NeoForge's block-click event at {@code pos}, as a claim mod
     * refusing use there does, and checks that the click comes from a neighboring deposit's
     * consultation rather than from gameplay.
     */
    private static Runnable denyAdjacentUse(
            ServerLevel level, BlockPos pos, Consumer<PlayerInteractEvent.RightClickBlock> denial) {
        return onClickAt(
                level,
                pos,
                event -> {
                    check(
                            WorldEdits.isConsultingAdjacent(),
                            "Destination consultation lacks its gesture guard");
                    denial.accept(event);
                });
    }

    /** Denies block use at {@code pos} from a default-priority listener, as a claim mod does. */
    private static Runnable denyBlockUse(ServerLevel level, BlockPos pos) {
        return onClickAt(level, pos, event -> event.setUseBlock(TriState.FALSE));
    }

    // A null side asks NeoForge for the unsided item handler, which the block capability supports;
    // its generic context parameter carries no nullability NullAway can read.
    @Nullable
    @SuppressWarnings("NullAway")
    private static ResourceHandler<ItemResource> handlerOn(
            BlockEntity blockEntity, @Nullable Direction side) {
        return ((ServerLevel)
                        Objects.requireNonNull(
                                blockEntity.getLevel(), "Capability block entity has no level"))
                .getCapability(
                        Capabilities.Item.BLOCK,
                        blockEntity.getBlockPos(),
                        blockEntity.getBlockState(),
                        blockEntity,
                        side);
    }

    /**
     * The hooks through which the catalog's tests reach NeoForge. The fake player is {@code
     * FakePlayerFactory}'s, the same actor {@link
     * com.github.crittscott.somestacks.server.NeoForgeEditAuthority} uses.
     *
     * @return NeoForge's hooks, including the ones only NeoForge has
     */
    public static GameTestCatalog.LoaderHooks hooks() {
        return new GameTestCatalog.LoaderHooks(
                GameTestCatalog.Loader.NEOFORGE,
                NeoForgeGameTestSupport::automation,
                (blockEntity, side) -> handlerOn(blockEntity, side) != null,
                FakePlayerFactory::getMinecraft,
                null,
                player -> NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player)),
                new GameTestCatalog.NeoForgeHooks(
                        NeoForgeGameTestSupport::refusePlacementEvents,
                        () -> reloadTrackedConfig(false),
                        () -> reloadTrackedConfig(true),
                        SomeStacksGameTests::useFirstProbe),
                new GameTestCatalog.ProtectionHooks(
                        List.of(
                                (level, pos) ->
                                        denyAdjacentUse(
                                                level, pos, event -> event.setCanceled(true)),
                                (level, pos) ->
                                        denyAdjacentUse(
                                                level,
                                                pos,
                                                event -> event.setUseBlock(TriState.FALSE)),
                                (level, pos) ->
                                        denyAdjacentUse(
                                                level,
                                                pos,
                                                event -> event.setUseItem(TriState.FALSE))),
                        NeoForgeGameTestSupport::denyBlockUse,
                        (level, pos, onConsult) -> onClickAt(level, pos, event -> onConsult.run()),
                        NeoForgeGameTestSupport::observeRemoval,
                        (level, pos) -> refusePlacementEvents(level, pos, () -> {})),
                FMLPaths.CONFIGDIR.get().resolve(ServerConfig.FILE_NAME));
    }

    /**
     * Hands NeoForge's break event at {@code pos} to {@code observed}, and cancels it unless {@code
     * allowed} accepts the breaking player, as a claim mod deciding removal does.
     */
    private static Runnable observeRemoval(
            ServerLevel level, BlockPos pos, Consumer<Player> observed, Predicate<Player> allowed) {
        Consumer<BreakBlockEvent> listener =
                event -> {
                    // The removal must happen in this test's very live level.
                    @SuppressWarnings("ReferenceEquality")
                    boolean testLevel = event.getLevel() == level;
                    if (testLevel && event.getPos().equals(pos)) {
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
     * @param handler the capability to insert into
     * @param slot the slot index to insert at
     * @param stack the stack to offer; its count is the amount offered and it is not modified
     * @param commit whether to commit the transaction rather than roll it back
     * @return the number of items the handler accepted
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
     * Hands NeoForge's block-click event at {@code pos} to {@code action} from a default-priority
     * listener until the returned action unregisters it.
     */
    private static Runnable onClickAt(
            ServerLevel level, BlockPos pos, Consumer<PlayerInteractEvent.RightClickBlock> action) {
        Consumer<PlayerInteractEvent.RightClickBlock> listener =
                event -> {
                    // The click must come from this test's very live level.
                    @SuppressWarnings("ReferenceEquality")
                    boolean testLevel = event.getLevel() == level;
                    if (testLevel && event.getPos().equals(pos)) {
                        action.accept(event);
                    }
                };
        NeoForge.EVENT_BUS.addListener(listener);
        return () -> NeoForge.EVENT_BUS.unregister(listener);
    }

    /**
     * Cancels NeoForge's place event at {@code pos}, as a claim mod refusing placement does,
     * running {@code onRefusal} for each event it cancels.
     */
    private static Runnable refusePlacementEvents(
            ServerLevel level, BlockPos pos, Runnable onRefusal) {
        Consumer<BlockEvent.EntityPlaceEvent> listener =
                event -> {
                    // The placement must happen in this test's very live level.
                    @SuppressWarnings("ReferenceEquality")
                    boolean testLevel = event.getLevel() == level;
                    if (testLevel && event.getPos().equals(pos)) {
                        onRefusal.run();
                        event.setCanceled(true);
                    }
                };
        NeoForge.EVENT_BUS.addListener(listener);
        return () -> NeoForge.EVENT_BUS.unregister(listener);
    }

    /**
     * Hands the mod's server-config listener NeoForge's reload event for a config NeoForge tracks
     * whose spec is the mod's server spec, or with {@code own} false, one whose spec is not:
     * NeoForge registers its own configs beside the mod's.
     */
    private static void reloadTrackedConfig(boolean own) {
        for (ModConfig.Type type : ModConfig.Type.values()) {
            for (ModConfig candidate : ModConfigs.getConfigSet(type)) {
                // Identity is what the backend's own filter compares.
                @SuppressWarnings("ReferenceEquality")
                boolean ownSpec = candidate.getSpec() == NeoForgeServerConfig.INSTANCE.spec;
                if (ownSpec == own) {
                    NeoForgeServerConfig.INSTANCE.onReloading(
                            new ModConfigEvent.Reloading(candidate));
                    return;
                }
            }
        }
        throw new IllegalStateException(
                "NeoForge tracks no config "
                        + (own ? "with" : "without")
                        + " the mod's server spec");
    }
}
