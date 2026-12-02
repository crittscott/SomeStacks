package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.mojang.authlib.GameProfile;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** The loader-independent identity attributed to Some Stacks automation. */
public final class AutomationActor {
    /** The automation identity's UUID, derived by name from the mod id so it is stable. */
    public static final UUID ID =
            UUID.nameUUIDFromBytes(
                    (SomeStacksCommon.MODID + ":automation").getBytes(StandardCharsets.UTF_8));

    /** The automation identity's player name, carried by every edit attributed to automation. */
    public static final String NAME = "[SomeStacks]";

    /** The profile of the loader fake player that acts as the automation identity. */
    public static final GameProfile PROFILE = new GameProfile(ID, NAME);

    private AutomationActor() {}
}
