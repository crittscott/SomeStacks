package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.firstBarItem;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeBar;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeSingles;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeStorage;

import com.github.crittscott.somestacks.client.ClientGestures;
import com.github.crittscott.somestacks.client.ClientServerSettings;
import com.github.crittscott.somestacks.network.ConfigSyncPkt;
import com.github.crittscott.somestacks.network.GestureStatePkt;
import com.github.crittscott.somestacks.util.StackMode;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

import javax.annotation.Nullable;

/**
 * Checks of the click decisions and state sync in {@link ClientGestures}, runnable without a client
 * singleton: air clicks state whether the crosshair is on a block instead of reading it.
 */
public final class ClientGestureChecks {
    private ClientGestureChecks() {}

    private record Click(
            int target,
            Item held,
            boolean shift,
            boolean modifier,
            StackMode mode,
            boolean consumed) {}

    /**
     * Only main-hand clicks that name a gesture are consumed, and every block click first sends its
     * mode and modifier state. To reproduce in-game: try plain extraction, modified deposit, Shift
     * torch rotation, and empty-hand permanence on each stack type, then repeat with an off-hand
     * item and on an ordinary block. Unclaimed clicks retain ordinary use. Toggle Permanent
     * reserves modified clicks against deposit and placement.
     *
     * @param helper the GameTest helper running this test
     * @param playerFactory gives a Survival fake player holding the given main-hand stack
     */
    public static void blockRulesRespectPrecedenceAndHands(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        var storage = placeStorage(helper, ORIGIN);
        var singles = placeSingles(helper, ORIGIN.east(3));
        var bars = placeBar(helper, ORIGIN.east(6));
        BlockPos ordinary = helper.absolutePos(ORIGIN.south(3));
        helper.getLevel().setBlock(ordinary, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        BlockPos[] targets = {
            storage.getBlockPos(), singles.getBlockPos(), bars.getBlockPos(), ordinary
        };
        List<Click> cases = new ArrayList<>();
        for (int target = 0; target < 4; target++) {
            for (Item held : new Item[] {Items.AIR, Items.APPLE}) {
                // Items.AIR is the registered singleton an empty hand holds.
                @SuppressWarnings("ReferenceEquality")
                boolean emptyHand = held == Items.AIR;
                cases.add(
                        new Click(target, held, false, false, StackMode.STORAGE_STACK, target < 3));
                cases.add(new Click(target, held, true, false, StackMode.STORAGE_STACK, false));
                cases.add(
                        new Click(target, held, false, true, StackMode.STORAGE_STACK, !emptyHand));
                cases.add(
                        new Click(
                                target,
                                held,
                                false,
                                true,
                                StackMode.TOGGLE_PERMANENT,
                                emptyHand && target == 0));
                cases.add(new Click(target, held, true, true, StackMode.STORAGE_STACK, false));
            }
            for (boolean modifier : new boolean[] {false, true}) {
                cases.add(
                        new Click(
                                target,
                                Items.REDSTONE_TORCH,
                                true,
                                modifier,
                                StackMode.STORAGE_STACK,
                                target < 2));
                cases.add(
                        new Click(
                                target,
                                Items.SOUL_TORCH,
                                true,
                                modifier,
                                StackMode.STORAGE_STACK,
                                target == 1));
            }
        }
        cases.add(new Click(0, Items.AIR, true, true, StackMode.TOGGLE_PERMANENT, true));
        cases.add(new Click(0, Items.REDSTONE_TORCH, true, true, StackMode.TOGGLE_PERMANENT, true));
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        ItemStack originalOffhand = player.getOffhandItem().copy();
        boolean originalShift = player.isShiftKeyDown();
        try (GestureStateScope scope = new GestureStateScope()) {
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.DIRT));
            for (Click click : cases) {
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(click.held()));
                player.setShiftKeyDown(click.shift());
                selectMode(click.mode());
                for (InteractionHand hand : InteractionHand.values()) {
                    boolean claimed =
                            ClientGestures.blockClick(
                                    player,
                                    helper.getLevel(),
                                    hand,
                                    targets[click.target()],
                                    click.modifier());
                    boolean expected = hand == InteractionHand.MAIN_HAND && click.consumed();
                    checkEquals(expected, claimed, "Cancellation for " + click + " / " + hand);
                    checkEquals(
                            new GestureStatePkt(click.mode(), click.modifier()),
                            scope.sent.get(scope.sent.size() - 1),
                            "State synced for " + click + " / " + hand);
                }
            }
            selectMode(StackMode.STORAGE_STACK);
            // Both clicked and adjacent destinations consume the same client gesture.
            placeSingles(helper, ORIGIN.north());
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.APPLE));
            assertConsumed(player, storage.getBlockPos());
            placeSingles(helper, ORIGIN.south(3).north());
            assertConsumed(player, ordinary);
        } finally {
            player.setShiftKeyDown(originalShift);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, originalOffhand);
        }
        helper.succeed();
    }

    /**
     * A modified top-face click on any stack is consumed whether its cells are empty, partly
     * occupied, or full; the server deposits or places the selected type above. To reproduce
     * in-game: modifier-click the top face of each stack type while holding an eligible item, with
     * its cells empty and then full. The held item is never used against the block.
     *
     * @param helper the GameTest helper running this test
     * @param playerFactory gives a Survival fake player holding the given main-hand stack
     */
    // The scope supplies the sender and restores gesture state on close; the body never reads it.
    @SuppressWarnings("try")
    public static void topFaceModifiedClicksAreConsumed(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        var storage = placeStorage(helper, ORIGIN);
        var singles = placeSingles(helper, ORIGIN.east(3));
        var bars = placeBar(helper, ORIGIN.east(6));
        ServerPlayer player = playerFactory.apply(new ItemStack(Items.APPLE));
        boolean originalShift = player.isShiftKeyDown();
        try (GestureStateScope scope = new GestureStateScope()) {
            player.setShiftKeyDown(false);
            selectMode(StackMode.STORAGE_STACK);
            for (var be : List.of(storage, singles, bars)) {
                // Identity picks the bars fixture entity out of the three being walked.
                @SuppressWarnings("ReferenceEquality")
                boolean isBars = be == bars;
                Item item = isBars ? firstBarItem() : Items.APPLE;
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
                assertConsumed(player, be.getBlockPos());
                be.getItems().setStackInSlot(0, new ItemStack(item));
                assertConsumed(player, be.getBlockPos());
                GameTestScaffold.fill(be, item);
                assertConsumed(player, be.getBlockPos());
            }
        } finally {
            player.setShiftKeyDown(originalShift);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
        helper.succeed();
    }

    private static void assertConsumed(ServerPlayer player, BlockPos pos) {
        check(
                ClientGestures.blockClick(
                        player, player.level(), InteractionHand.MAIN_HAND, pos, true),
                "Modified click at " + pos + " was not consumed");
    }

    /**
     * Air cycling distinguishes hit type and hand, skips disabled types, and always retains
     * permanence; a published server policy moves the selection off a type it disables. To
     * reproduce in-game: hold the modifier and click air with empty and occupied main hands, also
     * holding an off-hand item. Modes cycle only from the main hand, and disabled types are
     * skipped. Clicking a block must not cycle the mode. Then select Storage, have an operator
     * disable Storage and run /ss reload: the hotbar shows Singles mode.
     *
     * @param helper the GameTest helper running this test
     * @param playerFactory gives a Survival fake player holding the given main-hand stack
     */
    public static void airRulesAndDisabledModeCycling(
            GameTestHelper helper, Function<ItemStack, ServerPlayer> playerFactory) {
        ServerPlayer player = playerFactory.apply(ItemStack.EMPTY);
        ItemStack originalOffhand = player.getOffhandItem().copy();
        try (GestureStateScope scope = new GestureStateScope()) {
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.DIRT));
            for (boolean occupied : new boolean[] {false, true}) {
                player.setItemInHand(
                        InteractionHand.MAIN_HAND,
                        occupied ? new ItemStack(Items.APPLE) : ItemStack.EMPTY);
                for (boolean hittingBlock : new boolean[] {false, true}) {
                    for (boolean modifier : new boolean[] {false, true}) {
                        for (InteractionHand hand : InteractionHand.values()) {
                            var before = ClientGestures.currentMode();
                            boolean consumed =
                                    ClientGestures.airClick(player, hand, modifier, hittingBlock);
                            boolean cycles =
                                    hand == InteractionHand.MAIN_HAND && modifier && !hittingBlock;
                            checkEquals(cycles && occupied, consumed, "Air cancellation");
                            checkEquals(
                                    cycles,
                                    before != ClientGestures.currentMode(),
                                    "Air mode change");
                            checkEquals(
                                    new GestureStatePkt(
                                            ClientGestures.currentMode(), modifier, consumed),
                                    scope.sent.get(scope.sent.size() - 1),
                                    "Air state sync");
                        }
                    }
                }
            }
            for (int mask = 0; mask < 8; mask++) {
                publishEnabled(true, true, true);
                selectMode(StackMode.STORAGE_STACK);
                boolean storage = (mask & 1) != 0;
                publishEnabled(storage, (mask & 2) != 0, (mask & 4) != 0);
                // The modes that follow Storage in cycle order, Storage last when enabled.
                List<StackMode> expected = new ArrayList<>();
                if ((mask & 2) != 0) expected.add(StackMode.SINGLES_STACK);
                if ((mask & 4) != 0) expected.add(StackMode.BAR_STACK);
                expected.add(StackMode.TOGGLE_PERMANENT);
                if (storage) expected.add(StackMode.STORAGE_STACK);
                // A policy disabling the selected Storage moves the selection one step on.
                int start = storage ? 0 : 1;
                checkEquals(
                        storage ? StackMode.STORAGE_STACK : expected.get(0),
                        ClientGestures.currentMode(),
                        "Published policy selection " + mask);
                for (int step = 0; step < expected.size(); step++) {
                    ClientGestures.cycleMode();
                    checkEquals(
                            expected.get((start + step) % expected.size()),
                            ClientGestures.currentMode(),
                            "Disabled-mode cycle " + mask);
                }
                ClientGestures.cycleMode();
                checkEquals(
                        expected.get(start % expected.size()),
                        ClientGestures.currentMode(),
                        "Cycle wrap " + mask);
            }
            publishEnabled(true, true, true);
            selectMode(StackMode.STORAGE_STACK);
            publishEnabled(false, true, true);
            checkEquals(
                    StackMode.SINGLES_STACK,
                    ClientGestures.currentMode(),
                    "Published policy kept a disabled mode");
            publishEnabled(true, true, true);
            checkEquals(
                    StackMode.SINGLES_STACK,
                    ClientGestures.currentMode(),
                    "Published policy changed an enabled mode");
        } finally {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, originalOffhand);
        }
        helper.succeed();
    }

    /**
     * The empty-main-hand air gesture changes the interaction mode whatever the offhand holds. This
     * checks the predicate Fabric's {@code MinecraftMixin} consults; the mixin itself injects into
     * vanilla's private {@code startUseItem}, which no Fabric callback can drive, so its firing
     * stays a manual check. {@code /ssclienttest} drives Fabric's item-use callback.
     *
     * <p>To reproduce in-game: leave the main hand empty, hold an item in the offhand, and use the
     * empty-hand air gesture; the SomeStacks interaction mode still changes.
     *
     * @param helper the GameTest helper running this test
     * @param player the level's fake player; its hands are left empty afterwards
     */
    public static void emptyMainHandAirClickIgnoresOccupiedOffhand(
            GameTestHelper helper, ServerPlayer player) {
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        try {
            check(
                    ClientGestures.isEmptyMainHandAirClick(
                            player, BlockHitResult.miss(Vec3.ZERO, Direction.NORTH, BlockPos.ZERO)),
                    "Occupied offhand blocked empty-main-hand mode cycling");
        } finally {
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        }
        helper.succeed();
    }

    /**
     * Only changed mode/modifier state is sent, and a reconnect makes the next click send it again.
     * To reproduce in-game: with the Stack Modifier at open air, select Singles Stack; holding an
     * item and the modifier, click the top of an ordinary block, and a Singles Stack is placed.
     * Disconnect, rejoin the server, and without cycling repeat that click: a Singles Stack is
     * placed again, not a Storage Stack. Release the modifier and plain-click the new stack with an
     * empty hand: the item comes out into the hand.
     *
     * <p>That unchanged state is not resent is visible only to the packet sender, which this test
     * observes.
     *
     * @param helper the GameTest helper running this test
     */
    public static void gestureSyncSendsChangesAndResets(GameTestHelper helper) {
        try (GestureStateScope scope = new GestureStateScope()) {
            selectMode(StackMode.STORAGE_STACK);
            ClientGestures.syncState(false);
            ClientGestures.syncState(false);
            ClientGestures.syncState(true);
            ClientGestures.syncState(true);
            ClientGestures.cycleMode();
            ClientGestures.syncState(true);
            ClientGestures.syncState(true);
            ClientGestures.resetSync();
            ClientGestures.syncState(true);
            ClientGestures.syncState(true);
            ClientGestures.syncState(false);
            checkEquals(
                    List.of(
                            new GestureStatePkt(StackMode.STORAGE_STACK, false),
                            new GestureStatePkt(StackMode.STORAGE_STACK, true),
                            new GestureStatePkt(StackMode.SINGLES_STACK, true),
                            new GestureStatePkt(StackMode.SINGLES_STACK, true),
                            new GestureStatePkt(StackMode.SINGLES_STACK, false)),
                    scope.sent,
                    "Changed-only/reset packets");
        }
        helper.succeed();
    }

    /**
     * Publishes which stack types the server enables, with empty namespace lists, through the entry
     * point a received snapshot takes.
     */
    private static void publishEnabled(boolean storage, boolean singles, boolean bar) {
        ClientServerSettings.apply(
                new ConfigSyncPkt(storage, singles, bar, List.of(), List.of()), null);
    }

    private static void selectMode(StackMode mode) {
        for (int i = 0;
                i < StackMode.values().length && ClientGestures.currentMode() != mode;
                i++) {
            ClientGestures.cycleMode();
        }
        checkEquals(mode, ClientGestures.currentMode(), "Could not select enabled mode");
    }

    private static final class GestureStateScope implements AutoCloseable {
        private final List<CustomPacketPayload> sent = new ArrayList<>();
        @Nullable private final Consumer<CustomPacketPayload> previousSender;
        private final StackMode previousMode = ClientGestures.currentMode();

        private GestureStateScope() {
            publishEnabled(true, true, true);
            previousSender = ClientGestures.setSender(sent::add);
            ClientGestures.resetSync();
        }

        @Override
        public void close() {
            publishEnabled(true, true, true);
            selectMode(previousMode);
            SynchronizationChecks.restoreServerPolicy();
            ClientGestures.setSender(previousSender);
            ClientGestures.resetSync();
        }
    }
}
