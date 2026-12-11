package com.github.crittscott.somestacks.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.Connection;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;

import java.util.function.Supplier;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The Forge stack block entities. Native update entry points validate the complete stack snapshot
 * before inherited loading, and each entity exposes one whole-run {@code
 * ForgeCapabilities.ITEM_HANDLER} view, the same for every queried side, invalidated with the
 * entity's other capabilities.
 */
public final class ForgeStackBlockEntities {
    private ForgeStackBlockEntities() {}

    private static <T> LazyOptional<T> capability(
            Capability<T> capability,
            LazyOptional<IItemHandler> itemHandler,
            Supplier<LazyOptional<T>> inherited) {
        return capability == ForgeCapabilities.ITEM_HANDLER ? itemHandler.cast() : inherited.get();
    }

    private static LazyOptional<IItemHandler> itemHandler(StackBlockEntity blockEntity) {
        return LazyOptional.of(() -> new ForgeRunItemHandler(blockEntity));
    }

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
        private final LazyOptional<IItemHandler> itemHandler = itemHandler(this);

        /**
         * Creates the block entity for a Storage stack block.
         *
         * @param pos the block's position
         * @param state the block's state
         */
        public Storage(BlockPos pos, BlockState state) {
            super(pos, state);
        }

        @Nonnull
        @Override
        public <T> LazyOptional<T> getCapability(
                @Nonnull Capability<T> cap, @Nullable Direction side) {
            return capability(cap, itemHandler, () -> super.getCapability(cap, side));
        }

        @Override
        public void handleUpdateTag(ValueInput input, HolderLookup.Provider registries) {
            update(this, input);
        }

        @Override
        public void invalidateCaps() {
            super.invalidateCaps();
            itemHandler.invalidate();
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
        private final LazyOptional<IItemHandler> itemHandler = itemHandler(this);

        /**
         * Creates the block entity for a Singles stack block.
         *
         * @param pos the block's position
         * @param state the block's state
         */
        public Singles(BlockPos pos, BlockState state) {
            super(pos, state);
        }

        @Nonnull
        @Override
        public <T> LazyOptional<T> getCapability(
                @Nonnull Capability<T> cap, @Nullable Direction side) {
            return capability(cap, itemHandler, () -> super.getCapability(cap, side));
        }

        @Override
        public void handleUpdateTag(ValueInput input, HolderLookup.Provider registries) {
            update(this, input);
        }

        @Override
        public void invalidateCaps() {
            super.invalidateCaps();
            itemHandler.invalidate();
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
        private final LazyOptional<IItemHandler> itemHandler = itemHandler(this);

        /**
         * Creates the block entity for a Bar stack block.
         *
         * @param pos the block's position
         * @param state the block's state
         */
        public Bar(BlockPos pos, BlockState state) {
            super(pos, state);
        }

        @Nonnull
        @Override
        public <T> LazyOptional<T> getCapability(
                @Nonnull Capability<T> cap, @Nullable Direction side) {
            return capability(cap, itemHandler, () -> super.getCapability(cap, side));
        }

        @Override
        public void handleUpdateTag(ValueInput input, HolderLookup.Provider registries) {
            update(this, input);
        }

        @Override
        public void invalidateCaps() {
            super.invalidateCaps();
            itemHandler.invalidate();
        }

        @Override
        public void onDataPacket(
                Connection connection, ValueInput input, HolderLookup.Provider registries) {
            update(this, input);
        }
    }
}
