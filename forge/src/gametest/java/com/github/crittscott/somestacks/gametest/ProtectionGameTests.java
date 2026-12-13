package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StackRun;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.server.ServerGestureState;
import com.github.crittscott.somestacks.server.WorldEdits;
import com.github.crittscott.somestacks.util.StackMode;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * How the mod meets Forge's own protection events: a click's item-use and block-use answers, both
 * positions of an adjacent deposit, a placement veto that only Forge's place event reports, and the
 * neighbor updates, reentrancy, and block snapshot capture around a checked placement.
 *
 * <p>These post the Forge events themselves, so they cover the order a consult and the commit that
 * follows must agree on.
 */
@GameTestHolder(SomeStacksCommon.MODID)
@PrefixGameTestTemplate(false)
public final class ProtectionGameTests {
    private ProtectionGameTests() {}

    /** Ticks a test watching a hopper against a stack may run, with room to spare. */
    private static final int BACK_OFF_TIMEOUT_TICKS = 140;

    /** How long a hopper feeds a vetoed pile before its trials are counted. */
    private static final int HOPPER_WATCH_TICKS = 80;

    /** How long a hopper feeds an obstructed column before its trials are counted. */
    private static final int OBSTRUCTED_WATCH_TICKS = 40;

    /** Bars the stack above a column holds. */
    private static final int UPPER_BARS = 8;

