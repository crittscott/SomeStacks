package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.mojang.authlib.GameProfile;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** The loader-independent identity attributed to Some Stacks automation. */
public final class AutomationActor {
    /** The stable name-based UUID of the automation actor, derived from the mod id. */
    public static final UUID ID =
            UUID.nameUUIDFromBytes(
                    (SomeStacksCommon.MODID + ":automation").getBytes(StandardCharsets.UTF_8));

    /** The automation actor's player name, as protection mods see it. */
    public static final String NAME = "[SomeStacks]";

    /** The game profile the loaders' fake players use when acting as Some Stacks automation. */
    public static final GameProfile PROFILE = new GameProfile(ID, NAME);

    private AutomationActor() {}
}
