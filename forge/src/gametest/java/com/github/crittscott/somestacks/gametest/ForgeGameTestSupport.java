package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.ForgeServerConfig;
import com.github.crittscott.somestacks.server.SyntheticPlayer;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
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
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Forge's {@link GameTestCatalog.LoaderHooks}: its {@code IItemHandler} capability and the shared
 * checks' automation view of it, a synthetic {@link ServerPlayer}, the real login and logout
 * events, the block-use, break, place and neighbor-notification events a protection mod listens to,
 * and the native server config's reload event. Everything loader-neutral lives in {@link
 * GameTestScaffold}.
 */
public final class ForgeGameTestSupport {
    private static final GameProfile FAKE_PLAYER_PROFILE =
            new GameProfile(
                    UUID.nameUUIDFromBytes("somestacks:gametest".getBytes(StandardCharsets.UTF_8)),
                    "[SomeStacksGameTest]");

    private static final Map<ServerLevel, ServerPlayer> FAKE_PLAYERS = new WeakHashMap<>();

    private ForgeGameTestSupport() {}

    /**
     * The hooks through which the catalog's tests reach Forge.
     *
     * @param useFirstProbe the registered item whose use-first hook calls {@link
     *     UseFirstChecks#recordUseFirst}
     * @return Forge's loader hooks
     */
    static GameTestCatalog.LoaderHooks hooks(Item useFirstProbe) {
        ForgeServerConfig config = ForgeServerConfig.INSTANCE;
        return new GameTestCatalog.LoaderHooks(
                GameTestCatalog.Loader.FORGE,
                // On Forge only the config-file reload check needs its own environment
                // (mod-platform-notes, NeoForge config note, recalled), so this runs at once.
                (helper, check) -> check.run(),
                ForgeGameTestSupport::automation,
                (blockEntity, side) ->
                        blockEntity.getCapability(ForgeCapabilities.ITEM_HANDLER, side).isPresent(),
                new GameTestCatalog.ForgeFamilyHooks(
                        config,
                        server ->
                                server.getWorldPath(LevelResource.ROOT)
                                        .resolve("serverconfig")
                                        .resolve("somestacks-server.toml"),
                        ForgeGameTestSupport::observeNeighbors,
                        ForgeGameTestSupport::observePlacement,
                        () ->
                                config.onReloading(
                                        new ModConfigEvent.Reloading(trackedConfig(false))),
                        () -> config.onReloading(new ModConfigEvent.Reloading(trackedConfig(true))),
                        ForgeGameTestSupport::probeBlockUse,
                        // A simulated insertion places nothing, so only the commit fires the event.
                        false,
                        level ->
                                !level.captureBlockSnapshots
                                        && !level.restoringBlockSnapshots
                                        && level.capturedBlockSnapshots.isEmpty(),
                        useFirstProbe),
                player ->
                        PlayerEvent.PlayerLoggedInEvent.BUS.post(
                                new PlayerEvent.PlayerLoggedInEvent(player)),
                player ->
                        PlayerEvent.PlayerLoggedOutEvent.BUS.post(
                                new PlayerEvent.PlayerLoggedOutEvent(player)),
                new GameTestCatalog.ProtectionHooks(
                        ForgeGameTestSupport::denyBlockUse,
                        ForgeGameTestSupport::observeRemoval,
                        ForgeGameTestSupport::vetoPlacement),
                ForgeGameTestSupport::survivalPlayer);
    }

