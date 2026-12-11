package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.ForgeServerConfig;
import com.github.crittscott.somestacks.server.SyntheticPlayer;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.items.IItemHandler;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Forge-native scaffolding for the GameTests: the unprefixed template name, {@code IItemHandler}
 * capability access and the shared scenarios' automation view of it, a synthetic {@link
 * ServerPlayer}, the real login and logout events, and the listeners on Forge's block events
 * through which the shared scenarios act as a claim mod. Everything loader-neutral lives in {@link
 * GameTestScaffold}.
 */
public final class ForgeGameTestSupport {
    /**
     * Fully qualified so Forge does not dot-prefix it with the {@code @GameTestHolder} namespace;
     * it resolves straight to {@code data/somestacks/structure/somestacks_empty.nbt}.
     */
    public static final String TEMPLATE = GameTestCatalog.TEMPLATE;

    private static final GameProfile FAKE_PLAYER_PROFILE =
            new GameProfile(
                    UUID.nameUUIDFromBytes("somestacks:gametest".getBytes(StandardCharsets.UTF_8)),
                    "[SomeStacksGameTest]");

    private static final Map<ServerLevel, ServerPlayer> FAKE_PLAYERS = new WeakHashMap<>();

    /** The hooks through which the {@link GameTestCatalog} tests reach Forge. */
    static final GameTestCatalog.LoaderHooks HOOKS =
            new GameTestCatalog.LoaderHooks(
                    GameTestCatalog.Loader.FORGE,
                    (helper, check) -> check.run(),
                    ForgeGameTestSupport::automation,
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
    public static GameTestScaffold.Automation automation(BlockEntity blockEntity) {
        IItemHandler handler = capability(blockEntity);
        return GameTestScaffold.Automation.slotted(
                handler::extractItem,
                handler::insertItem,
                handler::getSlots,
                handler::getStackInSlot);
    }

    /**
     * The sideless item handler of {@code blockEntity}, failing the test when it exposes none.
     *
     * @param blockEntity the block entity to query
     * @return the item handler, never {@code null}
     */
    public static IItemHandler capability(BlockEntity blockEntity) {
        IItemHandler handler =
                blockEntity.getCapability(ForgeCapabilities.ITEM_HANDLER).orElse(null);
        GameTestScaffold.check(
                handler != null, "Missing item-handler capability at " + blockEntity.getBlockPos());
        return handler;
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
     * A synthetic {@link ServerPlayer} for {@code level}, one per level for the run, standing in
     * for the {@code FakePlayerFactory} Forge does not ship. Real clicks and breaks reach vanilla
     * code that writes to {@code player.connection}, so it has a connection that never sends a
     * packet.
     *
     * @param level the level the player belongs to
     * @return the level's synthetic player, created on first request
     */
    public static ServerPlayer fakePlayer(ServerLevel level) {
        return FAKE_PLAYERS.computeIfAbsent(
                level, key -> new SyntheticPlayer(key, FAKE_PLAYER_PROFILE));
    }

    /**
     * Posts Forge's player-login event for {@code player} on the game bus, as the server does once
     * a joining player is on the player list, so the mod's own login listener runs.
     *
     * @param player the player who joins
     */
    public static void join(ServerPlayer player) {
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
    }

    /**
     * Registers {@code listener} on Forge's game bus and returns the action that unregisters it.
     */
    private static <T extends Event> Runnable listen(Consumer<T> listener) {
        MinecraftForge.EVENT_BUS.addListener(listener);
        return () -> MinecraftForge.EVENT_BUS.unregister(listener);
    }

    /**
     * Posts Forge's player-logout event for {@code player} on the game bus, as the server does when
     * a player leaves, so the mod's own logout listener runs.
     *
     * @param player the player who leaves
     */
    public static void logout(ServerPlayer player) {
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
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
        return listen((BlockEvent.NeighborNotifyEvent event) -> {
            // Events from the live test level are told apart by identity.
            @SuppressWarnings("ReferenceEquality")
            boolean testLevel = event.getLevel() == level;
            if (testLevel && event.getPos().equals(pos)) notified.run();
        });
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
        return listen((BlockEvent.EntityPlaceEvent event) -> {
            // Events from the live test level are told apart by identity.
            @SuppressWarnings("ReferenceEquality")
            boolean testLevel = event.getLevel() == level;
            if (testLevel && !listener.test(event.getPos().immutable(), event.getPlacedAgainst())) {
                event.setCanceled(true);
            }
        });
    }

    /**
     * Observes Forge's break event at {@code pos}: it reports each acting player to {@code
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
            // Events from the live test level are told apart by identity.
            @SuppressWarnings("ReferenceEquality")
            boolean testLevel = event.getLevel() == level;
            if (testLevel && event.getPos().equals(pos)) {
                observed.accept(event.getPlayer());
                if (!allowed.test(event.getPlayer())) {
                    event.setCanceled(true);
                }
            }
        });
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
        return listen((PlayerInteractEvent.RightClickBlock event) -> {
            // Events from the live test level are told apart by identity.
            @SuppressWarnings("ReferenceEquality")
            boolean testLevel = event.getLevel() == level;
            if (!testLevel || !event.getPos().equals(pos)) return;
            switch (onClick.get()) {
                case CANCEL -> event.setCanceled(true);
                case DENY_BLOCK_USE -> event.setUseBlock(Event.Result.DENY);
                case DENY_ITEM_USE -> event.setUseItem(Event.Result.DENY);
                case NONE -> {}
            }
        });
    }

    /**
     * Cancels Forge's place event at {@code pos}, as a claim mod refusing placement there does.
     *
     * @param level the test's level; events from any other level are ignored
     * @param pos the protected position
     * @return the action that removes the listener
     */
    static Runnable vetoPlacement(ServerLevel level, BlockPos pos) {
        return observePlacement(level, (placed, against) -> !placed.equals(pos));
    }
}
