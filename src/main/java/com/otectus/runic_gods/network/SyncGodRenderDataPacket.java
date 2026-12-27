package com.otectus.runic_gods.network;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.ClientDist;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import com.otectus.runic_gods.data.GodRenderData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Syncs rendering-relevant god data from server to client.
 * Sent on player login and when god data is reloaded.
 */
public class SyncGodRenderDataPacket implements CustomPacketPayload {
    public static final Type<SyncGodRenderDataPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "sync_god_render_data"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SyncGodRenderDataPacket> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), SyncGodRenderDataPacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }


    private final Map<ResourceLocation, GodRenderData> data;

    public SyncGodRenderDataPacket(Map<ResourceLocation, GodRenderData> data) {
        this.data = Map.copyOf(data);
    }

    public Map<ResourceLocation, GodRenderData> data() {
        return data;
    }

    public static void encode(SyncGodRenderDataPacket packet, FriendlyByteBuf buf) {
        int start = buf.writerIndex();
        buf.writeVarInt(PacketLimits.count(packet.data.size(), PacketLimits.GODS, "god"));
        for (var entry : packet.data.entrySet()) {
            buf.writeUtf(entry.getKey().toString(), PacketLimits.ID);
            GodRenderData rd = entry.getValue();
            buf.writeUtf(rd.skinTexture().toString(), PacketLimits.ID);
            buf.writeUtf(rd.enragedSkinTexture() == null ? "" : rd.enragedSkinTexture().toString(),
                    PacketLimits.ID);
            buf.writeVarInt(PacketLimits.count(rd.accessories().size(), PacketLimits.ACCESSORIES, "accessory"));
            for (String accessory : rd.accessories()) {
                buf.writeUtf(accessory, PacketLimits.NAME);
            }
            buf.writeUtf(rd.divineDomain(), PacketLimits.DOMAIN);
            buf.writeUtf(rd.displayName(), PacketLimits.NAME);
            buf.writeUtf(rd.gender(), PacketLimits.NAME);
            buf.writeUtf(rd.modelResource().toString(), PacketLimits.ID);
            buf.writeUtf(rd.animationResource().toString(), PacketLimits.ID);
            buf.writeUtf(rd.vfxProfile() == null ? "" : rd.vfxProfile().toString(), PacketLimits.ID);
            if (buf.writerIndex() - start > 1024 * 1024) {
                throw new IllegalArgumentException("God render snapshot exceeds 1 MiB");
            }
        }
    }

    public static SyncGodRenderDataPacket decode(FriendlyByteBuf buf) {
        if (buf.readableBytes() > 1024 * 1024) {
            throw new IllegalArgumentException("God render snapshot exceeds 1 MiB");
        }
        int size = PacketLimits.count(buf.readVarInt(), PacketLimits.GODS, "god");
        Map<ResourceLocation, GodRenderData> data = new HashMap<>(size);
        for (int i = 0; i < size; i++) {
            ResourceLocation id = ResourceLocation.parse(buf.readUtf(PacketLimits.ID));
            ResourceLocation skinTexture = ResourceLocation.parse(buf.readUtf(PacketLimits.ID));
            String enragedRaw = buf.readUtf(PacketLimits.ID);
            ResourceLocation enragedSkinTexture = enragedRaw.isEmpty()
                    ? null : ResourceLocation.parse(enragedRaw);
            int accCount = PacketLimits.count(buf.readVarInt(), PacketLimits.ACCESSORIES, "accessory");
            List<String> accessories = new ArrayList<>(accCount);
            for (int j = 0; j < accCount; j++) {
                accessories.add(buf.readUtf(PacketLimits.NAME));
            }
            String divineDomain = buf.readUtf(PacketLimits.DOMAIN);
            String displayName = buf.readUtf(PacketLimits.NAME);
            String gender = buf.readUtf(PacketLimits.NAME);
            ResourceLocation modelResource = ResourceLocation.parse(buf.readUtf(PacketLimits.ID));
            ResourceLocation animationResource = ResourceLocation.parse(buf.readUtf(PacketLimits.ID));
            String vfx = buf.readUtf(PacketLimits.ID);
            data.put(id, new GodRenderData(skinTexture, enragedSkinTexture,
                    List.copyOf(accessories), divineDomain, displayName, gender,
                    modelResource, animationResource, vfx.isEmpty() ? null : ResourceLocation.parse(vfx)));
        }
        return new SyncGodRenderDataPacket(data);
    }

    public static void handle(SyncGodRenderDataPacket packet, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientDist.run(() -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handleGodRenderData(packet.data)));
    }
}
