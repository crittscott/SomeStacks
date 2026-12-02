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
        /** Played when a player rotates a whole singles stack block. */
        SINGLES_ROTATE("block.singles_stack.rotate"),
        /** Played when a player rotates one item within a singles stack. */
        SINGLES_ROTATE_ITEM("block.singles_stack.rotate_item"),
        /** Played when items are deposited into a storage stack. */
        STORAGE_DEPOSIT("block.storage_stack.deposit"),
        /** Played when items are extracted from a storage stack. */
        STORAGE_EXTRACT("block.storage_stack.extract"),
        /** Played when a player rotates a storage stack block. */
        STORAGE_ROTATE("block.storage_stack.rotate");

        // ResourceLocation is a value type whose namespace and path are final strings.
        @SuppressWarnings("ImmutableEnumChecker")
        private final ResourceLocation id;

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
         * @return the sound event's registry id
         */
        public ResourceLocation id() {
            return id;
        }
    }

    /**
     * The registered storage stack block, available once the loader has registered blocks.
     *
     * @return the block registered under {@link #STORAGE_STACK_BLOCK}
     */
    public static Block storageStackBlock() {
        return lookup(BuiltInRegistries.BLOCK, STORAGE_STACK_BLOCK);
    }

    /**
     * The registered singles stack block, available once the loader has registered blocks.
     *
     * @return the block registered under {@link #SINGLES_STACK_BLOCK}
     */
    public static Block singlesStackBlock() {
        return lookup(BuiltInRegistries.BLOCK, SINGLES_STACK_BLOCK);
    }

    /**
     * The registered bar stack block, available once the loader has registered blocks.
     *
     * @return the block registered under {@link #BAR_STACK_BLOCK}
     */
    public static Block barStackBlock() {
        return lookup(BuiltInRegistries.BLOCK, BAR_STACK_BLOCK);
    }

    /**
     * The registered storage stack block entity type, available once the loader has registered
     * block entity types.
     *
     * @return the type registered under {@link #STORAGE_STACK_BE}
     */
    public static BlockEntityType<StorageStackBE> storageStackBe() {
        return blockEntityType(STORAGE_STACK_BE);
    }

    /**
     * The registered singles stack block entity type, available once the loader has registered
     * block entity types.
     *
     * @return the type registered under {@link #SINGLES_STACK_BE}
     */
    public static BlockEntityType<SinglesStackBE> singlesStackBe() {
        return blockEntityType(SINGLES_STACK_BE);
    }

    /**
     * The registered bar stack block entity type, available once the loader has registered block
     * entity types.
     *
     * @return the type registered under {@link #BAR_STACK_BE}
     */
    public static BlockEntityType<BarStackBE> barStackBe() {
        return blockEntityType(BAR_STACK_BE);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(SomeStacksCommon.MODID, path);
    }

    // Callers read only this class's ids, which each loader registers during mod setup, before any
    // reader runs.
    @SuppressWarnings("NullAway")
    private static <T> T lookup(Registry<T> registry, ResourceLocation id) {
        return registry.getValue(id);
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> BlockEntityType<T> blockEntityType(ResourceLocation id) {
        return (BlockEntityType<T>) lookup(BuiltInRegistries.BLOCK_ENTITY_TYPE, id);
    }
}
