package com.otectus.runic_gods.client.vfx;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.client.ClientGodDataCache;
import com.otectus.runic_gods.vfx.VfxProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Resource-pack profiles with a server-selected, synchronized datapack profile reference. */
@EventBusSubscriber(modid = RunicGodsMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class VfxProfiles extends SimpleJsonResourceReloadListener {
    private static final VfxProfile FALLBACK = new VfxProfile(VfxProfile.FALLBACK, Map.of());
    private static Map<ResourceLocation, VfxProfile> profiles = Map.of();
    private static final Map<String, VfxProfile> RESOLVED = new HashMap<>();
    /** The one alias table, shared with the identity colours, so a legacy god's colours and effects agree. */
    private static final Map<String, String> ALIASES = com.otectus.runic_gods.util.DomainColors.ALIASES;

    private VfxProfiles() { super(new Gson(), "vfx"); }

    @SubscribeEvent
    public static void register(RegisterClientReloadListenersEvent event) { event.registerReloadListener(new VfxProfiles()); }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> resources, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, VfxProfile> next = new HashMap<>();
        for (var entry : resources.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            if (next.size() >= 256) break;
            try { next.put(entry.getKey(), VfxProfile.parse(entry.getValue().getAsJsonObject())); }
            catch (RuntimeException error) { RunicGodsMod.LOGGER.warn("Rejected VFX profile {}: {}", entry.getKey(), error.getMessage()); }
        }
        profiles = Map.copyOf(next);
        clearResolved();
        DivineVfxEngine.reset();
    }

    public static VfxProfile resolve(String god, String domain) {
        String key = god + '|' + domain;
        VfxProfile cached = RESOLVED.get(key);
        if (cached != null) return cached;
        ResourceLocation godId = ResourceLocation.tryParse(god);
        var data = godId == null ? null : ClientGodDataCache.get(godId);
        VfxProfile result = data == null || data.vfxProfile() == null ? null : profiles.get(data.vfxProfile());
        if (result == null && godId != null) result = profiles.get(godId);
        String normalized = domain.toLowerCase(Locale.ROOT);
        if (result == null) result = profiles.get(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID,
                "domains/" + ALIASES.getOrDefault(normalized, normalized.matches("[a-z0-9_./-]+") ? normalized : "default")));
        if (result == null) result = profiles.getOrDefault(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "default"), FALLBACK);
        if (RESOLVED.size() < 512) RESOLVED.put(key, result);
        return result;
    }

    public static void clearResolved() { RESOLVED.clear(); }
}
