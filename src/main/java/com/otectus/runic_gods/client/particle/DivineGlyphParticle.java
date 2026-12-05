package com.otectus.runic_gods.client.particle;

import com.otectus.runic_gods.particle.DivineGlyphOptions;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * A god's glyph symbol, drifting slowly upward and fading out. The sprite is picked
 * from the eight glyph textures by index rather than at random, so a telegraph always
 * shows the symbol of the god that cast it.
 */
@OnlyIn(Dist.CLIENT)
public class DivineGlyphParticle extends TextureSheetParticle {

    protected DivineGlyphParticle(ClientLevel level, double x, double y, double z,
                                   DivineGlyphOptions options, SpriteSet sprites) {
        super(level, x, y, z, 0.0, 0.0, 0.0);
        this.lifetime = 30;
        this.gravity = 0.0F;
        this.quadSize = 0.2F;
        this.xd = 0.0;
        this.yd = 0.012;
        this.zd = 0.0;
        this.alpha = 1.0F;
        // get(i, max) resolves to sprites.get(i * (size - 1) / max), so max = last index
        // maps each glyph index onto its own sprite.
        this.setSprite(sprites.get(options.glyph(), DivineGlyphOptions.GLYPH_ORDER.size() - 1));
        int color = options.color();
        this.rCol = ((color >> 16) & 0xFF) / 255.0F;
        this.gCol = ((color >> 8) & 0xFF) / 255.0F;
        this.bCol = (color & 0xFF) / 255.0F;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public void tick() {
        super.tick();
        // Fade out over the back half of the lifetime
        float progress = (float) this.age / this.lifetime;
        this.alpha = 1.0F - progress * progress;
    }

    @OnlyIn(Dist.CLIENT)
    public static class Provider implements ParticleProvider<DivineGlyphOptions> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(DivineGlyphOptions options, ClientLevel level,
                                        double x, double y, double z,
                                        double xSpeed, double ySpeed, double zSpeed) {
            // Glyphs are tells - Umbriel's and Nyxara's sequences, the rift's landing mark - never decoration,
            // so no cosmetic setting removes them; the server sends them past Minecraft's particle limiter too.
            return new DivineGlyphParticle(level, x, y, z, options, this.sprites);
        }
    }
}
