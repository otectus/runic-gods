package com.otectus.runic_gods.client.vfx;

import com.otectus.runic_gods.network.SemanticVfxPacket;
import com.otectus.runic_gods.vfx.VfxChoreography;
import com.otectus.runic_gods.vfx.VfxEvent;
import com.otectus.runic_gods.vfx.VfxProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SculkChargeParticleOptions;
import net.minecraft.world.phys.Vec3;

/** Small vanilla accents within the semantic event's existing particle allowance. Client only. */
final class VanillaVfxAccents {
    private static final SculkChargeParticleOptions[] CHARGES = {
            new SculkChargeParticleOptions(0), new SculkChargeParticleOptions((float) (Math.PI / 2)),
            new SculkChargeParticleOptions((float) Math.PI), new SculkChargeParticleOptions((float) (-Math.PI / 2))
    };

    private VanillaVfxAccents() {}

    /** At most one third of a granted burst, leaving the custom particles in the majority. */
    static int count(VfxEvent event, int age, int allowance) {
        if (allowance < 3) return 0;
        boolean beat = VfxChoreography.staged(event) && (age == 0 || age == 8 || age == 16);
        boolean contact = age == 0 && switch (event) {
            case WEAPON, ATTACK, IMPACT, SUMMON, MANIFEST -> true;
            default -> false;
        };
        // Anticipation gets two small perimeter accents, never a filled field or constant haze.
        if (event == VfxEvent.TELEGRAPH && age % 16 == 0) return Math.min(2, allowance / 3);
        return beat || contact ? Math.min(6, allowance / 3) : 0;
    }

    /** Uses the resolved profile's pattern, so domain fallbacks and custom gods follow the same language. */
    static ParticleOptions option(VfxProfile.Pattern pattern, String ability, VfxEvent event,
                                  int index, int age, long seed) {
        int beat = Math.floorMod(index + age / 8, 3);
        boolean tell = event == VfxEvent.TELEGRAPH;
        boolean impact = event == VfxEvent.IMPACT;
        boolean defeat = event == VfxEvent.DEFEAT;
        return switch (pattern) {
            case CONSTRUCTION -> tell ? ParticleTypes.SMALL_FLAME
                    : defeat && age >= 8 || beat == 2 ? ParticleTypes.ASH
                    : impact || beat == 1 ? ParticleTypes.FLAME : ParticleTypes.SMALL_FLAME;
            case CLOCK -> tell || beat == 0 ? ParticleTypes.END_ROD : ParticleTypes.PORTAL;
            case WAR -> tell || beat == 0 ? ParticleTypes.CRIT : ParticleTypes.ELECTRIC_SPARK;
            case GRID -> tell || beat == 0 ? ParticleTypes.ENCHANT : ParticleTypes.GLOW;
            case SOUL -> tell || beat == 0 ? ParticleTypes.SOUL_FIRE_FLAME
                    : defeat || beat == 2 ? ParticleTypes.SOUL : ParticleTypes.SCULK_SOUL;
            case ARCANE -> tell || beat == 0 ? ParticleTypes.WITCH
                    : impact && beat == 1 ? ParticleTypes.DRAGON_BREATH : ParticleTypes.PORTAL;
            case FRACTURE -> {
                if (tell) yield ParticleTypes.ELECTRIC_SPARK;
                if (ability.endsWith("/frost")) yield ParticleTypes.SNOWFLAKE;
                if (ability.endsWith("/hex")) yield ParticleTypes.WITCH;
                if (ability.endsWith("/displace")) yield ParticleTypes.PORTAL;
                if (ability.endsWith("/spark")) yield ParticleTypes.ELECTRIC_SPARK;
                yield beat == 0 ? ParticleTypes.ELECTRIC_SPARK : CHARGES[(int) ((seed + index + age / 8) & 3)];
            }
            case LIFE -> tell || beat == 0 ? ParticleTypes.SPORE_BLOSSOM_AIR
                    : impact ? ParticleTypes.COMPOSTER : ParticleTypes.FALLING_SPORE_BLOSSOM;
        };
    }

    static int lifetime(VfxEvent event, int authored, int remaining) {
        return Math.max(1, Math.min(remaining, Math.min(authored,
                event.essential() ? 8 : VfxChoreography.staged(event) ? 24 : 16)));
    }

    /** Called only after preferences, tier, distance and the shared budget have admitted this particle. */
    static Particle spawn(SemanticVfxPacket packet, VfxProfile.Style style, int index, int count,
                          int age, int remaining) {
        var mote = VfxChoreography.mote(packet, style.pattern(), index, count, age);
        Vec3 at = packet.origin().add(mote.offset());
        Vec3 velocity = mote.velocity().scale(.5);
        ParticleOptions option = option(style.pattern(), packet.ability(), packet.event(), index, age, packet.seed());
        // Keep the returned vanilla instance so interruption, toggles and owner cleanup remove it too.
        Particle particle = Minecraft.getInstance().particleEngine.createParticle(option,
                at.x, at.y, at.z, velocity.x, velocity.y, velocity.z);
        if (particle != null) {
            particle.setLifetime(Math.min(particle.getLifetime(), lifetime(packet.event(), style.lifetime(), remaining)));
            particle.scale(packet.event().essential() ? .5f : .75f);
            if (packet.event().essential()) {
                particle.setPos(at.x, at.y, at.z);
                particle.setParticleSpeed(0, 0, 0);
            }
            // Portal motion fits Time, but its native purple would contradict Chronyx's pale clockwork.
            if (style.pattern() == VfxProfile.Pattern.CLOCK && option == ParticleTypes.PORTAL) {
                int color = style.accent();
                particle.setColor(((color >>> 16) & 255) / 255f, ((color >>> 8) & 255) / 255f, (color & 255) / 255f);
            }
        }
        return particle;
    }
}
