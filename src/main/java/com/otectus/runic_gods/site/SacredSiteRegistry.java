package com.otectus.runic_gods.site;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Persistent world registry of Sacred Sites (Roadside Shrines, Temple Sanctuaries,
 * and player- or pack-registered holy grounds). Every site owns a stable UUID
 * identity so discoveries, pilgrimages, rituals, settlement patronage, and temple
 * avatar summons stay coherent across restarts and existing-world upgrades.
 */
public final class SacredSiteRegistry {

    public enum SiteKind {
        SHRINE,
        TEMPLE,
        SANCTUARY,
        CUSTOM;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static SiteKind parse(String raw) {
            if (raw == null) return SHRINE;
            for (SiteKind kind : values()) {
                if (kind.name().equalsIgnoreCase(raw)) return kind;
            }
            return SHRINE;
        }
    }

    public record Record(
            UUID siteId,
            String godId,
            SiteKind kind,
            String dimension,
            BlockPos center,
            int radius,
            String siteName,
            long registeredTick,
            long lastSummonTick,
            Set<UUID> discoveredBy
    ) {
        public Record {
            discoveredBy = Collections.unmodifiableSet(new LinkedHashSet<>(discoveredBy));
        }

        public boolean contains(String dim, BlockPos pos) {
            if (!dimension.equals(dim)) return false;
            int dx = pos.getX() - center.getX();
            int dz = pos.getZ() - center.getZ();
            int dy = Math.abs(pos.getY() - center.getY());
            return dx * dx + dz * dz <= radius * radius && dy <= Math.max(12, radius);
        }

        public BoundingBox bounds() {
            return new BoundingBox(
                    center.getX() - radius, center.getY() - 6, center.getZ() - radius,
                    center.getX() + radius, center.getY() + 18, center.getZ() + radius);
        }

        public Record withDiscovery(UUID player) {
            Set<UUID> next = new LinkedHashSet<>(discoveredBy);
            next.add(player);
            return new Record(siteId, godId, kind, dimension, center, radius, siteName, registeredTick, lastSummonTick, next);
        }

        public Record withLastSummonTick(long tick) {
            return new Record(siteId, godId, kind, dimension, center, radius, siteName, registeredTick, tick, discoveredBy);
        }

        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("SiteId", siteId);
            tag.putString("GodId", godId);
            tag.putString("Kind", kind.name());
            tag.putString("Dim", dimension);
            tag.putInt("X", center.getX());
            tag.putInt("Y", center.getY());
            tag.putInt("Z", center.getZ());
            tag.putInt("Radius", radius);
            if (siteName != null && !siteName.isEmpty()) {
                tag.putString("Name", siteName);
            }
            tag.putLong("RegisteredTick", registeredTick);
            tag.putLong("LastSummonTick", lastSummonTick);
            if (!discoveredBy.isEmpty()) {
                ListTag list = new ListTag();
                for (UUID id : discoveredBy) {
                    list.add(StringTag.valueOf(id.toString()));
                }
                tag.put("DiscoveredBy", list);
            }
            return tag;
        }

