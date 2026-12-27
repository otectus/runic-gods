package com.otectus.runic_gods.compat;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Isolated compatibility class for Iron's Spells n' Spellbooks.
 * Uses reflection to access the API at runtime without compile-time dependencies.
 * This class is ONLY referenced when ModCompatHandler.IRONS_SPELLS_LOADED is true.
 *
 * Iron's Spells 3.x API:
 *   SpellRegistry.getSpell(ResourceLocation) → AbstractSpell (returns none() sentinel, NOT null)
 *   SpellRegistry.none() → AbstractSpell sentinel for "no spell"
 *   AbstractSpell.onCast(Level, int, LivingEntity, CastSource, MagicData)
 *   MagicData.getPlayerMagicData(LivingEntity) → works for any entity
 *   CastSource.MOB → enum for mob-origin casting
 *
 * An entity's MagicData persists between casts (3.x keeps one per entity), and
 * targeted spells read their target from its additional cast data, which only
 * the spell's own checkPreCastConditions sets. So a cast runs the sequence
 * Iron's own casting mobs run for an instant spell: clear the old cast data,
 * checkPreCastConditions (which picks the target the caster faces), onCast,
 * onServerCastComplete. Skipping the check left a targeted spell with no target
 * or a stale one - a slow that did nothing, a haste or heal that landed on the
 * player hit last - and a stale target made teleport's cast-data cast throw.
 */
public class IronsSpellsCompat {

    // Cached reflection objects
    private static boolean reflectionInitialized = false;
    private static boolean reflectionFailed = false;

    private static Method getSpellMethod;       // SpellRegistry.getSpell(ResourceLocation)
    private static Method noneMethod;           // SpellRegistry.none() → sentinel
    private static Object noneSentinel;         // cached none() result for fast == comparison
    private static Method castMethod;           // AbstractSpell.onCast(Level, int, LivingEntity, CastSource, MagicData)
    private static Method getMagicDataMethod;   // MagicData.getPlayerMagicData(LivingEntity)
    private static Object castSourceMob;        // CastSource.MOB enum constant
    private static String castMethodStyle = "";
    // Optional: absent in an older 3.x, in which case the cast runs without them
    private static Method preCastMethod;        // AbstractSpell.checkPreCastConditions(Level, int, LivingEntity, MagicData)
    private static Method castCompleteMethod;   // AbstractSpell.onServerCastComplete(Level, int, LivingEntity, MagicData, boolean)
    private static Method resetCastDataMethod;  // MagicData.resetAdditionalCastData()
    private static Method castTypeMethod;       // AbstractSpell.getCastType() -> CastType

