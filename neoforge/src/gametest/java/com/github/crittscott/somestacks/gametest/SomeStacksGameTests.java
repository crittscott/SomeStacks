package com.github.crittscott.somestacks.gametest;

import net.neoforged.fml.common.Mod;

/** Development-only mod entry point that makes NeoForge discover this source set's GameTests. */
@Mod(SomeStacksGameTests.MOD_ID)
public final class SomeStacksGameTests {
    /** Mod id of this GameTest mod, as declared in its {@code neoforge.mods.toml}. */
    public static final String MOD_ID = "somestacks_gametest";

    /** Constructed by NeoForge when it loads the {@code @Mod} class; registers nothing. */
    public SomeStacksGameTests() {}
}
