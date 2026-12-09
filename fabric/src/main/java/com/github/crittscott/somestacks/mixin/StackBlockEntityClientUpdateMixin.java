package com.github.crittscott.somestacks.mixin;

import com.github.crittscott.somestacks.block.StackBlockEntity;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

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
 * loadWithComponents} also replaces the inherited component map outside it (recalled vanilla
 * behavior, as is {@code loadWithComponents} being final, not confirmed from source).
 */
@Mixin(BlockEntity.class)
abstract class StackBlockEntityClientUpdateMixin {
    // Mixin invokes this injector at the head of BlockEntity.loadWithComponents.
    @SuppressWarnings({"UnusedMethod", "PMD.UnusedPrivateMethod"})
    @Inject(method = "loadWithComponents", at = @At("HEAD"), cancellable = true)
    private void somestacks$validateClientUpdate(
            CompoundTag tag, HolderLookup.Provider registries, CallbackInfo callback) {
        if ((Object) this instanceof StackBlockEntity stack
                && stack.getLevel() != null
                && stack.getLevel().isClientSide
                && !stack.isValidClientUpdate(tag, registries)) {
            callback.cancel();
        }
    }
}
