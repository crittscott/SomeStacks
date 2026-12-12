package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.client.ClientGestures;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The interaction test that checks the predicate Fabric's air-click mixin consults. */
public final class InteractionGameTests {
    private InteractionGameTests() {}

    /**
     * The test here, which checks the predicate Fabric's air-click mixin consults; NeoForge reaches
     * an empty-hand air click through its own event.
     *
     * @return the tests
     */
    static List<GameTestCatalog.Test> tests() {
        return List.of(
                GameTestCatalog.Test.of(
                        "emptyMainHandAirClickIgnoresOccupiedOffhand",
                        InteractionGameTests::emptyMainHandAirClickIgnoresOccupiedOffhand));
    }

    /**
     * The empty-main-hand air gesture changes the interaction mode whatever the offhand holds. This
     * checks the predicate {@code MinecraftMixin} consults; the mixin itself injects into vanilla's
     * private {@code startUseItem}, which no Fabric callback can drive, so its firing stays a
     * manual check. {@code /ssclienttest} drives Fabric's item-use callback.
     *
     * <p>To reproduce in-game: leave the main hand empty, hold an item in the offhand, and use the
     * empty-hand air gesture; the SomeStacks interaction mode still changes.
     *
     * @param helper the GameTest helper running this check
     */
    public static void emptyMainHandAirClickIgnoresOccupiedOffhand(GameTestHelper helper) {
        ServerPlayer player = FakePlayer.get(helper.getLevel());
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        BlockHitResult miss = BlockHitResult.miss(Vec3.ZERO, Direction.NORTH, BlockPos.ZERO);

        GameTestScaffold.check(
                ClientGestures.isEmptyMainHandAirClick(player, miss),
                "Occupied offhand blocked empty-main-hand mode cycling");
        helper.succeed();
    }
}
