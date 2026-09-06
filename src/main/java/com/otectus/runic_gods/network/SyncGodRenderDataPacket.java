package com.otectus.runic_gods.network;

import com.otectus.runic_gods.data.GodRenderData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Syncs rendering-relevant god data from server to client.
 * Sent on player login and when god data is reloaded.
 */
public class SyncGodRenderDataPacket {

    private final Map<ResourceLocation, GodRenderData> data;

    public SyncGodRenderDataPacket(Map<ResourceLocation, GodRenderData> data) {
        this.data = data;
    }

    public Map<ResourceLocation, GodRenderData> data() {
        return data;
    }

    public static void encode(SyncGodRenderDataPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.data.size());
        for (var entry : packet.data.entrySet()) {
            buf.writeResourceLocation(entry.getKey());
            GodRenderData rd = entry.getValue();
            buf.writeUtf(rd.skinTexture().toString());
            buf.writeUtf(rd.enragedSkinTexture() == null ? "" : rd.enragedSkinTexture().toString());
            buf.writeVarInt(rd.accessories().size());
            for (String accessory : rd.accessories()) {
                buf.writeUtf(accessory);
            }
            buf.writeUtf(rd.divineDomain());
            buf.writeUtf(rd.displayName());
            buf.writeUtf(rd.gender());
            buf.writeResourceLocation(rd.modelResource());
            buf.writeResourceLocation(rd.animationResource());
        }
    }

    public static SyncGodRenderDataPacket decode(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        Map<ResourceLocation, GodRenderData> data = new HashMap<>(size);
        for (int i = 0; i < size; i++) {
            ResourceLocation id = buf.readResourceLocation();
            ResourceLocation skinTexture = new ResourceLocation(buf.readUtf());
            String enragedRaw = buf.readUtf();
            ResourceLocation enragedSkinTexture = enragedRaw.isEmpty()
                    ? null : new ResourceLocation(enragedRaw);
            int accCount = buf.readVarInt();
            List<String> accessories = new ArrayList<>(accCount);
            for (int j = 0; j < accCount; j++) {
                accessories.add(buf.readUtf());
            }
            String divineDomain = buf.readUtf();
            String displayName = buf.readUtf();
            String gender = buf.readUtf();
            ResourceLocation modelResource = buf.readResourceLocation();
            ResourceLocation animationResource = buf.readResourceLocation();
            data.put(id, new GodRenderData(skinTexture, enragedSkinTexture,
                    List.copyOf(accessories), divineDomain, displayName, gender,
                    modelResource, animationResource));
        }
        return new SyncGodRenderDataPacket(data);
    }

    public static void handle(SyncGodRenderDataPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.handleGodRenderData(packet.data)));
        ctx.get().setPacketHandled(true);
    }
}
