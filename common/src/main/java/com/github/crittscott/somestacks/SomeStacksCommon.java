package com.github.crittscott.somestacks;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared mod identity for common code. Loader entry points use these constants so registry names,
 * logging, and metadata remain identical on NeoForge and Fabric.
 */
public final class SomeStacksCommon {
    private SomeStacksCommon() {}

    /** The mod id, which is also the namespace of every registry entry and resource it owns. */
    public static final String MODID = "somestacks";

    /**
     * The network protocol version; each loader's networking requires the peer to declare the same
     * value, so a client and server with different packet formats refuse to connect.
     */
    public static final int PROTOCOL_VERSION = 7;

    /** The mod's logger, named by {@link #MODID}. */
    public static final Logger LOGGER = LoggerFactory.getLogger(MODID);
}
