package com.github.crittscott.somestacks.client;

import com.github.crittscott.somestacks.util.BlockType;

/**
 * The loader-neutral client copy of which stack types the server has enabled, delivered by the
 * configuration sync. It decides only which modes the placement-mode gesture may select; the server
 * enforces the setting itself, so a stale copy here cannot create a block the server has disabled.
 */
public final class StackState {
    private StackState() {}

    private static boolean enableStackBlock = true;
    private static boolean enableSinglesBlock = true;
    private static boolean enableBarBlock = true;

    /**
     * Records whether the server has enabled a stack type.
     *
     * @param blockType the stack type
     * @param enabled whether the server allows placing that type
     */
    public static void setBlockEnabled(BlockType blockType, boolean enabled) {
        switch (blockType) {
            case STORAGE_STACK -> enableStackBlock = enabled;
            case SINGLES_STACK -> enableSinglesBlock = enabled;
            case BAR_STACK -> enableBarBlock = enabled;
        }
    }

    /**
     * Tells whether the server has enabled a stack type, as last synced; true until a sync says
     * otherwise.
     *
     * @param blockType the stack type
     * @return whether the placement-mode gesture may select that type
     */
    public static boolean isBlockTypeEnabled(BlockType blockType) {
        return switch (blockType) {
            case STORAGE_STACK -> enableStackBlock;
            case SINGLES_STACK -> enableSinglesBlock;
            case BAR_STACK -> enableBarBlock;
        };
    }
}
