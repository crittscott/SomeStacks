package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.BarStackBlock;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBlock;
import com.github.crittscott.somestacks.block.StackBlock;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.block.StorageStackBlock;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.Set;

/**
 * The mod's registered blocks, block entity types, and sounds, and the Forge registration glue
 * behind them. Common code reads the registered values through {@link CommonRegistry}.
 *
 * <p>There are deliberately no block items, no recipes, and no menus: stacks reach the world only
 * through a player gesture or capability-driven growth, and their contents are reached by clicking
 * the rendered cells rather than by opening a screen.
 *
 * <p>Singles and Bar declare a dynamic shape, because theirs follows their contents. All three
 * block piston movement, since a moved stack would leave its block entity behind.
 */
public final class ModRegistry {
    private ModRegistry() {}

    /** The deferred register for the stack blocks. */
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, SomeStacks.MODID);

    /** The deferred register for the stack block entity types. */
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, SomeStacks.MODID);

    /** The deferred register for the mod's sounds. */
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, SomeStacks.MODID);

    /** The registered Bar Stack block. */
    public static final RegistryObject<Block> BAR_STACK_BLOCK =
            BLOCKS.register(
                    CommonRegistry.BAR_STACK_BLOCK.getPath(),
                    () ->
                            new BarStackBlock(
                                    StackBlock.barProperties()
                                            .setId(blockKey(CommonRegistry.BAR_STACK_BLOCK))));

    /** The registered Singles Stack block. */
    public static final RegistryObject<Block> SINGLES_STACK_BLOCK =
            BLOCKS.register(
                    CommonRegistry.SINGLES_STACK_BLOCK.getPath(),
                    () ->
                            new SinglesStackBlock(
                                    StackBlock.singlesProperties()
                                            .setId(blockKey(CommonRegistry.SINGLES_STACK_BLOCK))));

    /** The registered Storage Stack block. */
    public static final RegistryObject<Block> STORAGE_STACK_BLOCK =
            BLOCKS.register(
                    CommonRegistry.STORAGE_STACK_BLOCK.getPath(),
                    () ->
                            new StorageStackBlock(
                                    StackBlock.storageProperties()
                                            .setId(blockKey(CommonRegistry.STORAGE_STACK_BLOCK))));

    /** The registered block entity type of the Bar Stack block. */
    public static final RegistryObject<BlockEntityType<BarStackBE>> BAR_STACK_BE =
            BLOCK_ENTITIES.register(
                    CommonRegistry.BAR_STACK_BE.getPath(),
                    () -> new BlockEntityType<>(BarStackBE::new, Set.of(BAR_STACK_BLOCK.get())));

    /** The registered block entity type of the Singles Stack block. */
    public static final RegistryObject<BlockEntityType<SinglesStackBE>> SINGLES_STACK_BE =
            BLOCK_ENTITIES.register(
                    CommonRegistry.SINGLES_STACK_BE.getPath(),
                    () ->
                            new BlockEntityType<>(
                                    SinglesStackBE::new, Set.of(SINGLES_STACK_BLOCK.get())));

    /** The registered block entity type of the Storage Stack block. */
    public static final RegistryObject<BlockEntityType<StorageStackBE>> STORAGE_STACK_BE =
            BLOCK_ENTITIES.register(
                    CommonRegistry.STORAGE_STACK_BE.getPath(),
                    () ->
                            new BlockEntityType<>(
                                    StorageStackBE::new, Set.of(STORAGE_STACK_BLOCK.get())));

    private static ResourceKey<Block> blockKey(ResourceLocation id) {
        return ResourceKey.create(Registries.BLOCK, id);
    }

    /**
     * Subscribes the block, block entity, and sound registers (after adding every sound) to the mod
     * bus. Runs once from the mod constructor.
     *
     * @param modBus the mod's event bus
     */
    public static void init(IEventBus modBus) {
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        for (CommonRegistry.Sound sound : CommonRegistry.Sound.values()) {
            SOUNDS.register(
                    sound.id().getPath(), () -> SoundEvent.createVariableRangeEvent(sound.id()));
        }
        SOUNDS.register(modBus);
    }
}
