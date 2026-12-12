package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.PlatformServices;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.server.EditAuthority;
import com.github.crittscott.somestacks.server.WorldEdits;
import com.mojang.authlib.GameProfile;

import eu.pb4.common.protection.api.CommonProtection;
import eu.pb4.common.protection.api.ProtectionProvider;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Predicate;

import javax.annotation.Nullable;

/**
 * Fabric's own protection tests, and the Fabric protection hooks every protection test answers
 * through. These tests stay in the Fabric module because they drive Fabric's own protection path:
 * the Common Protection API placement and interaction queries that Fabric asks where Forge and
 * NeoForge post their events, and Fabric API's fake player as the automation actor.
 *
 * <p>{@link #registerListeners} installs a Common Protection API provider that answers through
 * {@link #consult}, a default-phase {@code UseBlockCallback} that denies block use where a test
 * asks and records block-use callbacks, and a {@code PlayerBlockBreakEvents.BEFORE} listener that
 * observes and answers removals where a test asks.
 */
public final class ProtectionGameTests {
    /**
     * Placement probes keyed by level and absolute position; a test installs one to answer and
     * record the protection consultation and block-use callback at that position.
     */
    private static final Map<TestTarget, PlacementProbe> PLACEMENT_PROBES =
            new ConcurrentHashMap<>();

    private static final Map<TestTarget, RemovalProbe> REMOVAL_PROBES = new ConcurrentHashMap<>();
    private static final Set<TestTarget> BLOCK_USE_DENIALS = ConcurrentHashMap.newKeySet();

    private ProtectionGameTests() {}

