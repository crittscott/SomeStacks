package com.github.crittscott.somestacks.gametest;

import net.neoforged.fml.common.Mod;

/** Development-only mod entry point that makes NeoForge discover this source set's GameTests. */
@Mod(SomeStacksGameTests.MOD_ID)
public final class SomeStacksGameTests {
    /** The GameTest mod's id, distinct from the main mod's. */
    public static final String MOD_ID = "somestacks_gametest";

    /** Creates the GameTest mod; NeoForge constructs it from the {@link Mod} annotation. */
    public SomeStacksGameTests() {}
}
