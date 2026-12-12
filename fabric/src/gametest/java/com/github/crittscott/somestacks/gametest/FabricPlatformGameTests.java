package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.PlatformServices;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.network.ProtocolPkt;
import com.github.crittscott.somestacks.server.EditAuthority;
import com.github.crittscott.somestacks.server.WorldEdits;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Tests of what only Fabric has: the Common Protection API provider growth asks, Fabric API's fake
 * player as the automation actor, and the configuration-phase protocol refusal. Their whole
 * scenario is that mechanism, so they are not in {@link GameTestCatalog}; {@link #tests} lists them
 * for {@link SomeStacksGameTests} to register.
 */
public final class FabricPlatformGameTests {
    private FabricPlatformGameTests() {}

    /**
     * This class's tests, each with the catalog's default timeout and environment, for {@link
     * SomeStacksGameTests} to register beside the catalog's.
     *
     * @return the tests of the Common Protection API provider, the fake player and the protocol
     *     refusal
     */
    public static List<GameTestCatalog.Test> tests() {
        return List.of(
                GameTestCatalog.Test.withDefaults(
                        "automationActorUsesVersionSpecificPlayer",
                        FabricPlatformGameTests::automationActorUsesVersionSpecificPlayer),
                GameTestCatalog.Test.withDefaults(
                        "barGrowthAnswersToProtectionQueries",
                        FabricPlatformGameTests::barGrowthAnswersToProtectionQueries),
                GameTestCatalog.Test.withDefaults(
                        "protocolRefusalTellsMissingModFromVersionMismatch",
                        FabricPlatformGameTests::protocolRefusalTellsMissingModFromVersionMismatch),
                GameTestCatalog.Test.withDefaults(
                        "singlesGrowthAnswersToProtectionQueries",
                        FabricPlatformGameTests::singlesGrowthAnswersToProtectionQueries),
                GameTestCatalog.Test.withDefaults(
                        "storageGrowthAnswersToProtectionQueries",
                        FabricPlatformGameTests::storageGrowthAnswersToProtectionQueries));
    }

    /**
     * No in-game form: this guards that Fabric backs the shared SomeStacks automation identity with
     * Fabric API's fake player, which protection mods recognize as a machine and whose connection
     * discards the packets vanilla code sends it.
     *
     * @param helper the GameTest helper running this test
     */
    private static void automationActorUsesVersionSpecificPlayer(GameTestHelper helper) {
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
     * To reproduce in-game: with a protection mod that denies placement to [SomeStacks] above a
     * full Bar column, insert through item automation; nothing is accepted and no block is created.
     *
     * @param helper the GameTest helper running this test
     */
    private static void barGrowthAnswersToProtectionQueries(GameTestHelper helper) {
        BarStackBE bars = GameTestScaffold.placeBar(helper, ORIGIN);
        Item bar = GameTestScaffold.firstBarItem();
        for (int slot = 0; slot < BarStackBE.SLOTS; slot++) {
            bars.getItems().insertItem(slot, new ItemStack(bar));
        }
        checkRefusedGrowth(
                helper,
                bars,
                BarStackBE.SLOTS,
                new ItemStack(bar, 4),
                CommonRegistry.barStackBlock());
    }

    /**
     * A Fabric peer missing Some Stacks or speaking another network protocol is turned away with a
     * message naming the problem.
     *
     * <p>To reproduce in-game: on a Fabric server running this build, join from a Fabric client
     * without Some Stacks, then from one whose Some Stacks uses another network protocol. The first
     * is told the mod is required on both sides; the second is told the server's protocol and to
     * update Some Stacks. From a client of this build, join a Fabric server whose Some Stacks uses
     * another protocol; the message names that server's protocol. The fixture checks the message
     * each side builds from the channels its peer declared; the configuration-phase exchange itself
     * needs the two-process manual check.
     *
     * @param helper the GameTest helper running this check
     */
    private static void protocolRefusalTellsMissingModFromVersionMismatch(GameTestHelper helper) {
        Identifier unrelated = Identifier.fromNamespaceAndPath("examplemod", "protocol_1");
        Identifier otherMarker =
                Identifier.fromNamespaceAndPath(SomeStacksCommon.MODID, "protocol_999");
        checkRefusal(
                ProtocolPkt.refusal(Set.of(unrelated), false),
                ProtocolPkt.MISSING_MOD_KEY,
                List.of());
        checkRefusal(
                ProtocolPkt.refusal(Set.of(unrelated), true),
                ProtocolPkt.MISSING_MOD_KEY,
                List.of());
        checkRefusal(
                ProtocolPkt.refusal(Set.of(unrelated, otherMarker), false),
                ProtocolPkt.VERSION_MISMATCH_KEY,
                List.of(String.valueOf(SomeStacksCommon.PROTOCOL_VERSION)));
        checkRefusal(
                ProtocolPkt.refusal(Set.of(otherMarker), true),
                ProtocolPkt.VERSION_MISMATCH_KEY,
                List.of("999"));
        helper.succeed();
    }

    /**
     * To reproduce in-game: with a protection mod that denies placement to [SomeStacks] above a
     * full Singles column, insert through item automation; nothing is accepted and no block is
     * created.
     *
     * @param helper the GameTest helper running this test
     */
    private static void singlesGrowthAnswersToProtectionQueries(GameTestHelper helper) {
        SinglesStackBE singles = GameTestScaffold.placeSingles(helper, ORIGIN);
        for (int slot = 0; slot < SinglesStackBE.SLOTS; slot++) {
            singles.getItems().insertItem(slot, new ItemStack(Items.STONE));
        }
        checkRefusedGrowth(
                helper,
                singles,
                SinglesStackBE.SLOTS,
                new ItemStack(Items.STONE, 4),
                CommonRegistry.singlesStackBlock());
    }

    /**
     * To reproduce in-game: with a protection mod that denies placement to [SomeStacks] above a
     * full Storage pile, insert through item automation; nothing is accepted and no block is
     * created.
     *
     * @param helper the GameTest helper running this test
     */
    private static void storageGrowthAnswersToProtectionQueries(GameTestHelper helper) {
        StorageStackBE storage = GameTestScaffold.placeStorage(helper, ORIGIN);
        for (int slot = 0; slot < StorageStackBE.SLOTS; slot++) {
            storage.getItems().insertItem(slot, new ItemStack(Items.DIRT, 64));
        }
        checkRefusedGrowth(
                helper,
                storage,
                StorageStackBE.SLOTS,
                new ItemStack(Items.STONE, 4),
                CommonRegistry.storageStackBlock());
    }

    /**
     * Fails unless {@code message} is the translatable text {@code key} with exactly {@code args}.
     */
    private static void checkRefusal(Component message, String key, List<Object> args) {
        check(
                message.getContents() instanceof TranslatableContents contents
                        && contents.getKey().equals(key)
                        && Arrays.asList(contents.getArgs()).equals(args),
                "Protocol refusal should use " + key + " with " + args + ", got " + message);
    }

    /**
     * Offers {@code offered} to the headroom slot of {@code stack}'s storage while the test
     * provider refuses automation placement above it, and checks that nothing is accepted or
     * placed.
     */
    private static void checkRefusedGrowth(
            GameTestHelper helper,
            StackBlockEntity stack,
            int headroom,
            ItemStack offered,
            Block stackBlock) {
        Runnable lift =
                FabricGameTestSupport.refuseAutomationGrowth(
                        helper.getLevel(), helper.absolutePos(ORIGIN.above()));
        try {
            checkEquals(
                    4,
                    FabricGameTestSupport.insertAt(
                                    FabricGameTestSupport.storage(stack), headroom, offered, false)
                            .getCount(),
                    "Committed remainder");
        } finally {
            lift.run();
        }
        checkEquals(4, offered.getCount(), "Input stack must not be mutated");
        check(!WorldEdits.isConsultingAdjacent(), "Growth consultation guard leaked");
        helper.assertBlockNotPresent(stackBlock, ORIGIN.above());
        helper.succeed();
    }
}
