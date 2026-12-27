package com.otectus.runic_gods.particle;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.otectus.runic_gods.registry.ModParticles;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record DomainMoteOptions(int color) implements ParticleOptions {

    public static final MapCodec<DomainMoteOptions> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.INT.fieldOf("color").forGetter(DomainMoteOptions::color)
    ).apply(instance, DomainMoteOptions::new));

    public static final StreamCodec<ByteBuf, DomainMoteOptions> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, DomainMoteOptions::color,
            DomainMoteOptions::new
    );

    public DomainMoteOptions {
        color &= 0xFFFFFF;
    }

    @Override
    public ParticleType<?> getType() {
        return ModParticles.DOMAIN_MOTE.get();
    }
}
