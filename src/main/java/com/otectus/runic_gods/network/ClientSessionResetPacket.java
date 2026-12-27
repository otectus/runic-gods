package com.otectus.runic_gods.network;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.ClientDist;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import net.minecraft.network.FriendlyByteBuf;


/**
 * Tells the client to drop cached state it was given by this server.
 *
 * Every client cache in this mod is static, so without an explicit reset a
 * second world inherits the first one's gods, boss set, prayer bar and screen
 * effects. The disconnect path resets locally; this packet covers the cases the
 * client cannot see for itself, such as a datapack reload replacing the
 * pantheon under a client that never left.
 */
public class ClientSessionResetPacket implements CustomPacketPayload {
    public static final Type<ClientSessionResetPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "client_session_reset"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientSessionResetPacket> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), ClientSessionResetPacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }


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

    public static void handle(ClientSessionResetPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientDist.run(() -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handleSessionReset(msg.scope)));
    }
}
