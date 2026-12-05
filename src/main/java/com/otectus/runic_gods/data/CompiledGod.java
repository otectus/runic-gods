package com.otectus.runic_gods.data;

import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.effect.BlessingCompiler;
import com.otectus.runic_gods.monument.RitualDeclaration;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

/**
 * Everything about one god that gameplay reads every tick, compiled once per
 * reload from its {@link GodDefinition}: the blessing snapshot of every tier,
 * the declared rituals, the resolved offering validator, the worship
 * numbers each profile needs, and its devotion objectives, vow and feat.
 */
public record CompiledGod(
        ResourceLocation id,
        BlessingCompiler.CompiledBlessings blessings,
        Map<DivineTier, RitualDeclaration> rituals,
        @Nullable ResourceLocation offeringValidator,
        float prayerFavor,
        long classicGraceMs,
        long adventurerGraceTicks,
        com.otectus.runic_gods.devotion.DevotionDefinition devotion
) {
    public CompiledGod {
        Map<DivineTier, RitualDeclaration> copy = new EnumMap<>(DivineTier.class);
        copy.putAll(rituals);
        rituals = java.util.Collections.unmodifiableMap(copy);
        if (devotion == null) {
            devotion = com.otectus.runic_gods.devotion.DevotionDefinition.NONE;
        }
    }

    /** A god compiled without devotion content. */
    public CompiledGod(ResourceLocation id, BlessingCompiler.CompiledBlessings blessings,
                       Map<DivineTier, RitualDeclaration> rituals, @Nullable ResourceLocation offeringValidator,
                       float prayerFavor, long classicGraceMs, long adventurerGraceTicks) {
        this(id, blessings, rituals, offeringValidator, prayerFavor, classicGraceMs, adventurerGraceTicks, null);
    }

    /** Default Adventurer offering grace: eight hours of online play. */
    public static final long DEFAULT_ADVENTURER_GRACE_TICKS = 8L * 3600L * 20L;
}
