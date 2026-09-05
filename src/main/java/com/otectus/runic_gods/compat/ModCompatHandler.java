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

    public static void init() {
        int detected = 0;

        if (IRONS_SPELLS_LOADED) { detected++; log("Iron's Spells n' Spellbooks", "boss spellcasting, Nyxara mana compat"); }
        if (SIMPLY_SWORDS_LOADED) { detected++; log("SimplySwords", "boss weapon loot"); }
        if (BETTER_COMBAT_LOADED) { detected++; log("Better Combat", "Khelr combo integration"); }
        if (EPIC_FIGHT_LOADED) { detected++; log("Epic Fight", "Khelr stagger resistance"); }
        if (ARS_NOUVEAU_LOADED) { detected++; log("Ars Nouveau", "Nyxara mana efficiency"); }
        if (APOTHEOSIS_LOADED) { detected++; log("Apotheosis", "Aurex enchant modifier slots"); }
        if (CREATE_LOADED) { detected++; log("Create", "Aurex crafting quality"); }
        if (TINKERS_LOADED) { detected++; log("Tinker's Construct", "Aurex durability modifier"); }
        if (FARMERS_DELIGHT_LOADED) { detected++; log("Farmer's Delight", "Viren crop yield bonus"); }
        if (BOTANIA_LOADED) { detected++; log("Botania", "Viren mana flower growth"); }
        if (GRAVESTONE_LOADED) { detected++; log("Gravestone", "Mortyss death recovery"); }
        if (CORPSE_LOADED) { detected++; log("Corpse", "Mortyss death recovery"); }
        if (MINECOLONIES_LOADED) { detected++; log("MineColonies", "Meridian colony efficiency"); }
        if (GUARD_VILLAGERS_LOADED) { detected++; log("Guard Villagers", "Meridian guard effectiveness"); }
        if (LOOTR_LOADED) { detected++; log("Lootr", "Umbriel loot chances"); }
        if (JADE_LOADED) { detected++; log("Jade", "monument tooltips"); }
        if (CURIOS_LOADED) { detected++; log("Curios", "divine trinket support"); }
        if (JEI_LOADED) { detected++; log("JEI", "recipe integration"); }
        if (KUBEJS_LOADED) { detected++; log("KubeJS", "scripting bindings"); }
        if (FTB_QUESTS_LOADED) { detected++; log("FTB Quests", "quest hooks"); }
        if (PATCHOULI_LOADED) { detected++; log("Patchouli", "divine codex guidebook"); }

        logLine("[RunicGods] Mod compatibility scan complete: {} integrations detected", detected);
    }

    private static void log(String modName, String integration) {
        logLine("[RunicGods] {} detected - {}", modName, integration);
    }

    /** Detection chatter is DEBUG noise unless the pack author asked for it. */
    private static void logLine(String format, Object... args) {
        if (RunicGodsConfig.COMMON.debugModCompat.get()) {
            RunicGodsMod.LOGGER.info(format, args);
        } else {
            RunicGodsMod.LOGGER.debug(format, args);
        }
    }
}
