package com.github.crittscott.somestacks;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared mod identity for common code. Loader entry points use these constants so registry names,
 * logging, and metadata remain identical on Forge, NeoForge, and Fabric.
 */
public final class SomeStacksCommon {
    private SomeStacksCommon() {}

    /** The mod ID, used as the namespace of every registry name, resource, and config path. */
    public static final String MODID = "somestacks";

    /**
     * The network protocol version; client and server must have the same value to connect with the
     * mod's channels.
     */
    public static final int PROTOCOL_VERSION = 7;

    /** The mod's shared logger, named for the mod ID. */
    public static final Logger LOGGER = LoggerFactory.getLogger(MODID);
}
