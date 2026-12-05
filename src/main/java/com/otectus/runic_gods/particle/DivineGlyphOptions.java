package com.otectus.runic_gods.particle;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.otectus.runic_gods.registry.ModParticles;
import com.otectus.runic_gods.util.DomainColors;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * Particle payload for a god's glyph: which of the eight glyph sprites to draw and
 * the colour to tint its neutral mask with - the domain's VFX shade, so the tell
 * matches the god's other world-space effects. Built-in gods map to a fixed sprite
 * index so a telegraph always shows the same symbol; custom gods get a hashed
 * sprite and white.
 */
public record DivineGlyphOptions(int glyph, int color) implements ParticleOptions {

    /** Sprite order in assets/runic_gods/particles/divine_glyph.json. */
    public static final List<String> GLYPH_ORDER = List.of(
            "aurex", "chronyx", "khelr", "meridian", "mortyss", "nyxara", "umbriel", "viren");

    /** Domain per built-in god, parallel to {@link #GLYPH_ORDER}. */
    private static final List<String> GLYPH_DOMAINS = List.of(
            "creation", "time", "war", "order", "death", "arcana", "chaos", "life");

    public static final Codec<DivineGlyphOptions> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("glyph").forGetter(DivineGlyphOptions::glyph),
            Codec.INT.fieldOf("color").forGetter(DivineGlyphOptions::color)
    ).apply(instance, DivineGlyphOptions::new));

    public static final Deserializer<DivineGlyphOptions> DESERIALIZER = new Deserializer<>() {
        @Override
        public DivineGlyphOptions fromCommand(ParticleType<DivineGlyphOptions> type, StringReader reader)
                throws CommandSyntaxException {
            reader.expect(' ');
            int glyph = reader.readInt();
            reader.expect(' ');
            int color = reader.readInt();
            return new DivineGlyphOptions(glyph, color);
        }

        @Override
        public DivineGlyphOptions fromNetwork(ParticleType<DivineGlyphOptions> type, FriendlyByteBuf buf) {
            return new DivineGlyphOptions(buf.readVarInt(), buf.readInt());
        }
    };

    /** Clamps the sprite index so a bad payload can never index off the sheet. */
    public DivineGlyphOptions {
        glyph = Math.floorMod(glyph, GLYPH_ORDER.size());
    }

    /** Glyph sprite + domain color for a god, or a hashed sprite and white for unknown gods. */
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

    @Override
    public void writeToNetwork(FriendlyByteBuf buf) {
        buf.writeVarInt(glyph);
        buf.writeInt(color);
    }

    @Override
    public String writeToString() {
        return net.minecraftforge.registries.ForgeRegistries.PARTICLE_TYPES.getKey(getType())
                + " " + glyph + " " + color;
    }
}