    /**
     * Installs the block-use and block-break listeners and the Common Protection API provider that
     * the probes and denials of these tests and of {@link FabricGameTestSupport#hooks} answer
     * through. Called once, from the GameTest mod's initializer, before any test runs.
     */
    static void registerListeners() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (BLOCK_USE_DENIALS.contains(new TestTarget(level, hit.getBlockPos()))) {
                return InteractionResult.FAIL;
            }
            PlacementProbe probe = PLACEMENT_PROBES.get(new TestTarget(level, hit.getBlockPos()));
            if (probe != null) probe.syntheticClick().set(true);
            return InteractionResult.PASS;
        });
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            RemovalProbe probe = REMOVAL_PROBES.get(new TestTarget(level, pos));
            if (probe != null) {
                probe.actor().accept(player);
                return probe.allowed().test(player);
            }
            return true;
        });
        CommonProtection.register(
                Identifier.fromNamespaceAndPath(GameTestCatalog.NAMESPACE, "test_protection"),
                new ProtectionProvider() {
                    @Override
                    public boolean isProtected(Level level, BlockPos pos) {
                        return false;
                    }

                    @Override
                    public boolean isAreaProtected(Level level, AABB area) {
                        return false;
                    }

                    @Override
                    public boolean canPlaceBlock(
                            Level level,
                            BlockPos pos,
                            GameProfile profile,
                            @Nullable Player player) {
                        return consult(level, pos, player);
                    }

                    @Override
                    public boolean canInteractBlock(
                            Level level,
                            BlockPos pos,
                            GameProfile profile,
                            @Nullable Player player) {
                        return consult(level, pos, player);
                    }

                    @Override
                    public boolean canBreakBlock(
                            Level level,
                            BlockPos pos,
                            GameProfile profile,
                            @Nullable Player player) {
                        return true;
                    }
                });
    }

    /**
     * Answers a placement or interaction query from the Common Protection API provider {@link
     * #registerListeners} installs. With no probe at the position the query is allowed; otherwise
     * this records on the probe that it ran, whether the position was air, and the player asked
     * about, and answers with the probe's verdict.
     *
     * @param level the level being consulted
     * @param pos the absolute position being consulted
     * @param player the player the consultation is for, or null when none is known
     * @return true when the action is allowed: always when no probe is installed at the position,
     *     otherwise only when the probe allows it
     */
    private static boolean consult(Level level, BlockPos pos, @Nullable Player player) {
        PlacementProbe probe = PLACEMENT_PROBES.get(new TestTarget(level, pos));
        if (probe == null) return true;
        probe.invoked().set(true);
        probe.sawAir().set(level.getBlockState(pos).isAir());
        probe.actor().set(player);
        return probe.allowed();
    }

    /**
     * Installs a probe at {@code key} that answers every consultation there with {@code allowed}.
     */
    private static PlacementProbe installProbe(TestTarget key, boolean allowed) {
        PlacementProbe probe =
                new PlacementProbe(
                        allowed,
                        new AtomicBoolean(),
                        new AtomicBoolean(),
                        new AtomicReference<>(),
                        new AtomicBoolean());
        PLACEMENT_PROBES.put(key, probe);
        return probe;
    }

    /**
     * Automation growth asks the Common Protection API with the automation actor before placing,
     * without inventing a block-use callback. No in-game form for which actor the query names.
     *
     * <p>To reproduce in-game: deny [SomeStacks] placement in a Common Protection API claim, then
     * insert into a full Storage pile through automation. Growth accepts nothing and keeps the
     * input.
     *
     * @param helper the GameTest helper running this check
     */
    public static void automationGrowthConsultsProtectionWithoutSyntheticClick(
            GameTestHelper helper) {
        StorageStackBE base = GameTestScaffold.placeStorage(helper, ORIGIN);
        for (int slot = 0; slot < StorageStackBE.SLOTS; slot++) {
            base.getItems().insertItem(slot, new ItemStack(Items.STONE, 64));
        }
        TestTarget key = new TestTarget(helper.getLevel(), base.getBlockPos().above());
        PlacementProbe probe = installProbe(key, false);
        try {
            ItemStack offered = new ItemStack(Items.STONE, 4);
            checkEquals(
                    4,
                    FabricGameTestSupport.insertAt(
                                    FabricGameTestSupport.storage(base),
                                    StorageStackBE.SLOTS,
                                    offered,
                                    false)
                            .getCount(),
                    "Denied growth remainder");
            check(probe.invoked().get(), "Automation skipped the placement query");
            // The query must name the very player object that is the level's automation actor.
            @SuppressWarnings("ReferenceEquality")
            boolean askedByActor =
                    probe.actor().get()
                            == PlatformServices.editAuthority().automationActor(helper.getLevel());
            check(askedByActor, "Protection query lost the automation actor");
            check(probe.sawAir().get(), "Automation queried protection after placement");
            check(!probe.syntheticClick().get(), "Automation fabricated a block-use callback");
            helper.assertBlockNotPresent(CommonRegistry.storageStackBlock(), ORIGIN.above());
        } finally {
            PLACEMENT_PROBES.remove(key);
        }
        helper.succeed();
    }

    /**
     * No in-game form: this guards that Fabric backs the shared SomeStacks automation identity with
     * Fabric API's fake player, which protection mods recognize as a machine and whose connection
     * discards the packets vanilla code sends it.
     *
     * @param helper the GameTest helper running this check
     */
    public static void automationActorUsesVersionSpecificPlayer(GameTestHelper helper) {
        ServerPlayer actor = PlatformServices.editAuthority().automationActor(helper.getLevel());
        check(
                actor.getGameProfile().equals(EditAuthority.AUTOMATION_PROFILE),
                "Fabric automation actor did not use the shared Some Stacks identity");
        check(
                actor instanceof FakePlayer,
                "Fabric automation actor is not Fabric API's FakePlayer");
        check(actor.connection != null, "Automation actor lacks a packet listener");
        actor.connection.send(
                new ClientboundBlockUpdatePacket(helper.getLevel(), helper.absolutePos(ORIGIN)));
        helper.succeed();
    }

    /**
     * A neighboring deposit consults protection for its destination before anything is placed
     * there.
     *
     * <p>To reproduce in-game: stand outside a claim and click toward a denied destination inside
     * it. Fabric consults that destination while it is still air and places nothing there.
     *
     * @param helper the GameTest helper running this check
     */
    public static void destinationConsultationRunsBeforePlacement(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = FakePlayer.get(level);
        BlockPos target = helper.absolutePos(ORIGIN);
        TestTarget key = new TestTarget(level, target);
        PlacementProbe probe = installProbe(key, false);
        try {
            check(
                    !WorldEdits.placeChecked(
                            player,
                            level,
                            target,
                            Blocks.STONE.defaultBlockState(),
                            Direction.DOWN,
                            Shapes.block()),
                    "A handled destination consultation permitted placement");
        } finally {
            PLACEMENT_PROBES.remove(key);
        }

        check(probe.invoked().get(), "Fabric did not consult the placement destination");
        check(probe.sawAir().get(), "Fabric consulted protection only after placement");
        check(!probe.syntheticClick().get(), "Placement fabricated a block-use callback");
        helper.assertBlockNotPresent(Blocks.STONE, ORIGIN);
        helper.succeed();
    }

    /**
     * Destination protection queries can refuse neighboring deposits. To reproduce in-game: deny
     * block use at a stack with a Common Protection API claim, then modifier-click its support
     * through an empty cell. No item moves.
     *
     * @param helper the GameTest helper running this check
     */
    public static void adjacentDepositsHonorProtectionQueries(GameTestHelper helper) {
        TestTarget key = new TestTarget(helper.getLevel(), helper.absolutePos(ORIGIN));
        PlacementProbe probe = installProbe(key, false);
        try {
            ProtectionChecks.checkAdjacentAndDirectDeposits(
                    helper, FabricGameTestSupport.hooks().playerFactory(helper), false);
            check(probe.invoked().get(), "Fabric did not consult the neighbor deposit destination");
            check(!WorldEdits.isConsultingAdjacent(), "Destination consultation guard leaked");
            check(
                    !probe.syntheticClick().get(),
                    "Neighbor deposit fabricated a block-use callback");
        } finally {
            PLACEMENT_PROBES.remove(key);
        }
        helper.succeed();
    }

    /**
     * Placement and neighboring deposits are allowed when no protection provider objects.
     *
     * <p>To reproduce in-game outside any claim: place a stack against an ordinary block, then
     * modifier-click through empty grounded cells at their support. Both placement and neighboring
     * deposits work when no protection provider objects.
     *
     * @param helper the GameTest helper running this test
     */
    public static void placementAndAdjacentDepositsWorkWithoutClaims(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(ORIGIN);
        ServerPlayer player = FakePlayer.get(helper.getLevel());
        check(
                WorldEdits.mayPlace(player, helper.getLevel(), pos, Direction.DOWN),
                "Unprotected placement was denied");
        check(WorldEdits.mayUseAdjacent(player, pos), "Unprotected neighboring deposit was denied");
        check(
                WorldEdits.placeChecked(
                        player,
                        helper.getLevel(),
                        pos,
                        Blocks.STONE.defaultBlockState(),
                        Direction.DOWN,
                        Shapes.block()),
                "Unprotected placement failed");
        helper.assertBlockPresent(Blocks.STONE, ORIGIN);
        helper.getLevel().removeBlock(pos, false);
        ProtectionChecks.checkAdjacentAndDirectDeposits(
                helper, FabricGameTestSupport.hooks().playerFactory(helper), true);
        helper.succeed();
    }

    /**
     * A neighboring deposit that the Common Protection API allows goes through.
     *
     * <p>To reproduce in-game: hold the modifier and click a neighboring face toward a Singles
     * Stack allowed by Common Protection API. One item is deposited.
     *
     * @param helper the GameTest helper running this check
     */
    public static void allowedAdjacentDepositUsesProtectionQuery(GameTestHelper helper) {
        TestTarget key = new TestTarget(helper.getLevel(), helper.absolutePos(ORIGIN));
        PlacementProbe probe = installProbe(key, true);
        try {
            ProtectionChecks.checkAdjacentAndDirectDeposits(
                    helper, FabricGameTestSupport.hooks().playerFactory(helper), true);
            check(probe.invoked().get(), "Neighbor deposit skipped protection");
            check(
                    !probe.syntheticClick().get(),
                    "Neighbor deposit fabricated a block-use callback");
        } finally {
            PLACEMENT_PROBES.remove(key);
        }
        helper.succeed();
    }

    /**
     * Refuses Common Protection API placement queries at {@code pos} through the provider {@link
     * #registerListeners} installs, as a claim mod does.
     *
     * @param level the level holding the position
     * @param pos the absolute position to refuse placement at
     * @return removes the refusal
     */
    static Runnable vetoPlacement(ServerLevel level, BlockPos pos) {
        TestTarget key = new TestTarget(level, pos);
        installProbe(key, false);
        return () -> PLACEMENT_PROBES.remove(key);
    }

    /**
     * Denies block use at {@code pos} by failing the default-phase {@code UseBlockCallback}, which
     * runs before the mod's gesture phase, as a claim mod does.
     *
     * @param level the level holding the position
     * @param pos the absolute position to deny block use at
     * @return removes the denial
     */
    static Runnable denyBlockUse(ServerLevel level, BlockPos pos) {
        TestTarget key = new TestTarget(level, pos);
        BLOCK_USE_DENIALS.add(key);
        return () -> BLOCK_USE_DENIALS.remove(key);
    }

    /**
     * Observes and answers {@code PlayerBlockBreakEvents.BEFORE} at {@code pos}, as a claim mod
     * does.
     *
     * @param level the level holding the position
     * @param pos the absolute position whose removal is observed
     * @param observed receives the player each removal check is for
     * @param allowed answers whether that player may remove the block
     * @return removes the observer
     */
    static Runnable observeRemoval(
            ServerLevel level, BlockPos pos, Consumer<Player> observed, Predicate<Player> allowed) {
        TestTarget key = new TestTarget(level, pos);
        REMOVAL_PROBES.put(key, new RemovalProbe(allowed, observed));
        return () -> REMOVAL_PROBES.remove(key);
    }

    /**
     * Identifies one probed position in one level.
     *
     * @param level the level holding the position
     * @param pos the absolute block position
     */
    private record TestTarget(Level level, BlockPos pos) {}

    /**
     * A test's answer to protection consultations at one position, with what the consultation and
     * block-use callback observed there.
     *
     * @param allowed whether the probe allows the action consulted about
     * @param invoked set once a protection consultation reaches the probe
     * @param sawAir set to whether the position was air when the consultation ran
     * @param actor set to the player the last consultation was for, or null when none was known
     * @param syntheticClick set once a block-use callback fires at the position
     */
    private record PlacementProbe(
            boolean allowed,
            AtomicBoolean invoked,
            AtomicBoolean sawAir,
            AtomicReference<Player> actor,
            AtomicBoolean syntheticClick) {}

    private record RemovalProbe(Predicate<Player> allowed, Consumer<Player> actor) {}
}
