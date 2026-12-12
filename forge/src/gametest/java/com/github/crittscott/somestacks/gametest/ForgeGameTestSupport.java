package com.github.crittscott.somestacks.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Forge-native scaffolding for the GameTests: the unprefixed template name, {@code IItemHandler}
 * capability access, and the hooks through which the {@link GameTestCatalog} tests reach Forge: its
 * fake players, logout event, and the block-use, break, and place events a claim or logging mod
 * listens to. Everything loader-neutral lives in {@link GameTestScaffold}.
 */
public final class ForgeGameTestSupport {
    /**
     * Name of the empty structure every annotated Forge GameTest here starts in. It carries no
     * class prefix because the test holders are annotated {@code @PrefixGameTestTemplate(false)},
     * and Forge adds the {@code @GameTestHolder} namespace.
     */
    public static final String TEMPLATE = "somestacks_empty";

    /** The hooks through which the {@link GameTestCatalog} tests reach Forge. */
    static final GameTestCatalog.LoaderHooks HOOKS =
            new GameTestCatalog.LoaderHooks(
                    ForgeGameTestSupport::automation,
                    (blockEntity, side) ->
                            blockEntity
                                    .getCapability(ForgeCapabilities.ITEM_HANDLER, side)
                                    .isPresent(),
                    FakePlayerFactory::getMinecraft,
                    ForgeGameTestSupport::messagePlayer,
                    ForgeGameTestSupport::logout,
                    ForgeGameTestSupport::withBlockUseVeto,
                    ForgeGameTestSupport::withRemovalVeto,
                    ForgeGameTestSupport::observePlacement);

    private ForgeGameTestSupport() {}

    /**
     * The {@link GameTestScaffold.Automation} view of {@code blockEntity}'s item-handler
     * capability, as a hopper or pipe reaches it.
     *
     * @param blockEntity the stack block entity whose capability is wrapped; it must expose one
     * @return an automation view that forwards every call to that block's {@code IItemHandler}
     */
    public static GameTestScaffold.Automation automation(BlockEntity blockEntity) {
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
            public ItemStack insertStacked(ItemStack stack, boolean simulate) {
                return ItemHandlerHelper.insertItemStacked(handler, stack, simulate);
            }

            @Override
            public int slotLimit(int slot) {
                return handler.getSlotLimit(slot);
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
     * Looks up {@code blockEntity}'s item-handler capability, failing the test when it is absent.
     *
     * @param blockEntity the block entity to query, from no particular side
     * @return the block's item handler; never null
     */
    public static IItemHandler capability(BlockEntity blockEntity) {
        IItemHandler handler =
                blockEntity.getCapability(ForgeCapabilities.ITEM_HANDLER).orElse(null);
        GameTestScaffold.check(
                handler != null, "Missing item-handler capability at " + blockEntity.getBlockPos());
        return handler;
    }

    /**
     * Posts Forge's player-logout event for {@code player} on the game bus, as the server does when
     * a player leaves, so the mod's own logout listener runs.
     *
     * @param player the player whose logout is posted
     */
    public static void logout(ServerPlayer player) {
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
    }

    /**
     * A Forge fake player in {@code level} that adds each hotbar and chat message the mod shows it
     * to {@code messages}.
     *
     * @param level the level the player belongs to
     * @param messages the list each message is added to
     * @return a new fake player with {@link GameTestCatalog#MESSAGE_PROFILE}
     */
    static ServerPlayer messagePlayer(ServerLevel level, List<Component> messages) {
        return new FakePlayer(level, GameTestCatalog.MESSAGE_PROFILE) {
            @Override
            public void displayClientMessage(Component message, boolean overlay) {
                messages.add(message);
            }
        };
    }

    /**
     * Runs {@code placed} for each Forge place event at {@code pos} in {@code level}.
     *
     * @param level the test's level; events from any other level are ignored
     * @param pos the position whose placements are observed
     * @param placed run once for each place event, while the event is posted
     * @return the action that removes the listener
     */
    static Runnable observePlacement(ServerLevel level, BlockPos pos, Runnable placed) {
        // Events from the live test level are told apart by identity.
        @SuppressWarnings("ReferenceEquality")
        Consumer<BlockEvent.EntityPlaceEvent> listener =
                event -> {
                    if (event.getLevel() == level && event.getPos().equals(pos)) placed.run();
                };
        MinecraftForge.EVENT_BUS.addListener(listener);
        return () -> MinecraftForge.EVENT_BUS.unregister(listener);
    }

    /**
     * Runs {@code scenario} with a default-priority {@code RightClickBlock} listener that sets
     * {@code setUseBlock(DENY)} for the player at the position its deny adapter names, until its
     * allow adapter clears it. The listener runs before the mod's own {@code LOWEST} one, as a
     * protection mod's would.
     *
     * @param scenario the check, given the deny and allow adapters
     */
    static void withBlockUseVeto(
            BiConsumer<BiConsumer<ServerPlayer, BlockPos>, Runnable> scenario) {
        ServerPlayer[] deniedPlayer = {null};
        BlockPos[] deniedPosition = {null};
        // The listener matches the fixture's own live player object, so identity is the meaning.
        @SuppressWarnings("ReferenceEquality")
        Consumer<PlayerInteractEvent.RightClickBlock> veto =
                event -> {
                    if (event.getEntity() == deniedPlayer[0]
                            && event.getPos().equals(deniedPosition[0])) {
                        event.setUseBlock(Event.Result.DENY);
                    }
                };
        MinecraftForge.EVENT_BUS.addListener(veto);
        try {
            scenario.accept(
                    (player, pos) -> {
                        deniedPlayer[0] = player;
                        deniedPosition[0] = pos;
                    },
                    () -> {
                        deniedPlayer[0] = null;
                        deniedPosition[0] = null;
                    });
        } finally {
            MinecraftForge.EVENT_BUS.unregister(veto);
        }
    }

    /**
     * Runs {@code scenario} with a {@code BlockEvent.BreakEvent} listener that cancels every break
     * at the position its deny adapter names, until its allow adapter clears it.
     *
     * @param scenario the check, given the deny and allow adapters
     */
    static void withRemovalVeto(BiConsumer<BiConsumer<ServerLevel, BlockPos>, Runnable> scenario) {
        ServerLevel[] deniedLevel = {null};
        BlockPos[] deniedPosition = {null};
        // The veto applies to the one live level the deny adapter names, not to an equal one.
        @SuppressWarnings("ReferenceEquality")
        Consumer<BlockEvent.BreakEvent> veto =
                event -> {
                    if (event.getLevel() == deniedLevel[0]
                            && event.getPos().equals(deniedPosition[0])) {
                        event.setCanceled(true);
                    }
                };
        MinecraftForge.EVENT_BUS.addListener(veto);
        try {
            scenario.accept(
                    (level, pos) -> {
                        deniedLevel[0] = level;
                        deniedPosition[0] = pos;
                    },
                    () -> {
                        deniedLevel[0] = null;
                        deniedPosition[0] = null;
                    });
        } finally {
            MinecraftForge.EVENT_BUS.unregister(veto);
        }
    }
}
