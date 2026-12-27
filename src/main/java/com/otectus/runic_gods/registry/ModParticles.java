package com.otectus.runic_gods.registry;

import com.mojang.serialization.MapCodec;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.particle.DivineGlyphOptions;
import com.otectus.runic_gods.particle.DomainMoteOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModParticles {

    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, RunicGodsMod.MODID);

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> DIVINE_AURA =
            PARTICLE_TYPES.register("divine_aura", () -> new SimpleParticleType(false));

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> DIVINE_RUNE =
            PARTICLE_TYPES.register("divine_rune", () -> new SimpleParticleType(false));

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> DIVINE_BURST =
            PARTICLE_TYPES.register("divine_burst", () -> new SimpleParticleType(false));

    public static final DeferredHolder<ParticleType<?>, ParticleType<DivineGlyphOptions>> DIVINE_GLYPH =
            PARTICLE_TYPES.register("divine_glyph", () ->
                    new ParticleType<DivineGlyphOptions>(false) {
                        @Override
                        public MapCodec<DivineGlyphOptions> codec() {
                            return DivineGlyphOptions.CODEC;
                        }

                        @Override
                        public StreamCodec<? super RegistryFriendlyByteBuf, DivineGlyphOptions> streamCodec() {
                            return DivineGlyphOptions.STREAM_CODEC;
                        }
                    });

    public static final DeferredHolder<ParticleType<?>, ParticleType<DomainMoteOptions>> DOMAIN_MOTE =
            PARTICLE_TYPES.register("domain_mote", () ->
                    new ParticleType<DomainMoteOptions>(false) {
                        @Override
                        public MapCodec<DomainMoteOptions> codec() {
                            return DomainMoteOptions.CODEC;
                        }

                        @Override
                        public StreamCodec<? super RegistryFriendlyByteBuf, DomainMoteOptions> streamCodec() {
                            return DomainMoteOptions.STREAM_CODEC;
                        }
                    });
}
