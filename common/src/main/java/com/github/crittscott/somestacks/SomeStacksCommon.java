package com.github.crittscott.somestacks;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared mod identity for common code. Loader entry points use these constants so registry names,
 * logging, and metadata remain identical on NeoForge and Fabric.
 */
public final class SomeStacksCommon {
    private SomeStacksCommon() {}

    /** The mod id, also the namespace of every registry name, resource, and translation key. */
    public static final String MODID = "somestacks";

    /**
     * The network protocol version each loader's networking requires a connected peer to match.
     * Raise it whenever a payload's wire format or meaning changes.
     */
    public static final int PROTOCOL_VERSION = 8;

    /** The mod's shared logger. */
    public static final Logger LOGGER = LoggerFactory.getLogger(MODID);
}
