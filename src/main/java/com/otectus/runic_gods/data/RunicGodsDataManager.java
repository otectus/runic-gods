package com.otectus.runic_gods.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.data.loader.RunicGodsReloadListener;
import com.otectus.runic_gods.data.validation.Diagnostic;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

public final class RunicGodsDataManager {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    /** One reference, one swap: readers never see half a reload. */
    private static final AtomicReference<DataSnapshot> SNAPSHOT = new AtomicReference<>(DataSnapshot.EMPTY);

    /** Findings from the most recent god reload, replayed by {@code /runic_gods validate}. */
    private static final AtomicReference<List<Diagnostic>> LAST_DIAGNOSTICS = new AtomicReference<>(List.of());

    private RunicGodsDataManager() {
    }

    public static void registerReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new RunicGodsReloadListener(GSON));
    }

    public static DataSnapshot getSnapshot() {
        return SNAPSHOT.get();
    }

    public static Map<ResourceLocation, GodDefinition> getGods() {
        return SNAPSHOT.get().gods();
    }

    public static Map<ResourceLocation, OfferingValidatorDefinition> getOfferingValidators() {
        return SNAPSHOT.get().offeringValidators();
    }

    public static Map<ResourceLocation, MonumentDefinition> getMonuments() {
        return SNAPSHOT.get().monuments();
    }

    public static Map<ResourceLocation, EffectDefinition> getEffects() {
        return SNAPSHOT.get().effects();
    }

    /** The compiled form of a god, or null when it is not loaded or failed to compile. */
    public static CompiledGod getCompiled(ResourceLocation godId) {
        return SNAPSHOT.get().compiled().get(godId);
    }

    public static Map<ResourceLocation, com.otectus.runic_gods.site.SacredSiteDefinition> getSacredSites() {
        return SNAPSHOT.get().sacredSites();
    }

    public static Map<ResourceLocation, com.otectus.runic_gods.quest.DivineQuestDefinition> getQuests() {
        return SNAPSHOT.get().quests();
    }

    public static Map<ResourceLocation, com.otectus.runic_gods.omen.OmenDefinition> getOmens() {
        return SNAPSHOT.get().omens();
    }

    public static Map<ResourceLocation, com.otectus.runic_gods.order.ReligiousOrderDefinition> getOrders() {
        return SNAPSHOT.get().orders();
    }

    /**
     * Drops everything a stopped server loaded. An integrated client that leaves
     * one world and joins another must not keep reading the first world's gods.
     */
    public static void clear() {
        SNAPSHOT.updateAndGet(previous -> new DataSnapshot(previous.generation() + 1,
                Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of()));
        LAST_DIAGNOSTICS.set(List.of());
    }

    public static List<Diagnostic> getLastDiagnostics() {
        return LAST_DIAGNOSTICS.get();
    }

    public static void setLastDiagnostics(List<Diagnostic> diagnostics) {
        LAST_DIAGNOSTICS.set(List.copyOf(diagnostics));
    }

    /**
     * The single commit point. The generation is assigned here so no caller can
     * publish a snapshot that reuses a live generation number.
     */
    public static DataSnapshot commit(Map<ResourceLocation, GodDefinition> gods,
                                      Map<ResourceLocation, OfferingValidatorDefinition> offeringValidators,
                                      Map<ResourceLocation, MonumentDefinition> monuments,
                                      Map<ResourceLocation, EffectDefinition> effects) {
        return commit(gods, offeringValidators, monuments, effects, Map.of(), Map.of());
    }

    /** Commits raw definitions together with what the reload compiled from them. */
    public static DataSnapshot commit(Map<ResourceLocation, GodDefinition> gods,
                                      Map<ResourceLocation, OfferingValidatorDefinition> offeringValidators,
                                      Map<ResourceLocation, MonumentDefinition> monuments,
                                      Map<ResourceLocation, EffectDefinition> effects,
                                      Map<ResourceLocation, CompiledGod> compiled,
                                      Map<ResourceLocation, com.otectus.runic_gods.offering.OfferingValidator> compiledValidators) {
        return commit(gods, offeringValidators, monuments, effects, compiled, compiledValidators,
                Map.of(), Map.of(), Map.of(), Map.of());
    }

    public static DataSnapshot commit(Map<ResourceLocation, GodDefinition> gods,
                                      Map<ResourceLocation, OfferingValidatorDefinition> offeringValidators,
                                      Map<ResourceLocation, MonumentDefinition> monuments,
                                      Map<ResourceLocation, EffectDefinition> effects,
                                      Map<ResourceLocation, CompiledGod> compiled,
                                      Map<ResourceLocation, com.otectus.runic_gods.offering.OfferingValidator> compiledValidators,
                                      Map<ResourceLocation, com.otectus.runic_gods.site.SacredSiteDefinition> sacredSites,
                                      Map<ResourceLocation, com.otectus.runic_gods.quest.DivineQuestDefinition> quests,
                                      Map<ResourceLocation, com.otectus.runic_gods.omen.OmenDefinition> omens,
                                      Map<ResourceLocation, com.otectus.runic_gods.order.ReligiousOrderDefinition> orders) {
        DataSnapshot committed = SNAPSHOT.updateAndGet(previous -> new DataSnapshot(
                previous.generation() + 1, gods, offeringValidators, monuments, effects, compiled, compiledValidators,
                sacredSites, quests, omens, orders));
        RunicGodsMod.LOGGER.info("[RunicGods] DataManager: committed generation {} — {} gods, {} validators, {} sites, {} quests, {} omens, {} orders",
                committed.generation(), committed.gods().size(), committed.offeringValidators().size(),
                committed.sacredSites().size(), committed.quests().size(), committed.omens().size(), committed.orders().size());
        return committed;
    }

    /** Test/command hook: replaces only the god set, still as one atomic swap. */
    public static void setGods(Map<ResourceLocation, GodDefinition> data) {
        DataSnapshot committed = SNAPSHOT.updateAndGet(previous -> new DataSnapshot(
                previous.generation() + 1, data, previous.offeringValidators(),
                previous.monuments(), previous.effects(), previous.compiled(), previous.compiledValidators(),
                previous.sacredSites(), previous.quests(), previous.omens(), previous.orders()));
        RunicGodsMod.LOGGER.info("[RunicGods] DataManager: stored {} god definitions. Keys: {}",
                data.size(), data.keySet());
        RunicGodsMod.LOGGER.debug("[RunicGods] DataManager: generation now {}", committed.generation());
    }
}
