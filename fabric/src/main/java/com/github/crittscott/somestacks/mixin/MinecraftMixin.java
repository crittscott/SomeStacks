package com.github.crittscott.somestacks.mixin;

import com.github.crittscott.somestacks.client.ClientGestures;
import com.github.crittscott.somestacks.client.FabricClientSetup;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import javax.annotation.Nullable;

/**
 * Supplies Fabric's missing empty-hand, open-air right-click callback. Fabric has no event for this
 * click, and vanilla reaches {@code UseItemCallback} only for a nonempty hand. The injection sits
 * at the head of {@code startUseItem}, before vanilla's own gates, so it reapplies the two that
 * stop a right-click there: it does nothing while the player is breaking a block ({@code
 * isDestroying}) or has busy hands ({@code isHandsBusy}, as when steering a boat). It acts only
 * when the crosshair is at a miss, so it tells {@link ClientGestures#airClick} that no block is
 * targeted.
 */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Shadow @Nullable public MultiPlayerGameMode gameMode;
    @Shadow @Nullable public HitResult hitResult;
    @Shadow @Nullable public LocalPlayer player;

    // Mixin invokes this injector in startUseItem; the callback parameter is its required
    // signature. Vanilla startUseItem's first statements dereference gameMode (isDestroying) and
    // player (isHandsBusy), so both are non-null whenever it runs, and so at its head.
    @SuppressWarnings({"UnusedMethod", "UnusedVariable", "PMD.UnusedPrivateMethod", "NullAway"})
    @Inject(method = "startUseItem", at = @At("HEAD"))
    private void somestacks$onEmptyHandAirClick(CallbackInfo callback) {
        if (gameMode.isDestroying()
                || player.isHandsBusy()
                || !ClientGestures.isEmptyMainHandAirClick(player, hitResult)) {
            return;
        }

        ClientGestures.airClick(
                player,
                InteractionHand.MAIN_HAND,
                FabricClientSetup.STACK_MODE_KEY.isDown(),
                false);
    }
}
