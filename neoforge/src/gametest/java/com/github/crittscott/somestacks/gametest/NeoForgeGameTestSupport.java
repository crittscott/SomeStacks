package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.NeoForgeServerConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.TriState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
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
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javax.annotation.Nullable;

/**
 * NeoForge-native scaffolding for the GameTests: the {@link GameTestCatalog.LoaderHooks} the shared
 * catalog runs with, built from {@code ResourceHandler} capability access through {@code
 * Capabilities.Item.BLOCK}, the level's fake player, the real login and logout events, the
 * block-use, break, place and neighbor-notification events a protection mod listens to, and the
 * native server config's reload event. Everything loader-neutral lives in {@link GameTestScaffold}.
 */
public final class NeoForgeGameTestSupport {
    private NeoForgeGameTestSupport() {}

    /**
     * The hooks through which the catalog's tests reach NeoForge.
     *
     * @param useFirstProbe the registered item whose use-first hook calls {@link
     *     UseFirstChecks#recordUseFirst}
     * @return the NeoForge loader hooks
     */
    public static GameTestCatalog.LoaderHooks hooks(Item useFirstProbe) {
        NeoForgeServerConfig config = NeoForgeServerConfig.INSTANCE;
        return new GameTestCatalog.LoaderHooks(
                GameTestCatalog.Loader.NEOFORGE,
                NeoForgeGameTestSupport::afterConfigSettles,
                NeoForgeGameTestSupport::automation,
                NeoForgeGameTestSupport::capabilityPresent,
                new GameTestCatalog.ForgeFamilyHooks(
                        config,
                        server -> FMLPaths.CONFIGDIR.get().resolve("somestacks-server.toml"),
                        NeoForgeGameTestSupport::observeNeighbors,
                        NeoForgeGameTestSupport::observePlacement,
                        () ->
                                config.onReloading(
                                        new ModConfigEvent.Reloading(trackedConfig(false))),
                        () -> config.onReloading(new ModConfigEvent.Reloading(trackedConfig(true))),
                        NeoForgeGameTestSupport::probeBlockUse,
                        // The transfer's tentative placement fires the place event inside the
                        // uncommitted transaction, so a simulation reaches it too.
                        true,
                        NeoForgeGameTestSupport::snapshotsIdle,
                        useFirstProbe),
                NeoForgeGameTestSupport::join,
                NeoForgeGameTestSupport::logout,
                new GameTestCatalog.ProtectionHooks(
                        NeoForgeGameTestSupport::denyBlockUse,
                        NeoForgeGameTestSupport::observeRemoval,
                        NeoForgeGameTestSupport::vetoPlacement),
                NeoForgeGameTestSupport::survivalPlayer);
    }