    /**
     * The {@link GameTestScaffold.Automation} view of {@code blockEntity}'s item-handler
     * capability, as a hopper or pipe reaches it from no particular side.
     */
    private static GameTestScaffold.Automation automation(BlockEntity blockEntity) {
        IItemHandler handler =
                blockEntity
                        .getCapability(ForgeCapabilities.ITEM_HANDLER)
                        .orElseThrow(() ->
                                new GameTestAssertException(
                                        Component.literal(
                                                "Missing item-handler capability at "
                                                        + blockEntity.getBlockPos()),
                                        0));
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
     * The level's synthetic {@link ServerPlayer}, one per level for the run, standing in for the
     * {@code FakePlayerFactory} Forge does not ship, given the Survival abilities that decide item
     * spending: the checks expect Survival spending, but the player starts in the server's default
     * mode. Real clicks and breaks reach vanilla code that writes to {@code player.connection}, so
     * it has a connection that never sends a packet.
     */
    private static ServerPlayer survivalPlayer(ServerLevel level) {
        ServerPlayer player =
                FAKE_PLAYERS.computeIfAbsent(
                        level, key -> new SyntheticPlayer(key, FAKE_PLAYER_PROFILE));
        GameType.SURVIVAL.updatePlayerAbilities(player.getAbilities());
        return player;
    }

    /**
     * Answers Forge's block-use event at {@code pos} as {@code onClick} says, as a claim mod does.
     */
    private static Runnable probeBlockUse(
            ServerLevel level, BlockPos pos, Supplier<ProtectionChecks.BlockUseRefusal> onClick) {
        Predicate<PlayerInteractEvent.RightClickBlock> listener =
                event -> {
                    if (!level.equals(event.getLevel()) || !event.getPos().equals(pos)) {
                        return false;
                    }
                    return switch (onClick.get()) {
                        case NONE -> false;
                        case CANCEL -> true;
                        case DENY_BLOCK_USE -> {
                            event.setUseBlock(Result.DENY);
                            yield false;
                        }
                        case DENY_ITEM_USE -> {
                            event.setUseItem(Result.DENY);
                            yield false;
                        }
                    };
                };
        EventListener registration = PlayerInteractEvent.RightClickBlock.BUS.addListener(listener);
        return () -> PlayerInteractEvent.RightClickBlock.BUS.removeListener(registration);
    }

    /** Denies block use at {@code pos} from a default-priority listener, as a claim mod does. */
    private static Runnable denyBlockUse(ServerLevel level, BlockPos pos) {
        return probeBlockUse(level, pos, () -> ProtectionChecks.BlockUseRefusal.DENY_BLOCK_USE);
    }

    /**
     * Runs {@code notified} for each Forge neighbor-notification event a change at {@code pos}
     * posts.
     */
    private static Runnable observeNeighbors(ServerLevel level, BlockPos pos, Runnable notified) {
        Consumer<BlockEvent.NeighborNotifyEvent> listener =
                event -> {
                    if (level.equals(event.getLevel()) && event.getPos().equals(pos)) {
                        notified.run();
                    }
                };
        EventListener registration = BlockEvent.NeighborNotifyEvent.BUS.addListener(listener);
        return () -> BlockEvent.NeighborNotifyEvent.BUS.removeListener(registration);
    }

    /**
     * Hands each Forge place event in {@code level} to {@code listener}, canceling the event where
     * it answers false.
     */
    private static Runnable observePlacement(
            ServerLevel level, BiPredicate<BlockPos, BlockState> listener) {
        Predicate<BlockEvent.EntityPlaceEvent> cancel =
                event ->
                        level.equals(event.getLevel())
                                && !listener.test(
                                        event.getPos().immutable(), event.getPlacedAgainst());
        EventListener registration = BlockEvent.EntityPlaceEvent.BUS.addListener(cancel);
        return () -> BlockEvent.EntityPlaceEvent.BUS.removeListener(registration);
    }

    /** Cancels Forge's place event at {@code pos}, as a claim mod refusing placement there does. */
    private static Runnable vetoPlacement(ServerLevel level, BlockPos pos) {
        return observePlacement(level, (placed, against) -> !placed.equals(pos));
    }

    /**
     * Reports each Forge break event at {@code pos} to {@code observed}, and denies it where {@code
     * allowed} refuses the player it is charged to.
     */
    private static Runnable observeRemoval(
            ServerLevel level, BlockPos pos, Consumer<Player> observed, Predicate<Player> allowed) {
        Consumer<BlockEvent.BreakEvent> listener =
                event -> {
                    if (level.equals(event.getLevel()) && event.getPos().equals(pos)) {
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
     * A config Forge tracks whose spec is the mod's server spec, or with {@code own} false, one
     * whose spec is not: Forge registers its own configs beside the mod's.
     */
    private static ModConfig trackedConfig(boolean own) {
        for (Set<ModConfig> configs : ConfigTracker.INSTANCE.configSets().values()) {
            for (ModConfig candidate : configs) {
                // Identity is what the backend's own filter compares.
                @SuppressWarnings("ReferenceEquality")
                boolean ownSpec = candidate.getSpec() == ForgeServerConfig.INSTANCE.spec;
                if (ownSpec == own) return candidate;
            }
        }
        throw new GameTestAssertException(
                Component.literal(
                        "Forge tracks no config "
                                + (own ? "with" : "without")
                                + " the mod's server spec"),
                0);
    }
}
