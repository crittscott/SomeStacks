package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.NeoForgeServerConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.TriState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.Event;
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
import net.neoforged.neoforge.items.IItemHandler;

import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javax.annotation.Nullable;

/**
 * NeoForge-native scaffolding for the GameTests: {@code IItemHandler} capability access through
 * {@code Capabilities.ItemHandler.BLOCK} and the shared scenarios' automation view of it, the
 * level's fake player, the real login and logout events, the listeners on NeoForge's block events
 * through which the shared scenarios act as a claim mod, and the reload events of NeoForge's config
 * tracking. Everything loader-neutral lives in {@link GameTestScaffold}.
 */
public final class NeoForgeGameTestSupport {
    /** The hooks through which the {@link GameTestCatalog} tests reach NeoForge. */
    static final GameTestCatalog.LoaderHooks HOOKS =
            new GameTestCatalog.LoaderHooks(
                    GameTestCatalog.Loader.NEOFORGE,
                    (helper, check) ->
                            helper.runAfterDelay(
                                    ConfigurationChecks.FILE_WATCHER_SETTLE_TICKS, check),
                    NeoForgeGameTestSupport::automation,
                    NeoForgeGameTestSupport::exposesItemAccess,
                    NeoForgeGameTestSupport::fakePlayer,
                    new GameTestCatalog.ForgeFamilyHooks(
                            NeoForgeServerConfig.INSTANCE,
                            server -> FMLPaths.CONFIGDIR.get().resolve("somestacks-server.toml"),
                            NeoForgeGameTestSupport::observeNeighbors,
                            NeoForgeGameTestSupport::observePlacement,
                            NeoForgeGameTestSupport::probeBlockUse,
                            helper -> reportConfigReload(helper, false),
                            helper -> reportConfigReload(helper, true),
                            level ->
                                    !level.captureBlockSnapshots
                                            && !level.restoringBlockSnapshots
                                            && level.capturedBlockSnapshots.isEmpty()),
                    NeoForgeGameTestSupport::join,
                    NeoForgeGameTestSupport::logout,
                    new GameTestCatalog.ProtectionHooks(
                            NeoForgeGameTestSupport::denyBlockUse,
                            NeoForgeGameTestSupport::observeRemoval,
                            NeoForgeGameTestSupport::vetoPlacement));

    private NeoForgeGameTestSupport() {}

    /**
     * The {@link GameTestScaffold.Automation} view of {@code blockEntity}'s item-handler
     * capability, as a hopper or pipe reaches it.
     *
     * @param blockEntity the block entity whose item handler is wrapped
     * @return an automation view delegating to that item handler; the test fails if the block
     *     entity exposes none
     */
    private static GameTestScaffold.Automation automation(BlockEntity blockEntity) {
        IItemHandler handler = capability(blockEntity);
        return new GameTestScaffold.Automation() {
            @Override
            public ItemStack extract(int slot, int amount, boolean simulate) {
                return handler.extractItem(slot, amount, simulate);
            }

            @Override
            public ItemStack insert(int slot, ItemStack stack, boolean simulate) {
                return handler.insertItem(slot, stack, simulate);
            }

            @Override
            public int slots() {
                return handler.getSlots();
            }

            @Override
            public ItemStack stackAt(int slot) {
                return handler.getStackInSlot(slot);
            }
        };
    }

    /**
     * The sideless item handler of {@code blockEntity}, failing the test when it exposes none.
     *
     * @param blockEntity the block entity to query
     * @return the item handler
     */
    private static IItemHandler capability(BlockEntity blockEntity) {
        return Objects.requireNonNull(
                handlerOn(blockEntity, null),
                "Missing item-handler capability at " + blockEntity.getBlockPos());
    }

    /**
     * Denies block use at {@code pos} from a default-priority listener, as a claim mod does.
     *
     * @param level the test's level; events from any other level are ignored
     * @param pos the protected position
     * @return the action that removes the listener
     */
    static Runnable denyBlockUse(ServerLevel level, BlockPos pos) {
        return probeBlockUse(level, pos, () -> ProtectionChecks.BlockUseRefusal.DENY_BLOCK_USE);
    }

    /**
     * Whether {@code blockEntity} exposes its item-handler capability on {@code side}.
     *
     * @param blockEntity the block entity to query
     * @param side the face to query, or null for the sideless query
     * @return true if an item handler is exposed there
     */
    static boolean exposesItemAccess(BlockEntity blockEntity, @Nullable Direction side) {
        return handlerOn(blockEntity, side) != null;
    }

    /**
     * The level's shared fake player, standing in for automation. This is the same actor {@link
     * com.github.crittscott.somestacks.server.NeoForgeEditAuthority} uses, and NeoForge still ships
     * {@code FakePlayerFactory}, so there is nothing to reconstruct by hand.
     *
     * @param level the level whose fake player is returned
     * @return NeoForge's shared Minecraft fake player for {@code level}
     */
    private static ServerPlayer fakePlayer(ServerLevel level) {
        return FakePlayerFactory.getMinecraft(level);
    }

    @Nullable
    private static IItemHandler handlerOn(BlockEntity blockEntity, @Nullable Direction side) {
        return ((ServerLevel)
                        Objects.requireNonNull(
                                blockEntity.getLevel(), "Capability block entity has no level"))
                .getCapability(
                        Capabilities.ItemHandler.BLOCK,
                        blockEntity.getBlockPos(),
                        blockEntity.getBlockState(),
                        blockEntity,
                        side);
    }

