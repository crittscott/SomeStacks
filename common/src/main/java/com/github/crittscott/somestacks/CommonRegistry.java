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

    /** Registry id of the storage stack block entity type. */
    public static final ResourceLocation STORAGE_STACK_BE = id("stack_be");

    /** Registry id of the singles stack block entity type. */
    public static final ResourceLocation SINGLES_STACK_BE = id("singles_stack_be");

    /** Registry id of the bar stack block entity type. */
    public static final ResourceLocation BAR_STACK_BE = id("bar_stack_be");

    /**
     * The mod's sound events, declared once. Each loader registers every entry under its {@link
     * #id()}, and common code plays {@link #get()}.
     */
    public enum Sound {
        /** Played when items are deposited into a bar stack. */
        BAR_DEPOSIT("block.bar_stack.deposit"),
        /** Played when items are extracted from a bar stack. */
        BAR_EXTRACT("block.bar_stack.extract"),
        /** Played when items are deposited into a singles stack. */
        SINGLES_DEPOSIT("block.singles_stack.deposit"),
        /** Played when items are extracted from a singles stack. */
        SINGLES_EXTRACT("block.singles_stack.extract"),
        /** Played when a singles stack is rotated. */
        SINGLES_ROTATE("block.singles_stack.rotate"),
        /** Played when an item held in a singles stack is rotated. */
        SINGLES_ROTATE_ITEM("block.singles_stack.rotate_item"),
        /** Played when items are deposited into a storage stack. */
        STORAGE_DEPOSIT("block.storage_stack.deposit"),
        /** Played when items are extracted from a storage stack. */
        STORAGE_EXTRACT("block.storage_stack.extract"),
        /** Played when a storage stack is rotated. */
        STORAGE_ROTATE("block.storage_stack.rotate");

        // ResourceLocation is an immutable namespace and path value that Minecraft does not
        // annotate @Immutable.
        @SuppressWarnings("ImmutableEnumChecker")
        private final ResourceLocation id;

        Sound(String path) {
            id = CommonRegistry.id(path);
        }

        /**
         * The registered event, available once the loader has registered sounds.
         *
         * @return the sound event registered under {@link #id()}
         * @throws IllegalStateException if no sound event is registered under that id
         */
        public SoundEvent get() {
            return require(BuiltInRegistries.SOUND_EVENT, id);
        }

        /**
         * The id each loader registers this sound event under.
         *
         * @return this sound's registry id in the mod's namespace
         */
        public ResourceLocation id() {
            return id;
        }
    }

    /**
     * The registered storage stack block.
     *
     * @return the block registered under {@link #STORAGE_STACK_BLOCK}
     * @throws IllegalStateException if the block has not been registered
     */
    public static Block storageStackBlock() {
        return require(BuiltInRegistries.BLOCK, STORAGE_STACK_BLOCK);
    }

    /**
     * The registered singles stack block.
     *
     * @return the block registered under {@link #SINGLES_STACK_BLOCK}
     * @throws IllegalStateException if the block has not been registered
     */
    public static Block singlesStackBlock() {
        return require(BuiltInRegistries.BLOCK, SINGLES_STACK_BLOCK);
    }

    /**
     * The registered bar stack block.
     *
     * @return the block registered under {@link #BAR_STACK_BLOCK}
     * @throws IllegalStateException if the block has not been registered
     */
    public static Block barStackBlock() {
        return require(BuiltInRegistries.BLOCK, BAR_STACK_BLOCK);
    }

    /**
     * The registered storage stack block entity type.
     *
     * @return the type registered under {@link #STORAGE_STACK_BE}
     * @throws IllegalStateException if the type has not been registered
     */
    public static BlockEntityType<StorageStackBE> storageStackBe() {
        return blockEntityType(STORAGE_STACK_BE);
    }

    /**
     * The registered singles stack block entity type.
     *
     * @return the type registered under {@link #SINGLES_STACK_BE}
     * @throws IllegalStateException if the type has not been registered
     */
    public static BlockEntityType<SinglesStackBE> singlesStackBe() {
        return blockEntityType(SINGLES_STACK_BE);
    }

    /**
     * The registered bar stack block entity type.
     *
     * @return the type registered under {@link #BAR_STACK_BE}
     * @throws IllegalStateException if the type has not been registered
     */
    public static BlockEntityType<BarStackBE> barStackBe() {
        return blockEntityType(BAR_STACK_BE);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(SomeStacksCommon.MODID, path);
    }

    // The containsKey check just above guarantees registry.get finds the entry.
    @SuppressWarnings("NullAway")
    private static <T> T require(Registry<T> registry, ResourceLocation id) {
        if (!registry.containsKey(id)) {
            throw new IllegalStateException("Some Stacks registry entry is missing: " + id);
        }
        return registry.get(id);
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> BlockEntityType<T> blockEntityType(ResourceLocation id) {
        return (BlockEntityType<T>) require(BuiltInRegistries.BLOCK_ENTITY_TYPE, id);
    }
}
