package com.github.crittscott.somestacks;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared mod identity for common code. Loader entry points use these constants so registry names,
 * logging, and metadata remain identical on Forge, NeoForge, and Fabric.
 */
public final class SomeStacksCommon {
    private SomeStacksCommon() {}

    /** The mod id: the namespace of every registry entry, resource, and network channel. */
    public static final String MODID = "somestacks";

    /**
     * The network protocol version; a client and server must use the same value for the mod's
     * networking to connect.
     */
    public static final int PROTOCOL_VERSION = 5;

    /** The mod's shared logger, named for {@link #MODID}. */
    public static final Logger LOGGER = LoggerFactory.getLogger(MODID);
}
