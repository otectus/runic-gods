package com.otectus.runic_gods.network;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.ClientDist;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import com.otectus.runic_gods.animation.PlayerAnimationType;
import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

public class PlayerAnimationPacket implements CustomPacketPayload {
    public static final Type<PlayerAnimationPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "player_animation"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PlayerAnimationPacket> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), PlayerAnimationPacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }


    public enum Action {
        PLAY,
        STOP
    }

    private final UUID targetPlayerId;
    private final PlayerAnimationType animationType;
    private final Action action;

    public PlayerAnimationPacket(UUID targetPlayerId, PlayerAnimationType animationType, Action action) {
        this.targetPlayerId = targetPlayerId;
        this.animationType = animationType;
        this.action = action;
    }

    public static void encode(PlayerAnimationPacket msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.targetPlayerId);
        buf.writeEnum(msg.animationType);
        buf.writeEnum(msg.action);
    }

    public static PlayerAnimationPacket decode(FriendlyByteBuf buf) {
        UUID targetPlayerId = buf.readUUID();
        PlayerAnimationType animationType = buf.readEnum(PlayerAnimationType.class);
        Action action = buf.readEnum(Action.class);
        return new PlayerAnimationPacket(targetPlayerId, animationType, action);
    }

    public static void handle(PlayerAnimationPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientDist.run(() -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handlePlayerAnimation(
                        msg.targetPlayerId, msg.animationType, msg.action)));
    }
}
