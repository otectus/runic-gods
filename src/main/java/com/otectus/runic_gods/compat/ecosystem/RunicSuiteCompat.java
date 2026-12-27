package com.otectus.runic_gods.compat.ecosystem;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.compat.IntegrationRegistry;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.order.OrderService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Optional reflection bridges for the Runic RPG suite on Forge 1.20.1:
 * Runic Skills, Runic Classes, and Runic Races.
 * Never imposes mandatory patron choices; offers domain-aligned order standing
 * and culturally aware priest dialogue when those sibling mods are present.
 */
public final class RunicSuiteCompat {

    private static volatile boolean initialized;

    private static volatile IntegrationRegistry.State skillsState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String skillsDetail = "-";

    private static volatile IntegrationRegistry.State classesState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String classesDetail = "-";

    private static volatile IntegrationRegistry.State racesState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String racesDetail = "-";

    @Nullable
    private static Method classApplied;
    @Nullable
    private static Method raceName;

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
            classesState = modLoaded("runicclasses") ? IntegrationRegistry.State.DISABLED : IntegrationRegistry.State.NOT_INSTALLED;
            racesState = modLoaded("runic_races") ? IntegrationRegistry.State.DISABLED : IntegrationRegistry.State.NOT_INSTALLED;
            skillsDetail = classesDetail = racesDetail = "ecosystemIntegrationEnabled = false";
            return;
        }
        initSkills();
        initClasses();
        initRaces();
    }

    private static boolean modLoaded(String id) {
        return ModList.get() != null && ModList.get().isLoaded(id);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Event> void subscribe(Class<?> rawEventClass, Consumer<T> handler) {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, (Class<T>) rawEventClass, handler);
    }

    private static void initSkills() {
        if (!modLoaded("runicskills")) return;
        try {
            Class<?> levelUp = Class.forName("com.otectus.runicskills.event.SkillLevelUpEvent");
            // SkillLevelUpEvent extends Forge PlayerEvent -> player getter is getEntity()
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

    private static void initClasses() {
        if (!modLoaded("runicclasses")) return;
        try {
            Class<?> helper = Class.forName("com.otectus.runicclasses.service.ClassHelper");
            classApplied = helper.getMethod("appliedClass", Player.class);
            classesState = IntegrationRegistry.State.ACTIVE;
            classesDetail = "class-aware priest greetings and optional thematic deity affinities";
        } catch (ClassNotFoundException e) {
            classesState = IntegrationRegistry.State.UNSUPPORTED_VERSION;
            classesDetail = "RunicClasses ClassHelper not found";
        } catch (Throwable t) {
            classesState = IntegrationRegistry.State.FAILED;
            classesDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
        }
    }

    private static void initRaces() {
        if (!modLoaded("runic_races")) return;
        try {
            Class<?> helper = Class.forName("com.otectus.runic_races.util.RaceHelper");
            raceName = helper.getMethod("getRaceName", Player.class);
            racesState = IntegrationRegistry.State.ACTIVE;
            racesDetail = "culturally aware priest greetings without mandatory patron choices";
        } catch (ClassNotFoundException e) {
            racesState = IntegrationRegistry.State.UNSUPPORTED_VERSION;
            racesDetail = "RunicRaces RaceHelper not found";
        } catch (Throwable t) {
            racesState = IntegrationRegistry.State.FAILED;
            racesDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
        }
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
        String classLabel = readClass(player);
        String raceLabel = readRace(player);
        if (classLabel != null && !classLabel.isBlank()) {
            return Component.translatable("runic_gods.acolyte.flavor.class", classLabel)
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
        }
        if (raceLabel != null && !raceLabel.isBlank()) {
            return Component.translatable("runic_gods.acolyte.flavor.race", raceLabel)
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
        }
        return null;
    }

    @Nullable
    public static String readClass(Player player) {
        if (classesState != IntegrationRegistry.State.ACTIVE || classApplied == null) return null;
        try {
            Object raw = classApplied.invoke(null, player);
            if (raw instanceof Optional<?> opt) raw = opt.orElse(null);
            return raw == null ? null : raw.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Nullable
    public static String readRace(Player player) {
        if (racesState != IntegrationRegistry.State.ACTIVE || raceName == null) return null;
        try {
            Object raw = raceName.invoke(null, player);
            if (raw instanceof Optional<?> opt) raw = opt.orElse(null);
            return raw == null ? null : raw.toString();
        } catch (Throwable ignored) {
            return null;
        }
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
    public static IntegrationRegistry.State classesStatus() { if (!initialized) init(); return classesState; }
    public static String classesDetail() { if (!initialized) init(); return classesDetail; }
    public static IntegrationRegistry.State racesStatus() { if (!initialized) init(); return racesState; }
    public static String racesDetail() { if (!initialized) init(); return racesDetail; }
}
