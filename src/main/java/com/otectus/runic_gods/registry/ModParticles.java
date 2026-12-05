package com.otectus.runic_gods.registry;

import com.mojang.serialization.Codec;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.particle.DivineGlyphOptions;
import com.otectus.runic_gods.particle.DomainMoteOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModParticles {

    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES =
            DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, RunicGodsMod.MODID);

    public static final RegistryObject<SimpleParticleType> DIVINE_AURA =
            PARTICLE_TYPES.register("divine_aura", () -> new SimpleParticleType(false));

    public static final RegistryObject<SimpleParticleType> DIVINE_RUNE =
            PARTICLE_TYPES.register("divine_rune", () -> new SimpleParticleType(false));

    public static final RegistryObject<SimpleParticleType> DIVINE_BURST =
            PARTICLE_TYPES.register("divine_burst", () -> new SimpleParticleType(false));

    /** Per-god glyph symbol; carries the sprite index and domain tint in its options. */
    public static final RegistryObject<ParticleType<DivineGlyphOptions>> DIVINE_GLYPH =
            PARTICLE_TYPES.register("divine_glyph", () ->
                    new ParticleType<DivineGlyphOptions>(false, DivineGlyphOptions.DESERIALIZER) {
                        @Override
                        public Codec<DivineGlyphOptions> codec() {
                            return DivineGlyphOptions.CODEC;
                        }
                    });

    /** An effect cloud's mote, tinted with the domain's VFX shade carried in its options. */
    public static final RegistryObject<ParticleType<DomainMoteOptions>> DOMAIN_MOTE =
            PARTICLE_TYPES.register("domain_mote", () ->
                    new ParticleType<DomainMoteOptions>(false, DomainMoteOptions.DESERIALIZER) {
                        @Override
                        public Codec<DomainMoteOptions> codec() {
                            return DomainMoteOptions.CODEC;
                        }
                    });
}
