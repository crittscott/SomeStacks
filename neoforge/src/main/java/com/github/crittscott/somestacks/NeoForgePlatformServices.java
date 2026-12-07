package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.network.ConfigSyncPkt;
import com.github.crittscott.somestacks.server.NeoForgeEditAuthority;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.file.Path;

/** NeoForge implementations of the common platform services. */
public final class NeoForgePlatformServices implements PlatformServices.Backend {
    private final NeoForgeEditAuthority editAuthority = new NeoForgeEditAuthority();

    /** Creates the services with a fresh edit authority; the NeoForge entry point installs them. */
    public NeoForgePlatformServices() {}

    @Override
    public void broadcastConfig(MinecraftServer server, ConfigSyncPkt packet) {
        // SERVER config loading and reload events already deliver policy through NeoForge.
    }

    @Override
    public Path configFolder() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public String modVersion(String namespace) {
        return ModList.get()
                .getModContainerById(namespace)
                .map(container -> container.getModInfo().getVersion().toString())
                .orElse(PlatformServices.UNKNOWN_VERSION);
    }

    @Override
    public void sendConfig(ServerPlayer player, ConfigSyncPkt packet) {
        // SERVER config loading and reload events already deliver policy through NeoForge.
    }

    @Override
    public NeoForgeEditAuthority editAuthority() {
        return editAuthority;
    }
}
