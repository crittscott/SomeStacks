package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.BarStackBlock;
import com.github.crittscott.somestacks.block.NeoForgeRunResourceHandler;
import com.github.crittscott.somestacks.block.NeoForgeStackBlockEntities;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBlock;
import com.github.crittscott.somestacks.block.StackBlock;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.block.StorageStackBlock;

import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.Set;

/**
 * The mod's registered blocks, block entity types, and sounds, the NeoForge registration glue
 * behind them, and the block entities' item-handler capability. Common code reads the registered
 * values through {@link CommonRegistry}.
 */
public final class NeoForgeRegistry {
    private NeoForgeRegistry() {}

    /** The deferred register for the mod's blocks. */
    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(SomeStacksCommon.MODID);

    /** The deferred register for the mod's block entity types. */
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SomeStacksCommon.MODID);

    /** The deferred register for the mod's sounds, one per {@link CommonRegistry.Sound}. */
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, SomeStacksCommon.MODID);

    /** The deferred register for the mod's data attachment types. */
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(
                    NeoForgeRegistries.Keys.ATTACHMENT_TYPES, SomeStacksCommon.MODID);

    /** Runtime-only journal: inventory persistence remains in the block entity. */
    public static final DeferredHolder<
                    AttachmentType<?>, AttachmentType<NeoForgeRunResourceHandler>>
            RUN_RESOURCES =
                    ATTACHMENTS.register(
                            "run_resources",
                            () ->
                                    AttachmentType.builder(holder ->
                                                    new NeoForgeRunResourceHandler(
                                                            (StackBlockEntity) holder))
                                            .build());

    // NeoForge for Minecraft 26.1.1 still provides this overload, and the shared StackBlock factory
    // supplies the finished properties it takes.
    /** The Bar Stack block, registered under {@link CommonRegistry#BAR_STACK_BLOCK}. */
    @SuppressWarnings("removal")
    public static final DeferredBlock<BarStackBlock> BAR_STACK_BLOCK =
            BLOCKS.registerBlock(
                    CommonRegistry.BAR_STACK_BLOCK.getPath(),
                    BarStackBlock::new,
                    StackBlock.barProperties());

    // NeoForge for Minecraft 26.1.1 still provides this overload, and the shared StackBlock factory
    // supplies the finished properties it takes.
    /** The Singles Stack block, registered under {@link CommonRegistry#SINGLES_STACK_BLOCK}. */
    @SuppressWarnings("removal")
    public static final DeferredBlock<SinglesStackBlock> SINGLES_STACK_BLOCK =
            BLOCKS.registerBlock(
                    CommonRegistry.SINGLES_STACK_BLOCK.getPath(),
                    SinglesStackBlock::new,
                    StackBlock.singlesProperties());

    // NeoForge for Minecraft 26.1.1 still provides this overload, and the shared StackBlock factory
    // supplies the finished properties it takes.
    /** The Storage Stack block, registered under {@link CommonRegistry#STORAGE_STACK_BLOCK}. */
    @SuppressWarnings("removal")
    public static final DeferredBlock<StorageStackBlock> STORAGE_STACK_BLOCK =
            BLOCKS.registerBlock(
                    CommonRegistry.STORAGE_STACK_BLOCK.getPath(),
                    StorageStackBlock::new,
                    StackBlock.storageProperties());

    /**
     * The Bar Stack block entity type, registered under {@link CommonRegistry#BAR_STACK_BE} and
     * creating the NeoForge Bar block entity for {@link #BAR_STACK_BLOCK}.
     */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BarStackBE>>
            BAR_STACK_BE =
                    BLOCK_ENTITIES.register(
                            CommonRegistry.BAR_STACK_BE.getPath(),
                            () ->
                                    new BlockEntityType<>(
                                            NeoForgeStackBlockEntities.Bar::new,
                                            Set.of(BAR_STACK_BLOCK.get())));

    /**
     * The Singles Stack block entity type, registered under {@link CommonRegistry#SINGLES_STACK_BE}
     * and creating the NeoForge Singles block entity for {@link #SINGLES_STACK_BLOCK}.
     */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SinglesStackBE>>
            SINGLES_STACK_BE =
                    BLOCK_ENTITIES.register(
                            CommonRegistry.SINGLES_STACK_BE.getPath(),
                            () ->
                                    new BlockEntityType<>(
                                            NeoForgeStackBlockEntities.Singles::new,
                                            Set.of(SINGLES_STACK_BLOCK.get())));

    /**
     * The Storage Stack block entity type, registered under {@link CommonRegistry#STORAGE_STACK_BE}
     * and creating the NeoForge Storage block entity for {@link #STORAGE_STACK_BLOCK}.
     */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StorageStackBE>>
            STORAGE_STACK_BE =
                    BLOCK_ENTITIES.register(
                            CommonRegistry.STORAGE_STACK_BE.getPath(),
                            () ->
                                    new BlockEntityType<>(
                                            NeoForgeStackBlockEntities.Storage::new,
                                            Set.of(STORAGE_STACK_BLOCK.get())));

    /**
     * Subscribes the deferred registers, every declared sound, and the capability registration to
     * the mod bus. Runs once from the mod constructor.
     *
     * @param modBus the mod's event bus
     */
    public static void init(IEventBus modBus) {
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        ATTACHMENTS.register(modBus);
        for (CommonRegistry.Sound sound : CommonRegistry.Sound.values()) {
            SOUNDS.register(
                    sound.id().getPath(), () -> SoundEvent.createVariableRangeEvent(sound.id()));
        }
        SOUNDS.register(modBus);
        modBus.addListener(NeoForgeRegistry::onRegisterCapabilities);
    }

    /**
     * Exposes {@code Capabilities.Item.BLOCK} on the three block entity types. The transient
     * attachment retains one transaction journal per block entity, and every view delegates to its
     * run base's journal, so a machine on any block of a run sees the entire run.
     */
    private static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.Item.BLOCK,
                STORAGE_STACK_BE.get(),
                (blockEntity, side) -> blockEntity.getData(RUN_RESOURCES));
        event.registerBlockEntity(
                Capabilities.Item.BLOCK,
                SINGLES_STACK_BE.get(),
                (blockEntity, side) -> blockEntity.getData(RUN_RESOURCES));
        event.registerBlockEntity(
                Capabilities.Item.BLOCK,
                BAR_STACK_BE.get(),
                (blockEntity, side) -> blockEntity.getData(RUN_RESOURCES));
    }
}
