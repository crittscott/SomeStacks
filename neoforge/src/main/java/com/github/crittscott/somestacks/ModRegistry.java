package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.BarStackBlock;
import com.github.crittscott.somestacks.block.RunItemHandler;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBlock;
import com.github.crittscott.somestacks.block.StackBlock;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.block.StorageStackBlock;

import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The mod's registered blocks, block entity types, and sounds, the NeoForge registration glue
 * behind them, and the block entities' item-handler capability. Common code reads the registered
 * values through {@link CommonRegistry}.
 */
public final class ModRegistry {
    private ModRegistry() {}

    /** Deferred register for the mod's three stack blocks. */
    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(SomeStacksNeoForge.MODID);

    /** Deferred register for the mod's three stack block entity types. */
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SomeStacksNeoForge.MODID);

    /** Deferred register for the mod's sound events, one per {@link CommonRegistry.Sound}. */
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, SomeStacksNeoForge.MODID);

    /** The bar stack block, registered under {@link CommonRegistry#BAR_STACK_BLOCK}. */
    public static final DeferredBlock<BarStackBlock> BAR_STACK_BLOCK =
            BLOCKS.registerBlock(
                    CommonRegistry.BAR_STACK_BLOCK.getPath(),
                    BarStackBlock::new,
                    StackBlock.barProperties());

    /** The singles stack block, registered under {@link CommonRegistry#SINGLES_STACK_BLOCK}. */
    public static final DeferredBlock<SinglesStackBlock> SINGLES_STACK_BLOCK =
            BLOCKS.registerBlock(
                    CommonRegistry.SINGLES_STACK_BLOCK.getPath(),
                    SinglesStackBlock::new,
                    StackBlock.singlesProperties());

    /** The storage stack block, registered under {@link CommonRegistry#STORAGE_STACK_BLOCK}. */
    public static final DeferredBlock<StorageStackBlock> STORAGE_STACK_BLOCK =
            BLOCKS.registerBlock(
                    CommonRegistry.STORAGE_STACK_BLOCK.getPath(),
                    StorageStackBlock::new,
                    StackBlock.storageProperties());

    /** The bar stack block entity type, valid on {@link #BAR_STACK_BLOCK}. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BarStackBE>>
            BAR_STACK_BE =
                    BLOCK_ENTITIES.register(
                            CommonRegistry.BAR_STACK_BE.getPath(),
                            () ->
                                    BlockEntityType.Builder.of(
                                                    BarStackBE::new, BAR_STACK_BLOCK.get())
                                            .build(null));

    /** The singles stack block entity type, valid on {@link #SINGLES_STACK_BLOCK}. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SinglesStackBE>>
            SINGLES_STACK_BE =
                    BLOCK_ENTITIES.register(
                            CommonRegistry.SINGLES_STACK_BE.getPath(),
                            () ->
                                    BlockEntityType.Builder.of(
                                                    SinglesStackBE::new, SINGLES_STACK_BLOCK.get())
                                            .build(null));

    /** The storage stack block entity type, valid on {@link #STORAGE_STACK_BLOCK}. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StorageStackBE>>
            STORAGE_STACK_BE =
                    BLOCK_ENTITIES.register(
                            CommonRegistry.STORAGE_STACK_BE.getPath(),
                            () ->
                                    BlockEntityType.Builder.of(
                                                    StorageStackBE::new, STORAGE_STACK_BLOCK.get())
                                            .build(null));

    /**
     * Subscribes the block, block entity, and sound registers (after adding every sound) and the
     * capability registration to the mod bus. Runs once from the mod constructor.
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
        modBus.addListener(ModRegistry::onRegisterCapabilities);
    }

    /**
     * Exposes {@code Capabilities.ItemHandler.BLOCK} on the three block entity types. Each provider
     * hands back a {@link RunItemHandler} whole-run view, so a machine on any block of a run sees
     * the entire run. The handler reads its run live on every call, so a run growing or shrinking
     * does not stale it.
     */
    private static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                STORAGE_STACK_BE.get(),
                (blockEntity, side) -> new RunItemHandler(blockEntity));
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                SINGLES_STACK_BE.get(),
                (blockEntity, side) -> new RunItemHandler(blockEntity));
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                BAR_STACK_BE.get(),
                (blockEntity, side) -> new RunItemHandler(blockEntity));
    }
}
