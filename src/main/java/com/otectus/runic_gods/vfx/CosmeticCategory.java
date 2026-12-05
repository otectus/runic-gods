package com.otectus.runic_gods.vfx;

/**
 * Which local switch a decorative particle burst answers to, besides the
 * particle tier and the shared budget every cosmetic emitter draws on.
 */
public enum CosmeticCategory {
    /** A ritual's completion burst and its growth sparkles: the worship-effects switch. */
    RITUAL,
    /** The boundary of a ritual aura: the persistent-effects switch. Its area stays marked without particles. */
    AURA,
    /** An avatar leaving its arena: the particle tier and budget only. */
    DEPARTURE
}
