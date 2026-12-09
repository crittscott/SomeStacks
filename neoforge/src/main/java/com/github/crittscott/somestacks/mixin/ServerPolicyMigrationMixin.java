package com.github.crittscott.somestacks.mixin;

import com.github.crittscott.somestacks.ServerConfigMigration;

import net.minecraft.server.MinecraftServer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Migrates world JSON before the loader reads its native world TOML override.
 *
 * <p>A {@code ServerAboutToStartEvent} listener would run too late: NeoForge posts that event at
 * the end of {@code handleServerAboutToStart}, after the same method has loaded the SERVER configs,
 * so the migrated TOML would not be read until the next start (recalled NeoForge ordering, not
 * confirmed from source).
 */
@Mixin(targets = "net.neoforged.neoforge.server.ServerLifecycleHooks", remap = false)
public abstract class ServerPolicyMigrationMixin {
    /** Creates the mixin; Mixin applies it from the mixin config and never instantiates it. */
    public ServerPolicyMigrationMixin() {}

    // Mixin invokes this injector in NeoForge's handleServerAboutToStart; the callback parameter is
    // its required signature.
    @SuppressWarnings({"UnusedMethod", "UnusedVariable", "PMD.UnusedPrivateMethod"})
    @Inject(method = "handleServerAboutToStart", at = @At("HEAD"), remap = false)
    private static void somestacks$migratePolicy(MinecraftServer server, CallbackInfo callback) {
        ServerConfigMigration.prepareWorld(server);
    }
}