    private static void initReflection() {
        if (reflectionInitialized) return;
        reflectionInitialized = true;

        try {
            // ── Core API classes ──
            Class<?> spellRegistryClass = Class.forName("io.redspace.ironsspellbooks.api.registry.SpellRegistry");
            Class<?> abstractSpellClass = Class.forName("io.redspace.ironsspellbooks.api.spells.AbstractSpell");
            Class<?> castSourceClass    = Class.forName("io.redspace.ironsspellbooks.api.spells.CastSource");
            Class<?> magicDataClass     = Class.forName("io.redspace.ironsspellbooks.api.magic.MagicData");

            // ── SpellRegistry.getSpell(ResourceLocation) ──
            getSpellMethod = spellRegistryClass.getMethod("getSpell", ResourceLocation.class);

            // ── SpellRegistry.none() — the sentinel returned for unknown spells ──
            noneMethod = spellRegistryClass.getMethod("none");
            noneSentinel = noneMethod.invoke(null);
            RunicGodsMod.LOGGER.info("[RunicGods] Iron's Spells: SpellRegistry.none() sentinel resolved: {}", noneSentinel);

            // ── CastSource.MOB enum value ──
            @SuppressWarnings("unchecked")
            Object mob = Enum.valueOf((Class<Enum>) castSourceClass, "MOB");
            castSourceMob = mob;

            // ── MagicData.getPlayerMagicData(LivingEntity) ──
            getMagicDataMethod = magicDataClass.getMethod("getPlayerMagicData", LivingEntity.class);

            // ── Resolve onCast method ──
            // Iron's Spells 3.x signature: onCast(Level, int, LivingEntity, CastSource, MagicData)
            // NOTE: First param is Level (not ServerLevel!)
            try {
                castMethod = abstractSpellClass.getMethod("onCast",
                        Level.class, int.class, LivingEntity.class, castSourceClass, magicDataClass);
                castMethodStyle = "onCast";
                RunicGodsMod.LOGGER.info("[RunicGods] Iron's Spells reflection: resolved onCast(Level, int, LivingEntity, CastSource, MagicData)");
            } catch (NoSuchMethodException e1) {
                RunicGodsMod.LOGGER.warn("[RunicGods] Iron's Spells: onCast(Level,...) not found, trying ServerLevel variant...", e1);
                // Fallback: some versions might use ServerLevel
                try {
                    castMethod = abstractSpellClass.getMethod("onCast",
                            ServerLevel.class, int.class, LivingEntity.class, castSourceClass, magicDataClass);
                    castMethodStyle = "onCast-ServerLevel";
                    RunicGodsMod.LOGGER.info("[RunicGods] Iron's Spells reflection: resolved onCast(ServerLevel,...) variant");
                } catch (NoSuchMethodException e2) {
                    RunicGodsMod.LOGGER.warn("[RunicGods] Iron's Spells: onCast(ServerLevel,...) also not found, trying attemptInitiateCast...", e2);
                    // Last resort: attemptInitiateCast
                    try {
                        castMethod = abstractSpellClass.getMethod("attemptInitiateCast",
                                ItemStack.class, int.class, Level.class,
                                LivingEntity.class, castSourceClass, boolean.class);
                        castMethodStyle = "attemptInitiateCast";
                        RunicGodsMod.LOGGER.info("[RunicGods] Iron's Spells reflection: resolved attemptInitiateCast");
                    } catch (NoSuchMethodException e3) {
                        // Unknown signatures cannot safely be invoked. Disable the
                        // adapter once and let the authoritative fallback action run.
                        reflectionFailed = true;
                        RunicGodsMod.LOGGER.warn("[RunicGods] Unsupported Iron's Spells casting API; using domain fallbacks");
                        return;
                    }
                }
            }

            preCastMethod = optionalMethod(abstractSpellClass, "checkPreCastConditions",
                    Level.class, int.class, LivingEntity.class, magicDataClass);
            castCompleteMethod = optionalMethod(abstractSpellClass, "onServerCastComplete",
                    Level.class, int.class, LivingEntity.class, magicDataClass, boolean.class);
            resetCastDataMethod = optionalMethod(magicDataClass, "resetAdditionalCastData");
            castTypeMethod = optionalMethod(abstractSpellClass, "getCastType");
            if (preCastMethod == null || castCompleteMethod == null || resetCastDataMethod == null) {
                RunicGodsMod.LOGGER.warn("[RunicGods] Iron's Spells: cast lifecycle methods missing (preCast {}, complete {},"
                                + " reset {}); targeted spells may not find their target",
                        preCastMethod != null, castCompleteMethod != null, resetCastDataMethod != null);
            }

            RunicGodsMod.LOGGER.info("[RunicGods] Iron's Spells reflection initialized successfully (method style: {})", castMethodStyle);
        } catch (ClassNotFoundException e) {
            RunicGodsMod.LOGGER.error("[RunicGods] Iron's Spells API classes not found. Spells will use vanilla fallbacks.", e);
            reflectionFailed = true;
        } catch (Exception e) {
            RunicGodsMod.LOGGER.error("[RunicGods] Failed to initialize Iron's Spells reflection.", e);
            reflectionFailed = true;
        }
    }

