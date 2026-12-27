package com.otectus.runic_gods.registry;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Map;

public class ModSounds {

    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, RunicGodsMod.MODID);

    // --- Generic divine cues ---
    public static final DeferredHolder<SoundEvent, SoundEvent> DIVINE_CAST = register("divine_cast");
    public static final DeferredHolder<SoundEvent, SoundEvent> DIVINE_IMPACT = register("divine_impact");
    public static final DeferredHolder<SoundEvent, SoundEvent> DIVINE_BLESSING = register("divine_blessing");
    public static final DeferredHolder<SoundEvent, SoundEvent> DIVINE_CURSE = register("divine_curse");
    public static final DeferredHolder<SoundEvent, SoundEvent> DIVINE_GAVEL = register("divine_gavel");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOSS_EMERGE = register("boss_emerge");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOSS_ENRAGE = register("boss_enrage");
    public static final DeferredHolder<SoundEvent, SoundEvent> APOSTASY_BEGIN = register("apostasy_begin");
    public static final DeferredHolder<SoundEvent, SoundEvent> PRAYER_COMPLETE = register("prayer_complete");

    // --- Per-god boss cues ---
    public static final DeferredHolder<SoundEvent, SoundEvent> AUREX_TELEGRAPH = register("boss.aurex.telegraph");
    public static final DeferredHolder<SoundEvent, SoundEvent> AUREX_PHASE = register("boss.aurex.phase");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHRONYX_TELEGRAPH = register("boss.chronyx.telegraph");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHRONYX_PHASE = register("boss.chronyx.phase");
    public static final DeferredHolder<SoundEvent, SoundEvent> KHELR_TELEGRAPH = register("boss.khelr.telegraph");
    public static final DeferredHolder<SoundEvent, SoundEvent> KHELR_PHASE = register("boss.khelr.phase");
    public static final DeferredHolder<SoundEvent, SoundEvent> MERIDIAN_TELEGRAPH = register("boss.meridian.telegraph");
    public static final DeferredHolder<SoundEvent, SoundEvent> MERIDIAN_PHASE = register("boss.meridian.phase");
    public static final DeferredHolder<SoundEvent, SoundEvent> MORTYSS_TELEGRAPH = register("boss.mortyss.telegraph");
    public static final DeferredHolder<SoundEvent, SoundEvent> MORTYSS_PHASE = register("boss.mortyss.phase");
    public static final DeferredHolder<SoundEvent, SoundEvent> NYXARA_TELEGRAPH = register("boss.nyxara.telegraph");
    public static final DeferredHolder<SoundEvent, SoundEvent> NYXARA_PHASE = register("boss.nyxara.phase");
    public static final DeferredHolder<SoundEvent, SoundEvent> UMBRIEL_TELEGRAPH = register("boss.umbriel.telegraph");
    public static final DeferredHolder<SoundEvent, SoundEvent> UMBRIEL_PHASE = register("boss.umbriel.phase");
    public static final DeferredHolder<SoundEvent, SoundEvent> VIREN_TELEGRAPH = register("boss.viren.telegraph");
    public static final DeferredHolder<SoundEvent, SoundEvent> VIREN_PHASE = register("boss.viren.phase");

    private static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> TELEGRAPHS = Map.of(
            "aurex", AUREX_TELEGRAPH,
            "chronyx", CHRONYX_TELEGRAPH,
            "khelr", KHELR_TELEGRAPH,
            "meridian", MERIDIAN_TELEGRAPH,
            "mortyss", MORTYSS_TELEGRAPH,
            "nyxara", NYXARA_TELEGRAPH,
            "umbriel", UMBRIEL_TELEGRAPH,
            "viren", VIREN_TELEGRAPH);

    private static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> PHASES = Map.of(
            "aurex", AUREX_PHASE,
            "chronyx", CHRONYX_PHASE,
            "khelr", KHELR_PHASE,
            "meridian", MERIDIAN_PHASE,
            "mortyss", MORTYSS_PHASE,
            "nyxara", NYXARA_PHASE,
            "umbriel", UMBRIEL_PHASE,
            "viren", VIREN_PHASE);

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, name);
        return SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(id));
    }

    public static SoundEvent telegraph(ResourceLocation godId) {
        DeferredHolder<SoundEvent, SoundEvent> event = godId != null ? TELEGRAPHS.get(godId.getPath()) : null;
        return (event != null ? event : DIVINE_CAST).get();
    }

    public static SoundEvent phase(ResourceLocation godId) {
        DeferredHolder<SoundEvent, SoundEvent> event = godId != null ? PHASES.get(godId.getPath()) : null;
        return (event != null ? event : BOSS_ENRAGE).get();
    }
}
