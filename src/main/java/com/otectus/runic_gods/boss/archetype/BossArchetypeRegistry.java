package com.otectus.runic_gods.boss.archetype;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Registry of combat archetypes, keyed by the {@code combat_archetype} field of
 * a boss definition. Populated by {@link BossArchetypes#registerBuiltins()}.
 */
public final class BossArchetypeRegistry {

    private static final Map<ResourceLocation, BossArchetype> ARCHETYPES = new HashMap<>();

    private BossArchetypeRegistry() {
    }

    public static void register(ResourceLocation id, BossArchetype archetype) {
        ARCHETYPES.put(id, archetype);
    }

    /** Returns the archetype for {@code id}, falling back to {@code runic_gods:melee}. */
    public static BossArchetype get(ResourceLocation id) {
        BossArchetype archetype = ARCHETYPES.get(id);
        if (archetype != null) return archetype;

        RunicGodsMod.LOGGER.warn("Unknown combat archetype '{}', falling back to '{}'",
                id, GodDefinition.BossDefinition.DEFAULT_ARCHETYPE);
        BossArchetype fallback = ARCHETYPES.get(GodDefinition.BossDefinition.DEFAULT_ARCHETYPE);
        if (fallback == null) {
            throw new IllegalStateException("Default combat archetype is not registered");
        }
        return fallback;
    }

    public static Set<ResourceLocation> ids() {
        return Collections.unmodifiableSet(ARCHETYPES.keySet());
    }
}
