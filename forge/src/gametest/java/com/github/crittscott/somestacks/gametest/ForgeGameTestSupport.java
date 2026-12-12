package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.ForgeServerConfig;
import com.github.crittscott.somestacks.server.SyntheticPlayer;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.listener.EventListener;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.items.IItemHandler;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javax.annotation.Nullable;

/**
 * Forge-native scaffolding for the GameTests: {@code IItemHandler} capability access and the shared
 * scenarios' automation view of it, a synthetic {@link ServerPlayer}, the real login and logout
 * events, the listeners on Forge's block events through which the shared scenarios act as a claim
 * mod, and the reload events of Forge's config tracker. Everything loader-neutral lives in {@link
 * GameTestScaffold}.
 */
public final class ForgeGameTestSupport {
    private static final GameProfile FAKE_PLAYER_PROFILE =
            new GameProfile(
                    UUID.nameUUIDFromBytes("somestacks:gametest".getBytes(StandardCharsets.UTF_8)),
                    "[SomeStacksGameTest]");

    private static final Map<ServerLevel, ServerPlayer> FAKE_PLAYERS = new WeakHashMap<>();

    /** The hooks through which the {@link GameTestCatalog} tests reach Forge. */
    static final GameTestCatalog.LoaderHooks HOOKS =
            new GameTestCatalog.LoaderHooks(
                    GameTestCatalog.Loader.FORGE,
                    // Runs at once: no reread by Forge's config file watcher has been seen to
                    // replace values a check saved in its own config_* environment.
                    (helper, check) -> check.run(),
                    ForgeGameTestSupport::automation,
                    ForgeGameTestSupport::exposesItemAccess,
                    ForgeGameTestSupport::fakePlayer,
                    new GameTestCatalog.ForgeFamilyHooks(
                            ForgeServerConfig.INSTANCE,
                            server ->
                                    server.getWorldPath(LevelResource.ROOT)
                                            .resolve("serverconfig")
                                            .resolve("somestacks-server.toml"),
                            ForgeGameTestSupport::observeNeighbors,
                            ForgeGameTestSupport::observePlacement,
                            ForgeGameTestSupport::probeBlockUse,
                            helper -> reportConfigReload(helper, false),
                            helper -> reportConfigReload(helper, true),
                            level ->
                                    !level.captureBlockSnapshots
                                            && !level.restoringBlockSnapshots
                                            && level.capturedBlockSnapshots.isEmpty()),
                    ForgeGameTestSupport::join,
                    ForgeGameTestSupport::logout,
                    new GameTestCatalog.ProtectionHooks(
                            ForgeGameTestSupport::denyBlockUse,
                            ForgeGameTestSupport::observeRemoval,
                            ForgeGameTestSupport::vetoPlacement));

    private ForgeGameTestSupport() {}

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
     * A synthetic {@link ServerPlayer} for {@code level}, one per level for the run, standing in
     * for the {@code FakePlayerFactory} Forge does not ship. Real clicks and breaks reach vanilla
     * code that writes to {@code player.connection}, so it has a connection that never sends a
     * packet.
     *
     * @param level the level the player belongs to
     * @return the level's synthetic player, created on first request
     */
    private static ServerPlayer fakePlayer(ServerLevel level) {
        return FAKE_PLAYERS.computeIfAbsent(
                level, key -> new SyntheticPlayer(key, FAKE_PLAYER_PROFILE));
    }

    @Nullable
    private static IItemHandler handlerOn(BlockEntity blockEntity, @Nullable Direction side) {
        return blockEntity.getCapability(ForgeCapabilities.ITEM_HANDLER, side).orElse(null);
    }

    /** Whether an event's level is the test's live level, which only identity tells apart. */
    @SuppressWarnings("ReferenceEquality")
    private static boolean isTestLevel(Object eventLevel, ServerLevel testLevel) {
        // Events from the test's live level object are told apart by identity.
        return eventLevel == testLevel;
    }

    /**
     * Posts Forge's player-login event for {@code player} on its bus, as the server does once a
     * joining player is on the player list, so the mod's own login listener runs.
     *
     * @param player the player who joins
     */
    private static void join(ServerPlayer player) {
        PlayerEvent.PlayerLoggedInEvent.BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
    }

    /**
     * Posts Forge's player-logout event for {@code player} on its bus, as the server does when a
     * player leaves, so the mod's own logout listener runs.
     *
     * @param player the player who leaves
     */
    private static void logout(ServerPlayer player) {
        PlayerEvent.PlayerLoggedOutEvent.BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
    }

