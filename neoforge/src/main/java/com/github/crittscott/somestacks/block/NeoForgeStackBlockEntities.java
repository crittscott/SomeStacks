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

    /**
     * The registered NeoForge storage block entity: validates client update tags and data packets
     * before loading them.
     */
    public static final class Storage extends StorageStackBE {
        /**
         * Creates the block entity; the registered block entity type calls this.
         *
         * @param pos the block entity's position
         * @param state the block state it belongs to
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

    /**
     * The registered NeoForge singles block entity: validates client update tags and data packets
     * before loading them.
     */
    public static final class Singles extends SinglesStackBE {
        /**
         * Creates the block entity; the registered block entity type calls this.
         *
         * @param pos the block entity's position
         * @param state the block state it belongs to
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

    /**
     * The registered NeoForge bar block entity: validates client update tags and data packets
     * before loading them.
     */
    public static final class Bar extends BarStackBE {
        /**
         * Creates the block entity; the registered block entity type calls this.
         *
         * @param pos the block entity's position
         * @param state the block state it belongs to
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
