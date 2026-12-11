package com.github.crittscott.somestacks;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared mod identity for common code. Loader entry points use these constants so registry names,
 * logging, and metadata remain identical on NeoForge and Fabric.
 */
public final class SomeStacksCommon {
    private SomeStacksCommon() {}

    /** The mod id, also the namespace of every registry id and resource. */
    public static final String MODID = "somestacks";

    /**
     * Network protocol version; each loader's networking registration includes it, so a client and
     * server carrying different versions are not treated as compatible peers.
     */
    public static final int PROTOCOL_VERSION = 8;

    /** The mod's logger, named for {@link #MODID}. */
    public static final Logger LOGGER = LoggerFactory.getLogger(MODID);
}