    /**
     * Runs {@code notified} for each Forge neighbor-notify event a change at {@code pos} posts.
     *
     * @param level the test's level; events from any other level are ignored
     * @param pos the position whose neighbor notifications are watched
     * @param notified run once for each notification
     * @return the action that removes the listener
     */
    static Runnable observeNeighbors(ServerLevel level, BlockPos pos, Runnable notified) {
        Consumer<BlockEvent.NeighborNotifyEvent> listener =
                event -> {
                    if (isTestLevel(event.getLevel(), level) && event.getPos().equals(pos)) {
                        notified.run();
                    }
                };
        EventListener registration = BlockEvent.NeighborNotifyEvent.BUS.addListener(listener);
        return () -> BlockEvent.NeighborNotifyEvent.BUS.removeListener(registration);
    }

    /**
     * Hands each Forge place event in {@code level} to {@code listener} with the block placed
     * against, and cancels the event when the listener refuses it.
     *
     * @param level the test's level; events from any other level are ignored
     * @param listener given each placed position and the state it was placed against; {@code false}
     *     cancels the placement
     * @return the action that removes the listener
     */
    static Runnable observePlacement(
            ServerLevel level, BiPredicate<BlockPos, BlockState> listener) {
        // Forge 58's cancellable events take a predicate whose true result cancels the event.
        Predicate<BlockEvent.EntityPlaceEvent> cancel =
                event ->
                        isTestLevel(event.getLevel(), level)
                                && !listener.test(
                                        event.getPos().immutable(), event.getPlacedAgainst());
        EventListener registration = BlockEvent.EntityPlaceEvent.BUS.addListener(cancel);
        return () -> BlockEvent.EntityPlaceEvent.BUS.removeListener(registration);
    }

    /**
     * Observes Forge's break event at {@code pos}: it reports each acting player to {@code
     * observed} and denies the break unless {@code allowed} accepts that player, as a claim mod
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
        Consumer<BlockEvent.BreakEvent> listener =
                event -> {
                    if (isTestLevel(event.getLevel(), level) && event.getPos().equals(pos)) {
                        observed.accept(event.getPlayer());
                        if (!allowed.test(event.getPlayer())) {
                            event.setResult(Result.DENY);
                        }
                    }
                };
        EventListener registration = BlockEvent.BreakEvent.BUS.addListener(listener);
        return () -> BlockEvent.BreakEvent.BUS.removeListener(registration);
    }

    /**
     * Answers each Forge block-use event at {@code pos} as {@code onClick} says, from a
     * default-priority listener, as a claim mod does.
     *
     * @param level the test's level; events from any other level are ignored
     * @param pos the protected position
     * @param onClick asked at each click for the refusal to apply
     * @return the action that removes the listener
     */
    static Runnable probeBlockUse(
            ServerLevel level, BlockPos pos, Supplier<ProtectionChecks.BlockUseRefusal> onClick) {
        // Forge 58's cancellable events take a predicate whose true result cancels the event.
        Predicate<PlayerInteractEvent.RightClickBlock> listener =
                event -> {
                    if (!isTestLevel(event.getLevel(), level) || !event.getPos().equals(pos)) {
                        return false;
                    }
                    switch (onClick.get()) {
                        case CANCEL -> {
                            return true;
                        }
                        case DENY_BLOCK_USE -> event.setUseBlock(Result.DENY);
                        case DENY_ITEM_USE -> event.setUseItem(Result.DENY);
                        case NONE -> {}
                    }
                    return false;
                };
        EventListener registration = PlayerInteractEvent.RightClickBlock.BUS.addListener(listener);
        return () -> PlayerInteractEvent.RightClickBlock.BUS.removeListener(registration);
    }

    /**
     * Hands the native backend's reload listener Forge's reload event for a config Forge tracks:
     * the mod's server config when {@code own}, otherwise one of the configs Forge registers beside
     * it.
     */
    private static void reportConfigReload(GameTestHelper helper, boolean own) {
        for (Set<ModConfig> configs : ConfigTracker.INSTANCE.configSets().values()) {
            for (ModConfig candidate : configs) {
                // Identity is what the backend's own filter compares.
                @SuppressWarnings("ReferenceEquality")
                boolean ownSpec = candidate.getSpec() == ForgeServerConfig.INSTANCE.spec;
                if (ownSpec == own) {
                    ForgeServerConfig.INSTANCE.onReloading(new ModConfigEvent.Reloading(candidate));
                    return;
                }
            }
        }
        throw helper.assertionException(
                Component.literal(
                        "Forge tracks no config "
                                + (own ? "with" : "without")
                                + " the mod's server spec"));
    }

    /**
     * Refuses Forge's place event at {@code pos}, as a claim mod refusing placement there does.
     *
     * @param level the test's level; events from any other level are ignored
     * @param pos the protected position
     * @return the action that removes the listener
     */
    static Runnable vetoPlacement(ServerLevel level, BlockPos pos) {
        return observePlacement(level, (placed, against) -> !placed.equals(pos));
    }
}
