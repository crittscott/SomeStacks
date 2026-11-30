package com.github.crittscott.somestacks;

import com.github.crittscott.somestacks.network.ConfigSyncPkt;
import com.github.crittscott.somestacks.network.FabricNetworking;
import com.github.crittscott.somestacks.server.FabricEditAuthority;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.nio.file.Path;

/** Fabric implementations of the common platform services. */
public final class FabricPlatformServices implements PlatformServices.Backend {
    /*
     * Vanilla's block pick range. 1.20.1 has no reach attribute, its only constants for this range
     * live in client-only code, and Fabric API offers no reach query, so the values are restated.
     */
    private static final double CREATIVE_BLOCK_REACH = 5.0;
    private static final double SURVIVAL_BLOCK_REACH = 4.5;

    private final FabricEditAuthority editAuthority = new FabricEditAuthority();

    @Override
    public double blockReach(Player player) {
        return player.getAbilities().instabuild ? CREATIVE_BLOCK_REACH : SURVIVAL_BLOCK_REACH;
    }

    /**
     * Encodes the snapshot once into a raw buffer on the {@link FabricNetworking.ConfigSync}
     * channel, because 1.20.1's {@code createS2CPacket} takes an id and buffer rather than a Fabric
     * packet, and sends that one packet to every connected player.
     */
    @Override
    public void broadcastConfig(MinecraftServer server, ConfigSyncPkt packet) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        ConfigSyncPkt.encode(packet, buf);
        server.getPlayerList()
                .broadcastAll(
                        ServerPlayNetworking.createS2CPacket(
                                FabricNetworking.ConfigSync.TYPE.getId(), buf));
    }

    @Override
    public Path configFolder() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public FabricEditAuthority editAuthority() {
        return editAuthority;
    }

    @Override
    public String modVersion(String namespace) {
        return FabricLoader.getInstance()
                .getModContainer(namespace)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse(PlatformServices.UNKNOWN_VERSION);
    }

    /** Requires the player's play connection. */
    @Override
    public void sendConfig(ServerPlayer player, ConfigSyncPkt packet) {
        ServerPlayNetworking.send(player, new FabricNetworking.ConfigSync(packet));
    }
}
