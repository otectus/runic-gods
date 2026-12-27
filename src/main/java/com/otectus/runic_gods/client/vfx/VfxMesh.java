package com.otectus.runic_gods.client.vfx;

import com.otectus.runic_gods.network.SemanticVfxPacket;
import com.otectus.runic_gods.vfx.VfxShape;
import com.otectus.runic_gods.vfx.VfxProfile;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/** Thin unfilled outlines built once per event, never rebuilt by a render callback. */
final class VfxMesh {
    private VfxMesh() {}

    static float[] outline(SemanticVfxPacket packet) {
        return outline(packet, .07, .065);
    }

    static float[] outline(SemanticVfxPacket packet, double width, double lift) {
        List<Float> vertices = new ArrayList<>();
        double radius = Math.max(.3, packet.radius());
        if (packet.shape() == VfxShape.LINE) {
            Vec3 end = packet.target().subtract(packet.origin());
            Vec3 sideDir = new Vec3(-end.z, 0, end.x).normalize();
            if (sideDir.lengthSqr() < .01) sideDir = new Vec3(1, 0, 0);
            Vec3 side = sideDir.scale(radius);
            segment(vertices, side, end.add(side)); segment(vertices, end.add(side), end.subtract(side));
            segment(vertices, end.subtract(side), side.scale(-1)); segment(vertices, side.scale(-1), side);
            // Arrowhead always points to the committed target, even at MINIMAL.
            Vec3 endDir = end.lengthSqr() > 1.0e-6 ? end.normalize() : new Vec3(0, 0, 1);
            Vec3 back = end.subtract(endDir.scale(Math.min(1, end.length() * .3)));
            segment(vertices, back.add(sideDir.scale(.4)), end);
            segment(vertices, back.subtract(sideDir.scale(.4)), end);
        } else {
            int segments = 48;
            for (int i = 0; i < segments; i++) {
                double a = 2 * Math.PI * i / segments, b = 2 * Math.PI * (i + 1) / segments;
                segment(vertices, new Vec3(Math.cos(a) * radius, 0, Math.sin(a) * radius),
                        new Vec3(Math.cos(b) * radius, 0, Math.sin(b) * radius));
            }
            if (packet.shape() == VfxShape.GRID) for (int i = -1; i <= 1; i++) {
                double at = i * radius * .5;
                segment(vertices, new Vec3(-radius * .7, 0, at), new Vec3(radius * .7, 0, at));
                segment(vertices, new Vec3(at, 0, -radius * .7), new Vec3(at, 0, radius * .7));
            }
        }
        // Diamond = interruptible; cross = committed/uninterruptible. Independent of color.
        if (packet.interruptible()) {
            Vec3[] diamond = {new Vec3(0, 0, -.3), new Vec3(.3, 0, 0), new Vec3(0, 0, .3), new Vec3(-.3, 0, 0)};
            for (int i = 0; i < 4; i++) segment(vertices, diamond[i], diamond[(i + 1) % 4]);
        } else {
            segment(vertices, new Vec3(-.2, 0, -.2), new Vec3(.2, 0, .2));
            segment(vertices, new Vec3(-.2, 0, .2), new Vec3(.2, 0, -.2));
        }
        float[] result = array(vertices);
        // Change only the strip thickness, never the committed centreline or radius.
        for (int q = 0; q < result.length; q += 12) {
            for (int end = 0; end < 2; end++) {
                int a = q + end * 3, b = q + (3 - end) * 3;
                float cx = (result[a] + result[b]) * .5f, cz = (result[a + 2] + result[b + 2]) * .5f;
                float dx = (result[a] - cx) * (float) (width / .07), dz = (result[a + 2] - cz) * (float) (width / .07);
                result[a] = cx + dx; result[b] = cx - dx;
                result[a + 2] = cz + dz; result[b + 2] = cz - dz;
                result[a + 1] += (float) (lift - .065); result[b + 1] += (float) (lift - .065);
            }
        }
        return result;
    }

    /** Instantaneous hits draw their entire path immediately; no fake projectile arrives a second late. */
    static float[] ribbon(SemanticVfxPacket packet) {
        Vec3 end = packet.target().subtract(packet.origin());
        if (end.lengthSqr() < .0001) return new float[0];
        Vec3 side = new Vec3(-end.z, 0, end.x).normalize();
        if (side.lengthSqr() < .01) side = new Vec3(1, 0, 0);
        side = side.scale(.055);
        Vec3 middle = end.scale(.5);
        List<Float> vertices = new ArrayList<>();
        quad(vertices, Vec3.ZERO, middle.add(side), end, middle.subtract(side));
        Vec3 upright = end.normalize().cross(side).normalize().scale(.045);
        quad(vertices, Vec3.ZERO, middle.add(upright), end, middle.subtract(upright));
        return array(vertices);
    }

