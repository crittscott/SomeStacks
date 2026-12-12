package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.server.EditAuthority;
import com.github.crittscott.somestacks.server.ServerGestureState;
import com.github.crittscott.somestacks.server.WorldEdits;
import com.github.crittscott.somestacks.util.StackMode;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import javax.annotation.Nullable;

/**
 * How the mod meets Fabric's own protection hooks: the block-use and break callbacks a claim or
 * logging mod listens to, reached with the right actor and original block on each removal, and
 * consulted only for clicks that really happened. Also the fixture those callbacks give the shared
 * checks' block-use and removal refusals ({@link #withBlockUseVeto}, {@link #withRemovalVeto}).
 */
public final class ProtectionGameTests implements FabricGameTest {
    @Nullable private static ServerPlayer deniedPlayer;
    @Nullable private static BlockPos deniedPosition;
    @Nullable private static BlockPos automatedRemovalPosition;
    @Nullable private static ServerLevel removalLevel;
    private static boolean denyRemoval;
    private static final List<RemovalNotice> removalNotices = new ArrayList<>();

    private record RemovalNotice(
            String phase, Player actor, BlockState state, @Nullable BlockEntity entity) {}

    static {
        registerFixtureCallbacks();
    }

    /**
     * Registers the use veto and the break callbacks the tests arm through the static fixture
     * fields; runs once from the static initializer.
     */
    // The callbacks match the fixture's own live player, level, and block entity objects, so
    // identity is the meaning.
    @SuppressWarnings("ReferenceEquality")
    private static void registerFixtureCallbacks() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) ->
                player == deniedPlayer && hit.getBlockPos().equals(deniedPosition)
                        ? InteractionResult.FAIL
                        : InteractionResult.PASS);
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            if (level != removalLevel || !pos.equals(automatedRemovalPosition)) return true;
            removalNotices.add(new RemovalNotice("before", player, state, blockEntity));
            return !denyRemoval;
        });
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (level == removalLevel && pos.equals(automatedRemovalPosition)) {
                removalNotices.add(new RemovalNotice("after", player, state, blockEntity));
                check(level.getBlockEntity(pos) != blockEntity, "AFTER ran before entity removal");
            }
        });
        PlayerBlockBreakEvents.CANCELED.register((level, player, pos, state, blockEntity) -> {
            if (level == removalLevel && pos.equals(automatedRemovalPosition)) {
                removalNotices.add(new RemovalNotice("canceled", player, state, blockEntity));
                check(
                        level.getBlockEntity(pos) == blockEntity,
                        "CANCELED lost the original entity");
            }
        });
    }

    /**
     * To reproduce: deny automated cleanup through a protection mod, then allow it. The empty stack
     * stays on veto; Fabric listeners receive BEFORE/CANCELED or BEFORE/AFTER with the [SomeStacks]
     * fake player and original block entity. A nearby sculk sensor receives only the accepted
     * destruction vibration.
     *
     * @param helper the GameTest helper running this test
     */
    // PMD.UnusedAssignment: the fixture fields assigned here are read by the registered fixture
    // callbacks during the click or removal, which PMD's flow analysis cannot see.
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    @SuppressWarnings("PMD.UnusedAssignment")
    public void automatedRemovalUsesNativeActorAndHonorsVeto(GameTestHelper helper) {
        StorageStackBE stack = GameTestScaffold.placeStorage(helper, ORIGIN);
        BlockPos target = stack.getBlockPos();
        BlockState state = helper.getLevel().getBlockState(target);
        ServerPlayer actor = FakePlayer.get(helper.getLevel(), EditAuthority.AUTOMATION_PROFILE);
        automatedRemovalPosition = target;
        removalLevel = helper.getLevel();
        denyRemoval = true;
        removalNotices.clear();
        try (var events = new WorldEditChecks.EventProbe(helper.getLevel(), target)) {
            // Fabric's FakePlayer.get caches one live player per level and profile; identity is
            // the check.
            @SuppressWarnings("ReferenceEquality")
            boolean nativeActor = WorldEdits.automationActor(helper.getLevel()) == actor;
            check(
                    nativeActor,
                    "Automation does not use Fabric's native actor with the shared profile");
            WorldEditChecks.outsideTheBorder(
                    helper,
                    () -> {
                        check(
                                !WorldEdits.removeChecked(null, helper.getLevel(), target),
                                "Protected removal was accepted");
                        checkEquals(
                                0,
                                removalNotices.size(),
                                "Protected removal invoked break callbacks");
                        events.expectNone();
                    });
            check(
                    !WorldEdits.removeChecked(null, helper.getLevel(), target),
                    "Vetoed removal was accepted");
            expectRemovalNotices(actor, state, stack, "before", "canceled");
            events.expectNone();
            helper.assertBlockPresent(CommonRegistry.STORAGE_STACK_BLOCK.get(), ORIGIN);
            denyRemoval = false;
            check(
                    WorldEdits.removeChecked(null, helper.getLevel(), target),
                    "Allowed removal was rejected");
            expectRemovalNotices(actor, state, stack, "before", "after");
            events.expectOne(GameEvent.BLOCK_DESTROY, actor, state);
            helper.assertBlockNotPresent(CommonRegistry.STORAGE_STACK_BLOCK.get(), ORIGIN);
            check(
                    !WorldEdits.removeChecked(null, helper.getLevel(), target),
                    "Unchanged air reported successful removal");
            expectRemovalNotices(actor, Blocks.AIR.defaultBlockState(), null, "before");
            events.expectNone();
        } finally {
            automatedRemovalPosition = null;
            removalLevel = null;
            denyRemoval = false;
            removalNotices.clear();
        }
        helper.succeed();
    }

    /**
     * Runs {@code scenario} with this class's default-phase {@code UseBlockCallback} returning
     * {@code FAIL} for the player at the position its deny adapter names, until its allow adapter
     * clears it. The callback runs before the mod's own late-phase one, as a protection mod's
     * would.
     *
     * @param scenario the check, given the deny and allow adapters
     */
    // PMD.UnusedAssignment: the fixture fields assigned here are read by the registered fixture
    // callback during the scenario's clicks, which PMD's flow analysis cannot see.
    @SuppressWarnings("PMD.UnusedAssignment")
    static void withBlockUseVeto(
            BiConsumer<BiConsumer<ServerPlayer, BlockPos>, Runnable> scenario) {
        Runnable clear =
                () -> {
                    deniedPlayer = null;
                    deniedPosition = null;
                };
        try {
            scenario.accept(
                    (player, pos) -> {
                        deniedPlayer = player;
                        deniedPosition = pos;
                    },
                    clear);
        } finally {
            clear.run();
        }
    }

    /**
     * Runs {@code scenario} with this class's {@code PlayerBlockBreakEvents.BEFORE} callback
     * refusing every removal at the position its deny adapter names, until its allow adapter clears
     * it.
     *
     * @param scenario the check, given the deny and allow adapters
     */
    static void withRemovalVeto(BiConsumer<BiConsumer<ServerLevel, BlockPos>, Runnable> scenario) {
        Runnable clear =
                () -> {
                    removalLevel = null;
                    automatedRemovalPosition = null;
                    denyRemoval = false;
                    removalNotices.clear();
                };
        try {
            scenario.accept(
                    (level, pos) -> {
                        removalLevel = level;
                        automatedRemovalPosition = pos;
                        denyRemoval = true;
                        removalNotices.clear();
                    },
                    clear);
        } finally {
            clear.run();
        }
    }

    /**
     * To reproduce: with a protection or logging mod listening to Fabric block breaks, extract the
     * last bar from a Bar Stack. The removal reaches BEFORE and AFTER as the extracting player,
     * with the original block state and block entity.
     *
     * @param helper the GameTest helper running this test
     */
    // PMD.UnusedAssignment: the fixture fields assigned here are read by the registered fixture
    // callbacks during the click or removal, which PMD's flow analysis cannot see.
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    @SuppressWarnings("PMD.UnusedAssignment")
    public void playerCleanupReachesBreakCallbacksAsThePlayer(GameTestHelper helper) {
        BarStackBE bars = GameTestScaffold.placeBar(helper, ORIGIN);
        bars.getItems().setStackInSlot(0, new ItemStack(GameTestScaffold.firstBarItem()));
        BlockPos target = bars.getBlockPos();
        BlockState state = helper.getLevel().getBlockState(target);
        ServerPlayer player = FakePlayer.get(helper.getLevel());
        automatedRemovalPosition = target;
        removalLevel = helper.getLevel();
        removalNotices.clear();
        try {
            checkEquals(1, bars.extractAt(0, player).getCount(), "Bar extraction");
            expectRemovalNotices(player, state, bars, "before", "after");
            helper.assertBlockNotPresent(CommonRegistry.BAR_STACK_BLOCK.get(), ORIGIN);
        } finally {
            automatedRemovalPosition = null;
            removalLevel = null;
            removalNotices.clear();
        }
        helper.succeed();
    }

    // The callbacks must report the very live actor and block entity the removal used.
    @SuppressWarnings("ReferenceEquality")
    private static void expectRemovalNotices(
            Player actor, BlockState state, @Nullable BlockEntity entity, String... phases) {
        checkEquals(phases.length, removalNotices.size(), "Removal callback count");
        for (int i = 0; i < phases.length; i++) {
            RemovalNotice notice = removalNotices.get(i);
            checkEquals(phases[i], notice.phase(), "Removal callback order");
            check(notice.actor() == actor, "Removal callback actor changed");
            checkEquals(state, notice.state(), "Removal callback lost original state");
            check(notice.entity() == entity, "Removal callback lost original block entity");
        }
        removalNotices.clear();
    }

    /**
     * Native adjacent-deposit fixture: put stone west of an empty Singles block and aim through the
     * stone's east face toward its bottom cell. A Fabric UseBlockCallback veto at the clicked stone
     * prevents the deposit, because the click is real. The same veto at the Singles destination is
     * never consulted: the destination is asked through Common Protection API only (see {@link
     * ProtectionApiGameTests#adjacentDepositConsultsProtectionApi}), so no gameplay callback runs
     * for a click that never happened, and one stone is deposited.
     *
     * <p>To check manually, put an existing Singles block east of a stone block and aim through
     * that face while V-depositing stone. With a mod that reacts to right-clicks on Singles Stacks
     * installed, the deposit does not trigger it; with protection denying use of the stone, nothing
     * is deposited.
     *
     * @param helper the GameTest helper running this test
     */
    // The player scope only restores the fake player and session state on close; the body never
    // reads it. PMD.UnusedAssignment: the fixture fields assigned here are read by the registered
    // fixture callbacks during the click or removal, which PMD's flow analysis cannot see.
    @SuppressWarnings({"try", "PMD.UnusedAssignment"})
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void nativeAdjacentDepositFiresNoDestinationCallback(GameTestHelper helper) {
        var singles = GameTestScaffold.placeSingles(helper, ORIGIN);
        BlockPos destination = singles.getBlockPos();
        BlockPos clicked = destination.west();
        helper.getLevel().setBlock(clicked, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        var player = FakePlayer.get(helper.getLevel());
        int expected = 0;
        try {
            for (BlockPos denied : new BlockPos[] {clicked, destination}) {
                deniedPlayer = player;
                deniedPosition = denied;
                try (InteractionChecks.PlayerScope scope =
                        new InteractionChecks.PlayerScope(player)) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE));
                    ServerGestureState.set(player, StackMode.STORAGE_STACK, true);
                    var hit = InteractionChecks.aim(player, clicked, 0.125, 0.125);
                    UseBlockCallback.EVENT
                            .invoker()
                            .interact(
                                    player,
                                    player.level(),
                                    InteractionHand.MAIN_HAND,
                                    new BlockHitResult(
                                            hit.getLocation(), Direction.EAST, clicked, false));
                    if (denied.equals(destination)) expected = 1;
                    checkEquals(
                            expected,
                            GameTestScaffold.count(singles.getItems(), Items.STONE),
                            denied.equals(clicked)
                                    ? "Deposit ignored the clicked block's use veto"
                                    : "Destination was asked through a synthetic use callback");
                }
            }
        } finally {
            deniedPlayer = null;
            deniedPosition = null;
        }
        helper.succeed();
    }
}
