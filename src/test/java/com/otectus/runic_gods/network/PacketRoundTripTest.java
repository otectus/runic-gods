package com.otectus.runic_gods.network;

import com.otectus.runic_gods.data.GodRenderData;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Encode/decode round trips for the packets whose wire format we hand-wrote.
 * Uses a bare {@link Unpooled} buffer, so no registry bootstrap is needed.
 */
class PacketRoundTripTest {

    private static final int ONE_MIB = 1024 * 1024;

    private static FriendlyByteBuf buf() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    @Test
    void prayerStartRoundTrips() {
        FriendlyByteBuf buf = buf();
        PrayerStartPacket.encode(new PrayerStartPacket(1234567L, 1200), buf);
        PrayerStartPacket out = PrayerStartPacket.decode(buf);

        assertEquals(1234567L, out.getStartServerTick());
        assertEquals(1200, out.getDurationTicks());
        assertEquals(0, buf.readableBytes(), "decode should consume the whole buffer");
    }

    @Test
    void prayerEndRoundTripsBothReasons() {
        for (PrayerEndPacket.Reason reason : PrayerEndPacket.Reason.values()) {
            FriendlyByteBuf buf = buf();
            PrayerEndPacket.encode(new PrayerEndPacket(reason), buf);
            PrayerEndPacket out = PrayerEndPacket.decode(buf);

            assertEquals(reason, out.getReason());
            assertEquals(0, buf.readableBytes(), "decode should consume the whole buffer");
        }
    }

    @Test
    void prayerProgressRoundTrips() {
        FriendlyByteBuf buf = buf();
        PrayerProgressPacket.encode(new PrayerProgressPacket(true, 0.375f, 42), buf);
        PrayerProgressPacket out = PrayerProgressPacket.decode(buf);

        assertTrue(out.isPraying());
        assertEquals(0.375f, out.getProgress());
        assertEquals(42, out.getRemainingSeconds());
        assertEquals(0, buf.readableBytes(), "decode should consume the whole buffer");
    }

    @Test
    void godRenderDataRoundTripsThreeGods() {
        Map<ResourceLocation, GodRenderData> in = godMap(3);

        FriendlyByteBuf buf = buf();
        SyncGodRenderDataPacket.encode(new SyncGodRenderDataPacket(in), buf);
        Map<ResourceLocation, GodRenderData> out = SyncGodRenderDataPacket.decode(buf).data();

        assertEquals(in, out);
        assertEquals(0, buf.readableBytes(), "decode should consume the whole buffer");
    }

    @Test
    void godRenderDataStaysUnderOneMebibyteAtTwoHundredGods() {
        Map<ResourceLocation, GodRenderData> in = godMap(200);

        FriendlyByteBuf buf = buf();
        SyncGodRenderDataPacket.encode(new SyncGodRenderDataPacket(in), buf);
        int encodedBytes = buf.readableBytes();

        System.out.println("SyncGodRenderDataPacket with 200 gods encodes to " + encodedBytes + " bytes");
        assertTrue(encodedBytes < ONE_MIB,
                "200-god sync must stay well under 1 MiB, was " + encodedBytes + " bytes");
        assertEquals(in, SyncGodRenderDataPacket.decode(buf).data());
    }

    private static Map<ResourceLocation, GodRenderData> godMap(int count) {
        Map<ResourceLocation, GodRenderData> gods = new LinkedHashMap<>(count);
        String[] domains = {"holy", "fire", "ice", "lightning", "blood", "nature", "ender", "eldritch", "evocation"};
        for (int i = 0; i < count; i++) {
            String path = "god_" + i;
            List<String> accessories = new ArrayList<>(List.of("crown", "cloak"));
            if (i % 2 == 0) {
                accessories.add("wings");
            }
            gods.put(new ResourceLocation("runic_gods", path), new GodRenderData(
                    new ResourceLocation("runic_gods", "textures/entity/boss_" + path + ".png"),
                    i % 3 == 0 ? null : new ResourceLocation("runic_gods", "textures/entity/boss_" + path + "_enraged.png"),
                    List.copyOf(accessories),
                    domains[i % domains.length],
                    "God " + i,
                    i % 2 == 0 ? "male" : "female",
                    new ResourceLocation("runic_gods", "geo/" + (i % 4 == 0 ? "god_boss" : path) + ".geo.json"),
                    new ResourceLocation("runic_gods", "animations/" + (i % 4 == 0 ? "god_boss" : path) + ".animation.json")));
        }
        return gods;
    }
}