    @Nullable
    private static Method optionalMethod(Class<?> owner, String name, Class<?>... parameters) {
        try {
            return owner.getMethod(name, parameters);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    /**
     * What this install of Iron's Spells supports, resolving the reflection
     * handles once: "cast" when spells can be cast, "lookup" when only spell ids
     * resolve, "none" when the API is unrecognized.
     */
    public static String capability() {
        initReflection();
        if (reflectionFailed || getSpellMethod == null) return "none";
        return castMethod != null ? "cast" : "lookup";
    }

    /**
     * Reports whether Iron's Spells knows the given spell id. Unknown ids come back
     * as the none() sentinel rather than null, so both count as absent — as does any
     * reflection failure, which keeps validation from inventing errors of its own.
     */
    public static boolean spellExists(ResourceLocation spellId) {
        initReflection();

        if (reflectionFailed || getSpellMethod == null || spellId == null) {
            return false;
        }

        try {
            Object spell = getSpellMethod.invoke(null, spellId);
            return spell != null && spell != noneSentinel;
        } catch (Exception e) {
            RunicGodsMod.LOGGER.debug("[RunicGods] Could not look up Iron's Spells spell '{}': {}",
                    spellId, e.getMessage());
            return false;
        }
    }

    /**
     * True for a registered spell whose cast type is CONTINUOUS. Such a spell
     * does its work in ticks while the caster keeps channeling (blaze storm,
     * fire breath, starfall), and Iron's drives that only for its own casting
     * mobs; cast once and completed it does nothing, so avatars decline it and
     * use the entry's fallback ability.
     */
    public static boolean isChanneled(ResourceLocation spellId) {
        initReflection();
        if (reflectionFailed || getSpellMethod == null || spellId == null) return false;
        try {
            return isChanneledSpell(getSpellMethod.invoke(null, spellId));
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isChanneledSpell(Object spell) {
        if (spell == null || spell == noneSentinel || castTypeMethod == null) return false;
        try {
            Object type = castTypeMethod.invoke(spell);
            return type instanceof Enum<?> e && "CONTINUOUS".equals(e.name());
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Attempt to cast a spell from Iron's Spellbooks programmatically using reflection.
     *
     * @return true if the spell was successfully cast
     */
    public static boolean castSpell(LivingEntity caster, LivingEntity target,
                                     String spellId, int level) {
        if (caster == null || target == null || !caster.isAlive() || !target.isAlive()
                || caster.level() != target.level() || caster.level().isClientSide()) return false;
        initReflection();

        if (reflectionFailed || castMethod == null) {
            return false;
        }

        try {
            // Resolve the spell from the registry
            ResourceLocation spellRL = ResourceLocation.parse(spellId);
            Object spell = getSpellMethod.invoke(null, spellRL);

            // Iron's Spells returns SpellRegistry.none() sentinel for unknown spells, NOT null.
            // The data validator already warned about the id once per reload.
            if (spell == null || spell == noneSentinel) {
                RunicGodsMod.LOGGER.debug("[RunicGods] Spell '{}' not found in Iron's Spells registry (got {} sentinel)",
                        spellId, spell == null ? "null" : "none()");
                return false;
            }

            if (isChanneledSpell(spell)) {
                RunicGodsMod.LOGGER.debug("[RunicGods] '{}' is channeled; the fallback ability acts instead", spellId);
                return false;
            }

            // Cap Iron's Spellbooks healing spells on god avatars so optional spellbooks cannot
            // bypass per-phase encounter healing limits and create endless stall fights.
            if (caster instanceof com.otectus.runic_gods.boss.GodBossEntity boss
                    && (spellRL.getPath().equals("heal") || spellRL.getPath().equals("healing_circle")
                    || spellRL.getPath().equals("blessing_of_life"))) {
                var memory = boss.getEncounterController().memory();
                String key = "irons_heals_phase_" + boss.getEncounterController().phaseIndex();
                long now = boss.level().getGameTime();
                if (memory.getInt(key) >= 2 || boss.getHealth() >= boss.getMaxHealth() * 0.85f
                        || now < memory.getLong("irons_next_heal")) {
                    return false;
                }
                memory.addInt(key, 1);
                memory.putLong("irons_next_heal", now + 400L);
            }

            // Aim the caster's eyes at the target's body, so directional spells fire
            // correctly and a targeted spell's pre-cast raycast finds the target.
            Vec3 look = target.getBoundingBox().getCenter().subtract(caster.getEyePosition()).normalize();
            float yRot = (float) (Math.atan2(-look.x, look.z) * (180.0 / Math.PI));
            float xRot = (float) (Math.atan2(-look.y, look.horizontalDistance()) * (180.0 / Math.PI));
            caster.setYRot(yRot);
            caster.setXRot(xRot);
            caster.yHeadRot = yRot;

            if (caster.level() instanceof ServerLevel serverLevel) {
                switch (castMethodStyle) {
                    case "onCast", "onCast-ServerLevel" -> {
                        // onCast(Level | ServerLevel, int, LivingEntity, CastSource, MagicData)
                        Object magicData = getMagicDataMethod.invoke(null, caster);
                        if (resetCastDataMethod != null) resetCastDataMethod.invoke(magicData);
                        if (preCastMethod != null
                                && !Boolean.TRUE.equals(preCastMethod.invoke(spell, (Level) serverLevel, level, caster, magicData))) {
                            // No target in sight, or the spell refuses this caster: the domain fallback acts instead.
                            if (resetCastDataMethod != null) resetCastDataMethod.invoke(magicData);
                            RunicGodsMod.LOGGER.debug("[RunicGods] '{}' declined its pre-cast check", spellId);
                            return false;
                        }
                        try {
                            castMethod.invoke(spell, serverLevel, level, caster, castSourceMob, magicData);
                        } finally {
                            if (castCompleteMethod != null) {
                                castCompleteMethod.invoke(spell, (Level) serverLevel, level, caster, magicData, false);
                            } else if (resetCastDataMethod != null) {
                                resetCastDataMethod.invoke(magicData);
                            }
                        }
                        RunicGodsMod.LOGGER.debug("[RunicGods] Cast '{}' lv{} via {}", spellId, level, castMethodStyle);
                        return true;
                    }
                    case "attemptInitiateCast" -> {
                        Object accepted = castMethod.invoke(spell, ItemStack.EMPTY, level, (Level) serverLevel, caster, castSourceMob, true);
                        return !(accepted instanceof Boolean result) || result;
                    }
                    default -> {
                        // Discovered method — try invoking with best-guess params
                        RunicGodsMod.LOGGER.warn("[RunicGods] Discovered method '{}' can't be reliably invoked with unknown signature", castMethodStyle);
                        return false;
                    }
                }
            }

            return false;
        } catch (Exception e) {
            RunicGodsMod.LOGGER.error("[RunicGods] Failed to cast Iron's Spells spell '{}' lv{}", spellId, level, e);
            return false;
        }
    }

    /**
     * Drop a spell scroll for a random spell from the boss's spell pool.
     * Uses reflection to create a real Iron's Spells scroll item via
     * ISpellContainer.createScrollContainer(AbstractSpell, int, ItemStack).
     * Silently drops nothing if reflection fails or the spell pool is empty.
     */
    public static void dropSchoolScroll(GodBossEntity boss, List<GodDefinition.SpellEntry> spellPool) {
        if (spellPool == null || spellPool.isEmpty()) return;

        initReflection();
        if (reflectionFailed || getSpellMethod == null) return;

        try {
            // Pick a weighted-random spell from the pool
            int totalWeight = spellPool.stream().mapToInt(GodDefinition.SpellEntry::weight).sum();
            if (totalWeight <= 0) return;

            ThreadLocalRandom rng = ThreadLocalRandom.current();
            int roll = rng.nextInt(totalWeight);
            GodDefinition.SpellEntry chosen = spellPool.get(spellPool.size() - 1);
            int cumulative = 0;
            for (GodDefinition.SpellEntry entry : spellPool) {
                cumulative += entry.weight();
                if (roll < cumulative) {
                    chosen = entry;
                    break;
                }
            }

            // Resolve the scroll item from Iron's Spells registry
            var scrollItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "scroll"));
            if (scrollItem == null || scrollItem == Items.AIR) {
                RunicGodsMod.LOGGER.debug("[RunicGods] irons_spellbooks:scroll item not found in registry, skipping scroll drop");
                return;
            }

            // Resolve the AbstractSpell object from Iron's Spells SpellRegistry
            ResourceLocation spellRL = ResourceLocation.parse(chosen.spellId());
            Object spell = getSpellMethod.invoke(null, spellRL);
            if (spell == null || spell == noneSentinel) {
                RunicGodsMod.LOGGER.debug("[RunicGods] Spell '{}' not found in Iron's Spells registry, skipping scroll drop", chosen.spellId());
                return;
            }

            // Pick a random level within the entry's range
            int spellLevel = chosen.minLevel() + (chosen.maxLevel() > chosen.minLevel()
                    ? rng.nextInt(chosen.maxLevel() - chosen.minLevel() + 1) : 0);

            // Create scroll ItemStack and apply spell data via ISpellContainer.createScrollContainer
            ItemStack scrollStack = new ItemStack(scrollItem);
            Class<?> spellContainerInterface = Class.forName("io.redspace.ironsspellbooks.api.spells.ISpellContainer");
            Class<?> abstractSpellClass = Class.forName("io.redspace.ironsspellbooks.api.spells.AbstractSpell");
            Method createScrollContainer = spellContainerInterface.getMethod(
                    "createScrollContainer", abstractSpellClass, int.class, ItemStack.class);
            createScrollContainer.invoke(null, spell, spellLevel, scrollStack);

            // Drop the scroll with the rest of the death loot, so drop events (grave and
            // corpse mods, loot collectors) see it like any other drop.
            boss.spawnAtLocation(scrollStack, 0.5F);

            RunicGodsMod.LOGGER.debug("[RunicGods] Dropped Iron's Spells scroll: {} lv{}", chosen.spellId(), spellLevel);
        } catch (Exception e) {
            RunicGodsMod.LOGGER.warn("[RunicGods] Failed to drop Iron's Spells scroll, skipping: {}", e.getMessage());
        }
    }
}
