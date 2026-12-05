package com.otectus.runic_gods.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * A softly glowing, slowly rising mote: an effect cloud's drift. Its sprite is a
 * neutral mask, tinted with the colour it is given - the domain's VFX shade for
 * a cloud's {@code domain_mote}, the old arcane violet for the legacy aura type.
 */
@OnlyIn(Dist.CLIENT)
public class DivineAuraParticle extends TextureSheetParticle {

    /** What the legacy aura sprite was drawn in before it became a neutral mask. */
    private static final int LEGACY_COLOR = 0x9933E5;

    protected DivineAuraParticle(ClientLevel level, double x, double y, double z,
                                  double xSpeed, double ySpeed, double zSpeed, int color) {
        super(level, x, y, z, xSpeed, ySpeed, zSpeed);
        this.rCol = ((color >> 16) & 0xFF) / 255f;
        this.gCol = ((color >> 8) & 0xFF) / 255f;
        this.bCol = (color & 0xFF) / 255f;
        this.lifetime = 20 + this.random.nextInt(20);
        this.gravity = -0.01F;
        this.quadSize = 0.08F + this.random.nextFloat() * 0.04F;
        this.xd = xSpeed + (this.random.nextDouble() - 0.5) * 0.02;
        this.yd = ySpeed + 0.01 + this.random.nextDouble() * 0.02;
        this.zd = zSpeed + (this.random.nextDouble() - 0.5) * 0.02;
        this.alpha = 0.8F;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public void tick() {
        super.tick();
        // Fade out over lifetime
        this.alpha = Math.max(0, 1.0F - ((float) this.age / this.lifetime));
        // Slowly shrink
        this.quadSize *= 0.98F;
    }

    @OnlyIn(Dist.CLIENT)
    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level,
                                        double x, double y, double z,
                                        double xSpeed, double ySpeed, double zSpeed) {
            // Effect-cloud motes are hazard decoration: the persistent-effects switch removes them (the hazard's
            // outline stays), and they share one owner's slice of the cosmetic budget, thinned by tier.
            if (!com.otectus.runic_gods.config.RunicGodsConfig.CLIENT.persistentArenaEffectsEnabled.get()
                    || !com.otectus.runic_gods.client.ParticleBudget.admit(level.getGameTime(),
                    com.otectus.runic_gods.client.ParticleBudget.LEGACY_OWNER)) return null;
            DivineAuraParticle particle = new DivineAuraParticle(level, x, y, z, xSpeed, ySpeed, zSpeed, LEGACY_COLOR);
            particle.pickSprite(this.sprites);
            return particle;
        }
    }

    /** An effect cloud's mote in its domain's VFX shade; the same switches and budget as the legacy aura. */
    @OnlyIn(Dist.CLIENT)
    public static class MoteProvider implements ParticleProvider<com.otectus.runic_gods.particle.DomainMoteOptions> {
        private final SpriteSet sprites;

        public MoteProvider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(com.otectus.runic_gods.particle.DomainMoteOptions options, ClientLevel level,
                                        double x, double y, double z,
                                        double xSpeed, double ySpeed, double zSpeed) {
            if (!com.otectus.runic_gods.config.RunicGodsConfig.CLIENT.persistentArenaEffectsEnabled.get()
                    || !com.otectus.runic_gods.client.ParticleBudget.admit(level.getGameTime(),
                    com.otectus.runic_gods.client.ParticleBudget.LEGACY_OWNER)) return null;
            DivineAuraParticle particle = new DivineAuraParticle(level, x, y, z, xSpeed, ySpeed, zSpeed, options.color());
            particle.pickSprite(this.sprites);
            return particle;
        }
    }
}
