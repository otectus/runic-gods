package com.otectus.runic_gods.data.loader;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.EffectDefinition;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.GodRenderData;
import com.otectus.runic_gods.data.MonumentDefinition;
import com.otectus.runic_gods.data.OfferingValidatorDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.data.validation.Diagnostic;
import com.otectus.runic_gods.data.validation.ContentCompiler;
import com.otectus.runic_gods.data.validation.GodDefinitionValidator;
import com.otectus.runic_gods.effect.EffectProfileCache;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.network.SyncGodRenderDataPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import com.otectus.runic_gods.offering.OfferingValidatorRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * The mod's only datapack reload listener.
 *
 * Forge cannot order independent listeners into one atomic commit, so every
 * directory (gods, offering validators, monuments, effects and devotion) is
 * scanned and parsed in a single pass and published as one
 * {@link com.otectus.runic_gods.data.DataSnapshot}. A validator error in strict
 * mode aborts the whole commit — the previous snapshot stays live rather than
 * the world running on a partially replaced dataset.
 */
public class RunicGodsReloadListener extends SimplePreparableReloadListener<RunicGodsReloadListener.RawData> {

    private static final String GODS_DIR = "runic_gods/gods";
    private static final String VALIDATORS_DIR = "runic_gods/offering_validators";
    private static final String MONUMENTS_DIR = "runic_gods/monuments";
    private static final String EFFECTS_DIR = "runic_gods/effects";
    private static final String DEVOTION_DIR = "runic_gods/devotion";
    private static final String SACRED_SITES_DIR = "runic_gods/sacred_sites";
    private static final String QUESTS_DIR = "runic_gods/quests";
    private static final String OMENS_DIR = "runic_gods/omens";
    private static final String ORDERS_DIR = "runic_gods/orders";

    private final Gson gson;
    private final Supplier<GodDefinitionValidator> validatorFactory;
    private final Supplier<ContentCompiler> compilerFactory;
    private final BooleanSupplier strictMode;

    public RunicGodsReloadListener(Gson gson) {
        this(gson, GodDefinitionValidator::production,
                () -> new ContentCompiler(ContentCompiler.Lookups.production()),
                RunicGodsReloadListener::strictValidation);
    }

    /** Test seam: production() needs live Forge registries a unit test has not got. */
    RunicGodsReloadListener(Gson gson, Supplier<GodDefinitionValidator> validatorFactory,
                            BooleanSupplier strictMode) {
        this(gson, validatorFactory, ContentCompiler::permissive, strictMode);
    }

    RunicGodsReloadListener(Gson gson, Supplier<GodDefinitionValidator> validatorFactory,
                            Supplier<ContentCompiler> compilerFactory, BooleanSupplier strictMode) {
        this.gson = gson;
        this.validatorFactory = validatorFactory;
        this.compilerFactory = compilerFactory;
        this.strictMode = strictMode;
    }

    /** Raw JSON for every directory, gathered before anything is parsed. */
    public record RawData(
            Map<ResourceLocation, JsonElement> gods,
            Map<ResourceLocation, JsonElement> offeringValidators,
            Map<ResourceLocation, JsonElement> monuments,
            Map<ResourceLocation, JsonElement> effects,
            Map<ResourceLocation, JsonElement> devotion,
            Map<ResourceLocation, JsonElement> sacredSites,
            Map<ResourceLocation, JsonElement> quests,
            Map<ResourceLocation, JsonElement> omens,
            Map<ResourceLocation, JsonElement> orders,
            int scanErrors
    ) {
        public RawData(Map<ResourceLocation, JsonElement> gods,
                       Map<ResourceLocation, JsonElement> offeringValidators,
                       Map<ResourceLocation, JsonElement> monuments,
                       Map<ResourceLocation, JsonElement> effects) {
            this(gods, offeringValidators, monuments, effects, Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), 0);
        }

