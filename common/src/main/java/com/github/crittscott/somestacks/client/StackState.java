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
     * Records whether the server enables a stack type.
     *
     * @param blockType the stack type
     * @param enabled whether the server allows it to be placed
     */
    public static void setBlockEnabled(BlockType blockType, boolean enabled) {
        switch (blockType) {
            case STORAGE_STACK -> enableStackBlock = enabled;
            case SINGLES_STACK -> enableSinglesBlock = enabled;
            case BAR_STACK -> enableBarBlock = enabled;
        }
    }

    /**
     * Whether the server, as last synchronized, enables a stack type; every type is enabled until a
     * sync says otherwise.
     *
     * @param blockType the stack type
     * @return true when the type is enabled
     */
    public static boolean isBlockTypeEnabled(BlockType blockType) {
        return switch (blockType) {
            case STORAGE_STACK -> enableStackBlock;
            case SINGLES_STACK -> enableSinglesBlock;
            case BAR_STACK -> enableBarBlock;
        };
    }
}
