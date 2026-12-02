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

    /** The Storage pile block entity, validating client updates before loading them. */
    public static final class Storage extends StorageStackBE {
        /**
         * Creates the block entity; its block entity type's factory calls this.
         *
         * @param pos the block position
         * @param state the block state at that position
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

    /** The Singles column block entity, validating client updates before loading them. */
    public static final class Singles extends SinglesStackBE {
        /**
         * Creates the block entity; its block entity type's factory calls this.
         *
         * @param pos the block position
         * @param state the block state at that position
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

    /** The Bar column block entity, validating client updates before loading them. */
    public static final class Bar extends BarStackBE {
        /**
         * Creates the block entity; its block entity type's factory calls this.
         *
         * @param pos the block position
         * @param state the block state at that position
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
