package com.otectus.runic_gods.util;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.joml.Vector3f;

import java.util.Map;

/**
 * Centralized domain-to-color and domain-to-particle mappings for the Runecraft pantheon.
 * Used by SpellcastingGoal, BossSpawnAnimationHandler, GodBossEntity, and render layers.
 */
public final class DomainColors {

    private DomainColors() {}

    // Runecraft pantheon divine domain colors
    private static final Vector3f COLOR_CREATION = new Vector3f(1.0f, 0.8f, 0.2f);   // Aurex: Gold/Amber
    private static final Vector3f COLOR_ARCANA   = new Vector3f(0.6f, 0.2f, 0.9f);   // Nyxara: Purple/Violet
    private static final Vector3f COLOR_WAR      = new Vector3f(0.8f, 0.15f, 0.1f);  // Khelr: Crimson/Iron
    private static final Vector3f COLOR_LIFE     = new Vector3f(0.2f, 0.8f, 0.3f);   // Viren: Emerald/Forest
    private static final Vector3f COLOR_DEATH    = new Vector3f(0.1f, 0.5f, 0.5f);   // Mortyss: Teal/Void-black
    private static final Vector3f COLOR_TIME     = new Vector3f(0.3f, 0.8f, 0.9f);   // Chronyx: Cyan/Silver
    private static final Vector3f COLOR_ORDER    = new Vector3f(0.85f, 0.9f, 1.0f);  // Meridian: White/Blue
    private static final Vector3f COLOR_CHAOS    = new Vector3f(0.9f, 0.3f, 0.9f);   // Umbriel: Shifting/Magenta
    private static final Vector3f COLOR_DEFAULT  = new Vector3f(0.8f, 0.6f, 1.0f);

    // Legacy mappings kept for backward compat with old datapacks
    private static final Map<String, Vector3f> COLOR_MAP = Map.ofEntries(
            Map.entry("creation", COLOR_CREATION),
            Map.entry("arcana", COLOR_ARCANA),
            Map.entry("war", COLOR_WAR),
            Map.entry("life", COLOR_LIFE),
            Map.entry("death", COLOR_DEATH),
            Map.entry("time", COLOR_TIME),
            Map.entry("order", COLOR_ORDER),
            Map.entry("chaos", COLOR_CHAOS),
            // Legacy domain names (old Spells 'n Gods magic schools)
            Map.entry("holy", COLOR_CREATION),
            Map.entry("fire", COLOR_WAR),
            Map.entry("ice", COLOR_TIME),
            Map.entry("lightning", COLOR_TIME),
            Map.entry("blood", COLOR_DEATH),
            Map.entry("nature", COLOR_LIFE),
            Map.entry("ender", COLOR_ARCANA),
            Map.entry("eldritch", COLOR_ARCANA),
            Map.entry("evocation", COLOR_ORDER)
    );

    /**
     * Returns the RGB color for a given divine domain as a Vector3f (0.0-1.0 per channel).
     * The returned vector is shared — callers must NOT mutate it.
     */
    public static Vector3f getDomainColor(String domain) {
        return COLOR_MAP.getOrDefault(domain.toLowerCase(), COLOR_DEFAULT);
    }

    /**
     * Returns the ARGB packed color for a given domain (alpha = 0xFF).
     */
    public static int getDomainColorARGB(String domain) {
        Vector3f c = getDomainColor(domain);
        int r = (int) (c.x * 255);
        int g = (int) (c.y * 255);
        int b = (int) (c.z * 255);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /**
     * Returns the domain-themed ambient particle type.
     */
    public static ParticleOptions getDomainParticle(String domain) {
        return switch (domain.toLowerCase()) {
            case "creation"  -> ParticleTypes.END_ROD;          // Aurex: golden sparks
            case "arcana"    -> ParticleTypes.ENCHANT;          // Nyxara: enchant glyphs
            case "war"       -> ParticleTypes.DAMAGE_INDICATOR; // Khelr: combat flash
            case "life"      -> ParticleTypes.SPORE_BLOSSOM_AIR;// Viren: nature spores
            case "death"     -> ParticleTypes.SCULK_SOUL;       // Mortyss: soul wisps
            case "time"      -> ParticleTypes.ELECTRIC_SPARK;   // Chronyx: temporal sparks
            case "order"     -> ParticleTypes.END_ROD;          // Meridian: beacon pillars
            case "chaos"     -> ParticleTypes.REVERSE_PORTAL;   // Umbriel: unstable sparks
            // Legacy fallbacks
            case "holy"      -> ParticleTypes.END_ROD;
            case "fire"      -> ParticleTypes.FLAME;
            case "ice"       -> ParticleTypes.SNOWFLAKE;
            case "lightning"  -> ParticleTypes.ELECTRIC_SPARK;
            case "blood"     -> ParticleTypes.DAMAGE_INDICATOR;
            case "nature"    -> ParticleTypes.SPORE_BLOSSOM_AIR;
            case "ender"     -> ParticleTypes.REVERSE_PORTAL;
            case "eldritch"  -> ParticleTypes.SCULK_SOUL;
            case "evocation" -> ParticleTypes.WITCH;
            default          -> ParticleTypes.ENCHANT;
        };
    }
}
