package com.github.crittscott.somestacks.util;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.block.BarColumn;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesColumn;
import com.github.crittscott.somestacks.block.StackBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * The three stack types, as a value that can be looked up in the registry or the server config, and
 * what differs between them before a block of the type exists: admission, enablement, whether the
 * block rotates, the sounds of deposits, extractions, and block rotations, and the shape of a new
 * block's first deposit.
 */
public enum BlockType {
    /** The Storage Stack, a 3 x 3 x 3 grid of item stacks. */
    STORAGE_STACK(true),
    /** The Singles Stack, a 4 x 4 x 4 grid of single items. */
    SINGLES_STACK(true),
    /** The Bar Stack, eight layers of bars laid in alternating directions. */
    BAR_STACK(false);

    private final boolean rotates;

    BlockType(boolean rotates) {
        this.rotates = rotates;
    }

    /**
     * The type whose block this is, or null when it names none of the three.
     *
     * @param block the block to classify
     * @return the stack type of {@code block}, or null when it is not a stack block
     */
    @Nullable
    public static BlockType of(Block block) {
        return block instanceof StackBlock stack ? stack.type() : null;
    }

    /**
     * Whether this type accepts {@code stack} as a new player or automation deposit, the rule its
     * block entities apply as {@code admits}. No type takes an empty stack or an item from a
     * namespace the server disables; Bar takes only the reloadable {@code somestacks:ingots} item
     * tag and Singles everything else, so widening the tag narrows what Singles accepts. The
     * per-item deny list applies to player deposits only and is not part of this rule.
     *
     * @param stack the item stack offered as a deposit
     * @return true if a block of this type accepts {@code stack}
     */
    public boolean admits(ItemStack stack) {
        if (stack.isEmpty()
                || ServerConfig.isModDisabled(
                        BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace())) {
            return false;
        }
        return switch (this) {
            case STORAGE_STACK -> true;
            case SINGLES_STACK -> !stack.is(BarStackBE.INGOTS);
            case BAR_STACK -> stack.is(BarStackBE.INGOTS);
        };
    }

    /**
     * The sound played when an item is deposited into a block of this type.
     *
     * @return this type's registered deposit sound
     */
    public SoundEvent depositSound() {
        return switch (this) {
            case STORAGE_STACK -> CommonRegistry.Sound.STORAGE_DEPOSIT.get();
            case SINGLES_STACK -> CommonRegistry.Sound.SINGLES_DEPOSIT.get();
            case BAR_STACK -> CommonRegistry.Sound.BAR_DEPOSIT.get();
        };
    }

    /**
     * The sound played when an item is extracted from a block of this type.
     *
     * @return this type's registered extract sound
     */
    public SoundEvent extractSound() {
        return switch (this) {
            case STORAGE_STACK -> CommonRegistry.Sound.STORAGE_EXTRACT.get();
            case SINGLES_STACK -> CommonRegistry.Sound.SINGLES_EXTRACT.get();
            case BAR_STACK -> CommonRegistry.Sound.BAR_EXTRACT.get();
        };
    }

    /**
     * The collision shape a new block of this type in {@code state} at {@code pos} would have once
     * it holds the first deposit along {@code ray}, or null when that deposit would find no
     * supported cell. Changes nothing. A new block starts empty and takes its real shape only with
     * its first deposit, so placement tests obstruction against this shape. Singles and Bar answer
     * through their run's rule for a new block ({@link SinglesColumn#firstDepositShape}, {@link
     * BarColumn#firstDepositShape}).
     *
     * @param level the level the block would be placed in
     * @param pos the position the block would occupy
     * @param state the block state the new block would have
     * @param ray the placing player's view ray, which picks the cell of the first deposit
     * @return the collision shape after the first deposit, or null when no supported cell is
     *     reachable along {@code ray}
     */
    @Nullable
    public VoxelShape firstDepositShape(Level level, BlockPos pos, BlockState state, ViewRay ray) {
        return switch (this) {
            case STORAGE_STACK -> state.getCollisionShape(level, pos, CollisionContext.empty());
            case SINGLES_STACK ->
                    SinglesColumn.firstDepositShape(
                            level,
                            pos,
                            QuarterTurns.fromDirection(
                                    state.getValue(StackBlock.HORIZONTAL_FACING)),
                            ray);
            case BAR_STACK -> BarColumn.firstDepositShape(level, pos, ray);
        };
    }

    /**
     * The registered block of this type.
     *
     * @return the block registered for this type
     */
    public Block getBlock() {
        return switch (this) {
            case STORAGE_STACK -> CommonRegistry.storageStackBlock();
            case SINGLES_STACK -> CommonRegistry.singlesStackBlock();
            case BAR_STACK -> CommonRegistry.barStackBlock();
        };
    }

    /**
     * Whether the server's published policy enables new blocks of this type, placed or grown.
     * Server side only: a client reads {@code ClientServerSettings.isBlockTypeEnabled} instead.
     *
     * @return true if the server config enables this type's block
     */
    public boolean isEnabled() {
        ServerConfig.Settings policy = ServerConfig.settings();
        return enabledAmong(
                policy.enableStorageStackBlock(),
                policy.enableSinglesStackBlock(),
                policy.enableBarStackBlock());
    }

    /**
     * Picks this type's flag from one per-type set of enablement flags, so the server's policy and
     * the client's copy of it map types to flags the same way.
     *
     * @param storage whether the Storage Stack is enabled
     * @param singles whether the Singles Stack is enabled
     * @param bar whether the Bar Stack is enabled
     * @return the flag of this type
     */
    public boolean enabledAmong(boolean storage, boolean singles, boolean bar) {
        return switch (this) {
            case STORAGE_STACK -> storage;
            case SINGLES_STACK -> singles;
            case BAR_STACK -> bar;
        };
    }

    /**
     * Whether blocks of this type have a layout facing that a player can rotate.
     *
     * @return true for Storage and Singles, false for Bar
     */
    public boolean rotates() {
        return rotates;
    }

    /**
     * The sound played when the layout of a block of this type is rotated.
     *
     * @return the registered rotate sound
     * @throws IllegalStateException for {@link #BAR_STACK}, whose blocks do not rotate
     */
    public SoundEvent rotateSound() {
        return switch (this) {
            case STORAGE_STACK -> CommonRegistry.Sound.STORAGE_ROTATE.get();
            case SINGLES_STACK -> CommonRegistry.Sound.SINGLES_ROTATE.get();
            case BAR_STACK -> throw new IllegalStateException("Bar Stacks do not rotate");
        };
    }
}
