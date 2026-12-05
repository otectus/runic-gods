package com.otectus.runic_gods.data.validation;

import com.otectus.runic_gods.boss.ability.BossAbilityRegistry;
import com.otectus.runic_gods.boss.archetype.BossArchetypeRegistry;
import com.otectus.runic_gods.compat.IronsSpellsCompat;
import com.otectus.runic_gods.compat.ModCompatHandler;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Checks a parsed {@link GodDefinition} against the registries and item ids it
 * claims to use, so a datapack typo produces a named diagnostic at load time
 * instead of a silently degraded boss hours later.
 *
 * Every lookup is injected, so the rules can be unit tested without a running
 * game; {@link #production()} wires the live registries.
 */
public final class GodDefinitionValidator {

    /** Namespaces that are always present, so a missing item in them is a real error. */
    private static final Set<String> ALWAYS_LOADED = Set.of("minecraft", "runic_gods");
    /** Accepted spawn tag prefixes. */
    private static final Set<String> SPAWN_TAG_PREFIXES = Set.of("tower:", "biome:");
    /** Every texture id must live under this path root. */
    private static final String TEXTURE_ROOT = "textures/";

    private final Predicate<ResourceLocation> itemExists;
    private final Predicate<String> modLoaded;
    @Nullable
    private final Predicate<ResourceLocation> spellExists;
    private final Set<ResourceLocation> archetypes;
    private final Set<ResourceLocation> profiles;
    private final Function<ResourceLocation, Boolean> actionExists;
    private final Predicate<ResourceLocation> assetExists;
    /** Spells the provider can only cast over time, which avatars cannot channel; null when unknown. */
    @Nullable
    private final Predicate<ResourceLocation> spellChanneled;

    /**
     * @param spellExists {@code null} when no spell provider is installed, in which
     *                    case spell ids are not checked at all
     */
    public GodDefinitionValidator(Predicate<ResourceLocation> itemExists,
                                  Predicate<String> modLoaded,
                                  @Nullable Predicate<ResourceLocation> spellExists,
                                  Set<ResourceLocation> archetypes,
                                  Set<ResourceLocation> profiles,
                                  Function<ResourceLocation, Boolean> actionExists) {
        this(itemExists, modLoaded, spellExists, archetypes, profiles, actionExists,
                GodDefinitionValidator::assetOnClasspath);
    }

    /**
     * @param assetExists resolves an {@code assets/} side file such as a rig geo, which the
     *                    server has no {@code ResourceManager} for and reads off the classpath
     */
    public GodDefinitionValidator(Predicate<ResourceLocation> itemExists,
                                  Predicate<String> modLoaded,
                                  @Nullable Predicate<ResourceLocation> spellExists,
                                  Set<ResourceLocation> archetypes,
                                  Set<ResourceLocation> profiles,
                                  Function<ResourceLocation, Boolean> actionExists,
                                  Predicate<ResourceLocation> assetExists) {
        this(itemExists, modLoaded, spellExists, archetypes, profiles, actionExists, assetExists, null);
    }

    private GodDefinitionValidator(Predicate<ResourceLocation> itemExists,
                                   Predicate<String> modLoaded,
                                   @Nullable Predicate<ResourceLocation> spellExists,
                                   Set<ResourceLocation> archetypes,
                                   Set<ResourceLocation> profiles,
                                   Function<ResourceLocation, Boolean> actionExists,
                                   Predicate<ResourceLocation> assetExists,
                                   @Nullable Predicate<ResourceLocation> spellChanneled) {
        this.spellChanneled = spellChanneled;
        this.assetExists = assetExists;
        this.itemExists = itemExists;
        this.modLoaded = modLoaded;
        this.spellExists = spellExists;
        this.archetypes = archetypes;
        this.profiles = profiles;
        this.actionExists = actionExists;
    }

    /**
     * The same validator, also warning about registered spells that are cast
     * over time (channeled). An avatar casts instantly, so such an entry always
     * runs its fallback ability.
     */
    public GodDefinitionValidator withChanneledSpells(@Nullable Predicate<ResourceLocation> channeled) {
        return new GodDefinitionValidator(itemExists, modLoaded, spellExists, archetypes, profiles, actionExists,
                assetExists, channeled);
    }

    /** The validator used at data-load time, backed by the live registries. */
    public static GodDefinitionValidator production() {
        return new GodDefinitionValidator(
                ForgeRegistries.ITEMS::containsKey,
                modId -> ModList.get().isLoaded(modId),
                ModCompatHandler.IRONS_SPELLS_LOADED ? IronsSpellsCompat::spellExists : null,
                BossArchetypeRegistry.ids(),
                BossAbilityRegistry.ids(),
                id -> BossAbilityRegistry.findAction(id) != null
        ).withChanneledSpells(ModCompatHandler.IRONS_SPELLS_LOADED ? IronsSpellsCompat::isChanneled : null);
    }

    /**
     * @param fileId the datapack file the definition came from, which the
     *               definition's own id must agree with
     */
    public List<Diagnostic> validate(ResourceLocation fileId, GodDefinition def) {
        List<Diagnostic> out = new ArrayList<>();
        ResourceLocation godId = def.id();

        if (!godId.equals(fileId)) {
            out.add(Diagnostic.error(godId, "id",
                    "declares id " + godId + " but lives in file " + fileId));
        }

        GodDefinition.BossDefinition boss = def.boss();
        range(out, godId, "boss.max_health", boss.maxHealth(), 1, 100000);
        range(out, godId, "boss.attack_damage", boss.attackDamage(), 0, 1000);
        range(out, godId, "boss.armor", boss.armor(), 0, 1000);
        range(out, godId, "boss.movement_speed", boss.movementSpeed(), 0.01, 2);
        range(out, godId, "boss.knockback_resistance", boss.knockbackResistance(), 0, 1);
        range(out, godId, "boss.leash_radius", boss.leashRadius(), 4, 128);
        range(out, godId, "boss.spell_cooldown_ticks", boss.spellCooldownTicks(), 1, 72000);
        range(out, godId, "boss.respawn_delay_ticks", boss.respawnDelayTicks(), 0, Integer.MAX_VALUE);
        range(out, godId, "boss.signature_weapon_repeat_chance", boss.signatureWeaponRepeatChance(), 0, 1);
        range(out, godId, "boss.signature_weapon_pity", boss.signatureWeaponPity(), 0, 10000);
        if (def.displayName().length() > 128 || def.gender().length() > 128 || def.divineDomain().length() > 64
                || godId.toString().length() > 256 || boss.accessories().size() > 32
                || boss.accessories().stream().anyMatch(a -> a.length() > 128)) {
            out.add(Diagnostic.error(godId, "render_data", "exceeds synchronized string/accessory bounds"));
        }
        if (boss.spellPool().size() > 64) out.add(Diagnostic.error(godId, "boss.spell_pool", "maximum 64 entries"));
        parameters(out, godId, "boss.phases", boss.phaseConfig());
        parameters(out, godId, "boss.encounter", boss.encounterConfig());
        validateWeapons(out, godId, boss);

        if (!archetypes.contains(boss.combatArchetype())) {
            out.add(Diagnostic.error(godId, "boss.combat_archetype",
                    "unknown combat archetype " + boss.combatArchetype() + ", known: " + sorted(archetypes)));
        }
        if (!profiles.contains(boss.abilityProfile())) {
            out.add(Diagnostic.error(godId, "boss.ability_profile",
                    "unknown ability profile " + boss.abilityProfile() + ", known: " + sorted(profiles)));
        }

        double enrage = boss.enrageHealthPercent();
        if (!(enrage > 0.0 && enrage < 1.0)
                && out.stream().noneMatch(d -> d.field().equals("boss.phases.enrage_health_percent"))) {
            out.add(Diagnostic.error(godId, "boss.phases.enrage_health_percent",
                    "must be between 0 and 1 exclusive, got " + enrage));
        }

        validateTexture(out, godId, "boss.skin_texture", boss.skinTexture());
        if (boss.enragedSkinTexture() != null) {
            validateTexture(out, godId, "boss.enraged_skin_texture", boss.enragedSkinTexture());
        }

        validateRig(out, def, boss);

        validateSpellPool(out, godId, boss);
        validateSpawnTags(out, godId, boss);

        String finale = def.apostasy().trials().finale();
        if (finale != null && com.otectus.runic_gods.apostasy.TrialFinale.parse(finale) == null) {
            out.add(Diagnostic.warn(godId, "apostasy.trials.finale", "unknown finale '" + finale
                    + "', known: " + java.util.Arrays.stream(com.otectus.runic_gods.apostasy.TrialFinale.values())
                    .map(com.otectus.runic_gods.apostasy.TrialFinale::key).toList() + "; the legacy finale is used"));
        }

        return out;
    }

    // --- Rules ---

    private static void range(List<Diagnostic> out, ResourceLocation god, String key, double value, double min, double max) {
        if (!Double.isFinite(value) || value < min || value > max) {
            out.add(Diagnostic.error(god, key, "must be finite and between " + min + " and " + max + ", got " + value));
        }
    }

    private static void parameters(List<Diagnostic> out, ResourceLocation god, String path, com.google.gson.JsonObject object) {
        if (object == null) return;
        if (object.size() > 128) out.add(Diagnostic.error(god, path, "maximum 128 parameters"));
        for (var entry : object.entrySet()) {
            if (entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isNumber()) {
                range(out, god, path + "." + entry.getKey(), entry.getValue().getAsDouble(), 0,
                        com.otectus.runic_gods.data.CombatParameters.maximum(entry.getKey()));
            }
        }
    }

    private void validateWeapons(List<Diagnostic> out, ResourceLocation godId, GodDefinition.BossDefinition boss) {
        ResourceLocation weapon = boss.weaponId();
        ResourceLocation fallback = boss.fallbackWeaponId();
        if (weapon == null) {
            out.add(Diagnostic.error(godId, "boss.weapon_id", "no weapon id declared"));
            return;
        }
        if (itemExists.test(weapon)) {
            return;
        }

        boolean fallbackUsable = fallback != null && itemExists.test(fallback);
        if (!fallbackUsable) {
            out.add(Diagnostic.error(godId, "boss.weapon_id",
                    "references missing item " + weapon + " and fallback "
                            + (fallback == null ? "is absent" : fallback + " is missing too")));
        } else if (namespaceLoaded(weapon.getNamespace())) {
            out.add(Diagnostic.error(godId, "boss.weapon_id",
                    "references missing item " + weapon));
        } else {
            out.add(Diagnostic.warn(godId, "boss.weapon_id",
                    "namespace '" + weapon.getNamespace() + "' is not loaded, fallback "
                            + fallback + " will be used"));
        }
    }

    private void validateSpellPool(List<Diagnostic> out, ResourceLocation godId, GodDefinition.BossDefinition boss) {
        List<GodDefinition.SpellEntry> pool = boss.spellPool();
        for (int i = 0; i < pool.size(); i++) {
            GodDefinition.SpellEntry entry = pool.get(i);
            String where = "boss.spell_pool[" + i + "]";
            range(out, godId, where + ".weight", entry.weight(), 0, 1000000);
            range(out, godId, where + ".min_level", entry.minLevel(), 1, 1000);
            range(out, godId, where + ".max_level", entry.maxLevel(), entry.minLevel(), 1000);
            range(out, godId, where + ".range", entry.range(), 0, 2048);
            range(out, godId, where + ".telegraph_ticks", entry.telegraphTicks(), 0, 72000);
            range(out, godId, where + ".recovery_ticks", entry.recoveryTicks(), 0, 72000);
            if (!Set.of("target", "locked_position", "none").contains(entry.tracking())) {
                out.add(Diagnostic.error(godId, where + ".tracking", "expected target, locked_position, or none"));
            }

            String spellId = entry.spellId();
            if (spellId == null || spellId.isBlank()) {
                out.add(Diagnostic.error(godId, where + ".spell_id", "is blank"));
            } else if (spellExists != null) {
                ResourceLocation parsed = ResourceLocation.tryParse(spellId);
                if (parsed == null || !spellExists.test(parsed)) {
                    out.add(Diagnostic.warn(godId, where + ".spell_id",
                            "spell " + spellId + " is not registered, the fallback ability will be used"));
                } else if (spellChanneled != null && spellChanneled.test(parsed)) {
                    out.add(Diagnostic.warn(godId, where + ".spell_id",
                            "spell " + spellId + " is channeled over time, which an avatar cannot do;"
                                    + " the fallback ability will be used"));
                }
            }

            ResourceLocation fallbackAbility = entry.fallbackAbility();
            if (fallbackAbility != null && !Boolean.TRUE.equals(actionExists.apply(fallbackAbility))) {
                out.add(Diagnostic.error(godId, where + ".fallback_ability",
                        "no registered boss action named " + fallbackAbility));
            }
        }
    }

    private void validateSpawnTags(List<Diagnostic> out, ResourceLocation godId, GodDefinition.BossDefinition boss) {
        for (String raw : boss.spawnTags()) {
            if (raw == null) continue;
            String entry = raw.trim();
            if (entry.isEmpty()) continue;

            String key = entry;
            int eq = entry.indexOf('=');
            if (eq >= 0) {
                key = entry.substring(0, eq).trim();
                String weight = entry.substring(eq + 1).trim();
                try {
                    Integer.parseInt(weight);
                } catch (NumberFormatException ex) {
                    out.add(Diagnostic.warn(godId, "boss.spawn_tags",
                            "entry '" + entry + "' has a non-integer weight '" + weight + "', 1 will be used"));
                }
            }

            String lower = key.toLowerCase(Locale.ROOT);
            if (SPAWN_TAG_PREFIXES.stream().noneMatch(lower::startsWith)) {
                out.add(Diagnostic.warn(godId, "boss.spawn_tags",
                        "entry '" + entry + "' has no tower: or biome: prefix and will never match"));
            }
        }
    }

    /**
     * A god that names its own rig must ship both halves of it; a half-present rig
     * silently falls back to the shared rig at render time, so it only warns.
     */
    private void validateRig(List<Diagnostic> out, GodDefinition def, GodDefinition.BossDefinition boss) {
        String rig = boss.rig();
        if (rig == null || rig.equals(GodDefinition.BossDefinition.DEFAULT_RIG)) {
            return;
        }
        if (rig.length() > 192 || ResourceLocation.tryParse("runic_gods:" + rig) == null) {
            out.add(Diagnostic.error(def.id(), "boss.rig", "invalid resource path"));
            return;
        }
        ResourceLocation geo = def.modelResource();
        ResourceLocation animation = def.animationResource();
        if (!assetExists.test(geo) || !assetExists.test(animation)) {
            out.add(Diagnostic.warn(def.id(), "boss.rig",
                    "rig '" + rig + "' is missing " + geo + " or " + animation
                            + ", the shared rig will be used"));
        }
    }

    /** Looks an {@code assets/} file up in the mod jar, which is on the server classpath too. */
    private static boolean assetOnClasspath(ResourceLocation location) {
        return GodDefinitionValidator.class.getResource(
                "/assets/" + location.getNamespace() + "/" + location.getPath()) != null;
    }

    private void validateTexture(List<Diagnostic> out, ResourceLocation godId, String field, ResourceLocation texture) {
        if (!texture.getPath().startsWith(TEXTURE_ROOT)) {
            out.add(Diagnostic.warn(godId, field,
                    "path '" + texture.getPath() + "' does not start with '" + TEXTURE_ROOT + "'"));
        }
    }

    /** minecraft and this mod always count as loaded. */
    private boolean namespaceLoaded(String namespace) {
        return ALWAYS_LOADED.contains(namespace) || modLoaded.test(namespace);
    }

    private static String sorted(Set<ResourceLocation> ids) {
        return ids.stream().map(ResourceLocation::toString).sorted().toList().toString();
    }
}