    /**
     * Runs {@code check}, which saves the native config, once a save an earlier batch made has been
     * reported by the file watcher.
     *
     * <p>NeoForge reloads the mod's config values as soon as they are saved, and its file watcher
     * rereads the file on its own thread after a save; a report of one check's save arriving while
     * another check saves in the same tick can put stale file values in place of those just set.
     * GameTests run in batches by test environment, so each such check also names its own
     * environment (data/somestacks_gametest/test_environment) in its test_instance file.
     *
     * @param helper the GameTest helper running the check
     * @param check the check to run
     */
    private static void afterConfigSettles(GameTestHelper helper, Runnable check) {
        helper.runAfterDelay(ConfigurationChecks.FILE_WATCHER_SETTLE_TICKS, check);
    }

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
     * The level's shared fake player, standing in for automation, set to spend items as in
     * Survival. This is the same actor {@link
     * com.github.crittscott.somestacks.server.NeoForgeEditAuthority} uses, and NeoForge still ships
     * {@code FakePlayerFactory}, so there is nothing to reconstruct by hand.
     */
    private static ServerPlayer survivalPlayer(ServerLevel level) {
        ServerPlayer player = FakePlayerFactory.getMinecraft(level);
        // Checks expect Survival spending; the shared fake player keeps whatever mode it last had.
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    /**
     * Posts NeoForge's player-login event for {@code player} on the game bus, as the server does
     * once a joining player is on the player list, so the mod's own login listener runs.
     */
    private static void join(ServerPlayer player) {
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
    }

    /**
     * Posts NeoForge's player-logout event for {@code player} on the game bus, as the server does
     * when a player leaves, so the mod's own logout listener runs.
     */
    private static void logout(ServerPlayer player) {
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
    }

    /**
     * Answers NeoForge's block-use event at {@code pos} as {@code onClick} says, as a claim does.
     */
    private static Runnable probeBlockUse(
            ServerLevel level, BlockPos pos, Supplier<ProtectionChecks.BlockUseRefusal> onClick) {
        Consumer<PlayerInteractEvent.RightClickBlock> listener =
                event -> {
                    if (!level.equals(event.getLevel()) || !event.getPos().equals(pos)) {
                        return;
                    }
                    switch (onClick.get()) {
                        case CANCEL -> event.setCanceled(true);
                        case DENY_BLOCK_USE -> event.setUseBlock(TriState.FALSE);
                        case DENY_ITEM_USE -> event.setUseItem(TriState.FALSE);
                        case NONE -> {}
                    }
                };
        NeoForge.EVENT_BUS.addListener(listener);
        return () -> NeoForge.EVENT_BUS.unregister(listener);
    }

    /** Denies block use at {@code pos} from a default-priority listener, as a claim mod does. */
    private static Runnable denyBlockUse(ServerLevel level, BlockPos pos) {
        return probeBlockUse(level, pos, () -> ProtectionChecks.BlockUseRefusal.DENY_BLOCK_USE);
    }

    /** Counts NeoForge's neighbor-notification events for a change at {@code pos}. */
    private static Runnable observeNeighbors(ServerLevel level, BlockPos pos, Runnable notified) {
        Consumer<BlockEvent.NeighborNotifyEvent> listener =
                event -> {
                    if (level.equals(event.getLevel()) && event.getPos().equals(pos)) {
                        notified.run();
                    }
                };
        NeoForge.EVENT_BUS.addListener(listener);
        return () -> NeoForge.EVENT_BUS.unregister(listener);
    }

    /**
     * Hands each NeoForge place event in {@code level} to {@code listener}, canceling it where the
     * listener answers false.
     */
    private static Runnable observePlacement(
            ServerLevel level, BiPredicate<BlockPos, BlockState> listener) {
        Consumer<BlockEvent.EntityPlaceEvent> observer =
                event -> {
                    if (level.equals(event.getLevel())
                            && !listener.test(
                                    event.getPos().immutable(), event.getPlacedAgainst())) {
                        event.setCanceled(true);
                    }
                };
        NeoForge.EVENT_BUS.addListener(observer);
        return () -> NeoForge.EVENT_BUS.unregister(observer);
    }

    /** Cancels NeoForge's place event at {@code pos}, as a claim mod refusing placement does. */
    private static Runnable vetoPlacement(ServerLevel level, BlockPos pos) {
        return observePlacement(level, (placed, against) -> !placed.equals(pos));
    }

    /**
     * Reports each NeoForge break event at {@code pos} to {@code observed}, canceling it where
     * {@code allowed} refuses the player it is charged to.
     */
    private static Runnable observeRemoval(
            ServerLevel level, BlockPos pos, Consumer<Player> observed, Predicate<Player> allowed) {
        Consumer<BlockEvent.BreakEvent> listener =
                event -> {
                    if (level.equals(event.getLevel()) && event.getPos().equals(pos)) {
                        observed.accept(event.getPlayer());
                        if (!allowed.test(event.getPlayer())) {
                            event.setCanceled(true);
                        }
                    }
                };
        NeoForge.EVENT_BUS.addListener(listener);
        return () -> NeoForge.EVENT_BUS.unregister(listener);
    }

    /** Whether {@code level} has no block snapshot capture under way or left over. */
    private static boolean snapshotsIdle(ServerLevel level) {
        return !level.captureBlockSnapshots
                && !level.restoringBlockSnapshots
                && level.capturedBlockSnapshots.isEmpty();
    }

    /**
     * A config NeoForge tracks whose spec is the mod's server spec, or with {@code own} false, one
     * whose spec is not: NeoForge registers its own configs beside the mod's.
     */
    private static ModConfig trackedConfig(boolean own) {
        for (ModConfig.Type type : ModConfig.Type.values()) {
            for (ModConfig candidate : ModConfigs.getConfigSet(type)) {
                // Identity is what the backend's own filter compares.
                @SuppressWarnings("ReferenceEquality")
                boolean ownSpec = candidate.getSpec() == NeoForgeServerConfig.INSTANCE.spec;
                if (ownSpec == own) return candidate;
            }
        }
        throw new IllegalStateException(
                "NeoForge tracks no config "
                        + (own ? "with" : "without")
                        + " the mod's server spec");
    }
}
