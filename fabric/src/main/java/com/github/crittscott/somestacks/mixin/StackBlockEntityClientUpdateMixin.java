package com.github.crittscott.somestacks.mixin;

import com.github.crittscott.somestacks.block.StackBlockEntity;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.ValueInput;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Rejects malformed stack updates before vanilla changes inherited component state.
 *
 * <p>Fabric has no update-tag or data-packet hook like the {@code handleUpdateTag}/{@code
 * onDataPacket} overrides in {@code ForgeStackBlockEntities} and {@code
 * NeoForgeStackBlockEntities}; all three call {@link StackBlockEntity#isValidClientUpdate}. An
 * override of {@code loadAdditional} cannot refuse the whole update, because {@code
 * loadWithComponents}, which is final, also replaces the inherited component map outside it.
 */
@Mixin(BlockEntity.class)
abstract class StackBlockEntityClientUpdateMixin {
    // Mixin invokes this injector at the head of BlockEntity.loadWithComponents.
    @SuppressWarnings({"UnusedMethod", "PMD.UnusedPrivateMethod"})
    @Inject(method = "loadWithComponents", at = @At("HEAD"), cancellable = true)
    private void somestacks$validateClientUpdate(ValueInput input, CallbackInfo callback) {
        if ((Object) this instanceof StackBlockEntity stack
                && stack.getLevel() != null
                && stack.getLevel().isClientSide
                && !stack.isValidClientUpdate(input)) {
            callback.cancel();
        }
    }
}
