package com.otectus.runic_gods.particle;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Server-side helper for spawning a god's glyph particles at a telegraph position.
 *
 * Glyphs carry counterplay - the order of Umbriel's and Nyxara's sequences, where
 * Nyxara's rift will open - so they are sent past Minecraft's particle limiter
 * (as vanilla does for "long distance" particles) to players within
 * {@link #RANGE} blocks, and no cosmetic setting on the client removes them.
 */
public final class DivineGlyphs {

    /** How far a glyph tell reaches, matching the range of essential danger outlines. */
    public static final double RANGE = 96;

    private DivineGlyphs() {
    }

    /**
     * Sends {@code count} glyph particles for {@code godId} to every player within
     * {@link #RANGE} of {@code pos}, scattered over {@code spread} blocks on each axis.
     */
    public static void spawn(ServerLevel level, Vec3 pos, @Nullable ResourceLocation godId,
                             int count, double spread) {
        spawn(level, pos, DivineGlyphOptions.forGod(godId), count, spread);
    }

    /**
     * Sends an explicit glyph, for the rules that name a sprite of their own
     * rather than the god's - Nyxara's schools and Umbriel's components.
     */
    public static void spawn(ServerLevel level, Vec3 pos, DivineGlyphOptions glyph,
                             int count, double spread) {
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(pos) <= RANGE * RANGE) {
                level.sendParticles(player, glyph, true, pos.x, pos.y, pos.z, count, spread, spread, spread, 0.0);
            }
        }
    }
}
