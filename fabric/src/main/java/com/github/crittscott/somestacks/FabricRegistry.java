package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.BarStackBlock;
import com.github.crittscott.somestacks.block.FabricRunItemStorage;
import com.github.crittscott.somestacks.block.FabricStackBlockEntities;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBlock;
import com.github.crittscott.somestacks.block.StackBlock;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.block.StorageStackBlock;

import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.function.Function;

/**
 * Fabric registration for the shared blocks, block entities, sounds, and the block entities'
 * whole-run Transfer API item storage.
 */
public final class FabricRegistry {
    private FabricRegistry() {}

    /** The registered Bar Stack block. */
    public static final Block BAR_STACK_BLOCK =
            registerBlock(
                    CommonRegistry.BAR_STACK_BLOCK, BarStackBlock::new, StackBlock.barProperties());

    /** The registered Singles Stack block. */
    public static final Block SINGLES_STACK_BLOCK =
            registerBlock(
                    CommonRegistry.SINGLES_STACK_BLOCK,
                    SinglesStackBlock::new,
                    StackBlock.singlesProperties());

    /** The registered Storage Stack block. */
    public static final Block STORAGE_STACK_BLOCK =
            registerBlock(
                    CommonRegistry.STORAGE_STACK_BLOCK,
                    StorageStackBlock::new,
                    StackBlock.storageProperties());

    /** The registered Bar Stack block entity type, valid for {@link #BAR_STACK_BLOCK}. */
    public static final BlockEntityType<BarStackBE> BAR_STACK_BE =
            registerBlockEntity(
                    CommonRegistry.BAR_STACK_BE,
                    FabricBlockEntityTypeBuilder.<BarStackBE>create(
                                    FabricStackBlockEntities.Bar::new, BAR_STACK_BLOCK)
                            .build());

    /** The registered Singles Stack block entity type, valid for {@link #SINGLES_STACK_BLOCK}. */
    public static final BlockEntityType<SinglesStackBE> SINGLES_STACK_BE =
            registerBlockEntity(
                    CommonRegistry.SINGLES_STACK_BE,
                    FabricBlockEntityTypeBuilder.<SinglesStackBE>create(
                                    FabricStackBlockEntities.Singles::new, SINGLES_STACK_BLOCK)
                            .build());

    /** The registered Storage Stack block entity type, valid for {@link #STORAGE_STACK_BLOCK}. */
    public static final BlockEntityType<StorageStackBE> STORAGE_STACK_BE =
            registerBlockEntity(
                    CommonRegistry.STORAGE_STACK_BE,
                    FabricBlockEntityTypeBuilder.<StorageStackBE>create(
                                    FabricStackBlockEntities.Storage::new, STORAGE_STACK_BLOCK)
                            .build());

    /**
     * Initializes this class, which registers the blocks and block entity types, then registers
     * every sound and each block entity type's whole-run item storage for every side. Runs once
     * from the common entry point.
     */
    public static void init() {
        for (CommonRegistry.Sound sound : CommonRegistry.Sound.values()) {
            Registry.register(
                    BuiltInRegistries.SOUND_EVENT,
                    sound.id(),
                    SoundEvent.createVariableRangeEvent(sound.id()));
        }
        ItemStorage.SIDED.registerForBlockEntity(
                (blockEntity, direction) -> itemStorage(blockEntity), STORAGE_STACK_BE);
        ItemStorage.SIDED.registerForBlockEntity(
                (blockEntity, direction) -> itemStorage(blockEntity), SINGLES_STACK_BE);
        ItemStorage.SIDED.registerForBlockEntity(
                (blockEntity, direction) -> itemStorage(blockEntity), BAR_STACK_BE);
    }

    /**
     * The block entity's one Transfer API adapter. A whole-run view: whichever block a caller asks,
     * it reads and stages edits against the complete run.
     *
     * @param blockEntity the stack block entity whose adapter is wanted; every one is built by this
     *     class's block entity types, so it is a {@link FabricStackBlockEntities.Automated}
     * @return the adapter {@code blockEntity} owns, the same instance on every call
     */
    public static FabricRunItemStorage itemStorage(StackBlockEntity blockEntity) {
        return ((FabricStackBlockEntities.Automated) blockEntity).itemStorage();
    }

    private static Block registerBlock(
            Identifier id,
            Function<BlockBehaviour.Properties, Block> factory,
            BlockBehaviour.Properties properties) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id);
        return Registry.register(
                BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key)));
    }

    private static <T extends BlockEntityType<?>> T registerBlockEntity(Identifier id, T type) {
        return Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id, type);
    }
}
