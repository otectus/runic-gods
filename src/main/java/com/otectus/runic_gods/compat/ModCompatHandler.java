package com.otectus.runic_gods.compat;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.config.RunicGodsConfig;
import net.minecraftforge.fml.ModList;

/**
 * Handles optional mod compatibility integrations.
 * Checks if mods are loaded before attempting to use their APIs.
 */
public class ModCompatHandler {

    // Core integrations
    public static final boolean JADE_LOADED = ModList.get().isLoaded("jade");
    public static final boolean CURIOS_LOADED = ModList.get().isLoaded("curios");
    public static final boolean JEI_LOADED = ModList.get().isLoaded("jei");
    public static final boolean ORIGINS_LOADED = ModList.get().isLoaded("origins");
    public static final boolean KUBEJS_LOADED = ModList.get().isLoaded("kubejs");
    public static final boolean FTB_QUESTS_LOADED = ModList.get().isLoaded("ftbquests");

    // Combat / weapons
    public static final boolean IRONS_SPELLS_LOADED = ModList.get().isLoaded("irons_spellbooks");
    public static final boolean SIMPLY_SWORDS_LOADED = ModList.get().isLoaded("simplyswords");
    public static final boolean BETTER_COMBAT_LOADED = ModList.get().isLoaded("bettercombat");
    public static final boolean EPIC_FIGHT_LOADED = ModList.get().isLoaded("epicfight");

    // Runecraft god-specific integrations
    public static final boolean ARS_NOUVEAU_LOADED = ModList.get().isLoaded("ars_nouveau");
    public static final boolean APOTHEOSIS_LOADED = ModList.get().isLoaded("apotheosis");
    public static final boolean CREATE_LOADED = ModList.get().isLoaded("create");
    public static final boolean TINKERS_LOADED = ModList.get().isLoaded("tconstruct");
    public static final boolean FARMERS_DELIGHT_LOADED = ModList.get().isLoaded("farmersdelight");
    public static final boolean BOTANIA_LOADED = ModList.get().isLoaded("botania");
    public static final boolean GRAVESTONE_LOADED = ModList.get().isLoaded("gravestone");
    public static final boolean CORPSE_LOADED = ModList.get().isLoaded("corpse");
    public static final boolean MINECOLONIES_LOADED = ModList.get().isLoaded("minecolonies");
    public static final boolean GUARD_VILLAGERS_LOADED = ModList.get().isLoaded("guardvillagers");
    public static final boolean LOOTR_LOADED = ModList.get().isLoaded("lootr");
    public static final boolean PLAYER_EX_LOADED = ModList.get().isLoaded("playerex");
    public static final boolean PATCHOULI_LOADED = ModList.get().isLoaded("patchouli");

    /**
     * Evaluates every integration into the {@link IntegrationRegistry}. The
     * flags above are presence only; what an integration actually does is the
     * registry's state, never this list.
     */
    public static void init() {
        IntegrationRegistry.init();
    }
}