    /**
     * Forge permission fixture: a RightClickBlock listener at an existing Storage block denies only
     * item use. Stack gestures are the block's own use, so a dirt deposit and an extraction both
     * still succeed. The block-use half is {@link
     * InteractionChecks#blockUseDenialFreezesStackGestures}.
     *
     * <p>To check manually, use a protection rule or test listener that denies item use at the
     * stack while allowing block use: V-deposit dirt, then release V and extract it; both work.
     *
     * @param helper the GameTest helper running this test
     */
    // The player scope only restores the fake player and session state on close; the body never
    // reads it.
    @SuppressWarnings("try")
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void itemUseDenialLeavesStackGesturesWorking(GameTestHelper helper) {
        var storage = GameTestScaffold.placeStorage(helper, ORIGIN);
        storage.getItems().setStackInSlot(0, new ItemStack(Items.STONE, 3));
        var player = FakePlayerFactory.getMinecraft(helper.getLevel());
        // The listener matches the fixture's own live player object, so identity is the meaning.
        @SuppressWarnings("ReferenceEquality")
        Consumer<PlayerInteractEvent.RightClickBlock> deny =
                event -> {
                    if (event.getEntity() == player
                            && event.getPos().equals(storage.getBlockPos())) {
                        event.setUseItem(Event.Result.DENY);
                    }
                };
        MinecraftForge.EVENT_BUS.addListener(deny);
        try (InteractionChecks.PlayerScope scope = new InteractionChecks.PlayerScope(player)) {
            var hit = InteractionChecks.aim(player, storage.getBlockPos(), 0.2, 0.2);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT));
            ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
            InteractionChecks.use(player, InteractionHand.MAIN_HAND, hit);
            checkEquals(
                    1,
                    GameTestScaffold.count(storage.getItems(), Items.DIRT),
                    "Item denial blocked deposit");
            ServerGestureState.set(player, StackMode.STORAGE_STACK, false);
            InteractionChecks.use(player, InteractionHand.MAIN_HAND, hit);
            checkEquals(
                    Items.STONE,
                    player.getMainHandItem().getItem(),
                    "Item denial blocked extraction");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(deny);
        }
        helper.succeed();
    }

    /**
     * Native adjacent-deposit fixture: put stone west of an empty Singles block and aim through the
     * stone's east face toward its bottom cell. A Forge RightClickBlock listener denying block use
     * is applied first at the clicked stone and then at the Singles destination. Either veto
     * prevents deposit; allowing both deposits one stone.
     *
     * <p>To check manually, put an existing Singles block east of a stone block and aim through
     * that face while V-depositing stone. Configure protection to deny interaction at the clicked
     * block, then only at the destination, then at neither. Only the last configuration deposits;
     * loader-exact callback vetoes require a test listener if the protection mod lacks separate
     * rules.
     *
     * @param helper the GameTest helper running this test
     */
    // The player scope only restores the fake player and session state on close; the body never
    // reads it.
    @SuppressWarnings("try")
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void nativeAdjacentDepositConsultsBothPositions(GameTestHelper helper) {
        var singles = GameTestScaffold.placeSingles(helper, ORIGIN);
        BlockPos destination = singles.getBlockPos();
        BlockPos clicked = destination.west();
        helper.getLevel().setBlock(clicked, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        var player = FakePlayerFactory.getMinecraft(helper.getLevel());
        for (BlockPos denied : new BlockPos[] {clicked, destination}) {
            // The listener matches the fixture's own live player object, so identity is the
            // meaning.
            @SuppressWarnings("ReferenceEquality")
            Consumer<PlayerInteractEvent.RightClickBlock> veto =
                    event -> {
                        if (event.getEntity() == player && event.getPos().equals(denied))
                            event.setUseBlock(Event.Result.DENY);
                    };
            MinecraftForge.EVENT_BUS.addListener(veto);
            try (InteractionChecks.PlayerScope scope = new InteractionChecks.PlayerScope(player)) {
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE));
                ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
                var hit = InteractionChecks.aim(player, clicked, 0.125, 0.125);
                ForgeHooks.onRightClickBlock(
                        player,
                        InteractionHand.MAIN_HAND,
                        clicked,
                        new BlockHitResult(hit.getLocation(), Direction.EAST, clicked, false));
                checkEquals(
                        0,
                        GameTestScaffold.count(singles.getItems(), Items.STONE),
                        "Denied adjacent deposit");
            } finally {
                MinecraftForge.EVENT_BUS.unregister(veto);
            }
        }
        try (InteractionChecks.PlayerScope scope = new InteractionChecks.PlayerScope(player)) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE));
            ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
            var hit = InteractionChecks.aim(player, clicked, 0.125, 0.125);
            ForgeHooks.onRightClickBlock(
                    player,
                    InteractionHand.MAIN_HAND,
                    clicked,
                    new BlockHitResult(hit.getLocation(), Direction.EAST, clicked, false));
            checkEquals(
                    1,
                    GameTestScaffold.count(singles.getItems(), Items.STONE),
                    "Allowed adjacent deposit");
        }
        helper.succeed();
    }

    /**
     * To reproduce: inside a claim that refuses placement by the {@code [SomeStacks]} automation
     * actor, fill a Storage Stack and feed it from a hopper. The claim refuses the growth, no block
     * appears, and the hopper keeps its items. Remove the claim and the stack grows about a second
     * later.
     *
     * <p>Internally a Forge {@code EntityPlaceEvent} listener stands in for the claim. Within one
     * tick, the first simulated offer to the headroom tries the placement once and is refused; the
     * commit and every later headroom offer in that tick are refused without another placement
     * event, and nothing schedules a pass at the pile. On the next tick, with the listener
     * allowing, the refusal still holds. Once {@link StackRun#AUTOMATION_GROWTH_RETRY_TICKS} have
     * passed, a simulation and its commit grow the pile with one trial and one placement, and a
     * simulation for the block above that tries the new headroom afresh.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE, timeoutTicks = BACK_OFF_TIMEOUT_TICKS)
    public static void vetoedAutomationGrowthBacksOff(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        StorageStackBE storage = fullStorage(helper);
        Block block = storage.getBlockState().getBlock();
        BlockPos base = storage.getBlockPos();
        BlockPos above = base.above();
        List<BlockPos> events = new ArrayList<>();
        boolean[] deny = {true};
        // The stand-in claim covers this test's one live level, not an equal one.
        @SuppressWarnings("ReferenceEquality")
        Consumer<BlockEvent.EntityPlaceEvent> claim =
                event -> {
                    BlockPos pos = event.getPos();
                    if (event.getLevel() == level
                            && pos.getX() == base.getX()
                            && pos.getZ() == base.getZ()
                            && pos.getY() > base.getY()) {
                        events.add(pos.immutable());
                        if (deny[0]) {
                            event.setCanceled(true);
                        }
                    }
                };
        GameTestScaffold.Automation hopper = ForgeGameTestSupport.automation(storage);
        ItemStack offered = new ItemStack(Items.STONE, 4);
        int headroom = StorageStackBE.SLOTS;
        // Past the setup's own scheduled pass, so a pass found later was scheduled by the veto.
        helper.runAfterDelay(
                2,
                () -> {
                    MinecraftForge.EVENT_BUS.addListener(claim);
                    whileListening(
                            claim,
                            () -> {
                                checkEquals(
                                        4,
                                        hopper.insert(headroom, offered, true).getCount(),
                                        "Simulation promised a vetoed growth");
                                checkEquals(1, events.size(), "Vetoed growth trials");
                                checkEquals(above, events.get(0), "Trial position");
                                checkEquals(
                                        4,
                                        hopper.insert(headroom, offered, false).getCount(),
                                        "Vetoed growth accepted items");
                                checkEquals(
                                        4,
                                        hopper.insert(headroom + 1, offered, false).getCount(),
                                        "Second headroom slot accepted items");
                                checkEquals(1, events.size(), "Refused growth was tried again");
                                check(level.getBlockState(above).isAir(), "Vetoed block placed");
                                check(
                                        !level.getBlockTicks().hasScheduledTick(base, block),
                                        "Undoing the trial scheduled a pass at the pile");
                            });
                    helper.runAfterDelay(
                            1,
                            () ->
                                    whileListening(
                                            claim,
                                            () -> {
                                                deny[0] = false;
                                                checkEquals(
                                                        4,
                                                        hopper.insert(headroom, offered, true)
                                                                .getCount(),
                                                        "Refused growth retried within its wait");
                                                checkEquals(
                                                        1,
                                                        events.size(),
                                                        "Refused growth was tried within its wait");
                                            }));
                    helper.runAfterDelay(
                            StackRun.AUTOMATION_GROWTH_RETRY_TICKS + 1,
                            () -> {
                                whileListening(
                                        claim,
                                        () -> {
                                            checkEquals(
                                                    0,
                                                    hopper.insert(headroom, offered, true)
                                                            .getCount(),
                                                    "Allowed growth refused after the wait");
                                            checkEquals(
                                                    0,
                                                    hopper.insert(headroom, offered, false)
                                                            .getCount(),
                                                    "Allowed growth refused its commit");
                                            checkEquals(
                                                    3,
                                                    events.size(),
                                                    "Growth took other than one trial and one"
                                                            + " placement");
                                            int next = StorageStackBE.SLOTS * 2;
                                            hopper.insert(next, offered, true);
                                            checkEquals(
                                                    4,
                                                    events.size(),
                                                    "New headroom was not tried afresh");
                                            checkEquals(
                                                    above.above(),
                                                    events.get(3),
                                                    "Fresh trial position");
                                        });
                                MinecraftForge.EVENT_BUS.unregister(claim);
                                helper.assertBlockPresent(block, ORIGIN.above());
                                helper.succeed();
                            });
                });
    }

    /**
     * To reproduce: inside a claim that refuses placement by the {@code [SomeStacks]} automation
     * actor, fill a Storage Stack and put a hopper beside it, facing into it, holding a stack of
     * stone. Over the next several seconds the stack does not grow, the hopper keeps all its stone,
     * and nothing drops; the claim is asked about once a second rather than on every hopper
     * transfer.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE, timeoutTicks = BACK_OFF_TIMEOUT_TICKS)
    public static void vetoedHopperKeepsItsItemsAndBacksOff(GameTestHelper helper) {
        StorageStackBE storage = fullStorage(helper);
        BlockPos above = storage.getBlockPos().above();
        int[] attempts = {0};
        Consumer<BlockEvent.EntityPlaceEvent> claim = placeListener(helper, above, attempts, true);
        HopperBlockEntity hopper = hopperInto(helper, ORIGIN, new ItemStack(Items.STONE, 64));
        MinecraftForge.EVENT_BUS.addListener(claim);
        helper.runAfterDelay(
                HOPPER_WATCH_TICKS,
                () -> {
                    MinecraftForge.EVENT_BUS.unregister(claim);
                    checkEquals(64, hopper.getItem(0).getCount(), "Hopper lost stone");
                    checkEquals(
                            0,
                            GameTestScaffold.droppedNear(helper, above, Items.STONE),
                            "Stone dropped");
                    check(helper.getLevel().getBlockState(above).isAir(), "Vetoed block placed");
                    check(attempts[0] >= 1, "The hopper never offered the headroom");
                    check(
                            attempts[0]
                                    <= HOPPER_WATCH_TICKS / StackRun.AUTOMATION_GROWTH_RETRY_TICKS
                                            + 1,
                            "Vetoed growth tried too often: " + attempts[0]);
                    helper.succeed();
                });
    }

    /**
     * To reproduce: fill a Storage Stack and put a hopper beside it, facing into it, holding stone.
     * The stack grows by one block holding the stone the hopper gave.
     *
     * <p>Internally the placement event is posted exactly twice for that growth: once for the
     * hopper's simulated offer and once for the real placement, since the commit trusts the
     * simulation's answer from the same tick.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE, timeoutTicks = BACK_OFF_TIMEOUT_TICKS)
    public static void allowedTrialGrowsWithOneTrial(GameTestHelper helper) {
        StorageStackBE storage = fullStorage(helper);
        BlockPos above = storage.getBlockPos().above();
        int[] attempts = {0};
        Consumer<BlockEvent.EntityPlaceEvent> claim = placeListener(helper, above, attempts, false);
        HopperBlockEntity hopper = hopperInto(helper, ORIGIN, new ItemStack(Items.STONE, 64));
        MinecraftForge.EVENT_BUS.addListener(claim);
        // Ends before the test's timeout, so a pile that never grows still unregisters the claim.
        long deadline = helper.getLevel().getGameTime() + HOPPER_WATCH_TICKS;
        helper.succeedWhen(() -> {
            if (!(helper.getLevel().getBlockEntity(above) instanceof StorageStackBE grown)) {
                if (helper.getLevel().getGameTime() > deadline) {
                    MinecraftForge.EVENT_BUS.unregister(claim);
                }
                throw new GameTestAssertException("Pile has not grown yet");
            }
            MinecraftForge.EVENT_BUS.unregister(claim);
            int stored = GameTestScaffold.count(grown.getItems(), Items.STONE);
            check(stored >= 1, "Grown block holds no stone");
            checkEquals(64, stored + hopper.getItem(0).getCount(), "Stone not conserved");
            checkEquals(2, attempts[0], "Placement events for one growth");
        });
    }

    /**
     * To reproduce: fill a Singles Stack, stand a mob that does not move on top of it, and put a
     * hopper beside it, facing into it, holding stone. Nothing grows and the hopper keeps its
     * stone; a claim mod logging placement attempts sees none. Remove the mob and the column grows
     * with the next transfer.
     *
     * <p>Internally a counting {@code EntityPlaceEvent} listener sees no event while the mob stands
     * there, because the trial placement comes after the per-cell obstruction check; once the mob
     * is gone, growth posts exactly two events, the trial and the placement.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE, timeoutTicks = BACK_OFF_TIMEOUT_TICKS)
    public static void obstructedSinglesColumnRunsNoTrial(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        SinglesStackBE singles = GameTestScaffold.placeSingles(helper, ORIGIN);
        for (int slot = 0; slot < SinglesStackBE.SLOTS; slot++) {
            singles.getItems().setStackInSlot(slot, new ItemStack(Items.STONE));
        }
        BlockPos above = singles.getBlockPos().above();
        Cow cow = Objects.requireNonNull(EntityType.COW.create(level), "Could not create cow");
        cow.setNoAi(true);
        cow.moveTo(above.getX() + 0.5, above.getY(), above.getZ() + 0.5, 0.0F, 0.0F);
        check(level.addFreshEntity(cow), "Could not add cow");
        checkEquals(
                SinglesStackBE.SLOTS * 2,
                ForgeGameTestSupport.automation(singles).slots(),
                "The mob removed the headroom");
        int[] attempts = {0};
        Consumer<BlockEvent.EntityPlaceEvent> claim = placeListener(helper, above, attempts, false);
        HopperBlockEntity hopper = hopperInto(helper, ORIGIN, new ItemStack(Items.STONE, 64));
        MinecraftForge.EVENT_BUS.addListener(claim);
        helper.runAfterDelay(
                OBSTRUCTED_WATCH_TICKS,
                () -> {
                    try {
                        checkEquals(0, attempts[0], "An obstructed growth was tried");
                        check(level.getBlockState(above).isAir(), "Obstructed column grew");
                        checkEquals(64, hopper.getItem(0).getCount(), "Hopper lost stone");
                    } catch (RuntimeException exception) {
                        MinecraftForge.EVENT_BUS.unregister(claim);
                        cow.discard();
                        throw exception;
                    }
                    cow.discard();
                    long deadline =
                            level.getGameTime() + StackRun.AUTOMATION_GROWTH_RETRY_TICKS + 10;
                    helper.succeedWhen(() -> {
                        if (level.getGameTime() > deadline) {
                            MinecraftForge.EVENT_BUS.unregister(claim);
                            throw new GameTestAssertException(
                                    "Column did not grow once the mob left");
                        }
                        check(
                                level.getBlockState(above).is(singles.getBlockState().getBlock()),
                                "Column has not grown yet");
                        MinecraftForge.EVENT_BUS.unregister(claim);
                        checkEquals(2, attempts[0], "Placement events for one growth");
                    });
                });
    }

    /**
     * To reproduce: fill a Bar Stack column and put a second Bar Stack with a few bars one block
     * above its top, leaving one empty space between them. Feed the column from a hopper, inside a
     * claim that refuses the automation actor and then outside it. The upper stack keeps its block
     * and all its bars both times.
     *
     * <p>Internally a growth simulation at each of two such columns tries the placement under the
     * upper stack and undoes it, with the listener refusing at one and allowing at the other. The
     * undone block does not collapse the stack above it.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void growthTrialLeavesTheBarStackAboveStanding(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Item bar = GameTestScaffold.firstBarItem();
        BarStackBE vetoed = fullBar(helper, new BlockPos(1, 1, 2), bar);
        BarStackBE allowed = fullBar(helper, new BlockPos(4, 1, 2), bar);
        BarStackBE vetoedUpper = upperBar(helper, new BlockPos(1, 3, 2), bar);
        BarStackBE allowedUpper = upperBar(helper, new BlockPos(4, 3, 2), bar);
        BlockPos vetoedSpot = vetoed.getBlockPos().above();
        BlockPos allowedSpot = allowed.getBlockPos().above();
        int[] attempts = {0};
        // The stand-in claim covers this test's one live level, not an equal one.
        @SuppressWarnings("ReferenceEquality")
        Consumer<BlockEvent.EntityPlaceEvent> claim =
                event -> {
                    if (event.getLevel() == level
                            && (event.getPos().equals(vetoedSpot)
                                    || event.getPos().equals(allowedSpot))) {
                        attempts[0]++;
                        if (event.getPos().equals(vetoedSpot)) {
                            event.setCanceled(true);
                        }
                    }
                };
        MinecraftForge.EVENT_BUS.addListener(claim);
        whileListening(
                claim,
                () -> {
                    checkEquals(
                            1,
                            ForgeGameTestSupport.automation(vetoed)
                                    .insert(BarStackBE.SLOTS, new ItemStack(bar), true)
                                    .getCount(),
                            "Vetoed trial promised growth");
                    checkEquals(
                            0,
                            ForgeGameTestSupport.automation(allowed)
                                    .insert(BarStackBE.SLOTS, new ItemStack(bar), true)
                                    .getCount(),
                            "Allowed trial refused growth");
                });
        MinecraftForge.EVENT_BUS.unregister(claim);
        checkEquals(2, attempts[0], "Growth trials");
        checkUpperIntact(helper, vetoedUpper, bar, "Vetoed: ");
        checkUpperIntact(helper, allowedUpper, bar, "Allowed: ");
        helper.runAfterDelay(
                2,
                () -> {
                    checkUpperIntact(helper, vetoedUpper, bar, "Vetoed, later: ");
                    checkUpperIntact(helper, allowedUpper, bar, "Allowed, later: ");
                    check(level.getBlockState(vetoedSpot).isAir(), "Vetoed trial left a block");
                    check(level.getBlockState(allowedSpot).isAir(), "Allowed trial left a block");
                    helper.succeed();
                });
    }

    /** Runs {@code body}, unregistering {@code claim} if it throws. */
    private static void whileListening(Object claim, Runnable body) {
        try {
            body.run();
        } catch (RuntimeException exception) {
            MinecraftForge.EVENT_BUS.unregister(claim);
            throw exception;
        }
    }

    /** A Storage Stack at {@link GameTestScaffold#ORIGIN} with every slot holding 64 dirt. */
    private static StorageStackBE fullStorage(GameTestHelper helper) {
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, ORIGIN);
        for (int slot = 0; slot < StorageStackBE.SLOTS; slot++) {
            storage.getItems().setStackInSlot(slot, new ItemStack(Items.DIRT, 64));
        }
        return storage;
    }

    /**
     * A place listener for {@code pos} in this test's level that counts events and refuses them
     * when {@code deny} is set.
     */
    // The stand-in claim covers this test's one live level, not an equal one.
    @SuppressWarnings("ReferenceEquality")
    private static Consumer<BlockEvent.EntityPlaceEvent> placeListener(
            GameTestHelper helper, BlockPos pos, int[] attempts, boolean deny) {
        ServerLevel level = helper.getLevel();
        return event -> {
            if (event.getLevel() == level && event.getPos().equals(pos)) {
                attempts[0]++;
                if (deny) {
                    event.setCanceled(true);
                }
            }
        };
    }

    /**
     * A hopper west of {@code target}, facing into it and holding {@code contents}; beside the
     * stack rather than on it, so the space above stays open for growth.
     */
    private static HopperBlockEntity hopperInto(
            GameTestHelper helper, BlockPos target, ItemStack contents) {
        BlockPos pos = target.west();
        helper.setBlock(
                pos,
                Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST));
        if (!(helper.getBlockEntity(pos) instanceof HopperBlockEntity hopper)) {
            throw new GameTestAssertException("No hopper placed at " + pos);
        }
        hopper.setItem(0, contents);
        return hopper;
    }

    /** A Bar Stack at {@code relative} with every slot holding one {@code bar}. */
    private static BarStackBE fullBar(GameTestHelper helper, BlockPos relative, Item bar) {
        BarStackBE column = GameTestScaffold.placeBar(helper, relative);
        for (int slot = 0; slot < BarStackBE.SLOTS; slot++) {
            column.getItems().setStackInSlot(slot, new ItemStack(bar));
        }
        return column;
    }

    /** A Bar Stack at {@code relative} holding {@link #UPPER_BARS} bars from its first slot. */
    private static BarStackBE upperBar(GameTestHelper helper, BlockPos relative, Item bar) {
        BarStackBE upper = GameTestScaffold.placeBar(helper, relative);
        for (int slot = 0; slot < UPPER_BARS; slot++) {
            upper.getItems().setStackInSlot(slot, new ItemStack(bar));
        }
        return upper;
    }

    private static void checkUpperIntact(
            GameTestHelper helper, BarStackBE upper, Item bar, String name) {
        check(
                !upper.isRemoved()
                        && helper.getLevel()
                                .getBlockState(upper.getBlockPos())
                                .is(upper.getBlockState().getBlock()),
                name + "the stack above lost its block");
        checkEquals(
                UPPER_BARS,
                GameTestScaffold.count(upper.getItems(), bar),
                name + "the stack above lost bars");
    }

    /**
     * To reproduce: put an observer facing the spot above a stone block, and a sculk sensor nearby.
     * Where a protection mod refuses placement, select Storage and modifier-click the top of the
     * stone holding dirt: no stack appears, and neither the observer nor the sensor reacts. Where
     * placement is allowed, the same click places the stack, and both react.
     *
     * <p>Internally it places an empty Storage Stack into air through {@code
     * WorldEdits.placeChecked} under a Forge {@code EntityPlaceEvent} listener that cancels it, and
     * asserts that no neighbor notification is posted before or after the refusal, no game event is
     * emitted, the air is restored, and no snapshot capture state is left behind; with the listener
     * allowing it, the placement notifies neighbors only after the event accepted it.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void stackPlacementNotifiesNeighborsOnlyOnceAccepted(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(ORIGIN);
        BlockState stack = CommonRegistry.STORAGE_STACK_BLOCK.get().defaultBlockState();
        int[] neighbors = {0};
        boolean[] deny = {true};
        // The listener matches the fixture's own live level object, so identity is the meaning.
        @SuppressWarnings("ReferenceEquality")
        Consumer<BlockEvent.NeighborNotifyEvent> observe =
                event -> {
                    if (event.getLevel() == level && event.getPos().equals(target)) neighbors[0]++;
                };
        // The listener matches the fixture's own live level object, so identity is the meaning.
        @SuppressWarnings("ReferenceEquality")
        Consumer<BlockEvent.EntityPlaceEvent> placement =
                event -> {
                    if (event.getLevel() == level && event.getPos().equals(target)) {
                        checkEquals(0, neighbors[0], "Placement published before acceptance");
                        if (deny[0]) {
                            event.setCanceled(true);
                        }
                    }
                };
        MinecraftForge.EVENT_BUS.addListener(observe);
        MinecraftForge.EVENT_BUS.addListener(placement);
        try {
            var player = FakePlayerFactory.getMinecraft(level);
            try (var events = new WorldEditChecks.EventProbe(level, target)) {
                check(level.getBlockState(target).isAir(), "Fixture target is not air");
                check(
                        !WorldEdits.placeChecked(
                                player, level, target, stack, Direction.DOWN, Shapes.block()),
                        "Denied placement accepted");
                events.expectNone();
                check(level.getBlockState(target).isAir(), "Denied placement left a block");
                checkEquals(0, neighbors[0], "Denied placement notified neighbors");
                check(
                        !level.captureBlockSnapshots
                                && !level.restoringBlockSnapshots
                                && level.capturedBlockSnapshots.isEmpty(),
                        "Snapshot state leaked");
            }
            deny[0] = false;
            check(
                    WorldEdits.placeChecked(
                            player, level, target, stack, Direction.DOWN, Shapes.block()),
                    "Accepted placement rejected");
            check(neighbors[0] > 0, "Accepted placement never notified neighbors");
            helper.assertBlockPresent(CommonRegistry.STORAGE_STACK_BLOCK.get(), ORIGIN);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(observe);
            MinecraftForge.EVENT_BUS.unregister(placement);
        }
        helper.succeed();
    }

    /**
     * No in-game form: both halves need another mod acting from inside Forge's placement machinery.
     * It guards that {@code WorldEdits.placeChecked} refuses a nested call made from inside an
     * {@code EntityPlaceEvent} listener while the outer placement still succeeds, and that it
     * refuses to run while another party has {@code captureBlockSnapshots} set, leaving that
     * party's capture flag as it was.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void placementRefusesReentrancyAndForeignCapture(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(ORIGIN);
        var player = FakePlayerFactory.getMinecraft(level);
        // The listener matches the fixture's own live level object, so identity is the meaning.
        @SuppressWarnings("ReferenceEquality")
        Consumer<BlockEvent.EntityPlaceEvent> listener =
                event -> {
                    if (event.getLevel() == level && event.getPos().equals(target)) {
                        check(
                                !WorldEdits.placeChecked(
                                        player,
                                        level,
                                        target.east(),
                                        Blocks.STONE.defaultBlockState(),
                                        Direction.DOWN,
                                        Blocks.STONE
                                                .defaultBlockState()
                                                .getCollisionShape(
                                                        level,
                                                        target.east(),
                                                        CollisionContext.empty())),
                                "Reentrant placement accepted");
                    }
                };
        MinecraftForge.EVENT_BUS.addListener(listener);
        try {
            check(
                    WorldEdits.placeChecked(
                            player,
                            level,
                            target,
                            Blocks.STONE.defaultBlockState(),
                            Direction.DOWN,
                            Blocks.STONE
                                    .defaultBlockState()
                                    .getCollisionShape(level, target, CollisionContext.empty())),
                    "Outer placement failed");
            level.captureBlockSnapshots = true;
            check(
                    !WorldEdits.placeChecked(
                            player,
                            level,
                            target.east(),
                            Blocks.STONE.defaultBlockState(),
                            Direction.DOWN,
                            Blocks.STONE
                                    .defaultBlockState()
                                    .getCollisionShape(
                                            level, target.east(), CollisionContext.empty())),
                    "Foreign capture accepted");
            check(level.captureBlockSnapshots, "Foreign capture changed");
        } finally {
            level.captureBlockSnapshots = false;
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        helper.succeed();
    }
}
