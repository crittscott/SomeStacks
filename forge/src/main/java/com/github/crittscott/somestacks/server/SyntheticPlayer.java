package com.github.crittscott.somestacks.server;

import com.mojang.authlib.GameProfile;

import io.netty.channel.ChannelFutureListener;

import net.minecraft.network.PacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

import javax.annotation.Nullable;

/**
 * A server-only player whose native event callbacks can safely send correction packets; Forge ships
 * no fake player of its own.
 */
public final class SyntheticPlayer extends ServerPlayer {
    /**
     * Creates a player in {@code level} whose connection discards every outgoing packet.
     *
     * @param level the level the player is in; its server owns the player
     * @param profile the identity the player acts as
     */
    public SyntheticPlayer(ServerLevel level, GameProfile profile) {
        super(level.getServer(), level, profile, ClientInformation.createDefault());
        connection =
                new ServerGamePacketListenerImpl(
                        level.getServer(),
                        // Qualified: inside a ServerPlayer subclass, the simple name resolves to
                        // the inherited WaypointTransmitter.Connection.
                        new net.minecraft.network.Connection(PacketFlow.SERVERBOUND) {
                            @Override
                            public void setListenerForServerboundHandshake(
                                    PacketListener listener) {}

                            @Override
                            public void send(Packet<?> packet) {}

                            @Override
                            public void send(
                                    Packet<?> packet, @Nullable ChannelFutureListener listener) {}

                            @Override
                            public void send(
                                    Packet<?> packet,
                                    @Nullable ChannelFutureListener listener,
                                    boolean flush) {}
                        },
                        this,
                        CommonListenerCookie.createInitial(profile, false)) {
                    @Override
                    public void send(Packet<?> packet) {}

                    @Override
                    public void send(Packet<?> packet, @Nullable ChannelFutureListener listener) {}
                };
    }

    @Override
    public void sendSystemMessage(Component message) {}

    @Override
    public void displayClientMessage(Component message, boolean actionBar) {}
}
