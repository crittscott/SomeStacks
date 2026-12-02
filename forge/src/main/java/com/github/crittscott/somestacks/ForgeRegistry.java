package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.BarStackBlock;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBlock;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.block.StorageStackBlock;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * The mod's registered blocks, block entity types, and sound events, and the Forge registration
 * glue behind them. Common code never registers anything itself; {@link CommonRegistry} is
 * populated below so it can still read back what got registered.
 */
public final class ForgeRegistry {
    private ForgeRegistry() {}

    /** Deferred register for the mod's three stack blocks. */
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, SomeStacksCommon.MODID);

    /** Deferred register for the block entity types of the three stack blocks. */
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, SomeStacksCommon.MODID);

    /** Deferred register for the sound events named by {@link CommonRegistry.Sound}. */
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, SomeStacksCommon.MODID);

    /** The Bar Stack block. */
    public static final RegistryObject<Block> BAR_STACK_BLOCK =
            BLOCKS.register(
                    CommonRegistry.BAR_STACK_BLOCK_ID,
                    () -> new BarStackBlock(BarStackBlock.properties()));

    /** The Singles Stack block. */
    public static final RegistryObject<Block> SINGLES_STACK_BLOCK =
            BLOCKS.register(
                    CommonRegistry.SINGLES_STACK_BLOCK_ID,
                    () -> new SinglesStackBlock(SinglesStackBlock.properties()));

    /** The Storage Stack block. */
    public static final RegistryObject<Block> STORAGE_STACK_BLOCK =
            BLOCKS.register(
                    CommonRegistry.STORAGE_STACK_BLOCK_ID,
                    () -> new StorageStackBlock(StorageStackBlock.properties()));

    /** Block entity type of {@link #BAR_STACK_BLOCK}. */
    public static final RegistryObject<BlockEntityType<BarStackBE>> BAR_STACK_BE =
            BLOCK_ENTITIES.register(
                    CommonRegistry.BAR_STACK_BE_ID,
                    () ->
                            BlockEntityType.Builder.of(BarStackBE::new, BAR_STACK_BLOCK.get())
                                    .build(null));

    /** Block entity type of {@link #SINGLES_STACK_BLOCK}. */
    public static final RegistryObject<BlockEntityType<SinglesStackBE>> SINGLES_STACK_BE =
            BLOCK_ENTITIES.register(
                    CommonRegistry.SINGLES_STACK_BE_ID,
                    () ->
                            BlockEntityType.Builder.of(
                                            SinglesStackBE::new, SINGLES_STACK_BLOCK.get())
                                    .build(null));

    /** Block entity type of {@link #STORAGE_STACK_BLOCK}. */
    public static final RegistryObject<BlockEntityType<StorageStackBE>> STORAGE_STACK_BE =
            BLOCK_ENTITIES.register(
                    CommonRegistry.STORAGE_STACK_BE_ID,
                    () ->
                            BlockEntityType.Builder.of(
                                            StorageStackBE::new, STORAGE_STACK_BLOCK.get())
                                    .build(null));

    static {
        // Populated eagerly, not lazily: each RegistryObject is itself the supplier and resolves
        // only when read, and setting them here keeps every common-side caller safe the moment
        // this class is touched, without depending on init() having run first.
        CommonRegistry.STORAGE_STACK_BLOCK = STORAGE_STACK_BLOCK;
        CommonRegistry.SINGLES_STACK_BLOCK = SINGLES_STACK_BLOCK;
        CommonRegistry.BAR_STACK_BLOCK = BAR_STACK_BLOCK;
        CommonRegistry.STORAGE_STACK_BE = STORAGE_STACK_BE;
        CommonRegistry.SINGLES_STACK_BE = SINGLES_STACK_BE;
        CommonRegistry.BAR_STACK_BE = BAR_STACK_BE;
        for (CommonRegistry.Sound entry : CommonRegistry.Sound.values()) {
            entry.bind(sound(entry.path()));
        }
    }

    /**
     * Subscribes the block, block entity type, and sound event registers to the mod bus, where
     * Forge registers their entries later. Runs once from the mod constructor.
     *
     * @param modBus the mod's own event bus
     */
    public static void init(IEventBus modBus) {
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        SOUNDS.register(modBus);
    }

    // Retain the 1.20.1 identifier constructor; Forge's removal warning concerns porting to 1.21.
    @SuppressWarnings("removal")
    private static RegistryObject<SoundEvent> sound(String path) {
        return SOUNDS.register(
                path,
                () ->
                        SoundEvent.createVariableRangeEvent(
                                new ResourceLocation(SomeStacksCommon.MODID, path)));
    }
}
