package com.otectus.runic_gods.util;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.joml.Vector3f;

import java.util.Locale;
import java.util.Map;

/**
 * Centralized domain-to-color and domain-to-particle mappings for the Runecraft pantheon.
 * Used by SpellcastingGoal, BossSpawnAnimationHandler, GodBossEntity, and render layers.
 *
 * Two palettes, each for its own path. The identity colours ({@link #getDomainColor})
 * are saturated and mark a patron on the HUD, the favor and prayer bars, bound items,
 * monuments and model tints. The VFX shades ({@link #getVfxShadeRGB}) are the softer
 * colours of the semantic VFX profiles ({@code assets/runic_gods/vfx/domains/*.json}),
 * for anything drawn into the world beside those effects - glyph tells and effect-cloud
 * motes - so a god's world-space language reads as one. Legacy domain names resolve
 * through one alias table, shared with the VFX profile resolver.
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

    /**
     * Legacy domain names (the old Spells 'n Gods magic schools) and the domain each now means.
     * The VFX profile resolver uses this same table, so a legacy god's colours and effects agree.
     */
    public static final Map<String, String> ALIASES = Map.of(
            "holy", "creation", "fire", "war", "ice", "order", "lightning", "time", "eldritch", "death",
            "nature", "life", "ender", "chaos", "evocation", "arcana", "blood", "death");

    private static final Map<String, Vector3f> COLOR_MAP = Map.of(
            "creation", COLOR_CREATION,
            "arcana", COLOR_ARCANA,
            "war", COLOR_WAR,
            "life", COLOR_LIFE,
            "death", COLOR_DEATH,
            "time", COLOR_TIME,
            "order", COLOR_ORDER,
            "chaos", COLOR_CHAOS);

    /** The base colour of each domain's VFX profile; kept equal to those files by a unit test. */
    private static final Map<String, Integer> VFX_SHADES = Map.of(
            "creation", 0xE8B44E,
            "arcana", 0xAA8ADC,
            "war", 0xDA7548,
            "life", 0x78B56B,
            "death", 0x75ACB7,
            "time", 0x65C7D5,
            "order", 0x8BAFDC,
            "chaos", 0xB481CB);
    /** The default VFX profile's colour, for domains with no profile of their own. */
    public static final int VFX_SHADE_DEFAULT = 0xB7B8E5;

    /** The domain a name means: a legacy name's modern domain, otherwise the name itself, lower-cased. */
    public static String canonical(String domain) {
        String normalized = domain == null ? "" : domain.toLowerCase(Locale.ROOT);
        return ALIASES.getOrDefault(normalized, normalized);
    }

    /**
     * Returns the RGB color for a given divine domain as a Vector3f (0.0-1.0 per channel).
     * The returned vector is shared — callers must NOT mutate it.
     */
    public static Vector3f getDomainColor(String domain) {
        return COLOR_MAP.getOrDefault(canonical(domain), COLOR_DEFAULT);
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

    /** The domain's VFX shade as 0xRRGGBB: what world-space glyphs and motes are tinted with. */
    public static int getVfxShadeRGB(String domain) {
        return VFX_SHADES.getOrDefault(canonical(domain), VFX_SHADE_DEFAULT);
    }

    /**
     * Returns the domain-themed ambient particle type.
     */
    public static ParticleOptions getDomainParticle(String domain) {
        return switch (domain.toLowerCase(Locale.ROOT)) {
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
