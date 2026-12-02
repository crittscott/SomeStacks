package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StorageStackBE;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Shared identifiers and access to values after loader-native registration completes. */
public final class CommonRegistry {
    private CommonRegistry() {}

    /** Registry id of the storage stack block. */
    public static final ResourceLocation STORAGE_STACK_BLOCK = id("storage_stack_block");

    /** Registry id of the singles stack block. */
    public static final ResourceLocation SINGLES_STACK_BLOCK = id("singles_stack_block");

    /** Registry id of the bar stack block. */
    public static final ResourceLocation BAR_STACK_BLOCK = id("bar_stack_block");

    /** Registry id of the storage stack's block entity type. */
    public static final ResourceLocation STORAGE_STACK_BE = id("stack_be");

    /** Registry id of the singles stack's block entity type. */
    public static final ResourceLocation SINGLES_STACK_BE = id("singles_stack_be");

    /** Registry id of the bar stack's block entity type. */
    public static final ResourceLocation BAR_STACK_BE = id("bar_stack_be");

    /**
     * The mod's sound events, declared once. Each loader registers every entry under its {@link
     * #id()}, and common code plays {@link #get()}.
     */
    public enum Sound {
        /** Played when items are added to a bar stack. */
        BAR_DEPOSIT("block.bar_stack.deposit"),
        /** Played when items are taken from a bar stack. */
        BAR_EXTRACT("block.bar_stack.extract"),
        /** Played when an item is added to a singles stack. */
        SINGLES_DEPOSIT("block.singles_stack.deposit"),
        /** Played when an item is taken from a singles stack. */
        SINGLES_EXTRACT("block.singles_stack.extract"),
        /** Played when a singles stack is rotated. */
        SINGLES_ROTATE("block.singles_stack.rotate"),
        /** Played when one item in a singles stack is rotated. */
        SINGLES_ROTATE_ITEM("block.singles_stack.rotate_item"),
        /** Played when items are added to a storage stack. */
        STORAGE_DEPOSIT("block.storage_stack.deposit"),
        /** Played when items are taken from a storage stack. */
        STORAGE_EXTRACT("block.storage_stack.extract"),
        /** Played when a storage stack is rotated. */
        STORAGE_ROTATE("block.storage_stack.rotate");

        // ResourceLocation keeps its namespace and path in private final String fields.
        @SuppressWarnings("ImmutableEnumChecker")
        private final ResourceLocation id;

        Sound(String path) {
            id = CommonRegistry.id(path);
        }

        /**
         * The registered event, available once the loader has registered sounds.
         *
         * @return the registered sound event for this entry
         * @throws IllegalStateException if the sound is not registered
         */
        public SoundEvent get() {
            return require(BuiltInRegistries.SOUND_EVENT, id);
        }

        /**
         * The id under which each loader registers this sound.
         *
         * @return this sound's registry id in the mod's namespace
         */
        public ResourceLocation id() {
            return id;
        }
    }

    /**
     * The registered storage stack block, available once loader-native registration has completed.
     *
     * @return the registered storage stack block
     * @throws IllegalStateException if it is not registered
     */
    public static Block storageStackBlock() {
        return require(BuiltInRegistries.BLOCK, STORAGE_STACK_BLOCK);
    }

    /**
     * The registered singles stack block, available once loader-native registration has completed.
     *
     * @return the registered singles stack block
     * @throws IllegalStateException if it is not registered
     */
    public static Block singlesStackBlock() {
        return require(BuiltInRegistries.BLOCK, SINGLES_STACK_BLOCK);
    }

    /**
     * The registered bar stack block, available once loader-native registration has completed.
     *
     * @return the registered bar stack block
     * @throws IllegalStateException if it is not registered
     */
    public static Block barStackBlock() {
        return require(BuiltInRegistries.BLOCK, BAR_STACK_BLOCK);
    }

    /**
     * The registered storage stack block entity type, available once loader-native registration has
     * completed.
     *
     * @return the registered storage stack block entity type
     * @throws IllegalStateException if it is not registered
     */
    public static BlockEntityType<StorageStackBE> storageStackBe() {
        return blockEntityType(STORAGE_STACK_BE);
    }

    /**
     * The registered singles stack block entity type, available once loader-native registration has
     * completed.
     *
     * @return the registered singles stack block entity type
     * @throws IllegalStateException if it is not registered
     */
    public static BlockEntityType<SinglesStackBE> singlesStackBe() {
        return blockEntityType(SINGLES_STACK_BE);
    }

    /**
     * The registered bar stack block entity type, available once loader-native registration has
     * completed.
     *
     * @return the registered bar stack block entity type
     * @throws IllegalStateException if it is not registered
     */
    public static BlockEntityType<BarStackBE> barStackBe() {
        return blockEntityType(BAR_STACK_BE);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(SomeStacksCommon.MODID, path);
    }

    // getValue returns null only for an absent id, and containsKey rejects that case first.
    @SuppressWarnings("NullAway")
    private static <T> T require(Registry<T> registry, ResourceLocation id) {
        if (!registry.containsKey(id)) {
            throw new IllegalStateException("Some Stacks registry entry is missing: " + id);
        }
        return registry.getValue(id);
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> BlockEntityType<T> blockEntityType(ResourceLocation id) {
        return (BlockEntityType<T>) require(BuiltInRegistries.BLOCK_ENTITY_TYPE, id);
    }
}
