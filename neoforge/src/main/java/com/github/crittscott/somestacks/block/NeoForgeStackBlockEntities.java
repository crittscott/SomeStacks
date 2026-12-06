package com.github.crittscott.somestacks.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.state.BlockState;

/** Native update entry points validate the complete stack snapshot before inherited loading. */
public final class NeoForgeStackBlockEntities {
    private NeoForgeStackBlockEntities() {}

    private static void update(
            StackBlockEntity blockEntity, CompoundTag tag, HolderLookup.Provider registries) {
        if (blockEntity.isValidClientUpdate(tag, registries)) {
            blockEntity.loadWithComponents(tag, registries);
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
        public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
            update(this, tag, registries);
        }

        @Override
        public void onDataPacket(
                Connection connection,
                ClientboundBlockEntityDataPacket packet,
                HolderLookup.Provider registries) {
            update(this, packet.getTag(), registries);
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
        public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
            update(this, tag, registries);
        }

        @Override
        public void onDataPacket(
                Connection connection,
                ClientboundBlockEntityDataPacket packet,
                HolderLookup.Provider registries) {
            update(this, packet.getTag(), registries);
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
        public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
            update(this, tag, registries);
        }

        @Override
        public void onDataPacket(
                Connection connection,
                ClientboundBlockEntityDataPacket packet,
                HolderLookup.Provider registries) {
            update(this, packet.getTag(), registries);
        }
    }
}
