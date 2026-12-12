package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.server.ForgeEditAuthority;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.function.Consumer;

/**
 * The Forge GameTests outside {@link GameTestCatalog}. They stay with the loader because they drive
 * Forge's own API, which no catalog hook reaches: the automation actor of Forge's edit authority.
 */
public final class ForgeNativeGameTests {
    private ForgeNativeGameTests() {}

    /**
     * These tests, each under the name that is the path of its test function and test instance ids.
     *
     * @return each test's name mapped to its function
     */
    static Map<String, Consumer<GameTestHelper>> testFunctions() {
        return Map.of(
                "automation_actor_discards_client_messages",
                ForgeNativeGameTests::automationActorDiscardsClientMessages);
    }

    /**
     * No in-game form: guards that a protection listener may message the Forge automation actor,
     * which has no client connection, and that the message is discarded safely.
     *
     * @param helper the GameTest helper running this check
     */
    public static void automationActorDiscardsClientMessages(GameTestHelper helper) {
        ForgeEditAuthority authority = new ForgeEditAuthority();
        ServerPlayer actor = authority.automationActor(helper.getLevel());
        actor.sendSystemMessage(Component.literal("ignored system message"));
        actor.displayClientMessage(Component.literal("ignored client message"), true);
        authority.clear();
        helper.succeed();
    }
}
