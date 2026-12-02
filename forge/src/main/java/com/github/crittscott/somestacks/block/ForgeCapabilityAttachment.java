package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.common.util.NonNullSupplier;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.IItemHandler;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Attaches {@code ForgeCapabilities.ITEM_HANDLER} to the mod's block entities from outside them,
 * through the ordinary Forge capability-attachment event rather than an overridden {@code
 * getCapability}. This is what keeps the block entity classes themselves loader-neutral: the common
 * module's unpatched compile environment has no {@code getCapability} to override in the first
 * place.
 *
 * <p>One {@link LazyOptional} is created per block entity and invalidated through the event's own
 * listener hook, the same lifecycle the block entity's own {@code invalidateCaps}/{@code
 * reviveCaps} would have driven if it owned the field itself.
 */
@Mod.EventBusSubscriber(modid = SomeStacksCommon.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ForgeCapabilityAttachment {
    // Retain the 1.20.1 identifier constructor; Forge's removal warning concerns porting to 1.21.
    @SuppressWarnings("removal")
    private static final ResourceLocation ITEM_HANDLER_ID =
            new ResourceLocation(SomeStacksCommon.MODID, "item_handler");

    private ForgeCapabilityAttachment() {}

    /**
     * Attaches the item-handler capability to every stack block entity as Forge constructs it;
     * other block entities are left alone.
     *
     * @param event Forge's capability-attachment event for one newly created block entity
     */
    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<BlockEntity> event) {
        if (event.getObject() instanceof StackBlockEntity stack) {
            attach(event, () -> new ForgeRunItemStorage(stack));
        }
    }

    private static void attach(
            AttachCapabilitiesEvent<BlockEntity> event, NonNullSupplier<IItemHandler> handler) {
        LazyOptional<IItemHandler> lazy = LazyOptional.of(handler);

        event.addCapability(
                ITEM_HANDLER_ID,
                new ICapabilityProvider() {
                    // Forge capabilities are registered singletons, so identity names the
                    // capability.
                    @SuppressWarnings("ReferenceEquality")
                    @Nonnull
                    @Override
                    public <T> LazyOptional<T> getCapability(
                            @Nonnull Capability<T> cap, @Nullable Direction side) {
                        return cap == ForgeCapabilities.ITEM_HANDLER
                                ? lazy.cast()
                                : LazyOptional.empty();
                    }
                });
        event.addListener(lazy::invalidate);
    }
}
