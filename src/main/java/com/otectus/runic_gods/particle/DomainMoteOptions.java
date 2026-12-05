package com.otectus.runic_gods.particle;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.otectus.runic_gods.registry.ModParticles;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.FriendlyByteBuf;

/**
 * A soft mote in one colour: what an avatar's effect cloud drifts with. Vanilla
 * hands a cloud's colour only to its own potion swirl, so the colour rides in
 * the particle's options instead - the domain's VFX shade, tinting the neutral
 * mote sprite.
 */
public record DomainMoteOptions(int color) implements ParticleOptions {

    public static final Codec<DomainMoteOptions> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("color").forGetter(DomainMoteOptions::color)
    ).apply(instance, DomainMoteOptions::new));

    public static final Deserializer<DomainMoteOptions> DESERIALIZER = new Deserializer<>() {
        @Override
        public DomainMoteOptions fromCommand(ParticleType<DomainMoteOptions> type, StringReader reader)
                throws CommandSyntaxException {
            reader.expect(' ');
            return new DomainMoteOptions(reader.readInt());
        }

        @Override
        public DomainMoteOptions fromNetwork(ParticleType<DomainMoteOptions> type, FriendlyByteBuf buf) {
            return new DomainMoteOptions(buf.readInt());
        }
    };

    public DomainMoteOptions {
        color &= 0xFFFFFF;
    }

    @Override
    public ParticleType<?> getType() {
        return ModParticles.DOMAIN_MOTE.get();
    }

    @Override
    public void writeToNetwork(FriendlyByteBuf buf) {
        buf.writeInt(color);
    }

    @Override
    public String writeToString() {
        return net.minecraftforge.registries.ForgeRegistries.PARTICLE_TYPES.getKey(getType()) + " " + color;
    }
}
