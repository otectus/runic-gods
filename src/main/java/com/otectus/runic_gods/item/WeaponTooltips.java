package com.otectus.runic_gods.item;

import com.google.gson.JsonObject;
import com.otectus.runic_gods.item.ability.DivineAbilityDefinition;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The numbers a weapon's ability actually uses, read from its definition, so a
 * tooltip states the real damage, range and duration rather than a description
 * that drifted from the data. Common code: no client classes.
 */
public final class WeaponTooltips {

    private WeaponTooltips() {
    }

    public static void abilityNumbers(@Nullable DivineAbilityDefinition definition, List<Component> tooltip) {
        if (definition == null) {
            return;
        }
        JsonObject p = definition.parameters();
        switch (definition.type()) {
            case "aoe_burst", "entropy_rotation" -> line(tooltip, "runic_gods.weapon.numbers.burst",
                    number(p, "damage"), number(p, "radius"));
            case "teleport" -> line(tooltip, "runic_gods.weapon.numbers.teleport",
                    number(p, "max_distance"), number(p, "arrival_damage"), number(p, "arrival_radius"));
            case "dash" -> line(tooltip, "runic_gods.weapon.numbers.dash",
                    number(p, "distance"), number(p, "damage"), number(p, "fire_seconds"));
            case "summon" -> line(tooltip, "runic_gods.weapon.numbers.summon",
                    number(p, "count"), seconds(p, "lifetime_ticks"));
            case "projectile_barrage" -> line(tooltip, "runic_gods.weapon.numbers.barrage",
                    number(p, "hit_count"), number(p, "damage_per_hit"), number(p, "target_range"));
            case "self_buff" -> line(tooltip, "runic_gods.weapon.numbers.self_buff",
                    number(p, "sacrifice_health"));
            case "targeted_debuff" -> line(tooltip, "runic_gods.weapon.numbers.targeted_debuff",
                    number(p, "damage"), number(p, "range"), seconds(p, "mark_duration_ticks"));
            default -> {
            }
        }
    }

    private static void line(List<Component> tooltip, String key, Object... args) {
        tooltip.add(Component.translatable(key, args).withStyle(ChatFormatting.GRAY));
    }

    private static String number(JsonObject p, String key) {
        if (!p.has(key) || !p.get(key).isJsonPrimitive()) {
            return "-";
        }
        double value = p.get(key).getAsDouble();
        return value == Math.rint(value) ? String.valueOf((long) value) : String.format("%.1f", value);
    }

    private static String seconds(JsonObject p, String key) {
        if (!p.has(key) || !p.get(key).isJsonPrimitive()) {
            return "-";
        }
        return String.format("%.0f", p.get(key).getAsDouble() / 20.0);
    }
}
