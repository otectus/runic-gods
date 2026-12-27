package com.otectus.runic_gods.network;

import com.otectus.runic_gods.TestBootstrap;
import com.otectus.runic_gods.vfx.CosmeticCategory;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Round trips and bounds for the protocol 7 visual packets: cosmetic bursts and Challenge Rite site markers. */
class VisualPacketsTest {

    @BeforeAll
    static void bootstrap() {
        TestBootstrap.ensure();
    }

    private static RegistryFriendlyByteBuf rbuf() {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY), ConnectionType.NEOFORGE);
    }

    private static FriendlyByteBuf buf() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    @Test
    void cosmeticBurstsRoundTripEveryCategoryAndShape() {
        for (CosmeticCategory category : CosmeticCategory.values()) {
            for (boolean ring : new boolean[]{false, true}) {
                var in = new CosmeticParticlesPacket(category, ring, -1234, ParticleTypes.END_ROD,
                        new Vec3(10.5, 64.3, -20.5), 12f, 0.05f, 48);
                RegistryFriendlyByteBuf buf = rbuf();
                CosmeticParticlesPacket.encode(in, buf);
                var out = CosmeticParticlesPacket.decode(buf);
                assertEquals(in.category(), out.category());
                assertEquals(in.ring(), out.ring());
                assertEquals(in.owner(), out.owner());
                assertEquals(in.particle().getType(), out.particle().getType());
                assertEquals(in.center(), out.center());
                assertEquals(in.size(), out.size());
                assertEquals(in.speed(), out.speed());
                assertEquals(in.count(), out.count());
                assertEquals(0, buf.readableBytes(), "decode should consume the whole buffer");
            }
        }
    }

    @Test
    void cosmeticBurstsCarryParticleOptions() {
        var dust = new DustParticleOptions(new Vector3f(0.9f, 0.1f, 0.1f), 1.2f);
        var in = new CosmeticParticlesPacket(CosmeticCategory.RITUAL, false, 7, dust, Vec3.ZERO, 0.5f, 0f, 3);
        RegistryFriendlyByteBuf buf = rbuf();
        CosmeticParticlesPacket.encode(in, buf);
        var out = (DustParticleOptions) CosmeticParticlesPacket.decode(buf).particle();
        assertEquals(dust.getColor(), out.getColor());
        assertEquals(dust.getScale(), out.getScale());
    }

    @Test
    void cosmeticBurstsAreBounded() {
        assertThrows(IllegalArgumentException.class, () -> new CosmeticParticlesPacket(CosmeticCategory.AURA, true, 0,
                ParticleTypes.END_ROD, Vec3.ZERO, 12f, 0f, CosmeticParticlesPacket.MAX_COUNT + 1));
        assertThrows(IllegalArgumentException.class, () -> new CosmeticParticlesPacket(CosmeticCategory.AURA, true, 0,
                ParticleTypes.END_ROD, Vec3.ZERO, Float.NaN, 0f, 1));
        // A forged count beyond the limit is refused before anything is allocated.
        RegistryFriendlyByteBuf forged = rbuf();
        forged.writeEnum(CosmeticCategory.RITUAL);
        forged.writeBoolean(false);
        forged.writeVarInt(0);
        forged.writeDouble(0);
        forged.writeDouble(0);
        forged.writeDouble(0);
        forged.writeFloat(1f);
        forged.writeFloat(0f);
        forged.writeVarInt(100_000);
        assertThrows(DecoderException.class, () -> CosmeticParticlesPacket.decode(forged));
    }

    @Test
    void siteMarkersRoundTripEveryCell() {
        List<BlockPos> gaps = new ArrayList<>();
        List<BlockPos> blocked = new ArrayList<>();
        for (int i = 0; i < 40; i++) gaps.add(new BlockPos(i - 8, 63, i % 17 - 8));
        for (int i = 0; i < 12; i++) blocked.add(new BlockPos(i, 64, -i));
        var in = new SiteMarkersPacket(new BlockPos(100, 64, -200), 8, 3, 6, 3, false, 300, gaps, blocked);
        FriendlyByteBuf buf = buf();
        SiteMarkersPacket.encode(in, buf);
        var out = SiteMarkersPacket.decode(buf);
        assertEquals(in, out);
        assertEquals(0, buf.readableBytes(), "decode should consume the whole buffer");
    }

    @Test
    void siteMarkersAreBounded() {
        assertThrows(IllegalArgumentException.class, () -> new SiteMarkersPacket(BlockPos.ZERO, 8, 9, 6, 3, true, 300,
                List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new SiteMarkersPacket(BlockPos.ZERO, 8, 3, 6, 3, true, 0,
                List.of(), List.of()));
        List<BlockPos> many = new ArrayList<>();
        for (int i = 0; i < SiteMarkersPacket.MAX_CELLS + 50; i++) many.add(new BlockPos(i, 0, 0));
        var clipped = new SiteMarkersPacket(BlockPos.ZERO, 8, 3, 6, 3, false, 300, many, many);
        assertEquals(SiteMarkersPacket.MAX_CELLS, clipped.badFloor().size());
        assertTrue(clipped.blocked().size() <= SiteMarkersPacket.MAX_CELLS);
    }
}
