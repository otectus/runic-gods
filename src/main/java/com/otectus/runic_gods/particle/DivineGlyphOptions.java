package com.otectus.runic_gods.particle;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.otectus.runic_gods.registry.ModParticles;
import com.otectus.runic_gods.util.DomainColors;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

public record DivineGlyphOptions(int glyph, int color) implements ParticleOptions {

    public static final List<String> GLYPH_ORDER = List.of(
            "aurex", "chronyx", "khelr", "meridian", "mortyss", "nyxara", "umbriel", "viren");

    private static final List<String> GLYPH_DOMAINS = List.of(
            "creation", "time", "war", "order", "death", "arcana", "chaos", "life");

    public static final MapCodec<DivineGlyphOptions> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.INT.fieldOf("glyph").forGetter(DivineGlyphOptions::glyph),
            Codec.INT.fieldOf("color").forGetter(DivineGlyphOptions::color)
    ).apply(instance, DivineGlyphOptions::new));

    public static final StreamCodec<ByteBuf, DivineGlyphOptions> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DivineGlyphOptions::glyph,
            ByteBufCodecs.INT, DivineGlyphOptions::color,
            DivineGlyphOptions::new
    );

    public DivineGlyphOptions {
        glyph = Math.floorMod(glyph, GLYPH_ORDER.size());
    }

    public static DivineGlyphOptions forGod(@Nullable ResourceLocation godId) {
        if (godId == null) {
            return new DivineGlyphOptions(0, 0xFFFFFF);
        }
        String path = godId.getPath().toLowerCase(Locale.ROOT);
        int index = GLYPH_ORDER.indexOf(path);
        if (index < 0) {
            return new DivineGlyphOptions(Math.floorMod(path.hashCode(), GLYPH_ORDER.size()), 0xFFFFFF);
        }
        return new DivineGlyphOptions(index, DomainColors.getVfxShadeRGB(GLYPH_DOMAINS.get(index)));
    }

    @Override
    public ParticleType<?> getType() {
        return ModParticles.DIVINE_GLYPH.get();
    }
}
