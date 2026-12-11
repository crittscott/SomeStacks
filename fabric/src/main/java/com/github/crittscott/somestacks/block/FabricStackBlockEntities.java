package com.github.crittscott.somestacks.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Fabric stack block entities. Each owns one whole-run Transfer API adapter for its lifetime,
 * which every side of the block and every block of its run resolving the run's ledger share,
 * because that adapter is the {@code SnapshotParticipant} holding a transaction's staged edits.
 */
public final class FabricStackBlockEntities {
    private FabricStackBlockEntities() {}

    /** A Fabric stack block entity, which owns its run's Transfer API adapter. */
    public interface Automated {
        /**
         * This block entity's one Transfer API adapter. A whole-run view: whichever block a caller
         * asks, it reads and stages edits against the complete run.
         *
         * @return the adapter this block entity owns, never null
         */
        FabricRunItemStorage itemStorage();
    }

    /** The Storage pile block entity with its Transfer API adapter. */
    public static final class Storage extends StorageStackBE implements Automated {
        private final FabricRunItemStorage itemStorage = new FabricRunItemStorage(this);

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
        public FabricRunItemStorage itemStorage() {
            return itemStorage;
        }
    }

    /** The Singles column block entity with its Transfer API adapter. */
    public static final class Singles extends SinglesStackBE implements Automated {
        private final FabricRunItemStorage itemStorage = new FabricRunItemStorage(this);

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
        public FabricRunItemStorage itemStorage() {
            return itemStorage;
        }
    }

    /** The Bar column block entity with its Transfer API adapter. */
    public static final class Bar extends BarStackBE implements Automated {
        private final FabricRunItemStorage itemStorage = new FabricRunItemStorage(this);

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
        public FabricRunItemStorage itemStorage() {
            return itemStorage;
        }
    }
}
