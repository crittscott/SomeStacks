package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StorageStackBE;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Shared identifiers and access to values after loader-native registration completes. */
public final class CommonRegistry {
    private CommonRegistry() {}

    /** The registry id of the Storage Stack block. */
    public static final Identifier STORAGE_STACK_BLOCK = id("storage_stack_block");

    /** The registry id of the Singles Stack block. */
    public static final Identifier SINGLES_STACK_BLOCK = id("singles_stack_block");

    /** The registry id of the Bar Stack block. */
    public static final Identifier BAR_STACK_BLOCK = id("bar_stack_block");

    /** The registry id of the Storage Stack block entity type. */
    public static final Identifier STORAGE_STACK_BE = id("stack_be");

    /** The registry id of the Singles Stack block entity type. */
    public static final Identifier SINGLES_STACK_BE = id("singles_stack_be");

    /** The registry id of the Bar Stack block entity type. */
    public static final Identifier BAR_STACK_BE = id("bar_stack_be");

    /**
     * The mod's sound events, declared once. Each loader registers every entry under its {@link
     * #id()}, and common code plays {@link #get()}.
     */
    public enum Sound {
        /** Played when items go into a Bar Stack. */
        BAR_DEPOSIT("block.bar_stack.deposit"),
        /** Played when items come out of a Bar Stack. */
        BAR_EXTRACT("block.bar_stack.extract"),
        /** Played when items go into a Singles Stack. */
        SINGLES_DEPOSIT("block.singles_stack.deposit"),
        /** Played when items come out of a Singles Stack. */
        SINGLES_EXTRACT("block.singles_stack.extract"),
        /** Played when a Singles Stack block is turned a quarter. */
        SINGLES_ROTATE("block.singles_stack.rotate"),
        /** Played when one item in a Singles Stack is turned a quarter. */
        SINGLES_ROTATE_ITEM("block.singles_stack.rotate_item"),
        /** Played when items go into a Storage Stack. */
        STORAGE_DEPOSIT("block.storage_stack.deposit"),
        /** Played when items come out of a Storage Stack. */
        STORAGE_EXTRACT("block.storage_stack.extract"),
        /** Played when a Storage Stack block is turned a quarter. */
        STORAGE_ROTATE("block.storage_stack.rotate");

        // Identifier keeps its namespace and path in private final strings, so the id never
        // changes.
        @SuppressWarnings("ImmutableEnumChecker")
        private final Identifier id;

        Sound(String path) {
            id = CommonRegistry.id(path);
        }

        /**
         * The registered event, available once the loader has registered sounds.
         *
         * @return the sound event registered under {@link #id()}
         */
        public SoundEvent get() {
            return lookup(BuiltInRegistries.SOUND_EVENT, id);
        }

        /**
         * The registry id this sound is registered under.
         *
         * @return the sound's id in the mod namespace
         */
        public Identifier id() {
            return id;
        }
    }

    /**
     * Looks up the registered Storage Stack block; valid once loader registration has run.
     *
     * @return the registered Storage Stack block
     */
    public static Block storageStackBlock() {
        return lookup(BuiltInRegistries.BLOCK, STORAGE_STACK_BLOCK);
    }

    /**
     * Looks up the registered Singles Stack block; valid once loader registration has run.
     *
     * @return the registered Singles Stack block
     */
    public static Block singlesStackBlock() {
        return lookup(BuiltInRegistries.BLOCK, SINGLES_STACK_BLOCK);
    }

    /**
     * Looks up the registered Bar Stack block; valid once loader registration has run.
     *
     * @return the registered Bar Stack block
     */
    public static Block barStackBlock() {
        return lookup(BuiltInRegistries.BLOCK, BAR_STACK_BLOCK);
    }

    /**
     * Looks up the registered Storage Stack block entity type; valid once loader registration has
     * run.
     *
     * @return the registered Storage Stack block entity type
     */
    public static BlockEntityType<StorageStackBE> storageStackBe() {
        return blockEntityType(STORAGE_STACK_BE);
    }

    /**
     * Looks up the registered Singles Stack block entity type; valid once loader registration has
     * run.
     *
     * @return the registered Singles Stack block entity type
     */
    public static BlockEntityType<SinglesStackBE> singlesStackBe() {
        return blockEntityType(SINGLES_STACK_BE);
    }

    /**
     * Looks up the registered Bar Stack block entity type; valid once loader registration has run.
     *
     * @return the registered Bar Stack block entity type
     */
    public static BlockEntityType<BarStackBE> barStackBe() {
        return blockEntityType(BAR_STACK_BE);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(SomeStacksCommon.MODID, path);
    }

    // Every id here names an entry each loader registers during mod setup, before any reader runs.
    @SuppressWarnings("NullAway")
    private static <T> T lookup(Registry<T> registry, Identifier id) {
        return registry.getValue(id);
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> BlockEntityType<T> blockEntityType(Identifier id) {
        return (BlockEntityType<T>) lookup(BuiltInRegistries.BLOCK_ENTITY_TYPE, id);
    }
}
