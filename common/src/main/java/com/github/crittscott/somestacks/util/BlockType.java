package com.github.crittscott.somestacks.util;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.block.BarStackBE;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import javax.annotation.Nullable;

/**
 * The three stack types: their registered blocks, server enablement settings, item admission, and
 * the sounds player deposits, extractions, and block rotations play.
 */
public enum BlockType {
    STORAGE_STACK,
    SINGLES_STACK,
    BAR_STACK;

    /** The type whose block this is, or null when it names none of the three. */
    // Blocks are registered singletons, so identity names the registered stack block.
    @Nullable
    @SuppressWarnings("ReferenceEquality")
    public static BlockType of(Block block) {
        for (BlockType type : values()) {
            if (type.getBlock() == block) {
                return type;
            }
        }
        return null;
    }

    public Block getBlock() {
        return switch (this) {
            case STORAGE_STACK -> CommonRegistry.STORAGE_STACK_BLOCK.get();
            case SINGLES_STACK -> CommonRegistry.SINGLES_STACK_BLOCK.get();
            case BAR_STACK -> CommonRegistry.BAR_STACK_BLOCK.get();
        };
    }

    /** The sound a player's deposit into this type plays. */
    public SoundEvent depositSound() {
        return switch (this) {
            case STORAGE_STACK -> CommonRegistry.Sound.STORAGE_DEPOSIT.get();
            case SINGLES_STACK -> CommonRegistry.Sound.SINGLES_DEPOSIT.get();
            case BAR_STACK -> CommonRegistry.Sound.BAR_DEPOSIT.get();
        };
    }

    /** The sound a player's extraction from this type plays. */
    public SoundEvent extractSound() {
        return switch (this) {
            case STORAGE_STACK -> CommonRegistry.Sound.STORAGE_EXTRACT.get();
            case SINGLES_STACK -> CommonRegistry.Sound.SINGLES_EXTRACT.get();
            case BAR_STACK -> CommonRegistry.Sound.BAR_EXTRACT.get();
        };
    }

    /**
     * Whether the server's published policy enables placing new blocks of this type. Server side
     * only: a client reads {@code ClientServerSettings.isBlockTypeEnabled} instead.
     */
    public boolean isEnabled() {
        ServerConfig.Settings settings = ServerConfig.settings();
        return switch (this) {
            case STORAGE_STACK -> settings.enableStorageStackBlock();
            case SINGLES_STACK -> settings.enableSinglesStackBlock();
            case BAR_STACK -> settings.enableBarStackBlock();
        };
    }

    /**
     * The sound a player's block rotation of this type plays. Bar Stacks do not rotate, so asking
     * for theirs is a routing defect.
     */
    public SoundEvent rotateSound() {
        return switch (this) {
            case STORAGE_STACK -> CommonRegistry.Sound.STORAGE_ROTATE.get();
            case SINGLES_STACK -> CommonRegistry.Sound.SINGLES_ROTATE.get();
            case BAR_STACK -> throw new IllegalStateException("Bar Stacks do not rotate");
        };
    }

    /**
     * Silent admission for simulation/commit; null denotes automation, which ignores exact-item
     * denial.
     */
    public boolean admits(ItemStack stack, @Nullable ServerPlayer depositor) {
        if (policyDenial(stack, depositor != null) != Denial.NONE) return false;
        return switch (this) {
            case STORAGE_STACK -> true;
            case SINGLES_STACK -> !stack.is(BarStackBE.INGOTS);
            case BAR_STACK -> stack.is(BarStackBE.INGOTS);
        };
    }

    /**
     * Player policy gate before placement-height/support checks. Type admission remains silent and
     * is checked during preflight/commit. Mod denial takes message precedence.
     */
    public static boolean permitsPlayerItemAndNotify(ItemStack stack, ServerPlayer player) {
        Denial denial = policyDenial(stack, true);
        if (denial == Denial.MOD || denial == Denial.ITEM) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            player.displayClientMessage(
                    denial == Denial.MOD
                            ? Component.translatable(
                                    "somestacks.message.disabled_mod", id.getNamespace())
                            : Component.translatable("somestacks.message.disabled_item", id),
                    true);
        }
        return denial == Denial.NONE;
    }

    private static Denial policyDenial(ItemStack stack, boolean playerDeposit) {
        if (stack.isEmpty()) return Denial.EMPTY;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (ServerConfig.isModDisabled(id.getNamespace())) return Denial.MOD;
        if (playerDeposit && ServerConfig.isItemDisabled(id)) return Denial.ITEM;
        return Denial.NONE;
    }

    private enum Denial {
        NONE,
        EMPTY,
        MOD,
        ITEM
    }
}
