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
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.resources.ResourceLocation;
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
 * The Fabric-only protection tests, which observe the Common Protection API queries and the
 * automation actor that only Fabric has, and the Fabric protection hooks the {@link
 * GameTestCatalog} tests use.
 *
 * <p>This holder registers the test's Common Protection API provider, which answers placement and
 * interaction queries through {@link #consult}, and the {@code UseBlockCallback} and before-break
 * listeners behind {@link #denyBlockUse} and {@link #observeRemoval}.
 */
public final class ProtectionGameTests {
    /**
     * Placement probes by target position. While a target has a probe, the {@code UseBlockCallback}
     * hook registered here and {@link #consult} record what reaches that position, and {@link
     * #consult} answers with the probe's result.
     */
    static final Map<TestTarget, PlacementProbe> PLACEMENT_PROBES = new ConcurrentHashMap<>();

    private static final Map<TestTarget, RemovalProbe> REMOVAL_PROBES = new ConcurrentHashMap<>();
    private static final Set<TestTarget> BLOCK_USE_DENIALS = ConcurrentHashMap.newKeySet();

    static {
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
                ResourceLocation.fromNamespaceAndPath("somestacks", "test_protection"),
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
     * Creates the test holder; Fabric Loader instantiates it as a {@code fabric-gametest}
     * entrypoint.
     */
    public ProtectionGameTests() {}

    /**
     * What a protection query and the block-use callback observed at one target, and the answer
     * {@link #consult} gives there.
     *
     * @param result {@code PASS} to allow the query; any other value denies it
     * @param invoked set when {@link #consult} ran for the target
     * @param sawAir set to whether the target was air when {@link #consult} ran
     * @param actor the player the last query was for, or null when it had none
     * @param syntheticClick set when a {@code UseBlockCallback} fired at the target
     */
    record PlacementProbe(
            InteractionResult result,
            AtomicBoolean invoked,
            AtomicBoolean sawAir,
            AtomicReference<Player> actor,
            AtomicBoolean syntheticClick) {}

    private record RemovalProbe(Predicate<Player> allowed, Consumer<Player> actor) {}

    /**
     * One position in one level, the key of the probe maps.
     *
     * @param level the level
     * @param pos the absolute block position
     */
    record TestTarget(Level level, BlockPos pos) {}

    /**
     * Destination protection queries can refuse neighboring deposits. To reproduce in-game: deny
     * block use at a stack with a Common Protection API claim, then modifier-click its support
     * through an empty cell. No item moves.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void adjacentDepositsHonorProtectionQueries(GameTestHelper helper) {
        TestTarget key = new TestTarget(helper.getLevel(), helper.absolutePos(ORIGIN));
        PlacementProbe probe =
                new PlacementProbe(
                        InteractionResult.FAIL,
                        new AtomicBoolean(),
                        new AtomicBoolean(),
                        new AtomicReference<>(),
                        new AtomicBoolean());
        PLACEMENT_PROBES.put(key, probe);
        try {
            ProtectionChecks.checkAdjacentAndDirectDeposits(
                    helper, FabricGameTestSupport.HOOKS.playerFactory(helper), false);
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
     * A neighboring deposit that the Common Protection API allows goes through.
     *
     * <p>To reproduce in-game: hold the modifier and click a neighboring face toward a Singles
     * Stack allowed by Common Protection API. One item is deposited.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void allowedAdjacentDepositUsesProtectionQuery(GameTestHelper helper) {
        TestTarget key = new TestTarget(helper.getLevel(), helper.absolutePos(ORIGIN));
        PlacementProbe probe =
                new PlacementProbe(
                        InteractionResult.PASS,
                        new AtomicBoolean(),
                        new AtomicBoolean(),
                        new AtomicReference<>(),
                        new AtomicBoolean());
        PLACEMENT_PROBES.put(key, probe);
        try {
            ProtectionChecks.checkAdjacentAndDirectDeposits(
                    helper, FabricGameTestSupport.HOOKS.playerFactory(helper), true);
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
     * No in-game form: this guards that Fabric backs the shared SomeStacks automation identity with
     * Fabric API's fake player, which protection mods recognize as a machine and whose connection
     * discards the packets vanilla code sends it.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void automationActorUsesVersionSpecificPlayer(GameTestHelper helper) {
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
     * Automation growth asks the Common Protection API with the automation actor before placing,
     * without inventing a block-use callback. No in-game form for which actor the query names.
     *
     * <p>To reproduce in-game: deny [SomeStacks] placement in a Common Protection API claim, then
     * insert into a full Storage pile through automation. Growth accepts nothing and keeps the
     * input.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void automationGrowthConsultsProtectionWithoutSyntheticClick(GameTestHelper helper) {
        StorageStackBE base = GameTestScaffold.placeStorage(helper, ORIGIN);
        for (int slot = 0; slot < StorageStackBE.SLOTS; slot++) {
            base.getItems().insertItem(slot, new ItemStack(Items.STONE, 64));
        }
        BlockPos target = base.getBlockPos().above();
        TestTarget key = new TestTarget(helper.getLevel(), target);
        PlacementProbe probe =
                new PlacementProbe(
                        InteractionResult.FAIL,
                        new AtomicBoolean(),
                        new AtomicBoolean(),
                        new AtomicReference<>(),
                        new AtomicBoolean());
        PLACEMENT_PROBES.put(key, probe);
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
            // The provider must be asked with the very live automation actor of this level.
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
     * Answers a placement or interaction query from the Common Protection API provider this holder
     * registers. With no probe at the position the query is allowed; otherwise this records on the
     * probe that it ran, whether the position was air, and the player asked about, and allows only
     * when the probe's result is {@code PASS}.
     *
     * @param level the level being queried
     * @param pos the position being queried
     * @param player the player the query is for, or null when the provider received none
     * @return true to allow the edit, false to deny it
     */
    static boolean consult(Level level, BlockPos pos, @Nullable Player player) {
        PlacementProbe probe = PLACEMENT_PROBES.get(new TestTarget(level, pos));
        if (probe == null) return true;
        probe.invoked().set(true);
        probe.sawAir().set(level.getBlockState(pos).isAir());
        probe.actor().set(player);
        // The probe holds the shared InteractionResult.PASS constant when the query is allowed.
        @SuppressWarnings("ReferenceEquality")
        boolean allowed = probe.result() == InteractionResult.PASS;
        return allowed;
    }

    /**
     * Denies block use at {@code pos} by failing the default-phase {@code UseBlockCallback}, which
     * runs before the mod's gesture phase, as a claim mod does.
     *
     * @param level the level the denial applies in
     * @param pos the denied position
     * @return the action that lifts the denial
     */
    static Runnable denyBlockUse(ServerLevel level, BlockPos pos) {
        TestTarget key = new TestTarget(level, pos);
        BLOCK_USE_DENIALS.add(key);
        return () -> BLOCK_USE_DENIALS.remove(key);
    }

    /**
     * A neighboring deposit consults protection for its destination before anything is placed
     * there.
     *
     * <p>To reproduce in-game: stand outside a claim and click toward a denied destination inside
     * it. Fabric consults that destination while it is still air and places nothing there.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void destinationConsultationRunsBeforePlacement(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = FakePlayer.get(level);
        BlockPos target = helper.absolutePos(ORIGIN);
        TestTarget key = new TestTarget(level, target);
        PlacementProbe probe =
                new PlacementProbe(
                        InteractionResult.FAIL,
                        new AtomicBoolean(),
                        new AtomicBoolean(),
                        new AtomicReference<>(),
                        new AtomicBoolean());
        PLACEMENT_PROBES.put(key, probe);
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
     * Observes Fabric's before-break event at {@code pos}: it reports each acting player to {@code
     * observed} and refuses the break unless {@code allowed} accepts that player, as a claim mod
     * does.
     *
     * @param level the level the observation applies in
     * @param pos the observed position
     * @param observed receives the player acting in each break at {@code pos}
     * @param allowed accepts the players whose breaks go ahead
     * @return the action that removes the observation
     */
    static Runnable observeRemoval(
            ServerLevel level, BlockPos pos, Consumer<Player> observed, Predicate<Player> allowed) {
        TestTarget key = new TestTarget(level, pos);
        REMOVAL_PROBES.put(key, new RemovalProbe(allowed, observed));
        return () -> REMOVAL_PROBES.remove(key);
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
    @GameTest(structure = FabricGameTestSupport.TEMPLATE, maxTicks = 100)
    public void placementAndAdjacentDepositsWorkWithoutClaims(GameTestHelper helper) {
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
                helper, FabricGameTestSupport.HOOKS.playerFactory(helper), true);
        helper.succeed();
    }

    /**
     * Refuses Common Protection API placement queries at {@code pos} through this holder's
     * provider, as a claim mod does.
     *
     * @param level the level the refusal applies in
     * @param pos the refused position
     * @return the action that lifts the refusal
     */
    static Runnable vetoPlacement(ServerLevel level, BlockPos pos) {
        TestTarget key = new TestTarget(level, pos);
        PLACEMENT_PROBES.put(
                key,
                new PlacementProbe(
                        InteractionResult.FAIL,
                        new AtomicBoolean(),
                        new AtomicBoolean(),
                        new AtomicReference<>(),
                        new AtomicBoolean()));
        return () -> PLACEMENT_PROBES.remove(key);
    }
}