        public RawData(Map<ResourceLocation, JsonElement> gods,
                       Map<ResourceLocation, JsonElement> offeringValidators,
                       Map<ResourceLocation, JsonElement> monuments,
                       Map<ResourceLocation, JsonElement> effects,
                       int scanErrors) {
            this(gods, offeringValidators, monuments, effects, Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), scanErrors);
        }

        public RawData(Map<ResourceLocation, JsonElement> gods,
                       Map<ResourceLocation, JsonElement> offeringValidators,
                       Map<ResourceLocation, JsonElement> monuments,
                       Map<ResourceLocation, JsonElement> effects,
                       Map<ResourceLocation, JsonElement> devotion,
                       int scanErrors) {
            this(gods, offeringValidators, monuments, effects, devotion, Map.of(), Map.of(), Map.of(), Map.of(), scanErrors);
        }
    }

    @Override
    protected RawData prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
        int[] errors = {0};
        var gods = scan(resourceManager, GODS_DIR, errors);
        var validators = scan(resourceManager, VALIDATORS_DIR, errors);
        var monuments = scan(resourceManager, MONUMENTS_DIR, errors);
        var effects = scan(resourceManager, EFFECTS_DIR, errors);
        var devotion = scan(resourceManager, DEVOTION_DIR, errors);
        var sacredSites = scan(resourceManager, SACRED_SITES_DIR, errors);
        var quests = scan(resourceManager, QUESTS_DIR, errors);
        var omens = scan(resourceManager, OMENS_DIR, errors);
        var orders = scan(resourceManager, ORDERS_DIR, errors);
        return new RawData(gods, validators, monuments, effects, devotion, sacredSites, quests, omens, orders, errors[0]);
    }

    private Map<ResourceLocation, JsonElement> scan(ResourceManager resourceManager, String directory, int[] errors) {
        Map<ResourceLocation, JsonElement> out = new HashMap<>();
        // Vanilla scanDirectory logs syntax/IO failures and discards them. Retain
        // their count so strict reload cannot silently delete a broken definition.
        resourceManager.listResources(directory, id -> id.getPath().endsWith(".json")).forEach((file, resource) -> {
            try (var reader = resource.openAsReader()) {
                String path = file.getPath();
                var id = ResourceLocation.fromNamespaceAndPath(file.getNamespace(),
                        path.substring(directory.length() + 1, path.length() - 5));
                JsonElement value = gson.fromJson(reader, JsonElement.class);
                if (value == null || value.isJsonNull()) throw new IllegalArgumentException("empty JSON definition");
                out.put(id, value);
            } catch (Exception ex) {
                errors[0]++;
                RunicGodsMod.LOGGER.error("runic_gods data: cannot read {}: {}", file, ex.getMessage());
            }
        });
        return out;
    }

    @Override
    protected void apply(RawData raw, ResourceManager resourceManager, ProfilerFiller profiler) {
        var gods = RunicGodsJsonLoader.parseAll("god", raw.gods(), GodDefinition::fromJson);
        var validators = RunicGodsJsonLoader.parseAll(
                "offering validator", raw.offeringValidators(), OfferingValidatorDefinition::fromJson);
        var monuments = RunicGodsJsonLoader.parseAll("monument", raw.monuments(), MonumentDefinition::fromJson);
        var effects = RunicGodsJsonLoader.parseAll("effect", raw.effects(), EffectDefinition::fromJson);
        var sacredSites = RunicGodsJsonLoader.parseAll("sacred site", raw.sacredSites(),
                com.otectus.runic_gods.site.SacredSiteDefinition::fromJson);
        var quests = RunicGodsJsonLoader.parseAll("quest", raw.quests(),
                com.otectus.runic_gods.quest.DivineQuestDefinition::fromJson);
        var omens = RunicGodsJsonLoader.parseAll("omen", raw.omens(),
                com.otectus.runic_gods.omen.OmenDefinition::fromJson);
        var orders = RunicGodsJsonLoader.parseAll("order", raw.orders(),
                com.otectus.runic_gods.order.ReligiousOrderDefinition::fromJson);

        boolean strict = strictMode.getAsBoolean();
        int parseErrors = raw.scanErrors() + gods.errors() + validators.errors() + monuments.errors() + effects.errors();
        if (sacredSites.errors() + quests.errors() + omens.errors() + orders.errors() > 0) {
            RunicGodsMod.LOGGER.warn("runic_gods data: skipped malformed Living Pantheon entries (sites={}, quests={}, omens={}, orders={})",
                    sacredSites.errors(), quests.errors(), omens.errors(), orders.errors());
        }

        // An offering validator naming an unimplemented type is a load-time
        // error for that definition, not something to fall back on silently.
        Map<ResourceLocation, OfferingValidatorDefinition> acceptedValidators = new HashMap<>();
        for (Map.Entry<ResourceLocation, OfferingValidatorDefinition> entry : validators.values().entrySet()) {
            if (OfferingValidatorRegistry.isSupportedType(entry.getValue())) {
                acceptedValidators.put(entry.getKey(), entry.getValue());
            }
        }

        GodDefinitionValidator validator = validatorFactory.get();
        List<Diagnostic> diagnostics = new ArrayList<>();
        int godErrors = gods.values().size() > 512 ? 1 : 0;
        if (godErrors > 0) RunicGodsMod.LOGGER.error("runic_gods data: at most 512 gods may be synchronized");
        int warnings = 0;

        for (Map.Entry<ResourceLocation, GodDefinition> entry : gods.values().entrySet()) {
            List<Diagnostic> found = validator.validate(entry.getKey(), entry.getValue());
            for (Diagnostic diagnostic : found) {
                if (diagnostic.isError()) {
                    godErrors++;
                    RunicGodsMod.LOGGER.error(diagnostic.format());
                } else {
                    warnings++;
                    RunicGodsMod.LOGGER.warn(diagnostic.format());
                }
            }
            diagnostics.addAll(found);
        }

        // The worship half: favor, prayer, grace, offering rules, every blessing
        // effect, every ritual, the weapon ability and the apostasy definition.
        ContentCompiler.Result compiled = compilerFactory.get().compile(gods.values(), validators.values(),
                raw.devotion());
        int validatorErrors = 0;
        for (Diagnostic diagnostic : compiled.diagnostics()) {
            if (diagnostic.isError()) {
                if (validators.values().containsKey(diagnostic.godId())) {
                    validatorErrors++;
                } else {
                    godErrors++;
                }
                RunicGodsMod.LOGGER.error(diagnostic.format());
            } else {
                warnings++;
                RunicGodsMod.LOGGER.warn(diagnostic.format());
            }
        }
        diagnostics.addAll(compiled.diagnostics());

        RunicGodsDataManager.setLastDiagnostics(diagnostics);

        // Degraded mode still must publish a snapshot that every client can
        // receive. Validate with the real encoder before changing live state.
        if (!canSynchronize(gods.values())) {
            RunicGodsMod.LOGGER.error("runic_gods data: render synchronization is unsafe — keeping generation {}",
                    RunicGodsDataManager.getSnapshot().generation());
            return;
        }
        if (strict && (parseErrors > 0 || godErrors > 0 || validatorErrors > 0)) {
            RunicGodsMod.LOGGER.error(
                    "runic_gods data: strict validation failed ({} parse errors, {} god errors, {} validator errors) — keeping generation {}",
                    parseErrors, godErrors, validatorErrors, RunicGodsDataManager.getSnapshot().generation());
            return;
        }

        RunicGodsMod.LOGGER.info("runic_gods data: loaded {} gods, {} warnings", gods.values().size(), warnings);

        RunicGodsDataManager.commit(
                gods.values(), Map.copyOf(acceptedValidators), monuments.values(), effects.values(),
                compiled.gods(), compiled.validators(),
                sacredSites.values(), quests.values(), omens.values(), orders.values());

        // Everything derived from the snapshot we just replaced goes with it:
        // effect profiles, and previews quoted against the old definitions.
        EffectProfileCache.onSnapshotChanged();
        com.otectus.runic_gods.monument.PendingConfirmation.clearAll();
        ContentReconciler.afterCommit();

        // Broadcast updated render data to all connected clients. Throwable,
        // not Exception: outside a running game the channel class does not even
        // initialise, and a reload must not fail on that.
        try {
            ModNetwork.broadcastGodRenderData();
        } catch (Throwable ignored) {
            // Network may not be ready during initial load
        }
    }

    private static boolean canSynchronize(Map<ResourceLocation, GodDefinition> gods) {
        if (gods.size() > 512) return false;
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            Map<ResourceLocation, GodRenderData> renderData = new HashMap<>();
            gods.forEach((id, god) -> renderData.put(id, GodRenderData.from(god)));
            SyncGodRenderDataPacket.encode(new SyncGodRenderDataPacket(renderData), buffer);
            return true;
        } catch (RuntimeException ex) {
            RunicGodsMod.LOGGER.error("runic_gods data: invalid render snapshot: {}", ex.getMessage());
            return false;
        } finally {
            buffer.release();
        }
    }

    /** Defaults to strict when the config has not been loaded yet (e.g. during data generation). */
    private static boolean strictValidation() {
        try {
            return RunicGodsConfig.COMMON.strictDataValidation.get();
        } catch (Exception ex) {
            return true;
        }
    }
}
