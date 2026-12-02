package com.github.crittscott.somestacks.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.Connection;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;

/** Native update entry points validate the complete stack snapshot before inherited loading. */
public final class ForgeStackBlockEntities {
    private ForgeStackBlockEntities() {}

    private static void update(StackBlockEntity blockEntity, ValueInput input) {
        if (blockEntity.isValidClientUpdate(input)) {
            blockEntity.loadWithComponents(input);
        }
    }

    /**
     * The Storage stack block entity Forge creates, whose client update entry points validate the
     * snapshot before loading it.
     */
    public static final class Storage extends StorageStackBE {
        /**
         * Creates the block entity for a Storage stack block.
         *
         * @param pos the block's position
         * @param state the block's state
         */
        public Storage(BlockPos pos, BlockState state) {
            super(pos, state);
        }

        @Override
        public void handleUpdateTag(ValueInput input, HolderLookup.Provider registries) {
            update(this, input);
        }

        @Override
        public void onDataPacket(
                Connection connection, ValueInput input, HolderLookup.Provider registries) {
            update(this, input);
        }
    }

    /**
     * The Singles stack block entity Forge creates, whose client update entry points validate the
     * snapshot before loading it.
     */
    public static final class Singles extends SinglesStackBE {
        /**
         * Creates the block entity for a Singles stack block.
         *
         * @param pos the block's position
         * @param state the block's state
         */
        public Singles(BlockPos pos, BlockState state) {
            super(pos, state);
        }

        @Override
        public void handleUpdateTag(ValueInput input, HolderLookup.Provider registries) {
            update(this, input);
        }

        @Override
        public void onDataPacket(
                Connection connection, ValueInput input, HolderLookup.Provider registries) {
            update(this, input);
        }
    }

    /**
     * The Bar stack block entity Forge creates, whose client update entry points validate the
     * snapshot before loading it.
     */
    public static final class Bar extends BarStackBE {
        /**
         * Creates the block entity for a Bar stack block.
         *
         * @param pos the block's position
         * @param state the block's state
         */
        public Bar(BlockPos pos, BlockState state) {
            super(pos, state);
        }

        @Override
        public void handleUpdateTag(ValueInput input, HolderLookup.Provider registries) {
            update(this, input);
        }

        @Override
        public void onDataPacket(
                Connection connection, ValueInput input, HolderLookup.Provider registries) {
            update(this, input);
        }
    }
}
