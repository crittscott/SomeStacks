package com.github.crittscott.somestacks;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared mod identity for common code. Loader entry points use these constants so registry names,
 * logging, and metadata remain identical on Forge, NeoForge, and Fabric.
 */
public final class SomeStacksCommon {
    private SomeStacksCommon() {}

    /** The mod id: the namespace of the mod's registry names and resources. */
    public static final String MODID = "somestacks";

    /**
     * Version of the mod's network protocol; each loader's networking uses it to tell whether both
     * ends of a connection speak the same packets.
     */
    public static final int PROTOCOL_VERSION = 6;

    /** The mod's shared logger, named for the mod id. */
    public static final Logger LOGGER = LoggerFactory.getLogger(MODID);
}
