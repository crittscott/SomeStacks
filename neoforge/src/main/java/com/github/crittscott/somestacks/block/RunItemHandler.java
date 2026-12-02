package com.github.crittscott.somestacks.block;

import net.neoforged.neoforge.items.IItemHandler;

/** NeoForge item-handler view over whichever complete run owns the attached stack block. */
public final class RunItemHandler extends RunItemHandlerBase implements IItemHandler {
    /**
     * Creates a handler over the run that owns the given block.
     *
     * @param blockEntity the stack block entity the capability was requested from
     */
    public RunItemHandler(StackBlockEntity blockEntity) {
        super(blockEntity);
    }
}
