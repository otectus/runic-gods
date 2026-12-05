package com.otectus.runic_gods.boss;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What each player actually did over one encounter: damage landed (their own,
 * their projectiles', their pets' and their summons'), support given to the
 * other fighters (healing missing health, beneficial effects), time spent in
 * the arena, and damage taken from the avatar. The death pass reads it back, so
 * a reward answers to a contribution rather than to standing in the right box
 * at the right moment. Saved with the boss, because an encounter outlives a
 * reload; cleared when the encounter resets.
 *
 * Eligibility: damage of at least {@code damageFraction} of the boss's health
 * (1% by default) or support worth {@link #supportThreshold}, plus enough
 * presence. Spectators and creative players are never eligible.
 */
public final class ParticipationLedger {

    /** The default share of the boss's max health a fighter must land. */
    public static final float DEFAULT_DAMAGE_FRACTION = 0.01f;
    /** Floor on that share, so a very small boss still asks for a real hit. */
    public static final float MIN_DAMAGE_ABSOLUTE = 1.0f;
    /** Support at least this much healing (or equivalent) counts as taking part. */
    public static final float MIN_SUPPORT_ABSOLUTE = 4.0f;

    private static final String LEDGER_KEY = "Participation";
    private static final String PLAYER_KEY = "Player";
    private static final String DAMAGE_KEY = "Damage";

    private final Map<UUID, Float> damage = new HashMap<>();
    private final Map<UUID, Float> support = new HashMap<>();
    private final Map<UUID, Integer> presence = new HashMap<>();
    private final Map<UUID, Long> lastSeen = new HashMap<>();
    private final Map<UUID, Float> taken = new HashMap<>();

    /** Credits {@code amount} of damage to a player. Non-positive amounts are ignored. */
    public void record(UUID playerId, float amount) {
        if (playerId == null || !(amount > 0.0f)) return;
        damage.merge(playerId, amount, Float::sum);
    }

    /** Credits support (healing points, or an effect's worth) given to another fighter. */
    public void recordSupport(UUID playerId, float amount) {
        if (playerId == null || !(amount > 0.0f)) return;
        support.merge(playerId, amount, Float::sum);
    }

    /** A player was present in the arena for {@code ticks} ticks ending at {@code now}. */
    public void recordPresence(UUID playerId, int ticks, long now) {
        if (playerId == null || ticks <= 0) return;
        presence.merge(playerId, ticks, Integer::sum);
        lastSeen.put(playerId, now);
    }

    /** Damage the avatar dealt to a player, for the flawless-victory record. */
    public void recordTaken(UUID playerId, float amount) {
        if (playerId == null || !(amount > 0.0f)) return;
        taken.merge(playerId, amount, Float::sum);
    }

    /** Total damage this player has landed on the boss. */
    public float damageBy(UUID playerId) {
        return damage.getOrDefault(playerId, 0.0f);
    }

    public float supportBy(UUID playerId) {
        return support.getOrDefault(playerId, 0.0f);
    }

    public int presenceTicks(UUID playerId) {
        return presence.getOrDefault(playerId, 0);
    }

    public long lastSeen(UUID playerId) {
        return lastSeen.getOrDefault(playerId, Long.MIN_VALUE);
    }

    public float takenBy(UUID playerId) {
        return taken.getOrDefault(playerId, 0.0f);
    }

    /** Damage every player has landed together. */
    public float total() {
        float sum = 0.0f;
        for (float value : damage.values()) sum += value;
        return sum;
    }

    public boolean isEmpty() {
        return damage.isEmpty() && support.isEmpty();
    }

    /** The damage bar a player has to clear on a boss of this size, at the default share. */
    public static float threshold(float bossMaxHealth) {
        return threshold(bossMaxHealth, DEFAULT_DAMAGE_FRACTION);
    }

    public static float threshold(float bossMaxHealth, float fraction) {
        return Math.max(MIN_DAMAGE_ABSOLUTE, bossMaxHealth * fraction);
    }

    /** Support that counts as taking part: two percent of the boss's health in healing, at least two hearts. */
    public static float supportThreshold(float bossMaxHealth) {
        return Math.max(MIN_SUPPORT_ABSOLUTE, bossMaxHealth * 0.02f);
    }

    /** True when this player fought or supported enough to be owed a share. */
    public boolean qualifies(UUID playerId, float bossMaxHealth) {
        return qualifies(playerId, bossMaxHealth, DEFAULT_DAMAGE_FRACTION);
    }

    public boolean qualifies(UUID playerId, float bossMaxHealth, float fraction) {
        return damageBy(playerId) >= threshold(bossMaxHealth, fraction)
                || supportBy(playerId) >= supportThreshold(bossMaxHealth);
    }

    /**
     * Whether this player is owed a share: they cleared a bar, and they are
     * playing the fight rather than watching it or standing over it in creative.
     */
    public boolean isRewardable(UUID playerId, float bossMaxHealth, boolean spectator,
                                boolean creative) {
        if (spectator || creative) return false;
        return qualifies(playerId, bossMaxHealth);
    }

    /** The full rule: a contribution over the bar, and at least {@code minPresenceTicks} in the arena. */
    public boolean eligible(UUID playerId, float bossMaxHealth, float fraction, int minPresenceTicks) {
        return qualifies(playerId, bossMaxHealth, fraction) && presenceTicks(playerId) >= minPresenceTicks;
    }

    /** Every player over a bar, in no particular order. */
    public List<UUID> qualifying(float bossMaxHealth) {
        List<UUID> out = new ArrayList<>();
        for (UUID id : candidates()) {
            if (qualifies(id, bossMaxHealth)) out.add(id);
        }
        return out;
    }

    /** Everyone who contributed anything. */
    public Set<UUID> candidates() {
        Set<UUID> ids = new LinkedHashSet<>(damage.keySet());
        ids.addAll(support.keySet());
        return ids;
    }

    /** True when this player is part of the fight in any way. */
    public boolean involves(UUID playerId) {
        return damage.containsKey(playerId) || support.containsKey(playerId) || presence.containsKey(playerId);
    }

    public void clear() {
        damage.clear();
        support.clear();
        presence.clear();
        lastSeen.clear();
        taken.clear();
    }

    public void save(CompoundTag tag) {
        ListTag list = new ListTag();
        Set<UUID> ids = new LinkedHashSet<>(candidates());
        ids.addAll(presence.keySet());
        ids.addAll(taken.keySet());
        for (UUID id : ids) {
            CompoundTag entryTag = new CompoundTag();
            entryTag.putUUID(PLAYER_KEY, id);
            entryTag.putFloat(DAMAGE_KEY, damageBy(id));
            entryTag.putFloat("Support", supportBy(id));
            entryTag.putInt("Presence", presenceTicks(id));
            if (lastSeen.containsKey(id)) entryTag.putLong("LastSeen", lastSeen.get(id));
            entryTag.putFloat("Taken", takenBy(id));
            list.add(entryTag);
        }
        tag.put(LEDGER_KEY, list);
    }

    public void load(CompoundTag tag) {
        clear();
        if (tag == null || !tag.contains(LEDGER_KEY, Tag.TAG_LIST)) return;
        ListTag list = tag.getList(LEDGER_KEY, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entryTag = list.getCompound(i);
            if (!entryTag.hasUUID(PLAYER_KEY)) continue;
            UUID id = entryTag.getUUID(PLAYER_KEY);
            record(id, entryTag.getFloat(DAMAGE_KEY));
            recordSupport(id, entryTag.getFloat("Support"));
            int ticks = entryTag.getInt("Presence");
            if (ticks > 0) presence.put(id, ticks);
            if (entryTag.contains("LastSeen")) lastSeen.put(id, entryTag.getLong("LastSeen"));
            recordTaken(id, entryTag.getFloat("Taken"));
        }
    }
}
