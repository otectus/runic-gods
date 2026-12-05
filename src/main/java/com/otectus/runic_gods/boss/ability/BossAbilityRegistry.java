package com.otectus.runic_gods.boss.ability;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Registry of ability profiles, keyed by the {@code ability_profile} field of a
 * boss definition (by convention {@code runic_gods:<divine_domain>}).
 */
public final class BossAbilityRegistry {

    private static final Map<ResourceLocation, BossAbilityProfile> PROFILES = new HashMap<>();

    private BossAbilityRegistry() {
    }

    public static void register(BossAbilityProfile profile) {
        PROFILES.put(profile.id(), profile);
    }

    /** Returns the profile for {@code id}, falling back to {@code runic_gods:default}. */
    public static BossAbilityProfile get(ResourceLocation id) {
        BossAbilityProfile profile = PROFILES.get(id);
        if (profile != null) return profile;

        RunicGodsMod.LOGGER.warn("Unknown ability profile '{}', falling back to '{}'",
                id, GodDefinition.BossDefinition.DEFAULT_ABILITY_PROFILE);
        BossAbilityProfile fallback = PROFILES.get(GodDefinition.BossDefinition.DEFAULT_ABILITY_PROFILE);
        if (fallback == null) {
            throw new IllegalStateException("Default ability profile is not registered");
        }
        return fallback;
    }

    /** Finds a single action by id across every registered profile. */
    @Nullable
    public static BossAction findAction(ResourceLocation actionId) {
        for (BossAbilityProfile profile : PROFILES.values()) {
            for (BossAction action : profile.actions()) {
                if (action.id().equals(actionId)) {
                    return action;
                }
            }
        }
        return null;
    }

    public static Set<ResourceLocation> ids() {
        return Collections.unmodifiableSet(PROFILES.keySet());
    }
}
