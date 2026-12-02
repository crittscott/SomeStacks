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

    /** The Storage Stack block entity, with its client updates validated before loading. */
    public static final class Storage extends StorageStackBE {
        /**
         * Creates the block entity of a Storage Stack block.
         *
         * @param pos the block's position
         * @param state the block's state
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

    /** The Singles Stack block entity, with its client updates validated before loading. */
    public static final class Singles extends SinglesStackBE {
        /**
         * Creates the block entity of a Singles Stack block.
         *
         * @param pos the block's position
         * @param state the block's state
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

    /** The Bar Stack block entity, with its client updates validated before loading. */
    public static final class Bar extends BarStackBE {
        /**
         * Creates the block entity of a Bar Stack block.
         *
         * @param pos the block's position
         * @param state the block's state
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
