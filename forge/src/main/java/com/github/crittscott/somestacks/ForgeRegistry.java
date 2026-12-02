package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.BarStackBlock;
import com.github.crittscott.somestacks.block.ForgeStackBlockEntities;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBlock;
import com.github.crittscott.somestacks.block.StackBlock;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.block.StorageStackBlock;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.bus.BusGroup;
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
public final class ForgeRegistry {
    private ForgeRegistry() {}

    /** The deferred register for the mod's stack blocks. */
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, SomeStacksCommon.MODID);

    /** The deferred register for the stack blocks' block entity types. */
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, SomeStacksCommon.MODID);

    /** The deferred register for the mod's sound events, one per {@link CommonRegistry.Sound}. */
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, SomeStacksCommon.MODID);

    /** The Bar stack block, registered under {@link CommonRegistry#BAR_STACK_BLOCK}. */
    public static final RegistryObject<Block> BAR_STACK_BLOCK =
            BLOCKS.register(
                    CommonRegistry.BAR_STACK_BLOCK.getPath(),
                    () ->
                            new BarStackBlock(
                                    StackBlock.barProperties()
                                            .setId(blockKey(CommonRegistry.BAR_STACK_BLOCK))));

    /** The Singles stack block, registered under {@link CommonRegistry#SINGLES_STACK_BLOCK}. */
    public static final RegistryObject<Block> SINGLES_STACK_BLOCK =
            BLOCKS.register(
                    CommonRegistry.SINGLES_STACK_BLOCK.getPath(),
                    () ->
                            new SinglesStackBlock(
                                    StackBlock.singlesProperties()
                                            .setId(blockKey(CommonRegistry.SINGLES_STACK_BLOCK))));

    /** The Storage stack block, registered under {@link CommonRegistry#STORAGE_STACK_BLOCK}. */
    public static final RegistryObject<Block> STORAGE_STACK_BLOCK =
            BLOCKS.register(
                    CommonRegistry.STORAGE_STACK_BLOCK.getPath(),
                    () ->
                            new StorageStackBlock(
                                    StackBlock.storageProperties()
                                            .setId(blockKey(CommonRegistry.STORAGE_STACK_BLOCK))));

    /**
     * The Bar stack block entity type, valid only on {@link #BAR_STACK_BLOCK} and creating Forge's
     * capability-bearing {@link ForgeStackBlockEntities.Bar}.
     */
    public static final RegistryObject<BlockEntityType<BarStackBE>> BAR_STACK_BE =
            BLOCK_ENTITIES.register(
                    CommonRegistry.BAR_STACK_BE.getPath(),
                    () ->
                            new BlockEntityType<>(
                                    ForgeStackBlockEntities.Bar::new,
                                    Set.of(BAR_STACK_BLOCK.get())));

    /**
     * The Singles stack block entity type, valid only on {@link #SINGLES_STACK_BLOCK} and creating
     * Forge's capability-bearing {@link ForgeStackBlockEntities.Singles}.
     */
    public static final RegistryObject<BlockEntityType<SinglesStackBE>> SINGLES_STACK_BE =
            BLOCK_ENTITIES.register(
                    CommonRegistry.SINGLES_STACK_BE.getPath(),
                    () ->
                            new BlockEntityType<>(
                                    ForgeStackBlockEntities.Singles::new,
                                    Set.of(SINGLES_STACK_BLOCK.get())));

    /**
     * The Storage stack block entity type, valid only on {@link #STORAGE_STACK_BLOCK} and creating
     * Forge's capability-bearing {@link ForgeStackBlockEntities.Storage}.
     */
    public static final RegistryObject<BlockEntityType<StorageStackBE>> STORAGE_STACK_BE =
            BLOCK_ENTITIES.register(
                    CommonRegistry.STORAGE_STACK_BE.getPath(),
                    () ->
                            new BlockEntityType<>(
                                    ForgeStackBlockEntities.Storage::new,
                                    Set.of(STORAGE_STACK_BLOCK.get())));

    private static ResourceKey<Block> blockKey(Identifier id) {
        return ResourceKey.create(Registries.BLOCK, id);
    }

    /**
     * Subscribes the block, block entity, and sound registers (after adding every sound) to the mod
     * bus. Runs once from the mod constructor.
     *
     * @param modBus the mod's event bus group the registers subscribe to
     */
    public static void init(BusGroup modBus) {
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        for (CommonRegistry.Sound sound : CommonRegistry.Sound.values()) {
            SOUNDS.register(
                    sound.id().getPath(), () -> SoundEvent.createVariableRangeEvent(sound.id()));
        }
        SOUNDS.register(modBus);
    }
}
