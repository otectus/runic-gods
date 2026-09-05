package com.otectus.runic_gods.registry;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.Map;

/**
 * Every mod-owned sound event. Definitions (and their subtitles) live in
 * assets/runic_gods/sounds.json; the per-god telegraph and phase cues give each
 * built-in god an audible signature, and custom gods fall back to the generic pair.
 */
public class ModSounds {

    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, RunicGodsMod.MODID);

    // --- Generic divine cues ---
    public static final RegistryObject<SoundEvent> DIVINE_CAST = register("divine_cast");
    public static final RegistryObject<SoundEvent> DIVINE_IMPACT = register("divine_impact");
    public static final RegistryObject<SoundEvent> DIVINE_BLESSING = register("divine_blessing");
    public static final RegistryObject<SoundEvent> DIVINE_CURSE = register("divine_curse");
    public static final RegistryObject<SoundEvent> DIVINE_GAVEL = register("divine_gavel");
    public static final RegistryObject<SoundEvent> BOSS_EMERGE = register("boss_emerge");
    public static final RegistryObject<SoundEvent> BOSS_ENRAGE = register("boss_enrage");
    public static final RegistryObject<SoundEvent> APOSTASY_BEGIN = register("apostasy_begin");
    public static final RegistryObject<SoundEvent> PRAYER_COMPLETE = register("prayer_complete");

    // --- Per-god boss cues ---
    public static final RegistryObject<SoundEvent> AUREX_TELEGRAPH = register("boss.aurex.telegraph");
    public static final RegistryObject<SoundEvent> AUREX_PHASE = register("boss.aurex.phase");
    public static final RegistryObject<SoundEvent> CHRONYX_TELEGRAPH = register("boss.chronyx.telegraph");
    public static final RegistryObject<SoundEvent> CHRONYX_PHASE = register("boss.chronyx.phase");
    public static final RegistryObject<SoundEvent> KHELR_TELEGRAPH = register("boss.khelr.telegraph");
    public static final RegistryObject<SoundEvent> KHELR_PHASE = register("boss.khelr.phase");
    public static final RegistryObject<SoundEvent> MERIDIAN_TELEGRAPH = register("boss.meridian.telegraph");
    public static final RegistryObject<SoundEvent> MERIDIAN_PHASE = register("boss.meridian.phase");
    public static final RegistryObject<SoundEvent> MORTYSS_TELEGRAPH = register("boss.mortyss.telegraph");
    public static final RegistryObject<SoundEvent> MORTYSS_PHASE = register("boss.mortyss.phase");
    public static final RegistryObject<SoundEvent> NYXARA_TELEGRAPH = register("boss.nyxara.telegraph");
    public static final RegistryObject<SoundEvent> NYXARA_PHASE = register("boss.nyxara.phase");
    public static final RegistryObject<SoundEvent> UMBRIEL_TELEGRAPH = register("boss.umbriel.telegraph");
    public static final RegistryObject<SoundEvent> UMBRIEL_PHASE = register("boss.umbriel.phase");
    public static final RegistryObject<SoundEvent> VIREN_TELEGRAPH = register("boss.viren.telegraph");
    public static final RegistryObject<SoundEvent> VIREN_PHASE = register("boss.viren.phase");

    private static final Map<String, RegistryObject<SoundEvent>> TELEGRAPHS = Map.of(
            "aurex", AUREX_TELEGRAPH,
            "chronyx", CHRONYX_TELEGRAPH,
            "khelr", KHELR_TELEGRAPH,
            "meridian", MERIDIAN_TELEGRAPH,
            "mortyss", MORTYSS_TELEGRAPH,
            "nyxara", NYXARA_TELEGRAPH,
            "umbriel", UMBRIEL_TELEGRAPH,
            "viren", VIREN_TELEGRAPH);

    private static final Map<String, RegistryObject<SoundEvent>> PHASES = Map.of(
            "aurex", AUREX_PHASE,
            "chronyx", CHRONYX_PHASE,
            "khelr", KHELR_PHASE,
            "meridian", MERIDIAN_PHASE,
            "mortyss", MORTYSS_PHASE,
            "nyxara", NYXARA_PHASE,
            "umbriel", UMBRIEL_PHASE,
            "viren", VIREN_PHASE);

    private static RegistryObject<SoundEvent> register(String name) {
        ResourceLocation id = new ResourceLocation(RunicGodsMod.MODID, name);
        return SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(id));
    }

    /** Ability wind-up cue for a god; generic divine cast for gods without one. */
    public static SoundEvent telegraph(ResourceLocation godId) {
        RegistryObject<SoundEvent> event = godId != null ? TELEGRAPHS.get(godId.getPath()) : null;
        return (event != null ? event : DIVINE_CAST).get();
    }

    /** Phase-transition cue for a god; generic enrage roar for gods without one. */
    public static SoundEvent phase(ResourceLocation godId) {
        RegistryObject<SoundEvent> event = godId != null ? PHASES.get(godId.getPath()) : null;
        return (event != null ? event : BOSS_ENRAGE).get();
    }
}