    /** Small, unfilled domain signatures, cached once. They are decoration, never danger boundaries. */
    static float[] sigil(VfxProfile.Pattern pattern, double radius) {
        List<Float> vertices = new ArrayList<>();
        double r = Math.max(.45, Math.min(5, radius));
        switch (pattern) {
            case CONSTRUCTION -> {
                polygon(vertices, 4, r, Math.PI / 4);
                polygon(vertices, 4, r * .55, Math.PI / 4);
                for (int i = 0; i < 4; i++) {
                    double a = i * Math.PI / 2 + Math.PI / 4;
                    segment(vertices, polar(a, r * .55), polar(a, r));
                }
            }
            case CLOCK -> {
                arc(vertices, r * .82, 0, Math.PI * 2, 36);
                for (int i = 0; i < 12; i++) segment(vertices, polar(i * Math.PI / 6, r * .87), polar(i * Math.PI / 6, r));
                segment(vertices, Vec3.ZERO, polar(-Math.PI / 2, r * .65));
                segment(vertices, Vec3.ZERO, polar(Math.PI / 6, r * .45));
            }
            case WAR -> {
                for (int i = 0; i < 3; i++) {
                    double z = (i - 1) * r * .5;
                    segment(vertices, new Vec3(-r * .55, 0, z + r * .2), new Vec3(0, 0, z - r * .2));
                    segment(vertices, new Vec3(0, 0, z - r * .2), new Vec3(r * .55, 0, z + r * .2));
                }
            }
            case GRID -> {
                polygon(vertices, 4, r, Math.PI / 4);
                for (int i = -1; i <= 1; i++) {
                    segment(vertices, new Vec3(i * r * .35, 0, -r * .7), new Vec3(i * r * .35, 0, r * .7));
                    segment(vertices, new Vec3(-r * .7, 0, i * r * .35), new Vec3(r * .7, 0, i * r * .35));
                }
            }
            case SOUL -> {
                arc(vertices, r, Math.PI * .12, Math.PI * 1.65, 28);
                arc(vertices, r * .65, Math.PI * .2, Math.PI * 1.55, 24);
                for (int i = 0; i < 5; i++) {
                    double a = Math.PI * (.3 + i * .25);
                    segment(vertices, polar(a, r * .65), polar(a, r));
                }
            }
            case ARCANE -> {
                polygon(vertices, 3, r, -Math.PI / 2);
                polygon(vertices, 3, r, Math.PI / 2);
                polygon(vertices, 6, r * .45, 0);
            }
            case FRACTURE -> {
                for (int i = 0; i < 7; i++) {
                    double a = i * Math.PI * 2 / 7;
                    Vec3 elbow = polar(a + .14, r * .65);
                    segment(vertices, polar(a, r * .3), elbow);
                    segment(vertices, elbow, polar(a - .1, r * (i % 2 == 0 ? 1 : .83)));
                }
            }
            case LIFE -> {
                for (int petal = 0; petal < 5; petal++) {
                    double a = petal * Math.PI * 2 / 5;
                    for (int i = 0; i < 12; i++) {
                        double t = i * Math.PI * 2 / 12, u = (i + 1) * Math.PI * 2 / 12;
                        segment(vertices, leaf(a, t, r), leaf(a, u, r));
                    }
                }
            }
        }
        float[] mesh = array(vertices);
        // Slightly broader than the informational centre stroke, but still entirely unfilled.
        for (int q = 0; q < mesh.length; q += 12) for (int end = 0; end < 2; end++) {
            int a = q + end * 3, b = q + (3 - end) * 3;
            float cx = (mesh[a] + mesh[b]) * .5f, cz = (mesh[a + 2] + mesh[b + 2]) * .5f;
            float dx = (mesh[a] - cx) * 1.4f, dz = (mesh[a + 2] - cz) * 1.4f;
            mesh[a] = cx + dx; mesh[b] = cx - dx;
            mesh[a + 2] = cz + dz; mesh[b + 2] = cz - dz;
        }
        return mesh;
    }

    private static Vec3 leaf(double angle, double t, double r) {
        double along = (.15 + (1 - Math.cos(t)) * .4) * r, across = Math.sin(t) * .16 * r;
        return new Vec3(Math.cos(angle) * along - Math.sin(angle) * across, 0,
                Math.sin(angle) * along + Math.cos(angle) * across);
    }

    private static Vec3 polar(double angle, double r) { return new Vec3(Math.cos(angle) * r, 0, Math.sin(angle) * r); }

    private static void polygon(List<Float> vertices, int sides, double r, double rotation) {
        for (int i = 0; i < sides; i++) segment(vertices, polar(rotation + i * Math.PI * 2 / sides, r),
                polar(rotation + (i + 1) * Math.PI * 2 / sides, r));
    }

    private static void arc(List<Float> vertices, double r, double from, double to, int segments) {
        for (int i = 0; i < segments; i++) segment(vertices, polar(from + (to - from) * i / segments, r),
                polar(from + (to - from) * (i + 1) / segments, r));
    }

    private static float[] array(List<Float> vertices) {
        float[] result = new float[vertices.size()];
        for (int i = 0; i < result.length; i++) result[i] = vertices.get(i);
        return result;
    }

    private static void quad(List<Float> points, Vec3... vertices) {
        for (Vec3 point : vertices) {
            points.add((float) point.x); points.add((float) point.y + .065f); points.add((float) point.z);
        }
    }

    private static void segment(List<Float> points, Vec3 a, Vec3 b) {
        Vec3 width = new Vec3(-(b.z - a.z), 0, b.x - a.x).normalize().scale(.035);
        quad(points, a.add(width), b.add(width), b.subtract(width), a.subtract(width));
    }
}
