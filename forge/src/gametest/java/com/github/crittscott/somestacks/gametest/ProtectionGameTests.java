package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.server.ForgeEditAuthority;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * The Forge-only protection test. Forge ships no fake player, so its automation actor is the mod's
 * own synthetic player with a connection that drops packets, which no other loader uses.
 */
public final class ProtectionGameTests {
    private ProtectionGameTests() {}

    /**
     * No in-game reproduction applies: a protection listener may message the Forge automation actor
     * even though it has no client connection, and that message must be discarded safely.
     *
     * @param helper the GameTest helper running this test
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
