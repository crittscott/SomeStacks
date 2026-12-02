package com.github.crittscott.somestacks.gametest;

import net.minecraftforge.fml.common.Mod;

/** Development-only mod entry point that makes Forge discover this source set's GameTests. */
@Mod(SomeStacksGameTests.MOD_ID)
public final class SomeStacksGameTests {
    /** The mod id of the GameTest mod, matching its {@code META-INF/mods.toml}. */
    public static final String MOD_ID = "somestacks_gametest";

    /** Creates the GameTest mod instance; Forge instantiates it reflectively from {@code @Mod}. */
    public SomeStacksGameTests() {}
}
