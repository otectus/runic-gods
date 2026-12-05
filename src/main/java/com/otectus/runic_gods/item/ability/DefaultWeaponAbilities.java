package com.otectus.runic_gods.item.ability;
import com.google.gson.JsonParser;
import java.util.Map;
/**
 * Fallbacks for a god definition that declares no {@code weapon_ability}. The
 * built-in gods declare theirs in data since 0.3.0; these keep a pack that
 * replaced a god file without the key working with the same numbers.
 */
public final class DefaultWeaponAbilities {
 private DefaultWeaponAbilities() {}
 private static DivineAbilityDefinition ability(String type,String name,int cooldown,String parameters) {
  return new DivineAbilityDefinition(type,name,"",cooldown,JsonParser.parseString(parameters).getAsJsonObject());
 }
 private static final Map<String,DivineAbilityDefinition> DEFAULTS=Map.of(
 "aurex",ability("aoe_burst","Divine Mandate",480,"""
 {"radius":5,"damage":8,"knockback":0.8,"effects":[{"id":"minecraft:glowing","duration":200}],
 "self_effects":[{"id":"minecraft:resistance","duration":120}],"sound":"minecraft:block.anvil.land"}
 """),
 "chronyx",ability("teleport","Rift Walk",300,"""
 {"max_distance":16,"arrival_damage":6,"arrival_radius":4,"arrival_effects":[{"id":"minecraft:blindness","duration":60}]}
 """),
 "khelr",ability("dash","Inferno Charge",400,"""
 {"distance":6,"damage":10,"fire_seconds":6,"self_effects":[{"id":"minecraft:fire_resistance","duration":80}]}
 """),
 "meridian",ability("summon","Prophet's Judgment",600,"""
 {"entity_type":"minecraft:vex","count":3,"lifetime_ticks":300,"spread":2,
 "self_effects":[{"id":"minecraft:luck","duration":300},{"id":"minecraft:resistance","duration":300}]}
 """),
 "mortyss",ability("self_buff","Sanguine Pact",360,"""
 {"sacrifice_health":8,"nbt_flags":[{"key":"SanguinePact","duration_ticks":160}]}
 """),
 "nyxara",ability("projectile_barrage","Eldritch Barrage",280,"""
 {"target_range":12,"hit_count":5,"damage_per_hit":5,"requires_hostile":true}
 """),
 "umbriel",ability("entropy_rotation","Entropy",440,"""
 {"radius":6,"damage":8}
 """));
 public static DivineAbilityDefinition get(String id){return DEFAULTS.get(id);}
}
