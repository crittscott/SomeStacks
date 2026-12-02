package com.github.crittscott.somestacks;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Shared mod identity for common code. Loader entry points use these constants so registry names,
 * logging, and metadata remain identical on Forge and Fabric.
 */
public final class SomeStacksCommon {
    private SomeStacksCommon() {}

    /** Wire-format version shared by both loader transports. */
    public static final int PROTOCOL_VERSION = 5;

    /** The mod id, used as the registry namespace and config directory name. */
    public static final String MODID = "somestacks";

    /** The mod's shared logger. */
    public static final Logger LOGGER = LogManager.getLogger(MODID);
}
