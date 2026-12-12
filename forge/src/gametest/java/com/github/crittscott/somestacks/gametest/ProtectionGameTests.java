package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.server.ForgeEditAuthority;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.gametest.GameTestHolder;

/** Forge's own automation actor discarding the messages a protection listener sends it. */
@GameTestHolder(SomeStacksCommon.MODID)
public final class ProtectionGameTests {
    private ProtectionGameTests() {}

    /**
     * No in-game reproduction applies: a protection listener may message the Forge automation actor
     * even though it has no client connection, and that message must be discarded safely.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void automationActorDiscardsClientMessages(GameTestHelper helper) {
        ForgeEditAuthority authority = new ForgeEditAuthority();
        ServerPlayer actor = authority.automationActor(helper.getLevel());
        actor.sendSystemMessage(Component.literal("ignored system message"));
        actor.displayClientMessage(Component.literal("ignored client message"), true);
        authority.clear();
        helper.succeed();
    }
}
