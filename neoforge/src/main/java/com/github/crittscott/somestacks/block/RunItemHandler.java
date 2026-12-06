package com.github.crittscott.somestacks.block;

import net.neoforged.neoforge.items.IItemHandler;

/** NeoForge item-handler view over whichever complete run owns the attached stack block. */
public final class RunItemHandler extends RunItemHandlerBase implements IItemHandler {
    /**
     * Creates a view whose run is resolved from this block entity on each access.
     *
     * @param blockEntity the stack block entity this view is attached to
     */
    public RunItemHandler(StackBlockEntity blockEntity) {
        super(blockEntity);
    }
}
