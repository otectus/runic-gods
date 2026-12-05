package com.otectus.runic_gods.network;

import com.otectus.runic_gods.data.GodRenderData;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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

    @Test
    void sessionResetRoundTripsEveryScope() {
        for (ClientSessionResetPacket.Scope scope : ClientSessionResetPacket.Scope.values()) {
            FriendlyByteBuf buf = buf();
            ClientSessionResetPacket.encode(new ClientSessionResetPacket(scope), buf);
            ClientSessionResetPacket out = ClientSessionResetPacket.decode(buf);

            assertEquals(scope, out.scope());
            assertEquals(0, buf.readableBytes(), "decode should consume the whole buffer");
        }
    }

    @Test
    void aDomainAtTheBoundRoundTripsAndOneOverItIsRefused() {
        String atBound = "d".repeat(PacketLimits.DOMAIN);

        FriendlyByteBuf ok = buf();
        BossVisualEffectPacket.encode(new BossVisualEffectPacket(
                BossVisualEffectPacket.EffectType.ENRAGE_FLASH, 1.0, 2.0, 3.0, atBound), ok);
        assertEquals(0, decodeAndCount(ok), "decode should consume the whole buffer");

        // Hand-written oversize payload: the encoder would refuse to produce one.
        FriendlyByteBuf oversized = buf();
        oversized.writeEnum(BossVisualEffectPacket.EffectType.ENRAGE_FLASH);
        oversized.writeDouble(1.0);
        oversized.writeDouble(2.0);
        oversized.writeDouble(3.0);
        oversized.writeUtf("d".repeat(PacketLimits.DOMAIN + 1), Short.MAX_VALUE);

        assertThrows(DecoderException.class, () -> BossVisualEffectPacket.decode(oversized));
    }

    @Test
    void aGodCountBeyondTheBoundIsRefusedBeforeAnythingIsAllocated() {
        FriendlyByteBuf buf = buf();
        buf.writeVarInt(PacketLimits.GODS + 1);

        assertThrows(DecoderException.class, () -> SyncGodRenderDataPacket.decode(buf));
    }

    @Test
    void anAccessoryCountBeyondTheBoundIsRefused() {
        FriendlyByteBuf buf = buf();
        buf.writeVarInt(1);
        buf.writeResourceLocation(new ResourceLocation("runic_gods", "aurex"));
        buf.writeUtf("runic_gods:textures/entity/boss_aurex.png", PacketLimits.ID);
        buf.writeUtf("", PacketLimits.ID);
        buf.writeVarInt(PacketLimits.ACCESSORIES + 1);

        assertThrows(DecoderException.class, () -> SyncGodRenderDataPacket.decode(buf));
    }

    private static int decodeAndCount(FriendlyByteBuf buf) {
        BossVisualEffectPacket.decode(buf);
        return buf.readableBytes();
    }

    @Test
    void prayerProgressRejectsNonfiniteAndOutOfRangeValues() {
        for (float value : new float[]{Float.NaN, Float.POSITIVE_INFINITY, -1, 2}) {
            FriendlyByteBuf buffer = buf();
            buffer.writeBoolean(true).writeFloat(value).writeInt(10);
            try { assertThrows(DecoderException.class, () -> PrayerProgressPacket.decode(buffer)); }
            finally { buffer.release(); }
        }
    }

    @Test
    void individuallyValidFieldsCannotExceedTheWholeSnapshotBudget() {
        var base = godMap(1).values().iterator().next();
        var data = new GodRenderData(base.skinTexture(), null,
                java.util.Collections.nCopies(PacketLimits.ACCESSORIES, "a".repeat(PacketLimits.NAME)),
                base.divineDomain(), base.displayName(), base.gender(), base.modelResource(), base.animationResource());
        Map<ResourceLocation, GodRenderData> oversized = new LinkedHashMap<>();
        for (int i = 0; i < 300; i++) oversized.put(new ResourceLocation("example", "god_" + i), data);
        FriendlyByteBuf buffer = buf();
        try {
            assertThrows(IllegalArgumentException.class,
                    () -> SyncGodRenderDataPacket.encode(new SyncGodRenderDataPacket(oversized), buffer));
        } finally { buffer.release(); }
    }

    @Test
    void customVfxProfileRoundTrips() {
        var base = godMap(1).values().iterator().next();
        var data = new GodRenderData(base.skinTexture(), base.enragedSkinTexture(), base.accessories(),
                base.divineDomain(), base.displayName(), base.gender(), base.modelResource(), base.animationResource(),
                new ResourceLocation("example", "blueprint"));
        var input = Map.of(new ResourceLocation("example", "god"), data);
        FriendlyByteBuf buffer = buf();
        try {
            SyncGodRenderDataPacket.encode(new SyncGodRenderDataPacket(input), buffer);
            assertEquals(input, SyncGodRenderDataPacket.decode(buffer).data());
        } finally { buffer.release(); }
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
