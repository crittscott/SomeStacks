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

    /** Registry ID of the storage stack block. */
    public static final Identifier STORAGE_STACK_BLOCK = id("storage_stack_block");

    /** Registry ID of the singles stack block. */
    public static final Identifier SINGLES_STACK_BLOCK = id("singles_stack_block");

    /** Registry ID of the bar stack block. */
    public static final Identifier BAR_STACK_BLOCK = id("bar_stack_block");

    /** Registry ID of the storage stack's block entity type. */
    public static final Identifier STORAGE_STACK_BE = id("stack_be");

    /** Registry ID of the singles stack's block entity type. */
    public static final Identifier SINGLES_STACK_BE = id("singles_stack_be");

    /** Registry ID of the bar stack's block entity type. */
    public static final Identifier BAR_STACK_BE = id("bar_stack_be");

    /**
     * The mod's sound events, declared once. Each loader registers every entry under its {@link
     * #id()}, and common code plays {@link #get()}.
     */
    public enum Sound {
        /** Played when items are put into a bar stack. */
        BAR_DEPOSIT("block.bar_stack.deposit"),
        /** Played when items are taken out of a bar stack. */
        BAR_EXTRACT("block.bar_stack.extract"),
        /** Played when an item is put into a singles stack. */
        SINGLES_DEPOSIT("block.singles_stack.deposit"),
        /** Played when an item is taken out of a singles stack. */
        SINGLES_EXTRACT("block.singles_stack.extract"),
        /** Played when a singles stack block is rotated. */
        SINGLES_ROTATE("block.singles_stack.rotate"),
        /** Played when an item inside a singles stack is rotated. */
        SINGLES_ROTATE_ITEM("block.singles_stack.rotate_item"),
        /** Played when items are put into a storage stack. */
        STORAGE_DEPOSIT("block.storage_stack.deposit"),
        /** Played when items are taken out of a storage stack. */
        STORAGE_EXTRACT("block.storage_stack.extract"),
        /** Played when a storage stack block is rotated. */
        STORAGE_ROTATE("block.storage_stack.rotate");

        // Identifier keeps its namespace and path in private final String fields.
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
         * The ID this sound event is registered under.
         *
         * @return the sound's registry ID in the mod's namespace
         */
        public Identifier id() {
            return id;
        }
    }

    /**
     * The registered storage stack block.
     *
     * @return the block registered under {@link #STORAGE_STACK_BLOCK}
     */
    public static Block storageStackBlock() {
        return lookup(BuiltInRegistries.BLOCK, STORAGE_STACK_BLOCK);
    }

    /**
     * The registered singles stack block.
     *
     * @return the block registered under {@link #SINGLES_STACK_BLOCK}
     */
    public static Block singlesStackBlock() {
        return lookup(BuiltInRegistries.BLOCK, SINGLES_STACK_BLOCK);
    }

    /**
     * The registered bar stack block.
     *
     * @return the block registered under {@link #BAR_STACK_BLOCK}
     */
    public static Block barStackBlock() {
        return lookup(BuiltInRegistries.BLOCK, BAR_STACK_BLOCK);
    }

    /**
     * The registered storage stack block entity type.
     *
     * @return the block entity type registered under {@link #STORAGE_STACK_BE}
     */
    public static BlockEntityType<StorageStackBE> storageStackBe() {
        return blockEntityType(STORAGE_STACK_BE);
    }

    /**
     * The registered singles stack block entity type.
     *
     * @return the block entity type registered under {@link #SINGLES_STACK_BE}
     */
    public static BlockEntityType<SinglesStackBE> singlesStackBe() {
        return blockEntityType(SINGLES_STACK_BE);
    }

    /**
     * The registered bar stack block entity type.
     *
     * @return the block entity type registered under {@link #BAR_STACK_BE}
     */
    public static BlockEntityType<BarStackBE> barStackBe() {
        return blockEntityType(BAR_STACK_BE);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(SomeStacksCommon.MODID, path);
    }

    // Every caller passes one of this class's IDs, which each loader registers during mod setup
    // before any lookup runs.
    @SuppressWarnings("NullAway")
    private static <T> T lookup(Registry<T> registry, Identifier id) {
        return registry.getValue(id);
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> BlockEntityType<T> blockEntityType(Identifier id) {
        return (BlockEntityType<T>) lookup(BuiltInRegistries.BLOCK_ENTITY_TYPE, id);
    }
}
