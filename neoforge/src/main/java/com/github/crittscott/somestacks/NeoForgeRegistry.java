package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.BarStackBlock;
import com.github.crittscott.somestacks.block.NeoForgeRunItemHandler;
import com.github.crittscott.somestacks.block.NeoForgeStackBlockEntities;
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
public final class NeoForgeRegistry {
    private NeoForgeRegistry() {}

    /** Deferred register of the mod's blocks. */
    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(SomeStacksCommon.MODID);

    /** Deferred register of the mod's block entity types. */
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SomeStacksCommon.MODID);

    /** Deferred register of the mod's sounds, filled by {@link #init}. */
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, SomeStacksCommon.MODID);

    /** The registered bar stack block. */
    public static final DeferredBlock<BarStackBlock> BAR_STACK_BLOCK =
            BLOCKS.registerBlock(
                    CommonRegistry.BAR_STACK_BLOCK.getPath(),
                    BarStackBlock::new,
                    StackBlock.barProperties());

    /** The registered singles stack block. */
    public static final DeferredBlock<SinglesStackBlock> SINGLES_STACK_BLOCK =
            BLOCKS.registerBlock(
                    CommonRegistry.SINGLES_STACK_BLOCK.getPath(),
                    SinglesStackBlock::new,
                    StackBlock.singlesProperties());

    /** The registered storage stack block. */
    public static final DeferredBlock<StorageStackBlock> STORAGE_STACK_BLOCK =
            BLOCKS.registerBlock(
                    CommonRegistry.STORAGE_STACK_BLOCK.getPath(),
                    StorageStackBlock::new,
                    StackBlock.storageProperties());

    /** The registered block entity type of {@link #BAR_STACK_BLOCK}. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BarStackBE>>
            BAR_STACK_BE =
                    BLOCK_ENTITIES.register(
                            CommonRegistry.BAR_STACK_BE.getPath(),
                            () ->
                                    BlockEntityType.Builder.<BarStackBE>of(
                                                    NeoForgeStackBlockEntities.Bar::new,
                                                    BAR_STACK_BLOCK.get())
                                            .build(null));

    /** The registered block entity type of {@link #SINGLES_STACK_BLOCK}. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SinglesStackBE>>
            SINGLES_STACK_BE =
                    BLOCK_ENTITIES.register(
                            CommonRegistry.SINGLES_STACK_BE.getPath(),
                            () ->
                                    BlockEntityType.Builder.<SinglesStackBE>of(
                                                    NeoForgeStackBlockEntities.Singles::new,
                                                    SINGLES_STACK_BLOCK.get())
                                            .build(null));

    /** The registered block entity type of {@link #STORAGE_STACK_BLOCK}. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StorageStackBE>>
            STORAGE_STACK_BE =
                    BLOCK_ENTITIES.register(
                            CommonRegistry.STORAGE_STACK_BE.getPath(),
                            () ->
                                    BlockEntityType.Builder.<StorageStackBE>of(
                                                    NeoForgeStackBlockEntities.Storage::new,
                                                    STORAGE_STACK_BLOCK.get())
                                            .build(null));

    /**
     * Subscribes the deferred registers, every declared sound, and the capability registration to
     * the mod bus. Runs once from the mod constructor.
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
        modBus.addListener(NeoForgeRegistry::onRegisterCapabilities);
    }

    /**
     * Exposes {@code Capabilities.ItemHandler.BLOCK} on the three block entity types. Each provider
     * hands back a {@link NeoForgeRunItemHandler} whole-run view, so a machine on any block of a
     * run sees the entire run; the handler reads its run live on every call, so growth does not
     * stale it.
     */
    private static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                STORAGE_STACK_BE.get(),
                (blockEntity, side) -> new NeoForgeRunItemHandler(blockEntity));
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                SINGLES_STACK_BE.get(),
                (blockEntity, side) -> new NeoForgeRunItemHandler(blockEntity));
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                BAR_STACK_BE.get(),
                (blockEntity, side) -> new NeoForgeRunItemHandler(blockEntity));
    }
}
