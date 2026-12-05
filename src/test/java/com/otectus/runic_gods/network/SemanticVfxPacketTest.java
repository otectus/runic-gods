package com.otectus.runic_gods.network;

import com.otectus.runic_gods.vfx.VfxEvent;
import com.otectus.runic_gods.vfx.VfxShape;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SemanticVfxPacketTest {
    @Test void allSemanticEventsRoundTripWithCompactLocalOffsets() {
        for (VfxEvent event : VfxEvent.values()) {
            var packet = new SemanticVfxPacket(123, "runic_gods:aurex", "creation", "forge_shockwave", "TELEGRAPH",
                    event, VfxShape.RING, new Vec3(30_000, 65, -40_000), new Vec3(30_004, 67, -39_992), 6, 40, 1234, true);
            FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
            try {
                SemanticVfxPacket.encode(packet, buffer);
                assertTrue(buffer.readableBytes() <= 128, "A semantic event must fit a compact descriptor");
                assertEquals(packet, SemanticVfxPacket.decode(buffer));
                assertEquals(0, buffer.readableBytes());
            } finally { buffer.release(); }
        }
    }

    @Test void rejectsBadEnumAndNonfiniteWirePosition() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeVarInt(1); buffer.writeUtf(""); buffer.writeUtf(""); buffer.writeUtf(""); buffer.writeUtf("");
            buffer.writeVarInt(Integer.MAX_VALUE);
            assertThrows(RuntimeException.class, () -> SemanticVfxPacket.decode(buffer));
            buffer.clear();
            buffer.writeVarInt(1); buffer.writeUtf(""); buffer.writeUtf(""); buffer.writeUtf(""); buffer.writeUtf("");
            buffer.writeEnum(VfxEvent.TELEGRAPH); buffer.writeEnum(VfxShape.RING);
            buffer.writeDouble(Double.NaN); buffer.writeDouble(64); buffer.writeDouble(0);
            buffer.writeFloat(0); buffer.writeFloat(0); buffer.writeFloat(0); buffer.writeFloat(3);
            buffer.writeVarInt(20); buffer.writeLong(1); buffer.writeBoolean(false);
            assertThrows(IllegalArgumentException.class, () -> SemanticVfxPacket.decode(buffer));
        } finally { buffer.release(); }
    }

    @Test void preventsRemoteTargetAndLegacyBurstAbuse() {
        assertThrows(IllegalArgumentException.class, () -> new SemanticVfxPacket(1, "", "", "", "", VfxEvent.ATTACK,
                VfxShape.LINE, Vec3.ZERO, new Vec3(129, 0, 0), 1, 20, 0, false));
        assertThrows(IllegalArgumentException.class, () -> new DivineVfxPacket(DivineVfxPacket.VfxType.TIER_UP,
                0, 64, 0, "creation", Integer.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> new DivineVfxPacket(DivineVfxPacket.VfxType.TIER_UP,
                Double.NaN, 64, 0, "creation", 1));
        assertThrows(IllegalArgumentException.class, () -> new BossVisualEffectPacket(BossVisualEffectPacket.EffectType.ENRAGE_FLASH,
                0, Double.POSITIVE_INFINITY, 0));
    }
}
