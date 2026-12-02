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

    /** The NeoForge Storage Stack block entity, validating client updates before loading them. */
    public static final class Storage extends StorageStackBE {
        /**
         * Creates an empty Storage Stack block entity.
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

    /** The NeoForge Singles Stack block entity, validating client updates before loading them. */
    public static final class Singles extends SinglesStackBE {
        /**
         * Creates an empty Singles Stack block entity.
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

    /** The NeoForge Bar Stack block entity, validating client updates before loading them. */
    public static final class Bar extends BarStackBE {
        /**
         * Creates an empty Bar Stack block entity.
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
