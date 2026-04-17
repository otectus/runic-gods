package com.otectus.runic_gods.network;

import com.otectus.runic_gods.client.ClientGodDataCache;
import com.otectus.runic_gods.data.GodRenderData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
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

    public static void encode(SyncGodRenderDataPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.data.size());
        for (var entry : packet.data.entrySet()) {
            buf.writeResourceLocation(entry.getKey());
            GodRenderData rd = entry.getValue();
            buf.writeUtf(rd.skinTexture());
            buf.writeUtf(rd.enragedSkinTexture());
            buf.writeVarInt(rd.accessories().size());
            for (String accessory : rd.accessories()) {
                buf.writeUtf(accessory);
            }
            buf.writeUtf(rd.divineDomain());
            buf.writeUtf(rd.displayName());
            buf.writeUtf(rd.gender());
        }
    }

    public static SyncGodRenderDataPacket decode(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        Map<ResourceLocation, GodRenderData> data = new HashMap<>(size);
        for (int i = 0; i < size; i++) {
            ResourceLocation id = buf.readResourceLocation();
            String skinTexture = buf.readUtf();
            String enragedSkinTexture = buf.readUtf();
            int accCount = buf.readVarInt();
            List<String> accessories = new ArrayList<>(accCount);
            for (int j = 0; j < accCount; j++) {
                accessories.add(buf.readUtf());
            }
            String divineDomain = buf.readUtf();
            String displayName = buf.readUtf();
            String gender = buf.readUtf();
            data.put(id, new GodRenderData(skinTexture, enragedSkinTexture,
                    List.copyOf(accessories), divineDomain, displayName, gender));
        }
        return new SyncGodRenderDataPacket(data);
    }

    public static void handle(SyncGodRenderDataPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ClientGodDataCache.update(packet.data));
        ctx.get().setPacketHandled(true);
    }
}
