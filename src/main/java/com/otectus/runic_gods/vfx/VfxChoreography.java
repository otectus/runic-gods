package com.otectus.runic_gods.vfx;

import com.otectus.runic_gods.network.SemanticVfxPacket;
import net.minecraft.world.phys.Vec3;

/** Deterministic presentation math. No client state, random stream, or gameplay mutation. */
public final class VfxChoreography {
    private VfxChoreography() {}

    public record Mote(Vec3 offset, Vec3 velocity) {}

    public static boolean staged(VfxEvent event) {
        return event == VfxEvent.PHASE || event == VfxEvent.ENRAGE || event == VfxEvent.DEFEAT;
    }

    public static boolean sigil(VfxEvent event) {
        return switch (event) {
            case MANIFEST, ATTACK, IMPACT, WEAPON, SUMMON, PHASE, ENRAGE, DEFEAT -> true;
            default -> false;
        };
    }

    /** Three beats share one authored count, rather than tripling a transition's particles. */
    public static int emission(VfxEvent event, int age, int count) {
        if (staged(event)) {
            if (age != 0 && age != 8 && age != 16) return 0;
            int beat = age / 8;
            return count / 3 + (beat < count % 3 ? 1 : 0);
        }
        boolean sustained = event == VfxEvent.TELEGRAPH || event == VfxEvent.HAZARD
                || event == VfxEvent.IDLE || event == VfxEvent.MANIFEST;
        return age == 0 || sustained && age % 8 == 0 ? count : 0;
    }

    public static Mote mote(SemanticVfxPacket packet, VfxProfile.Pattern pattern, int index, int count, int age) {
        double fraction = (index + .5) / Math.max(1, count);
        double angle = fraction * Math.PI * 2 + (packet.seed() & 65535L) * Math.PI * 2 / 65536;
        double radius = Math.max(.3, packet.radius());
        Vec3 direction = packet.target().subtract(packet.origin());
        if (packet.shape() == VfxShape.LINE) {
            Vec3 side = new Vec3(-direction.z, 0, direction.x).normalize();
            if (side.lengthSqr() < .01) side = new Vec3(1, 0, 0);
            double width = packet.event().essential() ? radius : Math.min(.12, radius * .2);
            Vec3 position = direction.scale(fraction).add(side.scale((index % 2 == 0 ? 1 : -1) * width));
            return new Mote(position.add(0, .08, 0), packet.event().essential() ? Vec3.ZERO
                    : side.scale((index % 2 == 0 ? 1 : -1) * .012));
        }
        // No decorative pattern may move the only visible particles off the committed perimeter.
        if (packet.event().essential()) return new Mote(new Vec3(Math.cos(angle) * radius, .12,
                Math.sin(angle) * radius), Vec3.ZERO);

        radius = Math.min(5, radius);
        boolean impact = packet.event() == VfxEvent.IMPACT || packet.event() == VfxEvent.ATTACK;
        boolean defeat = packet.event() == VfxEvent.DEFEAT;
        double spread = impact ? .35 : defeat ? Math.max(.15, .8 - age * .032) : .8;
        double x = Math.cos(angle), z = Math.sin(angle), y = .14;
        double vx = x * (impact ? .09 : .018), vz = z * (impact ? .09 : .018), vy = .018;
        switch (pattern) {
            case CONSTRUCTION -> {
                double edge = Math.max(Math.abs(x), Math.abs(z));
                x /= edge; z /= edge;
                y += (index % 3) * .08; vy = impact ? .045 : .025;
            }
            case CLOCK -> {
                angle = Math.floor(fraction * 12) * Math.PI / 6;
                x = Math.cos(angle); z = Math.sin(angle);
                vx = -z * .035; vz = x * .035;
            }
            case WAR -> { y += (index % 3) * .1; vy = impact ? .075 : .035; }
            case GRID -> {
                double edge = Math.max(Math.abs(x), Math.abs(z));
                x /= edge; z /= edge; vx = x * .012; vz = z * .012; vy = .008;
            }
            case SOUL -> {
                x *= .65; z *= .65; y += fraction * 1.2;
                vx = -x * .025; vz = -z * .025; vy = .05;
            }
            case ARCANE -> {
                double orbit = index % 2 == 0 ? 1 : .55;
                x *= orbit; z *= orbit; y += index % 2 * .35;
                vx = -z * .04; vz = x * .04;
            }
            case FRACTURE -> {
                double shard = .45 + ((packet.seed() >>> (index % 48)) & 7) / 14.0;
                x *= shard; z *= shard; y += (index % 3) * .14;
                vx = x * .055; vz = z * .055;
                if (packet.ability().endsWith("/tempest")) vy = .09;
                if (packet.ability().endsWith("/hex")) { vx *= -.3; vz *= -.3; vy = .035; }
                if (packet.ability().endsWith("/frost")) { vy = .005; y = .12; }
            }
            case LIFE -> {
                double petal = .65 + Math.cos(angle * 5) * .25;
                x *= petal; z *= petal; vy = .04;
                vx = -z * .018; vz = x * .018;
            }
        }
        if (defeat) { y += age * .045; vx = -x * .018; vz = -z * .018; vy = .065; }
        else if (staged(packet.event())) { y += age * .025; vy += .02; }
        return new Mote(new Vec3(x * radius * spread, y, z * radius * spread), new Vec3(vx, vy, vz));
    }
}