        @Nullable
        public static Record load(CompoundTag tag) {
            if (!tag.hasUUID("SiteId") || !tag.contains("GodId", Tag.TAG_STRING)
                    || !tag.contains("Dim", Tag.TAG_STRING)) {
                return null;
            }
            Set<UUID> seen = new LinkedHashSet<>();
            if (tag.contains("DiscoveredBy", Tag.TAG_LIST)) {
                ListTag list = tag.getList("DiscoveredBy", Tag.TAG_STRING);
                for (int i = 0; i < list.size(); i++) {
                    try {
                        seen.add(UUID.fromString(list.getString(i)));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
            return new Record(
                    tag.getUUID("SiteId"),
                    tag.getString("GodId"),
                    SiteKind.parse(tag.getString("Kind")),
                    tag.getString("Dim"),
                    new BlockPos(tag.getInt("X"), tag.getInt("Y"), tag.getInt("Z")),
                    Math.max(4, Math.min(64, tag.contains("Radius") ? tag.getInt("Radius") : 14)),
                    tag.getString("Name"),
                    Math.max(0L, tag.getLong("RegisteredTick")),
                    Math.max(0L, tag.getLong("LastSummonTick")),
                    seen);
        }
    }

    private final Map<UUID, Record> sites = new LinkedHashMap<>();

    public Collection<Record> all() {
        return Collections.unmodifiableCollection(sites.values());
    }

    public int size() {
        return sites.size();
    }

    public Optional<Record> get(UUID siteId) {
        return Optional.ofNullable(sites.get(siteId));
    }

    public Optional<Record> findAt(String dimension, BlockPos pos) {
        for (Record site : sites.values()) {
            if (site.contains(dimension, pos)) {
                return Optional.of(site);
            }
        }
        return Optional.empty();
    }

    /** Deduplicates registrations near the same anchor so reloading chunks never creates duplicates. */
    public Optional<Record> findNear(String dimension, BlockPos pos, int withinBlocks) {
        double maxSq = (double) withinBlocks * withinBlocks;
        Record best = null;
        double bestDist = Double.MAX_VALUE;
        for (Record site : sites.values()) {
            if (!site.dimension().equals(dimension)) continue;
            double dist = site.center().distSqr(pos);
            if (dist <= maxSq && dist < bestDist) {
                bestDist = dist;
                best = site;
            }
        }
        return Optional.ofNullable(best);
    }

    public List<Record> sitesForGod(String godId) {
        List<Record> out = new ArrayList<>();
        for (Record site : sites.values()) {
            if (site.godId().equals(godId)) {
                out.add(site);
            }
        }
        return out;
    }

    public Optional<Record> nearest(String godId, String dimension, BlockPos from, @Nullable SiteKind requiredKind) {
        Record best = null;
        double bestDist = Double.MAX_VALUE;
        for (Record site : sites.values()) {
            if (!site.dimension().equals(dimension)) continue;
            if (godId != null && !godId.isEmpty() && !site.godId().equals(godId)) continue;
            if (requiredKind != null && site.kind() != requiredKind) continue;
            double dist = site.center().distSqr(from);
            if (dist < bestDist) {
                bestDist = dist;
                best = site;
            }
        }
        return Optional.ofNullable(best);
    }

    public Record registerOrGet(UUID preferredId, String godId, SiteKind kind, String dimension,
                                BlockPos center, int radius, String siteName, long nowTick) {
        Optional<Record> existingById = preferredId == null ? Optional.empty() : get(preferredId);
        if (existingById.isPresent()) {
            return existingById.get();
        }
        Optional<Record> existingNear = findNear(dimension, center, Math.max(8, radius / 2));
        if (existingNear.isPresent() && existingNear.get().godId().equals(godId)) {
            return existingNear.get();
        }
        UUID id = preferredId != null ? preferredId : UUID.randomUUID();
        Record created = new Record(id, godId, kind, dimension, center.immutable(),
                Math.max(6, Math.min(64, radius)), siteName == null ? "" : siteName, nowTick, 0L, Set.of());
        sites.put(id, created);
        return created;
    }

    public void put(Record record) {
        sites.put(record.siteId(), record);
    }

    public boolean remove(UUID siteId) {
        return sites.remove(siteId) != null;
    }

    public void clear() {
        sites.clear();
    }

    public ListTag save() {
        ListTag list = new ListTag();
        for (Record record : sites.values()) {
            list.add(record.save());
        }
        return list;
    }

    public void load(ListTag list) {
        sites.clear();
        if (list == null) return;
        for (int i = 0; i < list.size(); i++) {
            Record loaded = Record.load(list.getCompound(i));
            if (loaded != null) {
                sites.put(loaded.siteId(), loaded);
            }
        }
    }
}
