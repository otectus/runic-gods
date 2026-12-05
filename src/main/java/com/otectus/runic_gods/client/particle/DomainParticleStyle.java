package com.otectus.runic_gods.client.particle;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Legacy domain-to-style identifiers retained for source compatibility.
 * New rendering resolves {@code VfxProfile} resources, including a reliable
 * fallback for unknown domains. This enum no longer selects an emitter.
 */
@Deprecated(forRemoval = false)
public enum DomainParticleStyle {
    /** Creation: golden double helix with light flashes. */
    HELIX,
    /** War: swirling embers and trailing smoke. */
    EMBERS,
    /** Order: slow pale orbit and frost mist. */
    ORBIT,
    /** Time: erratic sparks and brief arcs. */
    SPARKS,
    /** Death: sculk souls on a non-repeating spiral. */
    SOULS,
    /** Life: gentle orbit and leaf sparkles. */
    BLOOM,
    /** Chaos: implosion of portal motes. */
    IMPLOSION,
    /** Arcana: floating runes and ascending glyphs. */
    RUNES,
    /** Legacy {@code blood} only: rising crimson drops. */
    CRIMSON;

    /** The style for a domain, or null when nothing is authored for it. */
    @Nullable
    public static DomainParticleStyle forDomain(String domain) {
        if (domain == null) {
            return null;
        }
        return switch (domain.toLowerCase(Locale.ROOT)) {
            case "creation", "holy" -> HELIX;
            case "war", "fire" -> EMBERS;
            case "order", "ice" -> ORBIT;
            case "time", "lightning" -> SPARKS;
            case "death", "eldritch" -> SOULS;
            case "life", "nature" -> BLOOM;
            case "chaos", "ender" -> IMPLOSION;
            case "arcana", "evocation" -> RUNES;
            case "blood" -> CRIMSON;
            default -> null;
        };
    }
}
