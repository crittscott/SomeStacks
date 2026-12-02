package com.github.crittscott.somestacks.block;

/** Fabric-only storage attached to a stack block entity for its lifetime. */
public interface FabricStorageOwner {
    /**
     * Returns this block entity's Transfer API storage, creating it on first use.
     *
     * @return the same storage instance for the block entity's whole lifetime
     */
    FabricRunItemStorage someStacksStorage();
}
