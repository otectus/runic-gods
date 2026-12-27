package com.otectus.runic_gods.network;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.ClientDist;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/**
 * The Challenge Rite site the server just evaluated, for the player who asked:
 * its spawn point, the floor's radius, the central clearance and its headroom,
 * and every cell that failed - floor gaps and cells without the air the
 * avatar needs. The client outlines them in the world for a short while, so
 * the site reads without particles and without colour. Purely visual: it
 * changes nothing and is never trusted for anything.
 */
public record SiteMarkersPacket(BlockPos spawn, int radius, int centerRadius, int headroom, int outerHeadroom,
                                boolean ok, int durationTicks, List<BlockPos> badFloor, List<BlockPos> blocked) implements CustomPacketPayload {
    public static final Type<SiteMarkersPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "site_markers"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SiteMarkersPacket> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), SiteMarkersPacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }


    /** More cells than the 17 x 17 disc holds, so every evaluated cell fits. */
    public static final int MAX_CELLS = 320;

    public SiteMarkersPacket {
        badFloor = List.copyOf(badFloor.subList(0, Math.min(MAX_CELLS, badFloor.size())));
        blocked = List.copyOf(blocked.subList(0, Math.min(MAX_CELLS, blocked.size())));
        if (radius < 1 || radius > 32 || centerRadius < 0 || centerRadius > radius || headroom < 1 || headroom > 32
                || outerHeadroom < 1 || outerHeadroom > headroom || durationTicks < 1 || durationTicks > 1200) {
            throw new IllegalArgumentException("Invalid challenge site markers");
        }
    }

    public static void encode(SiteMarkersPacket packet, FriendlyByteBuf buf) {
        buf.writeBlockPos(packet.spawn);
        buf.writeVarInt(packet.radius);
        buf.writeVarInt(packet.centerRadius);
        buf.writeVarInt(packet.headroom);
        buf.writeVarInt(packet.outerHeadroom);
        buf.writeBoolean(packet.ok);
        buf.writeVarInt(packet.durationTicks);
        writeCells(buf, packet.badFloor);
        writeCells(buf, packet.blocked);
    }

    public static SiteMarkersPacket decode(FriendlyByteBuf buf) {
        BlockPos spawn = buf.readBlockPos();
        int radius = buf.readVarInt();
        int centerRadius = buf.readVarInt();
        int headroom = buf.readVarInt();
        int outerHeadroom = buf.readVarInt();
        boolean ok = buf.readBoolean();
        int duration = buf.readVarInt();
        return new SiteMarkersPacket(spawn, radius, centerRadius, headroom, outerHeadroom, ok, duration,
                readCells(buf), readCells(buf));
    }

    private static void writeCells(FriendlyByteBuf buf, List<BlockPos> cells) {
        buf.writeVarInt(cells.size());
        cells.forEach(buf::writeBlockPos);
    }

    private static List<BlockPos> readCells(FriendlyByteBuf buf) {
        int count = PacketLimits.count(buf.readVarInt(), MAX_CELLS, "challenge site cell");
        List<BlockPos> cells = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            cells.add(buf.readBlockPos());
        }
        return cells;
    }

    public static void handle(SiteMarkersPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> ClientDist.run(() -> () ->
                com.otectus.runic_gods.client.vfx.GroundMarkers.acceptSite(packet)));
    }
}
