package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.client.ClientGestures;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The Fabric-only interaction test: the predicate the Fabric client's {@code MinecraftMixin}
 * consults for the empty-main-hand air gesture.
 */
public final class InteractionGameTests {
    private static final String TEMPLATE = FabricGameTestSupport.TEMPLATE;

    /**
     * Creates the test holder; Fabric Loader instantiates it as a {@code fabric-gametest}
     * entrypoint.
     */
    public InteractionGameTests() {}

    /**
     * The empty-main-hand air gesture changes the interaction mode whatever the offhand holds. This
     * checks the predicate {@code MinecraftMixin} consults; the mixin itself injects into vanilla's
     * private {@code startUseItem}, which no Fabric callback can drive, so its firing stays a
     * manual check. {@code /ssclienttest} drives Fabric's item-use callback.
     *
     * <p>To reproduce in-game: leave the main hand empty, hold an item in the offhand, and use the
     * empty-hand air gesture; the SomeStacks interaction mode still changes.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = TEMPLATE, maxTicks = 100)
    public void emptyMainHandAirClickIgnoresOccupiedOffhand(GameTestHelper helper) {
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
