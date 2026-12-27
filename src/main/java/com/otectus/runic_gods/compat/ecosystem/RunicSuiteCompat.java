package com.otectus.runic_gods.compat.ecosystem;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.compat.IntegrationRegistry;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.order.OrderService;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Optional reflection bridge for Runic Skills on NeoForge 1.21.1.
 * Forge-only sibling mods (Runic Classes, Runic Races) are safely omitted on 1.21.1
 * with clean native fallback behavior.
 */
public final class RunicSuiteCompat {

    private static volatile boolean initialized;
    private static volatile IntegrationRegistry.State skillsState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String skillsDetail = "-";

    private RunicSuiteCompat() {
    }

    public static boolean enabled() {
        try {
            return RunicGodsConfig.COMMON.ecosystemIntegrationEnabled.get();
        } catch (RuntimeException e) {
            return true;
        }
    }

    public static synchronized void init() {
        if (initialized) return;
        initialized = true;
        if (!enabled()) {
            skillsState = modLoaded("runicskills") ? IntegrationRegistry.State.DISABLED : IntegrationRegistry.State.NOT_INSTALLED;
            skillsDetail = "ecosystemIntegrationEnabled = false";
            return;
        }
        initSkills();
    }

    private static boolean modLoaded(String id) {
        return ModList.get() != null && ModList.get().isLoaded(id);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Event> void subscribe(Class<?> rawEventClass, Consumer<T> handler) {
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, (Class<T>) rawEventClass, handler);
    }

    private static void initSkills() {
        if (!modLoaded("runicskills")) return;
        try {
            Class<?> levelUp = Class.forName("com.otectus.runicskills.event.SkillLevelUpEvent");
            // SkillLevelUpEvent extends PlayerEvent -> player getter is getEntity()
            Method getPlayer = findMethod(levelUp, "getEntity", "getPlayer", "player");
            Method getSkill = findMethod(levelUp, "getSkill", "getSkillId", "skillId", "skill");
            if (getPlayer == null || getSkill == null) {
                skillsState = IntegrationRegistry.State.UNSUPPORTED_VERSION;
                skillsDetail = "SkillLevelUpEvent getters not recognized";
                return;
            }
            subscribe(levelUp, event -> {
                try {
                    Object rawP = getPlayer.invoke(event);
                    if (!(rawP instanceof ServerPlayer player)) return;
                    PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
                    if (data == null || !data.isBound()) return;
                    String skillName = extractSkillId(getSkill.invoke(event));
                    if (skillMatchesGod(skillName, data.getChosenGodId())) {
                        OrderService.grantStanding(player, OrderService.orderIdForGod(data.getChosenGodId()), 3);
                    }
                } catch (Throwable ignored) {
                }
            });
            skillsState = IntegrationRegistry.State.ACTIVE;
            skillsDetail = "domain-aligned Runic Skills level-ups grant order standing";
        } catch (ClassNotFoundException e) {
            skillsState = IntegrationRegistry.State.UNSUPPORTED_VERSION;
            skillsDetail = "RunicSkills SkillLevelUpEvent not found";
        } catch (Throwable t) {
            skillsState = IntegrationRegistry.State.FAILED;
            skillsDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
            RunicGodsMod.LOGGER.warn("[RunicGods] RunicSkills adapter failed: {}", skillsDetail);
        }
    }

    private static String extractSkillId(@Nullable Object rawSkill) {
        if (rawSkill == null) return "";
        if (rawSkill instanceof String s) return s.toLowerCase(Locale.ROOT);
        for (String getter : new String[]{"getKey", "getName", "getId"}) {
            try {
                Object val = rawSkill.getClass().getMethod(getter).invoke(rawSkill);
                if (val != null) return val.toString().toLowerCase(Locale.ROOT);
            } catch (Throwable ignored) {
            }
        }
        return rawSkill.toString().toLowerCase(Locale.ROOT);
    }

    static boolean skillMatchesGod(String skill, @Nullable String godId) {
        if (godId == null || skill.isEmpty()) return false;
        String bare = godId.contains(":") ? godId.substring(godId.indexOf(':') + 1) : godId;
        return switch (bare) {
            case "aurex" -> skill.contains("smith") || skill.contains("min") || skill.contains("craft") || skill.contains("build");
            case "khelr" -> skill.contains("combat") || skill.contains("attack") || skill.contains("sword") || skill.contains("defense");
            case "viren" -> skill.contains("farm") || skill.contains("gather") || skill.contains("forag") || skill.contains("wood");
            case "nyxara" -> skill.contains("magic") || skill.contains("arcane") || skill.contains("enchant") || skill.contains("alchem");
            case "chronyx" -> skill.contains("agil") || skill.contains("speed") || skill.contains("explor");
            case "meridian" -> skill.contains("trade") || skill.contains("civic") || skill.contains("leader");
            case "mortyss" -> skill.contains("necro") || skill.contains("soul") || skill.contains("slay");
            case "umbriel" -> skill.contains("luck") || skill.contains("stealth") || skill.contains("chaos");
            default -> false;
        };
    }

    @Nullable
    public static Component acolyteFlavor(ServerPlayer player, String godId) {
        return null;
    }

    @Nullable
    private static Method findMethod(Class<?> cls, String... names) {
        for (String n : names) {
            try {
                return cls.getMethod(n);
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    public static IntegrationRegistry.State skillsStatus() { if (!initialized) init(); return skillsState; }
    public static String skillsDetail() { if (!initialized) init(); return skillsDetail; }
}
