package com.github.crittscott.somestacks.server;

import com.mojang.authlib.GameProfile;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** The loader-independent identity attributed to Some Stacks automation. */
public final class AutomationActor {
    /**
     * The game profile of the automation actor: a fixed name-based UUID and the display name {@code
     * [SomeStacks]}, stable across loaders and restarts so protection and logging mods see one
     * consistent identity.
     */
    public static final GameProfile PROFILE =
            new GameProfile(
                    UUID.nameUUIDFromBytes(
                            "somestacks:automation".getBytes(StandardCharsets.UTF_8)),
                    "[SomeStacks]");

    private AutomationActor() {}
}
