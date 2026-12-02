package com.github.crittscott.somestacks.gametest;

import net.minecraftforge.fml.common.Mod;

/** Development-only mod entry point that makes Forge discover this source set's GameTests. */
@Mod(SomeStacksGameTests.MOD_ID)
public final class SomeStacksGameTests {
    /**
     * Mod id of the GameTest mod, matching {@code modId} in this source set's {@code mods.toml};
     * client test listeners subscribe under it.
     */
    public static final String MOD_ID = "somestacks_gametest";

    /** Called by Forge when it loads this mod; registers nothing itself. */
    public SomeStacksGameTests() {}
}
