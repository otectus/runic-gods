package com.otectus.runic_gods.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.network.SiteMarkersPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Thin world-space line markers that carry information particles would
 * otherwise be the only carrier of. They are drawn whatever the particle
 * settings, are told apart by shape rather than colour, and expire on their
 * own:
 *
 * - a ritual aura's boundary, as a dashed ring, while its particle ring is
 *   suppressed (Minimal particles, persistent effects off) or cut by the
 *   budget - so the beneficial area stays visible without implying danger,
 *   which solid outlines mean;
 * - the Challenge Rite site the server just evaluated: a solid ring with
 *   eight ticks round the floor, the central clearance as a cylinder as tall
 *   as the headroom it needs, a crossed square on every floor gap and a tall
 *   box round every cell without enough air.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, value = Dist.CLIENT)
public final class GroundMarkers {

    /** How long an aura's ring stays after its last refresh; the server refreshes it every two seconds. */
    private static final int ZONE_TICKS = 50;
    private static final int ZONE_COLOR = 0xE8D8A0;
    private static final int SITE_OK = 0xF0C040;
    private static final int SITE_BAD = 0xFF5050;
    private static final int CELL_FLOOR = 0xFF4040;
    private static final int CELL_AIR = 0xFF9030;
    private static final int MAX_ZONES = 64;

    private record Zone(Vec3 center, float radius, long expires) {
    }

    private record Site(SiteMarkersPacket packet, long expires) {
    }

    private static final Map<Integer, Zone> ZONES = new HashMap<>();
    @Nullable
    private static Site site;
    @Nullable
    private static ClientLevel world;

    private GroundMarkers() {
    }

    /** Marks a beneficial area whose particle ring was not drawn; refreshing the same owner keeps one ring. */
    public static void zone(int owner, Vec3 center, float radius) {
        ClientLevel level = level();
        if (level == null) return;
        if (ZONES.size() >= MAX_ZONES && !ZONES.containsKey(owner)) return;
        ZONES.put(owner, new Zone(center, radius, level.getGameTime() + ZONE_TICKS));
    }

    public static void acceptSite(SiteMarkersPacket packet) {
        ClientLevel level = level();
        if (level == null) return;
        site = new Site(packet, level.getGameTime() + packet.durationTicks());
    }

    /** Test seam: whether a challenge site is being shown, and how many auras are marked. */
    public static boolean showingSite() {
        return site != null;
    }

    public static int zoneCount() {
        return ZONES.size();
    }

    public static void reset() {
        ZONES.clear();
        site = null;
        world = null;
    }

