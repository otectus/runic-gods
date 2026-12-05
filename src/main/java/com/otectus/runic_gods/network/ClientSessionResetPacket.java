package com.otectus.runic_gods.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Tells the client to drop cached state it was given by this server.
 *
 * Every client cache in this mod is static, so without an explicit reset a
 * second world inherits the first one's gods, boss set, prayer bar and screen
 * effects. The disconnect path resets locally; this packet covers the cases the
 * client cannot see for itself, such as a datapack reload replacing the
 * pantheon under a client that never left.
 */
public class ClientSessionResetPacket {

    public enum Scope {
        /** Everything: caches, tracked entities and in-flight screen state. */
        SESSION,
        /** Only what the server owns and is about to resend. */
        DATA
    }

    private final Scope scope;

    public ClientSessionResetPacket(Scope scope) {
        this.scope = scope;
    }

    public Scope scope() {
        return scope;
    }

    public static void encode(ClientSessionResetPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.scope);
    }

    public static ClientSessionResetPacket decode(FriendlyByteBuf buf) {
        return new ClientSessionResetPacket(buf.readEnum(Scope.class));
    }

    public static void handle(ClientSessionResetPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handleSessionReset(msg.scope)));
        ctx.get().setPacketHandled(true);
    }
}
