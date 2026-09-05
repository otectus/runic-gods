package com.otectus.runic_gods.particle;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Server-side helper for spawning a god's glyph particles at a telegraph position. */
public final class DivineGlyphs {

    private DivineGlyphs() {
    }

    /**
     * Sends {@code count} glyph particles for {@code godId} to every player tracking
     * {@code pos}, scattered over {@code spread} blocks on each axis.
     */
    public static void spawn(ServerLevel level, Vec3 pos, @Nullable ResourceLocation godId,
                             int count, double spread) {
        level.sendParticles(DivineGlyphOptions.forGod(godId),
                pos.x, pos.y, pos.z, count, spread, spread, spread, 0.0);
    }

    /**
     * Sends an explicit glyph, for the rules that name a sprite of their own
     * rather than the god's - Nyxara's schools and Umbriel's components.
     */
    public static void spawn(ServerLevel level, Vec3 pos, DivineGlyphOptions glyph,
                             int count, double spread) {
        level.sendParticles(glyph, pos.x, pos.y, pos.z, count, spread, spread, spread, 0.0);
    }
}
