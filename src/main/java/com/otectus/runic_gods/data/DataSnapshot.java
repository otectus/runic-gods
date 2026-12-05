package com.otectus.runic_gods.data;

import com.otectus.runic_gods.offering.OfferingValidator;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

/**
 * Every datapack-sourced dataset the mod owns, as one immutable value.
 *
 * Forge gives no ordering guarantee between independent reload listeners, so
 * five separate AtomicReferences meant a tick could observe new gods against old
 * effects. One snapshot swapped once removes that window entirely.
 *
 * The raw definitions travel with their compiled forms: the typed blessing
 * snapshots, rituals and worship numbers of each god, and the compiled offering
 * validators. A reader therefore never pairs a new god with an old validator or
 * an old effect list.
 *
 * {@code generation} increments on every committed swap. Downstream caches key
 * their invalidation on it rather than trying to observe the reload itself.
 */
public record DataSnapshot(
        long generation,
        Map<ResourceLocation, GodDefinition> gods,
        Map<ResourceLocation, OfferingValidatorDefinition> offeringValidators,
        Map<ResourceLocation, MonumentDefinition> monuments,
        Map<ResourceLocation, EffectDefinition> effects,
        Map<ResourceLocation, CompiledGod> compiled,
        Map<ResourceLocation, OfferingValidator> compiledValidators
) {
    public static final DataSnapshot EMPTY =
            new DataSnapshot(0L, Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of());

    public DataSnapshot {
        gods = Map.copyOf(gods);
        offeringValidators = Map.copyOf(offeringValidators);
        monuments = Map.copyOf(monuments);
        effects = Map.copyOf(effects);
        compiled = Map.copyOf(compiled);
        compiledValidators = Map.copyOf(compiledValidators);
    }

    /** A snapshot of raw definitions only, as tests and the command hook build them. */
    public DataSnapshot(long generation,
                        Map<ResourceLocation, GodDefinition> gods,
                        Map<ResourceLocation, OfferingValidatorDefinition> offeringValidators,
                        Map<ResourceLocation, MonumentDefinition> monuments,
                        Map<ResourceLocation, EffectDefinition> effects) {
        this(generation, gods, offeringValidators, monuments, effects, Map.of(), Map.of());
    }

    /** The display-safe view of this snapshot, derived once per generation. */
    public DisplaySnapshot display() {
        return DisplaySnapshot.derive(this);
    }

    /** Same datasets, next generation — used when committing a reload. */
    public DataSnapshot withGeneration(long next) {
        return new DataSnapshot(next, gods, offeringValidators, monuments, effects, compiled, compiledValidators);
    }
}
