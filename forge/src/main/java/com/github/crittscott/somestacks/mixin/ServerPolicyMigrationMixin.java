package com.github.crittscott.somestacks.mixin;

import com.github.crittscott.somestacks.ServerConfigMigration;

import net.minecraft.server.MinecraftServer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Migrates world JSON before the loader reads its native world TOML override.
 *
 * <p>A {@code ServerAboutToStartEvent} listener would run too late: Forge posts that event at the
 * end of {@code handleServerAboutToStart}, after the same method has loaded the world's SERVER
 * configs, so the migrated TOML would not be read until the next start (recalled Forge ordering,
 * not confirmed from source).
 */
@Mixin(targets = "net.minecraftforge.server.ServerLifecycleHooks", remap = false)
public abstract class ServerPolicyMigrationMixin {
    /** Creates the mixin; Mixin applies this class to its target and never instantiates it. */
    public ServerPolicyMigrationMixin() {}

    // Mixin invokes this injector in Forge's handleServerAboutToStart; the callback parameter is
    // its required signature.
    @SuppressWarnings({"UnusedMethod", "UnusedVariable", "PMD.UnusedPrivateMethod"})
    @Inject(method = "handleServerAboutToStart", at = @At("HEAD"), remap = false)
    private static void somestacks$migratePolicy(
            MinecraftServer server, CallbackInfoReturnable<Boolean> callback) {
        ServerConfigMigration.prepareWorld(server);
    }
}
