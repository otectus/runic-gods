package com.otectus.runic_gods.client.vfx;

import com.otectus.runic_gods.TestBootstrap;
import com.otectus.runic_gods.vfx.VfxChoreography;
import com.otectus.runic_gods.vfx.VfxEvent;
import com.otectus.runic_gods.vfx.VfxProfile;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SculkChargeParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class VanillaVfxAccentsTest {
    @BeforeAll static void bootstrap() { TestBootstrap.ensure(); }

    @Test void accentsStayWithinTheGrantedShareAndNeverRaiseTransitionTotals() {
        for (VfxEvent event : VfxEvent.values()) for (int count = 0; count <= 64; count++) {
            int total = 0;
            for (int age = 0; age < 80; age++) {
                int emission = VfxChoreography.emission(event, age, count);
                int vanilla = VanillaVfxAccents.count(event, age, emission);
                assertTrue(vanilla >= 0 && vanilla <= emission / 3 && vanilla <= 6);
                if (event.essential()) assertTrue(vanilla <= 2);
                total += vanilla;
                // Even a one-slot partial grant is reserved for the custom silhouette.
                assertEquals(0, VanillaVfxAccents.count(event, age, 1));
            }
            if (VfxChoreography.staged(event)) assertTrue(total <= count / 3);
        }
    }

    @Test void noAmbientOrPersistentHazardAccentsAndNoLateContactBursts() {
        for (VfxEvent event : new VfxEvent[]{VfxEvent.IDLE, VfxEvent.HAZARD, VfxEvent.MONUMENT, VfxEvent.PRAYER})
            for (int age = 0; age < 80; age++) assertEquals(0, VanillaVfxAccents.count(event, age, 64));
        assertEquals(2, VanillaVfxAccents.count(VfxEvent.TELEGRAPH, 16, 64));
        assertEquals(0, VanillaVfxAccents.count(VfxEvent.TELEGRAPH, 8, 64));
        assertEquals(0, VanillaVfxAccents.count(VfxEvent.IMPACT, 8, 64));
    }

    @Test void everyAccentIsRegisteredVanillaAndNoEmitterCanSpawnUnbudgetedChildren() {
        var used = new HashSet<String>();
        for (VfxProfile.Pattern pattern : VfxProfile.Pattern.values()) for (VfxEvent event : VfxEvent.values()) {
            for (String suffix : new String[]{"", "/frost", "/hex", "/displace", "/spark", "/tempest"}) {
                for (int age : new int[]{0, 8, 16}) for (int i = 0; i < 6; i++) {
                    var option = VanillaVfxAccents.option(pattern, "weapon/entropy_blade" + suffix, event, i, age, 1234);
                    var id = BuiltInRegistries.PARTICLE_TYPE.getKey(option.getType());
                    assertNotNull(id);
                    assertEquals("minecraft", id.getNamespace());
                    assertTrue(BuiltInRegistries.PARTICLE_TYPE.containsKey(id));
                    used.add(id.getPath());
                    assertNotSame(ParticleTypes.LAVA, option.getType(), "Lava spawns smoke outside our budget");
                    assertNotSame(ParticleTypes.EXPLOSION_EMITTER, option.getType());
                    assertNotSame(ParticleTypes.FIREWORK, option.getType());
                }
            }
        }
        assertTrue(used.containsAll(java.util.Set.of("flame", "ash", "end_rod", "portal", "crit", "electric_spark",
                "enchant", "glow", "soul", "soul_fire_flame", "sculk_soul", "witch", "dragon_breath",
                "sculk_charge", "snowflake", "spore_blossom_air", "falling_spore_blossom", "composter")));
    }

    @Test void entropyOutcomesKeepTheirSpecificTextureAndChargeRollIsBounded() {
        var pattern = VfxProfile.Pattern.FRACTURE;
        for (int i = 0; i < 6; i++) {
            assertSame(ParticleTypes.SNOWFLAKE, VanillaVfxAccents.option(pattern, "weapon/entropy_blade/frost", VfxEvent.WEAPON, i, 0, 0));
            assertSame(ParticleTypes.PORTAL, VanillaVfxAccents.option(pattern, "weapon/entropy_blade/displace", VfxEvent.WEAPON, i, 0, 0));
            assertSame(ParticleTypes.WITCH, VanillaVfxAccents.option(pattern, "weapon/entropy_blade/hex", VfxEvent.WEAPON, i, 0, 0));
            assertSame(ParticleTypes.ELECTRIC_SPARK, VanillaVfxAccents.option(pattern, "weapon/entropy_blade/spark", VfxEvent.WEAPON, i, 0, 0));
        }
        for (long seed : new long[]{Long.MIN_VALUE, -1, 0, 1, Long.MAX_VALUE}) {
            var charge = (SculkChargeParticleOptions) VanillaVfxAccents.option(pattern, "weapon", VfxEvent.PHASE, 1, 0, seed);
            assertTrue(Float.isFinite(charge.roll()) && Math.abs(charge.roll()) <= Math.PI + .00001);
        }
    }

    @Test void vanillaLifetimesCannotOutliveTheSemanticEffect() {
        for (VfxEvent event : VfxEvent.values()) for (int remaining = 1; remaining <= 100; remaining++) {
            int lifetime = VanillaVfxAccents.lifetime(event, 40, remaining);
            assertTrue(lifetime > 0 && lifetime <= remaining && lifetime <= 24);
            if (event.essential()) assertTrue(lifetime <= 8);
        }
    }
}
