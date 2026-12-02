package com.github.crittscott.somestacks.block;

import net.neoforged.neoforge.items.IItemHandler;

/** NeoForge item-handler view over whichever complete run owns the attached stack block. */
public final class RunItemHandler extends RunItemHandlerBase implements IItemHandler {
    /**
     * Creates the item handler for one stack block entity, viewing the whole run it belongs to.
     *
     * @param blockEntity the block entity the capability is provided for
     */
    public RunItemHandler(StackBlockEntity blockEntity) {
        super(blockEntity);
    }
}
