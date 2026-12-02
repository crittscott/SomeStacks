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

    /** Registry id of the Storage Stack block. */
    public static final Identifier STORAGE_STACK_BLOCK = id("storage_stack_block");

    /** Registry id of the Singles Stack block. */
    public static final Identifier SINGLES_STACK_BLOCK = id("singles_stack_block");

    /** Registry id of the Bar Stack block. */
    public static final Identifier BAR_STACK_BLOCK = id("bar_stack_block");

    /** Registry id of the Storage Stack block entity type. */
    public static final Identifier STORAGE_STACK_BE = id("stack_be");

    /** Registry id of the Singles Stack block entity type. */
    public static final Identifier SINGLES_STACK_BE = id("singles_stack_be");

    /** Registry id of the Bar Stack block entity type. */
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
        /** Played when an item goes into a Singles Stack. */
        SINGLES_DEPOSIT("block.singles_stack.deposit"),
        /** Played when an item comes out of a Singles Stack. */
        SINGLES_EXTRACT("block.singles_stack.extract"),
        /** Played when a Singles Stack block is rotated. */
        SINGLES_ROTATE("block.singles_stack.rotate"),
        /** Played when one item in a Singles Stack is rotated. */
        SINGLES_ROTATE_ITEM("block.singles_stack.rotate_item"),
        /** Played when items go into a Storage Stack. */
        STORAGE_DEPOSIT("block.storage_stack.deposit"),
        /** Played when items come out of a Storage Stack. */
        STORAGE_EXTRACT("block.storage_stack.extract"),
        /** Played when a Storage Stack block is rotated. */
        STORAGE_ROTATE("block.storage_stack.rotate");

        // Identifier is a value type of final namespace and path strings, assigned once here.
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
         * The id this sound is registered under, in the mod's namespace.
         *
         * @return the sound event id
         */
        public Identifier id() {
            return id;
        }
    }

    /**
     * The registered Storage Stack block, available once the loader has registered blocks.
     *
     * @return the block registered as {@link #STORAGE_STACK_BLOCK}
     */
    public static Block storageStackBlock() {
        return lookup(BuiltInRegistries.BLOCK, STORAGE_STACK_BLOCK);
    }

    /**
     * The registered Singles Stack block, available once the loader has registered blocks.
     *
     * @return the block registered as {@link #SINGLES_STACK_BLOCK}
     */
    public static Block singlesStackBlock() {
        return lookup(BuiltInRegistries.BLOCK, SINGLES_STACK_BLOCK);
    }

    /**
     * The registered Bar Stack block, available once the loader has registered blocks.
     *
     * @return the block registered as {@link #BAR_STACK_BLOCK}
     */
    public static Block barStackBlock() {
        return lookup(BuiltInRegistries.BLOCK, BAR_STACK_BLOCK);
    }

    /**
     * The registered Storage Stack block entity type, available once the loader has registered
     * block entity types.
     *
     * @return the type registered as {@link #STORAGE_STACK_BE}
     */
    public static BlockEntityType<StorageStackBE> storageStackBe() {
        return blockEntityType(STORAGE_STACK_BE);
    }

    /**
     * The registered Singles Stack block entity type, available once the loader has registered
     * block entity types.
     *
     * @return the type registered as {@link #SINGLES_STACK_BE}
     */
    public static BlockEntityType<SinglesStackBE> singlesStackBe() {
        return blockEntityType(SINGLES_STACK_BE);
    }

    /**
     * The registered Bar Stack block entity type, available once the loader has registered block
     * entity types.
     *
     * @return the type registered as {@link #BAR_STACK_BE}
     */
    public static BlockEntityType<BarStackBE> barStackBe() {
        return blockEntityType(BAR_STACK_BE);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(SomeStacksCommon.MODID, path);
    }

    // Callers pass only the mod's own ids, which each loader registers during mod setup before
    // any reader runs.
    @SuppressWarnings("NullAway")
    private static <T> T lookup(Registry<T> registry, Identifier id) {
        return registry.getValue(id);
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> BlockEntityType<T> blockEntityType(Identifier id) {
        return (BlockEntityType<T>) lookup(BuiltInRegistries.BLOCK_ENTITY_TYPE, id);
    }
}
