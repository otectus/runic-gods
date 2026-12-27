package com.otectus.runic_gods.order;

import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.site.SacredSiteRegistry;
import com.otectus.runic_gods.worldstate.GodWorldState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Optional settlement-level religious patronage. Recognizes settlements near
 * Sacred Sites or Monuments using authoritative external settlement APIs
 * (MCAKingdoms / Townstead) when available, or vanilla village bells in
 * standalone worlds, without ever altering native villager AI or ownership.
 * Deduplicates by persistent Sacred Site UUID so repeated altar visits never
 * inflate shrine counts or settlement devotion.
 */
public final class SettlementFaithService {

    private static final int VILLAGE_SCAN_RADIUS = 96;

    private SettlementFaithService() {
    }

    public static boolean enabled() {
        try {
            return RunicGodsConfig.SERVER.settlementPatronageEnabled.get();
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** Called when a Sacred Site is registered or consecrated near a settlement. */
    public static void noteSacredSite(ServerLevel level, SacredSiteRegistry.Record site) {
        if (!enabled() || level.getServer() == null) return;
        String dim = level.dimension().location().toString();
        String siteIdStr = site.siteId().toString();
        GodWorldState state = GodWorldState.get(level.getServer());

        // 1. Prefer authoritative external settlement IDs (MCAKingdoms or Townstead) if installed
        Optional<ExternalSettlement> external = resolveExternalSettlement(level, site.center());
        if (external.isPresent()) {
            ExternalSettlement ext = external.get();
            recordPatronage(state, ext.key(), ext.name(), dim, ext.center(), site.godId(),
                    siteIdStr, level.getServer().overworld().getGameTime());
            return;
        }

        // 2. Standalone fallback: check for a vanilla village Meeting/Bell POI within 96 blocks
        Optional<BlockPos> bell = level.getPoiManager().findClosest(
                holder -> holder.is(PoiTypes.MEETING), site.center(), VILLAGE_SCAN_RADIUS, PoiManager.Occupancy.ANY);
        if (bell.isPresent()) {
            BlockPos bellPos = bell.get();
            String key = "village:" + dim + ":" + (bellPos.getX() >> 6) + ":" + (bellPos.getZ() >> 6);
            recordPatronage(state, key, "Settlement (" + bellPos.getX() + ", " + bellPos.getZ() + ")",
                    dim, bellPos, site.godId(), siteIdStr, level.getServer().overworld().getGameTime());
        }
    }

    private static void recordPatronage(GodWorldState state, String key, String name, String dim,
                                        BlockPos center, String godId, String siteIdStr, long nowTick) {
        Optional<SettlementFaithRegistry.Entry> existingOpt = state.settlements().get(key);
        if (existingOpt.isPresent() && existingOpt.get().recognizedSiteIds().contains(siteIdStr)) {
            return; // Already counted this Sacred Site; idempotent.
        }
        Set<String> siteIds = new LinkedHashSet<>();
        if (existingOpt.isPresent()) {
            siteIds.addAll(existingOpt.get().recognizedSiteIds());
        }
        siteIds.add(siteIdStr);
        int devotion = existingOpt.map(e -> e.devotionScore() + 10).orElse(10);
        int shrines = existingOpt.map(e -> Math.max(siteIds.size(), e.recognizedShrines() + 1)).orElse(1);
        String patron = existingOpt.map(SettlementFaithRegistry.Entry::patronGodId).orElse(godId);
        state.settlements().put(new SettlementFaithRegistry.Entry(
                key, name, dim, center.immutable(), patron, OrderService.orderIdForGod(patron),
                devotion, shrines, nowTick, siteIds));
        state.setDirty();
    }

    public static Optional<SettlementFaithRegistry.Entry> findAt(ServerLevel level, BlockPos pos) {
        if (!enabled() || level.getServer() == null) return Optional.empty();
        GodWorldState state = GodWorldState.get(level.getServer());
        Optional<ExternalSettlement> ext = resolveExternalSettlement(level, pos);
        if (ext.isPresent()) {
            Optional<SettlementFaithRegistry.Entry> byKey = state.settlements().get(ext.get().key());
            if (byKey.isPresent()) return byKey;
        }
        return state.settlements().findNear(level.dimension().location().toString(), pos, VILLAGE_SCAN_RADIUS);
    }

    public record ExternalSettlement(String key, String name, BlockPos center) {
    }

    private static Optional<ExternalSettlement> resolveExternalSettlement(ServerLevel level, BlockPos pos) {
        Optional<ExternalSettlement> mca = com.otectus.runic_gods.compat.mca.McaEcosystemCompat.findKingdomSettlement(level, pos);
        if (mca.isPresent()) return mca;
        return com.otectus.runic_gods.compat.mca.TownsteadCompat.findVillage(level, pos);
    }
}
