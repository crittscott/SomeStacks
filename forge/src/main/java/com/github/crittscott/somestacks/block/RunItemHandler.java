package com.github.crittscott.somestacks.block;

import net.minecraftforge.items.IItemHandler;

/** Forge item-handler view over whichever complete run owns the attached stack block. */
public final class RunItemHandler extends RunItemHandlerBase implements IItemHandler {
    /**
     * Creates the item-handler view for one stack block entity.
     *
     * @param blockEntity the stack block entity the capability is attached to
     */
    public RunItemHandler(StackBlockEntity blockEntity) {
        super(blockEntity);
    }
}
