package com.github.crittscott.somestacks.server;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.mojang.authlib.GameProfile;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** The loader-independent identity attributed to Some Stacks automation. */
public final class AutomationActor {
    /** The automation identity's UUID, a name-based UUID derived from the mod id. */
    public static final UUID ID =
            UUID.nameUUIDFromBytes(
                    (SomeStacksCommon.MODID + ":automation").getBytes(StandardCharsets.UTF_8));

    /** The automation identity's profile name. */
    public static final String NAME = "[SomeStacks]";

    /** The game profile combining {@link #ID} and {@link #NAME}. */
    public static final GameProfile PROFILE = new GameProfile(ID, NAME);

    private AutomationActor() {}
}
