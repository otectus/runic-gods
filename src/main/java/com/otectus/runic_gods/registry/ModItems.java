package com.otectus.runic_gods.registry;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.content.RuneItem;
import com.otectus.runic_gods.item.DeitySigilItem;
import com.otectus.runic_gods.item.DivineBowItem;
import com.otectus.runic_gods.item.DivineCrossbowItem;
import com.otectus.runic_gods.item.DivineWeaponItem;
import com.otectus.runic_gods.item.GodLocatorItem;
import com.otectus.runic_gods.item.RunicFragmentItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, RunicGodsMod.MODID);

    public static final RegistryObject<Item> RUNE = ITEMS.register("rune", () -> new RuneItem(new Item.Properties()));
    public static final RegistryObject<Item> MONUMENT = ITEMS.register("monument", () -> new BlockItem(ModBlocks.MONUMENT.get(), new Item.Properties()));
    public static final RegistryObject<Item> RUINED_IDOL = ITEMS.register("ruined_idol", () -> new BlockItem(ModBlocks.RUINED_IDOL.get(), new Item.Properties()));
    public static final RegistryObject<Item> SACRED_ALTAR = ITEMS.register("sacred_altar", () -> new BlockItem(ModBlocks.SACRED_ALTAR.get(), new Item.Properties()));
    public static final RegistryObject<Item> SACRED_BRAZIER = ITEMS.register("sacred_brazier", () -> new BlockItem(ModBlocks.SACRED_BRAZIER.get(), new Item.Properties()));
    public static final RegistryObject<Item> INSCRIBED_STELE = ITEMS.register("inscribed_stele", () -> new BlockItem(ModBlocks.INSCRIBED_STELE.get(), new Item.Properties()));
    public static final RegistryObject<Item> SANCTUARY_PILLAR = ITEMS.register("sanctuary_pillar", () -> new BlockItem(ModBlocks.SANCTUARY_PILLAR.get(), new Item.Properties()));
    public static final RegistryObject<Item> RUNIC_FRAGMENT = ITEMS.register("runic_fragment", () -> new RunicFragmentItem(new Item.Properties()));
    public static final RegistryObject<Item> DEITY_SIGIL = ITEMS.register("deity_sigil", () -> new DeitySigilItem(new Item.Properties()));
    public static final RegistryObject<Item> CHALLENGE_TOKEN = ITEMS.register("challenge_token",
            () -> new com.otectus.runic_gods.item.ChallengeTokenItem(new Item.Properties()));
    public static final RegistryObject<Item> DIVINE_CODEX = ITEMS.register("divine_codex",
            () -> new com.otectus.runic_gods.item.DivineCodexItem(new Item.Properties()));
    public static final RegistryObject<Item> CEREMONIAL_INCENSE = ITEMS.register("ceremonial_incense",
            () -> new com.otectus.runic_gods.item.CeremonialIncenseItem(new Item.Properties()));
    public static final RegistryObject<Item> PILGRIM_LANTERN = ITEMS.register("pilgrim_lantern",
            () -> new com.otectus.runic_gods.item.PilgrimLanternItem(new Item.Properties()));
    public static final RegistryObject<Item> ORDER_INSIGNIA = ITEMS.register("order_insignia",
            () -> new com.otectus.runic_gods.item.OrderInsigniaItem(new Item.Properties()));
    public static final RegistryObject<Item> SANCTUARY_SCROLL = ITEMS.register("sanctuary_scroll",
            () -> new com.otectus.runic_gods.item.SanctuaryScrollItem(new Item.Properties()));

    // ── Runecraft Pantheon Temple Locators ──

    public static final RegistryObject<Item> FORGE_COMPASS = ITEMS.register("forge_compass",
            () -> new GodLocatorItem(new Item.Properties(), "runic_gods:aurex"));
    public static final RegistryObject<Item> ARCANE_PRISM = ITEMS.register("arcane_prism",
            () -> new GodLocatorItem(new Item.Properties(), "runic_gods:nyxara"));
    public static final RegistryObject<Item> WAR_HORN_SHARD = ITEMS.register("war_horn_shard",
            () -> new GodLocatorItem(new Item.Properties(), "runic_gods:khelr"));
    public static final RegistryObject<Item> VERDANT_SEED = ITEMS.register("verdant_seed",
            () -> new GodLocatorItem(new Item.Properties(), "runic_gods:viren"));
    public static final RegistryObject<Item> DEATH_BELL = ITEMS.register("death_bell",
            () -> new GodLocatorItem(new Item.Properties(), "runic_gods:mortyss"));
    public static final RegistryObject<Item> TEMPORAL_DIAL = ITEMS.register("temporal_dial",
            () -> new GodLocatorItem(new Item.Properties(), "runic_gods:chronyx"));
    public static final RegistryObject<Item> CIVIC_SEAL = ITEMS.register("civic_seal",
            () -> new GodLocatorItem(new Item.Properties(), "runic_gods:meridian"));
    public static final RegistryObject<Item> CHAOS_DIE = ITEMS.register("chaos_die",
            () -> new GodLocatorItem(new Item.Properties(), "runic_gods:umbriel"));

    public static List<RegistryObject<Item>> getAllLocators() {
        return List.of(FORGE_COMPASS, ARCANE_PRISM, WAR_HORN_SHARD, VERDANT_SEED,
                DEATH_BELL, TEMPORAL_DIAL, CIVIC_SEAL, CHAOS_DIE);
    }

    // ── Divine Weapons (dropped by god bosses) ──

    public static final RegistryObject<Item> WORLDSHAPER_HAMMER = ITEMS.register("worldshaper_hammer",
            () -> new DivineWeaponItem("aurex", 14, 0.9f, 480,
                    "Divine Mandate",
                    "AoE shockwave: 8 dmg, Glowing, Resistance I",
                    "+25% damage vs constructs/armored foes; worthy kills mend worn armor"));

    public static final RegistryObject<Item> STAFF_OF_THE_VEIL = ITEMS.register("staff_of_the_veil",
            () -> new DivineWeaponItem("nyxara", 6, 1.0f, 280,
                    "Eldritch Barrage",
                    "Five aimed magic pulses; cover blocks individual hits",
                    "Veil Echo arcane strikes & +15% XP from kills"));

    public static final RegistryObject<Item> WARBLADE_OF_KHELR = ITEMS.register("warblade_of_khelr",
            () -> new DivineWeaponItem("khelr", 12, 1.4f, 400,
                    "Inferno Charge",
                    "Dash 6 blocks, 10 fire dmg, ignite path",
                    "Attacks set targets on fire for 3s"));

    public static final RegistryObject<Item> LIFEWOOD_BOW = ITEMS.register("lifewood_bow",
            DivineBowItem::new);

    public static final RegistryObject<Item> LIFEWOOD_CROSSBOW = ITEMS.register("lifewood_crossbow",
            DivineCrossbowItem::new);

    public static final RegistryObject<Item> SOUL_SCYTHE = ITEMS.register("soul_scythe",
            () -> new DivineWeaponItem("mortyss", 7, 2.2f, 360,
                    "Sanguine Pact",
                    "Sacrifice 4 hearts: 8s lifesteal + Wither on-hit",
                    "Killing a mob restores 1 heart"));

    public static final RegistryObject<Item> CHRONO_RAPIER = ITEMS.register("chrono_rapier",
            () -> new DivineWeaponItem("chronyx", 8, 1.6f, 300,
                    "Rift Walk",
                    "Teleport 16 blocks + void pulse (6 dmg, Blindness)",
                    "Ender pearl immunity; every 3rd hit or crit inflicts Temporal Stagger"));

    public static final RegistryObject<Item> GAVEL_OF_ORDER = ITEMS.register("gavel_of_order",
            () -> new DivineWeaponItem("meridian", 9, 1.2f, 600,
                    "Prophet's Judgment",
                    "Summon 3 spectral Vex allies for 15s",
                    "Nearby hostiles glow while held"));

    public static final RegistryObject<Item> ENTROPY_BLADE = ITEMS.register("entropy_blade",
            () -> new DivineWeaponItem("umbriel", 15, 0.8f, 440,
                    "Entropy",
                    "Unleashes the announced chaotic outcome in a 6-block radius, then reveals the next.",
                    "Attacks apply Slowness I for 2s"));

    public static List<RegistryObject<Item>> getAllDivineWeapons() {
        return List.of(WORLDSHAPER_HAMMER, STAFF_OF_THE_VEIL, WARBLADE_OF_KHELR,
                LIFEWOOD_BOW, LIFEWOOD_CROSSBOW, SOUL_SCYTHE, CHRONO_RAPIER,
                GAVEL_OF_ORDER, ENTROPY_BLADE);
    }

    private ModItems() {
    }
}
