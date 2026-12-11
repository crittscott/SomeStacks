package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.NeoForgeServerConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.common.util.TriState;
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
 * NeoForge-native scaffolding for the GameTests: the unprefixed template name, {@code IItemHandler}
 * capability access through {@code Capabilities.ItemHandler.BLOCK} and the shared scenarios'
 * automation view of it, the level's fake player, the real login and logout events, and the
 * listeners on NeoForge's block events through which the shared scenarios act as a claim mod.
 * Everything loader-neutral lives in {@link GameTestScaffold}.
 */
public final class NeoForgeGameTestSupport {
    /**
     * Bare structure path. NeoForge prepends the {@code @GameTestHolder} namespace, and every
     * holder with {@code @GameTest} methods is {@code @PrefixGameTestTemplate(false)}, so this
     * resolves to {@code data/somestacks/structure/somestacks_empty.nbt} with no class-name
     * segment.
     */
    public static final String TEMPLATE = "somestacks_empty";

    /** The hooks through which the {@link GameTestCatalog} tests reach NeoForge. */
    static final GameTestCatalog.LoaderHooks HOOKS =
            new GameTestCatalog.LoaderHooks(
                    GameTestCatalog.Loader.NEOFORGE,
                    ConfigurationGameTests::afterFileWatcherSettles,
                    NeoForgeGameTestSupport::automation,
                    NeoForgeGameTestSupport::fakePlayer,
                    new GameTestCatalog.ForgeFamilyHooks(
                            NeoForgeServerConfig.INSTANCE,
                            server -> FMLPaths.CONFIGDIR.get().resolve("somestacks-server.toml"),
                            NeoForgeGameTestSupport::observeNeighbors,
                            NeoForgeGameTestSupport::observePlacement,
                            NeoForgeGameTestSupport::probeBlockUse,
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
        IItemHandler handler = handlerOn(blockEntity, null);
        GameTestScaffold.check(
                handler != null, "Missing item-handler capability at " + blockEntity.getBlockPos());
        return Objects.requireNonNull(
                handler, "Missing item-handler capability at " + blockEntity.getBlockPos());
    }

    /**
     * Whether the whole-run item handler is exposed on {@code side}; {@code null} is the sideless
     * query.
     *
     * @param blockEntity the block entity to query
     * @param side the face to query, or {@code null} for the sideless query
     * @return {@code true} if an item handler is exposed for that query
     */
    public static boolean capabilityPresent(BlockEntity blockEntity, @Nullable Direction side) {
        return handlerOn(blockEntity, side) != null;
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

    /**
     * The level's shared fake player, standing in for automation. This is the same actor {@link
     * com.github.crittscott.somestacks.server.NeoForgeEditAuthority} uses, and NeoForge still ships
     * {@code FakePlayerFactory}, so there is nothing to reconstruct by hand.
     *
     * @param level the level whose fake player is returned
     * @return NeoForge's shared Minecraft fake player for {@code level}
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
     * Registers {@code listener} on NeoForge's game bus and returns the action that unregisters it.
     */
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
    public static void logout(ServerPlayer player) {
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
            // The notification must come from this test's very live level.
            @SuppressWarnings("ReferenceEquality")
            boolean testLevel = event.getLevel() == level;
            if (testLevel && event.getPos().equals(pos)) notified.run();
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
            // The placement must happen in this test's very live level.
            @SuppressWarnings("ReferenceEquality")
            boolean testLevel = event.getLevel() == level;
            if (testLevel && !listener.test(event.getPos().immutable(), event.getPlacedAgainst())) {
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
            // The removal must happen in this test's very live level.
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
            // The click must come from this test's very live level.
            @SuppressWarnings("ReferenceEquality")
            boolean testLevel = event.getLevel() == level;
            if (!testLevel || !event.getPos().equals(pos)) return;
            switch (onClick.get()) {
                case CANCEL -> event.setCanceled(true);
                case DENY_BLOCK_USE -> event.setUseBlock(TriState.FALSE);
                case DENY_ITEM_USE -> event.setUseItem(TriState.FALSE);
                case NONE -> {}
            }
        });
    }

    /**
     * Cancels NeoForge's place event at {@code pos}, as a claim mod refusing placement does.
     *
     * @param level the test's level; events from any other level are ignored
     * @param pos the protected position
     * @return the action that removes the listener
     */
    static Runnable vetoPlacement(ServerLevel level, BlockPos pos) {
        return observePlacement(level, (placed, against) -> !placed.equals(pos));
    }
}
