package com.github.crittscott.somestacks;

import net.minecraft.server.MinecraftServer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import javax.annotation.Nullable;

/**
 * Fabric's server policy backend: instance defaults in the config directory with an optional world
 * override. Fabric has no native config system, so {@link TomlPolicyFile} reads and writes the
 * file.
 */
public final class FabricServerConfig implements ServerConfig.Backend {
    private final Path configDirectory;
    @Nullable private Path file;

    /**
     * Creates the backend; no file is selected until {@link #loadFor} runs at server start.
     *
     * @param configDirectory the instance config directory that holds the instance defaults file
     */
    public FabricServerConfig(Path configDirectory) {
        this.configDirectory = configDirectory;
    }

    /**
     * Migrates the world JSON, creates the instance file when absent, and selects the world's
     * {@code serverconfig/somestacks-server.toml} when it exists, otherwise the instance's {@code
     * config/somestacks-server.toml}. Only the selected file is read, so a stale instance file is
     * not reported while a world override is in effect; it is also the file later reloads read and
     * command edits save to.
     *
     * @throws IllegalStateException when a world JSON policy could not be migrated, which stops the
     *     server from starting on a policy the admin did not choose
     */
    @Override
    public Optional<ServerConfig.Settings> loadFor(MinecraftServer server) {
        Path override = ServerConfigMigration.prepareWorld(server);
        Path global = configDirectory.resolve(SomeStacksCommon.MODID + "-server.toml");
        new TomlPolicyFile(global).createIfMissing(ServerConfig.defaults());
        file = Files.exists(override) ? override : global;
        SomeStacksCommon.LOGGER.info("Reading server policy from {}", file.toAbsolutePath());
        return reload();
    }

    // ServerConfig reloads only after loadFor selected the file at server start.
    @SuppressWarnings("NullAway")
    @Override
    public Optional<ServerConfig.Settings> reload() {
        return new TomlPolicyFile(file).read(ServerConfig.defaults());
    }

    // ServerConfig saves only after loadFor selected the file at server start.
    @SuppressWarnings("NullAway")
    @Override
    public boolean save(ServerConfig.Settings settings) {
        return new TomlPolicyFile(file).write(settings);
    }
}