    @Nullable
    private static ClientLevel level() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != world) {
            ZONES.clear();
            site = null;
            world = level;
        }
        return level;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        ClientLevel level = level();
        if (level == null) return;
        long now = level.getGameTime();
        ZONES.values().removeIf(zone -> zone.expires() <= now);
        if (site != null && site.expires() <= now) site = null;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || (ZONES.isEmpty() && site == null)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        for (Zone zone : ZONES.values()) {
            dashedRing(lines, pose, zone.center(), zone.radius(), ZONE_COLOR);
        }
        if (site != null) {
            drawSite(lines, pose, site.packet());
        }
        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }

    private static void drawSite(VertexConsumer lines, PoseStack pose, SiteMarkersPacket packet) {
        BlockPos spawn = packet.spawn();
        Vec3 floor = new Vec3(spawn.getX() + 0.5, spawn.getY() + 0.03, spawn.getZ() + 0.5);
        int edge = packet.ok() ? SITE_OK : SITE_BAD;
        // The evaluated floor is every cell within the radius of the spawn cell: the ring encloses exactly those.
        double outer = packet.radius() + 0.5;
        ring(lines, pose, floor, outer, edge, 64);
        for (int i = 0; i < 8; i++) {
            double angle = Math.PI * 2 * i / 8;
            Vec3 at = floor.add(Math.cos(angle) * outer, 0, Math.sin(angle) * outer);
            line(lines, pose, at, at.add(Math.cos(angle) * 0.6, 0, Math.sin(angle) * 0.6), edge);
            // Short posts: the outer floor needs this much air.
            line(lines, pose, at, at.add(0, packet.outerHeadroom(), 0), edge);
        }
        // The central clearance: a cylinder as tall as the headroom the avatar needs.
        double inner = packet.centerRadius() + 0.5;
        ring(lines, pose, floor, inner, edge, 32);
        ring(lines, pose, floor.add(0, packet.headroom(), 0), inner, edge, 32);
        for (int i = 0; i < 4; i++) {
            double angle = Math.PI / 4 + Math.PI / 2 * i;
            Vec3 at = floor.add(Math.cos(angle) * inner, 0, Math.sin(angle) * inner);
            line(lines, pose, at, at.add(0, packet.headroom(), 0), edge);
        }
        for (BlockPos cell : packet.badFloor()) {
            // A crossed square on the gap's top face.
            double x = cell.getX(), y = cell.getY() + 1.02, z = cell.getZ();
            Vec3 a = new Vec3(x + 0.1, y, z + 0.1), b = new Vec3(x + 0.9, y, z + 0.1);
            Vec3 c = new Vec3(x + 0.9, y, z + 0.9), d = new Vec3(x + 0.1, y, z + 0.9);
            line(lines, pose, a, b, CELL_FLOOR);
            line(lines, pose, b, c, CELL_FLOOR);
            line(lines, pose, c, d, CELL_FLOOR);
            line(lines, pose, d, a, CELL_FLOOR);
            line(lines, pose, a, c, CELL_FLOOR);
            line(lines, pose, b, d, CELL_FLOOR);
        }
        for (BlockPos cell : packet.blocked()) {
            // A tall box round the column that lacks air, as high as that cell needs.
            int dx = cell.getX() - spawn.getX(), dz = cell.getZ() - spawn.getZ();
            int height = dx * dx + dz * dz <= packet.centerRadius() * packet.centerRadius()
                    ? packet.headroom() : packet.outerHeadroom();
            box(lines, pose, cell.getX() + 0.15, cell.getY() + 0.02, cell.getZ() + 0.15,
                    cell.getX() + 0.85, cell.getY() + height - 0.02, cell.getZ() + 0.85, CELL_AIR);
        }
    }

    private static void ring(VertexConsumer lines, PoseStack pose, Vec3 center, double radius, int color, int segments) {
        for (int i = 0; i < segments; i++) {
            double a = Math.PI * 2 * i / segments, b = Math.PI * 2 * (i + 1) / segments;
            line(lines, pose, center.add(Math.cos(a) * radius, 0, Math.sin(a) * radius),
                    center.add(Math.cos(b) * radius, 0, Math.sin(b) * radius), color);
        }
    }

    /** Every other segment: a beneficial area, never confused with a solid danger outline. */
    private static void dashedRing(VertexConsumer lines, PoseStack pose, Vec3 center, double radius, int color) {
        int segments = Math.max(24, Math.min(96, (int) (radius * 4)));
        for (int i = 0; i < segments; i += 2) {
            double a = Math.PI * 2 * i / segments, b = Math.PI * 2 * (i + 1) / segments;
            line(lines, pose, center.add(Math.cos(a) * radius, 0, Math.sin(a) * radius),
                    center.add(Math.cos(b) * radius, 0, Math.sin(b) * radius), color);
        }
    }

    private static void box(VertexConsumer lines, PoseStack pose, double x0, double y0, double z0,
                            double x1, double y1, double z1, int color) {
        Vec3[] bottom = {new Vec3(x0, y0, z0), new Vec3(x1, y0, z0), new Vec3(x1, y0, z1), new Vec3(x0, y0, z1)};
        Vec3[] top = {new Vec3(x0, y1, z0), new Vec3(x1, y1, z0), new Vec3(x1, y1, z1), new Vec3(x0, y1, z1)};
        for (int i = 0; i < 4; i++) {
            line(lines, pose, bottom[i], bottom[(i + 1) % 4], color);
            line(lines, pose, top[i], top[(i + 1) % 4], color);
            line(lines, pose, bottom[i], top[i], color);
        }
    }

    private static void line(VertexConsumer lines, PoseStack pose, Vec3 a, Vec3 b, int color) {
        Vec3 normal = b.subtract(a).normalize();
        PoseStack.Pose last = pose.last();
        float red = ((color >> 16) & 0xFF) / 255f, green = ((color >> 8) & 0xFF) / 255f, blue = (color & 0xFF) / 255f;
        lines.vertex(last.pose(), (float) a.x, (float) a.y, (float) a.z).color(red, green, blue, 1f)
                .normal(last.normal(), (float) normal.x, (float) normal.y, (float) normal.z).endVertex();
        lines.vertex(last.pose(), (float) b.x, (float) b.y, (float) b.z).color(red, green, blue, 1f)
                .normal(last.normal(), (float) normal.x, (float) normal.y, (float) normal.z).endVertex();
    }
}
