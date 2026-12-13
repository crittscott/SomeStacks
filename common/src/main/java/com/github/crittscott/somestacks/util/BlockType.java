package com.github.crittscott.somestacks.util;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.StackBlock;
import com.github.crittscott.somestacks.block.StackBlockEntity;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

import javax.annotation.Nullable;

/**
 * The three stack types: their registered blocks, server enablement settings, item admission, and
 * the sounds player deposits, extractions, and block rotations play.
 */
public enum BlockType {
    /** The Storage Stack: item stacks of any kind in a 3 x 3 x 3 grid. */
    STORAGE_STACK,
    /** The Singles Stack: single items outside the ingots tag in a 4 x 4 x 4 grid. */
    SINGLES_STACK,
    /** The Bar Stack: items in the ingots tag, laid as bars in alternating layers. */
    BAR_STACK;

    /**
     * The type whose block this is, or null when it names none of the three.
     *
     * @param block the block to identify
     * @return the stack type registered for {@code block}, or null when it is not a stack block
     */
    @Nullable
    public static BlockType of(Block block) {
        return block instanceof StackBlock stack ? stack.type() : null;
    }

    /**
     * The registered block entity type of this type.
     *
     * @return the registered stack block entity type for this type
     */
    public BlockEntityType<? extends StackBlockEntity> blockEntityType() {
        return switch (this) {
            case STORAGE_STACK -> CommonRegistry.STORAGE_STACK_BE.get();
            case SINGLES_STACK -> CommonRegistry.SINGLES_STACK_BE.get();
            case BAR_STACK -> CommonRegistry.BAR_STACK_BE.get();
        };
    }

    /**
     * The registered block of this type.
     *
     * @return the registered stack block for this type
     */
    public Block getBlock() {
        return switch (this) {
            case STORAGE_STACK -> CommonRegistry.STORAGE_STACK_BLOCK.get();
            case SINGLES_STACK -> CommonRegistry.SINGLES_STACK_BLOCK.get();
            case BAR_STACK -> CommonRegistry.BAR_STACK_BLOCK.get();
        };
    }

    /**
     * The sound a player's deposit into this type plays.
     *
     * @return the registered deposit sound for this type
     */
    public SoundEvent depositSound() {
        return switch (this) {
            case STORAGE_STACK -> CommonRegistry.Sound.STORAGE_DEPOSIT.get();
            case SINGLES_STACK -> CommonRegistry.Sound.SINGLES_DEPOSIT.get();
            case BAR_STACK -> CommonRegistry.Sound.BAR_DEPOSIT.get();
        };
    }

    /**
     * The sound a player's extraction from this type plays.
     *
     * @return the registered extraction sound for this type
     */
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
     *
     * @return true when the server settings enable placing this type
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
     *
     * @return the registered rotation sound for this type
     * @throws IllegalStateException when called on {@link #BAR_STACK}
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
     *
     * @param stack the item stack to admit
     * @param depositor the player depositing, or null for automation
     * @return true when the stack is not empty, the item policy allows it, and this type holds its
     *     item: the ingots tag for a Bar Stack, anything outside it for a Singles Stack, and
     *     anything for a Storage Stack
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
     *
     * @param stack the item stack the player would deposit
     * @param player the player depositing, who is told when the item's mod or the item is disabled
     * @return true when the stack is not empty and neither its mod nor the item is disabled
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
