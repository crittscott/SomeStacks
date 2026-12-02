package com.github.crittscott.somestacks.block;

import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;

/** Native update entry points validate the complete stack snapshot before inherited loading. */
public final class NeoForgeStackBlockEntities {
    private NeoForgeStackBlockEntities() {}

    private static void update(StackBlockEntity blockEntity, ValueInput input) {
        if (blockEntity.isValidClientUpdate(input)) {
            blockEntity.loadWithComponents(input);
        }
    }

    /** Storage stack block entity whose client update entry points validate before loading. */
    public static final class Storage extends StorageStackBE {
        /**
         * Creates the block entity for a Storage stack block.
         *
         * @param pos the block entity's position
         * @param state the block state at that position
         */
        public Storage(BlockPos pos, BlockState state) {
            super(pos, state);
        }

        @Override
        public void handleUpdateTag(ValueInput input) {
            update(this, input);
        }

        @Override
        public void onDataPacket(Connection connection, ValueInput input) {
            update(this, input);
        }
    }

    /** Singles stack block entity whose client update entry points validate before loading. */
    public static final class Singles extends SinglesStackBE {
        /**
         * Creates the block entity for a Singles stack block.
         *
         * @param pos the block entity's position
         * @param state the block state at that position
         */
        public Singles(BlockPos pos, BlockState state) {
            super(pos, state);
        }

        @Override
        public void handleUpdateTag(ValueInput input) {
            update(this, input);
        }

        @Override
        public void onDataPacket(Connection connection, ValueInput input) {
            update(this, input);
        }
    }

    /** Bar stack block entity whose client update entry points validate before loading. */
    public static final class Bar extends BarStackBE {
        /**
         * Creates the block entity for a Bar stack block.
         *
         * @param pos the block entity's position
         * @param state the block state at that position
         */
        public Bar(BlockPos pos, BlockState state) {
            super(pos, state);
        }

        @Override
        public void handleUpdateTag(ValueInput input) {
            update(this, input);
        }

        @Override
        public void onDataPacket(Connection connection, ValueInput input) {
            update(this, input);
        }
    }
}
