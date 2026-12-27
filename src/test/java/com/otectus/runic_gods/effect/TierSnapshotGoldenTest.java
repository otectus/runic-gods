package com.otectus.runic_gods.effect;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The effective effect set of every (god, tier), pinned to the authored value.
 *
 * A tier is a replacement snapshot, so an authored number is what the player
 * gets. Stacking the tiers instead multiplied them together: Aurex's authored
 * 0.5 durability arrived as 0.9 x 0.8 x 0.65 x 0.5 = 0.234, and Chronyx's 0.55
 * cooldown as 0.2772. The golden table below is read straight off the shipped
 * JSON, so re-authoring a tier is a deliberate edit here rather than a silent
 * change in what eight gods actually grant.
 */
class TierSnapshotGoldenTest {

    private static final Path GODS_DIR =
            Path.of("src/main/resources/data/runic_gods/runic_gods/gods");

    private static final List<DivineTier> BLESSING_TIERS = List.of(
            DivineTier.INITIATE, DivineTier.DEVOUT, DivineTier.EXALTED, DivineTier.ASCENDANT);

    /** god -> tier -> the exact entries in force, in the order they compose. */
    private static final Map<String, Map<DivineTier, List<String>>> GOLDEN = golden();

    @Test
    void everyGodAndTierComposesExactlyTheAuthoredSnapshot() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(GODS_DIR), "shipped gods not on the working dir");

        for (Map.Entry<String, Map<DivineTier, List<String>>> god : GOLDEN.entrySet()) {
            GodDefinition definition = load(god.getKey());
            for (Map.Entry<DivineTier, List<String>> tier : god.getValue().entrySet()) {
                List<String> actual = new ArrayList<>();
                for (JsonObject entry : EffectParser.effectEntriesForTier(definition, tier.getKey())) {
                    actual.add(render(entry));
                }
                assertEquals(tier.getValue(), actual,
                        god.getKey() + " at " + tier.getKey() + " no longer grants what it authors");
            }
        }
    }

    @Test
    void anUnboundTierGrantsNothing() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(GODS_DIR), "shipped gods not on the working dir");

        for (String god : GOLDEN.keySet()) {
            assertTrue(EffectParser.effectEntriesForTier(load(god), DivineTier.NONE).isEmpty(),
                    god + " grants effects at NONE");
        }
    }

    @Test
    void theTopTierMultipliersAreTheAuthoredNumbers() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(GODS_DIR), "shipped gods not on the working dir");

        assertEquals("durability_multiplier{multiplier=0.5}",
                render(EffectParser.effectEntriesForTier(load("aurex"), DivineTier.ASCENDANT).get(0)),
                "Aurex's ascendant durability is the authored 0.5, not the product of the tiers below it");
        assertEquals("cooldown_reduction{multiplier=0.55}",
                render(EffectParser.effectEntriesForTier(load("chronyx"), DivineTier.ASCENDANT).get(0)),
                "Chronyx's ascendant cooldown is the authored 0.55, not the product of the tiers below it");
    }

    /** The one thing a lower tier may still contribute is an explicit always_on entry. */
    @Test
    void anAlwaysOnEntryIsCarriedUpwardAndNothingElseIs() {
        GodDefinition god = GodDefinition.fromJson(
                ResourceLocation.fromNamespaceAndPath("runic_gods", "always_on_test"),
                JsonParser.parseString("""
                        {
                          "schema": 2,
                          "id": "always_on_test",
                          "display_name": "Always On",
                          "favor": {"thresholds": {"initiate": 10, "devout": 35, "exalted": 70, "ascendant": 95},
                                    "decay_per_day": 2.0},
                          "blessings": {
                            "initiate": {"effects": [
                              {"type": "durability_multiplier", "multiplier": 0.9},
                              {"type": "passive_regen", "heal_per_second": 0.1, "always_on": true}
                            ]},
                            "devout": {"effects": [
                              {"type": "durability_multiplier", "multiplier": 0.8}
                            ]}
                          }
                        }
                        """).getAsJsonObject()).orElseThrow();

        assertEquals(List.of("durability_multiplier{multiplier=0.9}",
                        "passive_regen{always_on=true,heal_per_second=0.1}"),
                rendered(god, DivineTier.INITIATE));
        assertEquals(List.of("durability_multiplier{multiplier=0.8}",
                        "passive_regen{always_on=true,heal_per_second=0.1}"),
                rendered(god, DivineTier.DEVOUT),
                "the lower tier's multiplier must not survive, only its always_on entry");
    }

    private static List<String> rendered(GodDefinition god, DivineTier tier) {
        List<String> rendered = new ArrayList<>();
        for (JsonObject entry : EffectParser.effectEntriesForTier(god, tier)) {
            rendered.add(render(entry));
        }
        return rendered;
    }

    /** An entry as {@code type{key=value,...}}, keys sorted so the golden is stable. */
    private static String render(JsonObject entry) {
        List<String> parts = new ArrayList<>();
        for (String key : new TreeSet<>(entry.keySet())) {
            if (!key.equals("type")) {
                var value = entry.get(key);
                parts.add(key + "=" + (value.isJsonPrimitive() ? value.getAsString() : value.toString()));
            }
        }
        return entry.get("type").getAsString() + "{" + String.join(",", parts) + "}";
    }

    private static GodDefinition load(String god) throws IOException {
        try (Reader reader = Files.newBufferedReader(GODS_DIR.resolve(god + ".json"), StandardCharsets.UTF_8)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            return GodDefinition.fromJson(ResourceLocation.fromNamespaceAndPath("runic_gods", god), json)
                    .orElseThrow(() -> new IllegalStateException(god + " failed to parse"));
        }
    }

    private static Map<String, Map<DivineTier, List<String>>> golden() {
        Map<String, Map<DivineTier, List<String>>> golden = new LinkedHashMap<>();
        List<Object[]> rows = List.of(
                entry("aurex", DivineTier.INITIATE,
                        "durability_multiplier{multiplier=0.9}",
                        "attribute_modifier{amount=1.0,attribute=minecraft:generic.armor,operation=addition}"),
                entry("aurex", DivineTier.DEVOUT,
                        "durability_multiplier{multiplier=0.8}",
                        "attribute_modifier{amount=2.0,attribute=minecraft:generic.armor,operation=addition}",
                        "passive_regen{heal_per_second=0.3}"),
                entry("aurex", DivineTier.EXALTED,
                        "durability_multiplier{multiplier=0.65}",
                        "attribute_modifier{amount=4.0,attribute=minecraft:generic.armor,operation=addition}",
                        "passive_regen{heal_per_second=0.5}"),
                entry("aurex", DivineTier.ASCENDANT,
                        "durability_multiplier{multiplier=0.5}",
                        "attribute_modifier{amount=6.0,attribute=minecraft:generic.armor,operation=addition}",
                        "passive_regen{heal_per_second=0.8}"),
                entry("chronyx", DivineTier.INITIATE,
                        "cooldown_reduction{multiplier=0.9}",
                        "attribute_modifier{amount=0.01,attribute=minecraft:generic.movement_speed,operation=addition}"),
                entry("chronyx", DivineTier.DEVOUT,
                        "cooldown_reduction{multiplier=0.8}",
                        "attribute_modifier{amount=0.02,attribute=minecraft:generic.movement_speed,operation=addition}"),
                entry("chronyx", DivineTier.EXALTED,
                        "cooldown_reduction{multiplier=0.7}",
                        "attribute_modifier{amount=0.03,attribute=minecraft:generic.movement_speed,operation=addition}",
                        "attribute_modifier{amount=0.15,attribute=minecraft:generic.attack_speed,operation=addition}",
                        "reactive_effects{cooldown_seconds=8,effects=[{\"effect_id\":\"minecraft:speed\",\"amplifier\":1,\"duration_seconds\":3},{\"effect_id\":\"minecraft:haste\",\"amplifier\":1,\"duration_seconds\":3}],trigger=hurt}"),
                entry("chronyx", DivineTier.ASCENDANT,
                        "cooldown_reduction{multiplier=0.55}",
                        "attribute_modifier{amount=0.04,attribute=minecraft:generic.movement_speed,operation=addition}",
                        "attribute_modifier{amount=0.25,attribute=minecraft:generic.attack_speed,operation=addition}",
                        "reactive_effects{cooldown_seconds=8,effects=[{\"effect_id\":\"minecraft:speed\",\"amplifier\":1,\"duration_seconds\":3},{\"effect_id\":\"minecraft:haste\",\"amplifier\":1,\"duration_seconds\":3}],trigger=hurt}"),
                entry("khelr", DivineTier.INITIATE,
                        "attribute_modifier{amount=1.0,attribute=minecraft:generic.attack_damage,operation=addition}",
                        "attribute_modifier{amount=0.1,attribute=minecraft:generic.knockback_resistance,operation=addition}"),
                entry("khelr", DivineTier.DEVOUT,
                        "attribute_modifier{amount=2.0,attribute=minecraft:generic.attack_damage,operation=addition}",
                        "attribute_modifier{amount=0.2,attribute=minecraft:generic.knockback_resistance,operation=addition}",
                        "conditional_combat{condition=outnumbered,damage_bonus=0.15}"),
                entry("khelr", DivineTier.EXALTED,
                        "attribute_modifier{amount=3.0,attribute=minecraft:generic.attack_damage,operation=addition}",
                        "attribute_modifier{amount=0.3,attribute=minecraft:generic.knockback_resistance,operation=addition}",
                        "conditional_combat{condition=outnumbered,damage_bonus=0.15}",
                        "conditional_combat{condition=low_health,damage_bonus=0.25,damage_resistance=0.15}"),
                entry("khelr", DivineTier.ASCENDANT,
                        "attribute_modifier{amount=5.0,attribute=minecraft:generic.attack_damage,operation=addition}",
                        "attribute_modifier{amount=0.4,attribute=minecraft:generic.knockback_resistance,operation=addition}",
                        "conditional_combat{condition=outnumbered,damage_bonus=0.2}",
                        "conditional_combat{condition=low_health,damage_bonus=0.4,damage_resistance=0.25}"),
                entry("meridian", DivineTier.INITIATE,
                        "trade_efficiency{trade_discount=0.1}",
                        "attribute_modifier{amount=1.0,attribute=minecraft:generic.armor,operation=addition}"),
                entry("meridian", DivineTier.DEVOUT,
                        "trade_efficiency{trade_discount=0.2}",
                        "attribute_modifier{amount=2.0,attribute=minecraft:generic.armor,operation=addition}"),
                entry("meridian", DivineTier.EXALTED,
                        "trade_efficiency{trade_discount=0.3}",
                        "attribute_modifier{amount=4.0,attribute=minecraft:generic.armor,operation=addition}",
                        "attribute_modifier{amount=4.0,attribute=minecraft:generic.max_health,operation=addition}"),
                entry("meridian", DivineTier.ASCENDANT,
                        "trade_efficiency{trade_discount=0.4}",
                        "attribute_modifier{amount=6.0,attribute=minecraft:generic.armor,operation=addition}",
                        "attribute_modifier{amount=6.0,attribute=minecraft:generic.max_health,operation=addition}"),
                entry("mortyss", DivineTier.INITIATE,
                        "death_penalty_reduction{item_retention=0.15,xp_retention=0.25}",
                        "potion_effect{ambient=true,amplifier=0,effect_id=minecraft:night_vision}"),
                entry("mortyss", DivineTier.DEVOUT,
                        "death_penalty_reduction{item_retention=0.3,xp_retention=0.5}",
                        "attribute_modifier{amount=2.0,attribute=minecraft:generic.max_health,operation=addition}",
                        "potion_effect{ambient=true,amplifier=0,effect_id=minecraft:night_vision}",
                        "reactive_effects{cooldown_seconds=0,effects=[{\"effect_id\":\"minecraft:resistance\",\"amplifier\":1,\"duration_seconds\":10},{\"effect_id\":\"minecraft:regeneration\",\"amplifier\":1,\"duration_seconds\":10},{\"effect_id\":\"minecraft:fire_resistance\",\"amplifier\":0,\"duration_seconds\":10}],trigger=respawn}"),
                entry("mortyss", DivineTier.EXALTED,
                        "death_penalty_reduction{item_retention=0.5,xp_retention=0.75}",
                        "attribute_modifier{amount=4.0,attribute=minecraft:generic.max_health,operation=addition}",
                        "attribute_modifier{amount=2.0,attribute=minecraft:generic.attack_damage,operation=addition}",
                        "potion_effect{ambient=true,amplifier=0,effect_id=minecraft:night_vision}",
                        "reactive_effects{cooldown_seconds=0,effects=[{\"effect_id\":\"minecraft:resistance\",\"amplifier\":1,\"duration_seconds\":10},{\"effect_id\":\"minecraft:regeneration\",\"amplifier\":1,\"duration_seconds\":10},{\"effect_id\":\"minecraft:fire_resistance\",\"amplifier\":0,\"duration_seconds\":10}],trigger=respawn}"),
                entry("mortyss", DivineTier.ASCENDANT,
                        "death_penalty_reduction{item_retention=0.75,xp_retention=1.0}",
                        "attribute_modifier{amount=6.0,attribute=minecraft:generic.max_health,operation=addition}",
                        "attribute_modifier{amount=3.0,attribute=minecraft:generic.attack_damage,operation=addition}",
                        "potion_effect{ambient=true,amplifier=0,effect_id=minecraft:night_vision}",
                        "reactive_effects{cooldown_seconds=0,effects=[{\"effect_id\":\"minecraft:resistance\",\"amplifier\":1,\"duration_seconds\":10},{\"effect_id\":\"minecraft:regeneration\",\"amplifier\":1,\"duration_seconds\":10},{\"effect_id\":\"minecraft:fire_resistance\",\"amplifier\":0,\"duration_seconds\":10}],trigger=respawn}"),
                entry("nyxara", DivineTier.INITIATE,
                        "cooldown_reduction{multiplier=0.95}",
                        "attribute_modifier{amount=0.05,attribute=minecraft:generic.attack_speed,operation=addition}",
                        "experience_bonus{fraction=0.1}"),
                entry("nyxara", DivineTier.DEVOUT,
                        "cooldown_reduction{multiplier=0.9}",
                        "attribute_modifier{amount=0.1,attribute=minecraft:generic.attack_speed,operation=addition}",
                        "potion_effect{ambient=true,amplifier=0,effect_id=minecraft:night_vision}",
                        "experience_bonus{fraction=0.1}"),
                entry("nyxara", DivineTier.EXALTED,
                        "cooldown_reduction{multiplier=0.8}",
                        "attribute_modifier{amount=0.15,attribute=minecraft:generic.attack_speed,operation=addition}",
                        "potion_effect{ambient=true,amplifier=0,effect_id=minecraft:night_vision}",
                        "experience_bonus{fraction=0.2}"),
                entry("nyxara", DivineTier.ASCENDANT,
                        "cooldown_reduction{multiplier=0.7}",
                        "attribute_modifier{amount=0.2,attribute=minecraft:generic.attack_speed,operation=addition}",
                        "attribute_modifier{amount=3.0,attribute=minecraft:generic.attack_damage,operation=addition}",
                        "potion_effect{ambient=true,amplifier=0,effect_id=minecraft:night_vision}",
                        "experience_bonus{fraction=0.2}"),
                entry("umbriel", DivineTier.INITIATE,
                        "luck_manipulation{luck_amplifier=1}",
                        "attribute_modifier{amount=1.0,attribute=minecraft:generic.luck,operation=addition}"),
                entry("umbriel", DivineTier.DEVOUT,
                        "luck_manipulation{bonus_drop_chance=0.1,luck_amplifier=2}",
                        "attribute_modifier{amount=2.0,attribute=minecraft:generic.luck,operation=addition}"),
                entry("umbriel", DivineTier.EXALTED,
                        "luck_manipulation{bonus_drop_chance=0.1,luck_amplifier=3}",
                        "attribute_modifier{amount=3.0,attribute=minecraft:generic.luck,operation=addition}",
                        "attribute_modifier{amount=2.0,attribute=minecraft:generic.attack_damage,operation=addition}"),
                entry("umbriel", DivineTier.ASCENDANT,
                        "luck_manipulation{bonus_drop_chance=0.25,luck_amplifier=4}",
                        "attribute_modifier{amount=4.0,attribute=minecraft:generic.luck,operation=addition}",
                        "attribute_modifier{amount=3.0,attribute=minecraft:generic.attack_damage,operation=addition}"),
                entry("viren", DivineTier.INITIATE,
                        "passive_regen{heal_per_second=0.3}",
                        "nourishment{amount=1,interval_seconds=30,max_food=14}",
                        "harvest_bonus{chance=0.15}"),
                entry("viren", DivineTier.DEVOUT,
                        "passive_regen{heal_per_second=0.6}",
                        "attribute_modifier{amount=4.0,attribute=minecraft:generic.max_health,operation=addition}",
                        "nourishment{amount=1,interval_seconds=25,max_food=16}",
                        "harvest_bonus{chance=0.15}"),
                entry("viren", DivineTier.EXALTED,
                        "passive_regen{heal_per_second=0.9}",
                        "attribute_modifier{amount=6.0,attribute=minecraft:generic.max_health,operation=addition}",
                        "potion_effect{ambient=true,amplifier=0,effect_id=minecraft:resistance}",
                        "nourishment{amount=1,interval_seconds=20,max_food=18}",
                        "harvest_bonus{chance=0.35}"),
                entry("viren", DivineTier.ASCENDANT,
                        "passive_regen{heal_per_second=1.2}",
                        "attribute_modifier{amount=8.0,attribute=minecraft:generic.max_health,operation=addition}",
                        "potion_effect{ambient=true,amplifier=0,effect_id=minecraft:resistance}",
                        "conditional_combat{condition=in_natural_biome,damage_resistance=0.15}",
                        "nourishment{amount=1,interval_seconds=15,max_food=18}",
                        "harvest_bonus{chance=0.35}"));

        for (Object[] row : rows) {
            golden.computeIfAbsent((String) row[0], g -> new LinkedHashMap<>())
                    .put((DivineTier) row[1], (List<String>) row[2]);
        }

        for (Map.Entry<String, Map<DivineTier, List<String>>> god : golden.entrySet()) {
            if (!god.getValue().keySet().containsAll(BLESSING_TIERS)) {
                throw new IllegalStateException("the golden table skips a tier of " + god.getKey());
            }
        }
        return golden;
    }

    private static Object[] entry(String god, DivineTier tier, String... effects) {
        return new Object[]{god, tier, List.of(effects)};
    }
}