    /** Whether an event's level is the test's live level, which only identity tells apart. */
    @SuppressWarnings("ReferenceEquality")
    private static boolean isTestLevel(Object eventLevel, ServerLevel testLevel) {
        // Events from the test's live level object are told apart by identity.
        return eventLevel == testLevel;
    }

    /**
     * Posts NeoForge's player-login event for {@code player} on the game bus, as the server does
     * once a joining player is on the player list, so the mod's own login listener runs.
     *
     * @param player the player who joins
     */
    private static void join(ServerPlayer player) {
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
    }

    /** Registers {@code listener} on NeoForge's game bus and returns the action that removes it. */
    private static <T extends Event> Runnable listen(Consumer<T> listener) {
        NeoForge.EVENT_BUS.addListener(listener);
        return () -> NeoForge.EVENT_BUS.unregister(listener);
    }

    /**
     * Posts NeoForge's player-logout event for {@code player} on the game bus, as the server does
     * when a player leaves, so the mod's own logout listener runs.
     *
     * @param player the player who leaves
     */
    private static void logout(ServerPlayer player) {
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
    }

    /**
     * Runs {@code notified} for each NeoForge neighbor-notify event a change at {@code pos} posts.
     *
     * @param level the test's level; events from any other level are ignored
     * @param pos the position whose neighbor notifications are watched
     * @param notified run once for each notification
     * @return the action that removes the listener
     */
    static Runnable observeNeighbors(ServerLevel level, BlockPos pos, Runnable notified) {
        return listen((BlockEvent.NeighborNotifyEvent event) -> {
            if (isTestLevel(event.getLevel(), level) && event.getPos().equals(pos)) {
                notified.run();
            }
        });
    }

    /**
     * Hands each NeoForge place event in {@code level} to {@code listener} with the block placed
     * against, and cancels the event when the listener refuses it.
     *
     * @param level the test's level; events from any other level are ignored
     * @param listener given each placed position and the state it was placed against; {@code false}
     *     cancels the placement
     * @return the action that removes the listener
     */
    static Runnable observePlacement(
            ServerLevel level, BiPredicate<BlockPos, BlockState> listener) {
        return listen((BlockEvent.EntityPlaceEvent event) -> {
            if (isTestLevel(event.getLevel(), level)
                    && !listener.test(event.getPos().immutable(), event.getPlacedAgainst())) {
                event.setCanceled(true);
            }
        });
    }

    /**
     * Observes NeoForge's break event at {@code pos}: it reports each acting player to {@code
     * observed} and cancels the break unless {@code allowed} accepts that player, as a claim mod
     * does.
     *
     * @param level the test's level; events from any other level are ignored
     * @param pos the protected position
     * @param observed receives the player acting in each break at {@code pos}
     * @param allowed accepts the players whose breaks go ahead
     * @return the action that removes the listener
     */
    static Runnable observeRemoval(
            ServerLevel level, BlockPos pos, Consumer<Player> observed, Predicate<Player> allowed) {
        return listen((BlockEvent.BreakEvent event) -> {
            if (isTestLevel(event.getLevel(), level) && event.getPos().equals(pos)) {
                observed.accept(event.getPlayer());
                if (!allowed.test(event.getPlayer())) {
                    event.setCanceled(true);
                }
            }
        });
    }

    /**
     * Answers each NeoForge block-use event at {@code pos} as {@code onClick} says, from a
     * default-priority listener, as a claim mod does.
     *
     * @param level the test's level; events from any other level are ignored
     * @param pos the protected position
     * @param onClick asked at each click for the refusal to apply
     * @return the action that removes the listener
     */
    static Runnable probeBlockUse(
            ServerLevel level, BlockPos pos, Supplier<ProtectionChecks.BlockUseRefusal> onClick) {
        return listen((PlayerInteractEvent.RightClickBlock event) -> {
            if (!isTestLevel(event.getLevel(), level) || !event.getPos().equals(pos)) {
                return;
            }
            switch (onClick.get()) {
                case CANCEL -> event.setCanceled(true);
                case DENY_BLOCK_USE -> event.setUseBlock(TriState.FALSE);
                case DENY_ITEM_USE -> event.setUseItem(TriState.FALSE);
                case NONE -> {}
            }
        });
    }

    /**
     * Hands the native backend's reload listener NeoForge's reload event for a config NeoForge
     * tracks: the mod's server config when {@code own}, otherwise one of the configs NeoForge
     * registers beside it.
     */
    private static void reportConfigReload(GameTestHelper helper, boolean own) {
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
        throw helper.assertionException(
                Component.literal(
                        "NeoForge tracks no config "
                                + (own ? "with" : "without")
                                + " the mod's server spec"));
    }

    /**
     * Cancels NeoForge's place event at {@code pos}, as a claim mod refusing placement there does.
     *
     * @param level the test's level; events from any other level are ignored
     * @param pos the protected position
     * @return the action that removes the listener
     */
    static Runnable vetoPlacement(ServerLevel level, BlockPos pos) {
        return observePlacement(level, (placed, against) -> !placed.equals(pos));
    }
}
