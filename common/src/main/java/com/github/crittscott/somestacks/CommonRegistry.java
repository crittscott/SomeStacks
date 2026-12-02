package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StorageStackBE;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.util.function.Supplier;

/**
 * Loader-neutral access to the registered blocks, block entity types, and sound events. Each
 * loader's registration class ({@code ForgeRegistry} or {@code FabricRegistry}) assigns these once
 * registration is set up; common code never registers anything itself, only reads these back.
 *
 * <p>There are no block items, recipes, or menus: stacks enter the world through player gestures or
 * automation, and players access contents by clicking rendered cells. Each block class supplies its
 * own shared properties. Singles and Bar use dynamic shapes; all types block pistons because moving
 * a stack would leave its block entity behind.
 */
public final class CommonRegistry {
    private CommonRegistry() {}

    /** Registry paths shared by the loader registration mechanisms. */
    public static final String STORAGE_STACK_BLOCK_ID = "storage_stack_block";

    /** Registry path of the Singles Stack block. */
    public static final String SINGLES_STACK_BLOCK_ID = "singles_stack_block";

    /** Registry path of the Bar Stack block. */
    public static final String BAR_STACK_BLOCK_ID = "bar_stack_block";

    /** Registry path of the Storage Stack block entity type. */
    public static final String STORAGE_STACK_BE_ID = "stack_be";

    /** Registry path of the Singles Stack block entity type. */
    public static final String SINGLES_STACK_BE_ID = "singles_stack_be";

    /** Registry path of the Bar Stack block entity type. */
    public static final String BAR_STACK_BE_ID = "bar_stack_be";

    /** The registered Storage Stack block. */
    // Each loader's registration class assigns this during mod setup, before any reader runs.
    @SuppressWarnings("NullAway.Init")
    public static Supplier<Block> STORAGE_STACK_BLOCK;

    /** The registered Singles Stack block. */
    // Each loader's registration class assigns this during mod setup, before any reader runs.
    @SuppressWarnings("NullAway.Init")
    public static Supplier<Block> SINGLES_STACK_BLOCK;

    /** The registered Bar Stack block. */
    // Each loader's registration class assigns this during mod setup, before any reader runs.
    @SuppressWarnings("NullAway.Init")
    public static Supplier<Block> BAR_STACK_BLOCK;

    /** The registered Storage Stack block entity type. */
    // Each loader's registration class assigns this during mod setup, before any reader runs.
    @SuppressWarnings("NullAway.Init")
    public static Supplier<BlockEntityType<StorageStackBE>> STORAGE_STACK_BE;

    /** The registered Singles Stack block entity type. */
    // Each loader's registration class assigns this during mod setup, before any reader runs.
    @SuppressWarnings("NullAway.Init")
    public static Supplier<BlockEntityType<SinglesStackBE>> SINGLES_STACK_BE;

    /** The registered Bar Stack block entity type. */
    // Each loader's registration class assigns this during mod setup, before any reader runs.
    @SuppressWarnings("NullAway.Init")
    public static Supplier<BlockEntityType<BarStackBE>> BAR_STACK_BE;

    /**
     * One sound event per stack action, {@code somestacks:block.<type>.<action>}. Each loader
     * registers every constant under its path and binds the registered event to it; resource packs
     * replace what each plays through {@code assets/somestacks/sounds.json}.
     */
    public enum Sound {
        /** A bar placed into a Bar Stack. */
        BAR_DEPOSIT("block.bar_stack.deposit"),
        /** A bar taken from a Bar Stack. */
        BAR_EXTRACT("block.bar_stack.extract"),
        /** An item placed into a Singles Stack. */
        SINGLES_DEPOSIT("block.singles_stack.deposit"),
        /** An item taken from a Singles Stack. */
        SINGLES_EXTRACT("block.singles_stack.extract"),
        /** A Singles Stack's layout rotated. */
        SINGLES_ROTATE("block.singles_stack.rotate"),
        /** One item in a Singles Stack rotated. */
        SINGLES_ROTATE_ITEM("block.singles_stack.rotate_item"),
        /** Items deposited into a Storage Stack. */
        STORAGE_DEPOSIT("block.storage_stack.deposit"),
        /** Items taken from a Storage Stack. */
        STORAGE_EXTRACT("block.storage_stack.extract"),
        /** A Storage Stack's layout rotated. */
        STORAGE_ROTATE("block.storage_stack.rotate");

        private final String path;

        // The loader binds the registered event once during registration, before any sound plays;
        // the constant holds that late binding rather than changing state.
        @SuppressWarnings({"ImmutableEnumChecker", "NullAway.Init"})
        private Supplier<SoundEvent> event;

        Sound(String path) {
            this.path = path;
        }

        /**
         * Binds the loader's registered event; the loader calls this once per constant.
         *
         * @param registered supplies the event registered under {@link #path()}
         */
        public void bind(Supplier<SoundEvent> registered) {
            event = registered;
        }

        /**
         * The registered event.
         *
         * @return the sound event bound for this action
         */
        public SoundEvent get() {
            return event.get();
        }

        /**
         * The registry path under the mod's namespace.
         *
         * @return the path, such as {@code block.bar_stack.deposit}
         */
        public String path() {
            return path;
        }
    }
}
