package com.otectus.runic_gods.capability;

import com.otectus.runic_gods.offering.OfferingHistory;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class PlayerDivinityData {

    /**
     * The monument a binding raised, by identity. Position alone repeats across
     * dimensions and across a rebuilt altar, so the id is what is matched.
     */
    public record HomeMonument(UUID monumentId, String dimension, BlockPos pos, UUID bindingId) {
        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("Id", monumentId);
            tag.putString("Dim", dimension);
            tag.putInt("X", pos.getX());
            tag.putInt("Y", pos.getY());
            tag.putInt("Z", pos.getZ());
            if (bindingId != null) {
                tag.putUUID("Binding", bindingId);
            }
            return tag;
        }

        public static HomeMonument load(CompoundTag tag) {
            if (!tag.hasUUID("Id") || !tag.contains("Dim")) {
                return null;
            }
            return new HomeMonument(tag.getUUID("Id"), tag.getString("Dim"),
                    new BlockPos(tag.getInt("X"), tag.getInt("Y"), tag.getInt("Z")),
                    tag.hasUUID("Binding") ? tag.getUUID("Binding") : null);
        }
    }

    /**
     * Bumped whenever the persisted shape changes; an absent key reads as 0.
     * 3 (0.3.0): the play-time clock, home monument, devotion, offering and
     * evidence ledgers, rituals, mastery and the persisted trial.
     * 4 (0.4.0): divine quests, religious order standing, sacred-site
     * pilgrimages, weapon attunements and personal omen pacing.
     */
    public static final int CURRENT_SCHEMA = 4;

    private String chosenGodId;
    private float favor;
    private long lastPrayerEpochMs;
    private long lastOfferingEpochMs;
    private long lastFavorUpdateMs;
    private long lastSettledEpochMs;
    private BlessingState blessingState;
    private DivineTier currentTier;
    private long apostasyCooldownEndMs;
    private long latentCurseEndMs;
    private OfferingHistory offeringHistory;

    // Apostasy system fields
    private ScarData scarData;
    private String lastAbandonedGodId;
    private boolean inApostasyTrial;
    private int currentTrialPhase;
    private long trialPhaseStartMs;
    /** The persisted departure trial; null when none is running or awaiting recovery. */
    @org.jetbrains.annotations.Nullable
    private com.otectus.runic_gods.apostasy.TrialRecord trial;
    private String apostasyMonumentDimension;
    private int apostasyMonumentX;
    private int apostasyMonumentY;
    private int apostasyMonumentZ;
    private HomeMonument homeMonument;
    private final ClockState clock = new ClockState();
    private final EvidenceLedger evidence = new EvidenceLedger();
    private final com.otectus.runic_gods.devotion.DevotionState devotion =
            new com.otectus.runic_gods.devotion.DevotionState();
    private final com.otectus.runic_gods.monument.ritual.RitualState rituals =
            new com.otectus.runic_gods.monument.ritual.RitualState();
    private final com.otectus.runic_gods.offering.OfferingLedger offeringLedger =
            new com.otectus.runic_gods.offering.OfferingLedger();
    private final com.otectus.runic_gods.quest.DivineQuestState quests =
            new com.otectus.runic_gods.quest.DivineQuestState();
    private final com.otectus.runic_gods.order.OrderStandingState orders =
            new com.otectus.runic_gods.order.OrderStandingState();
    private final com.otectus.runic_gods.site.PilgrimageState pilgrimages =
            new com.otectus.runic_gods.site.PilgrimageState();
    private final com.otectus.runic_gods.item.AttunementState attunements =
            new com.otectus.runic_gods.item.AttunementState();
    private final com.otectus.runic_gods.omen.OmenPlayerState omens =
            new com.otectus.runic_gods.omen.OmenPlayerState();

    /** The schema this record was read at; CURRENT_SCHEMA for a new one. Not persisted. */
    private int loadedSchema = CURRENT_SCHEMA;
    /**
     * A record written by a newer build than this one. It is kept byte-for-byte
     * and written back unchanged, and every mutation is refused, so a downgrade
     * can never overwrite future data as if it were an empty old record.
     */
    private CompoundTag futureRaw;
    /**
     * Written once, when an older save is first migrated: the schema it came
     * from, when, and the original record verbatim - including favor above the
     * 0.3 cap, which settlement clamps but never forgets. Carried forward unchanged.
     */
    @Nullable
    private CompoundTag migrationRecord;

    /**
     * Which mob effects this mod applied and under whose name, as
     * {@code source|effect_id} keys. Removal is scoped to these, so a beacon,
     * a drunk potion or another mod's buff is never collateral.
     */
    private final Set<String> ownedEffectKeys = new LinkedHashSet<>();

    /**
     * Monument ability cooldowns as {@code god_id|ability_type} keys mapped to the
     * game tick the cooldown ends on. The player owns them rather than the block
     * entity, so breaking and replacing a monument cannot hand back a free use.
     */
    private final Map<String, Long> monumentCooldownEndTicks = new LinkedHashMap<>();

    public PlayerDivinityData() {
        this.chosenGodId = null;
        this.favor = 0.0f;
        this.lastPrayerEpochMs = 0L;
        this.lastOfferingEpochMs = 0L;
        this.lastFavorUpdateMs = System.currentTimeMillis();
        this.lastSettledEpochMs = this.lastFavorUpdateMs;
        this.blessingState = BlessingState.UNBOUND;
        this.currentTier = DivineTier.NONE;
        this.apostasyCooldownEndMs = 0L;
        this.latentCurseEndMs = 0L;
        this.offeringHistory = new OfferingHistory();
        this.scarData = new ScarData();
        this.lastAbandonedGodId = null;
        this.inApostasyTrial = false;
        this.currentTrialPhase = 0;
        this.trialPhaseStartMs = 0L;
    }

    // Getters and setters
    public String getChosenGodId() {
        return chosenGodId;
    }

    public void setChosenGodId(String chosenGodId) {
        this.chosenGodId = chosenGodId;
    }

    public float getFavor() {
        return favor;
    }

    /** A non-finite favor is a corrupt value, not a number to clamp - it is dropped. */
    public void setFavor(float favor) {
        if (!Float.isFinite(favor)) {
            return;
        }
        this.favor = Math.max(0.0f, favor);
    }

    public void addFavor(float amount) {
        if (!Float.isFinite(amount)) {
            return;
        }
        setFavor(this.favor + amount);
    }

    public long getLastPrayerEpochMs() {
        return lastPrayerEpochMs;
    }

    public void setLastPrayerEpochMs(long lastPrayerEpochMs) {
        this.lastPrayerEpochMs = lastPrayerEpochMs;
    }

    public long getLastOfferingEpochMs() {
        return lastOfferingEpochMs;
    }

    public void setLastOfferingEpochMs(long lastOfferingEpochMs) {
        this.lastOfferingEpochMs = lastOfferingEpochMs;
    }

    /**
     * The instant decay was last charged up to. Only settlement advances it -
     * an ordinary action must never push it forward, or the elapsed decay it
     * skipped over is erased.
     */
    public long getLastSettledEpochMs() {
        return lastSettledEpochMs;
    }

    /** Settlement's only write. Never moves backwards. */
    public void advanceSettlement(long epochMs) {
        if (epochMs > this.lastSettledEpochMs) {
            this.lastSettledEpochMs = epochMs;
        }
    }

    public long getLastFavorUpdateMs() {
        return lastFavorUpdateMs;
    }

    public void setLastFavorUpdateMs(long lastFavorUpdateMs) {
        this.lastFavorUpdateMs = lastFavorUpdateMs;
    }

    public BlessingState getBlessingState() {
        return blessingState;
    }

    public void setBlessingState(BlessingState blessingState) {
        this.blessingState = blessingState;
    }

    public DivineTier getCurrentTier() {
        return currentTier;
    }

    public void setCurrentTier(DivineTier currentTier) {
        this.currentTier = currentTier;
    }

    public long getApostasyCooldownEndMs() {
        return apostasyCooldownEndMs;
    }

    public void setApostasyCooldownEndMs(long apostasyCooldownEndMs) {
        this.apostasyCooldownEndMs = apostasyCooldownEndMs;
    }

    public long getLatentCurseEndMs() {
        return latentCurseEndMs;
    }

    public void setLatentCurseEndMs(long latentCurseEndMs) {
        this.latentCurseEndMs = latentCurseEndMs;
    }

    public boolean isBound() {
        return chosenGodId != null && blessingState != BlessingState.UNBOUND;
    }

    public boolean canBind() {
        if (blessingState == BlessingState.UNBOUND) {
            return true;
        }
        if (blessingState == BlessingState.UNBOUND_COOLDOWN) {
            return faithCooldownRemainingMs(System.currentTimeMillis()) <= 0L;
        }
        return false;
    }

    /** Milliseconds until a faith-change cooldown ends, measured on this player's clock. */
    public long faithCooldownRemainingMs(long nowMs) {
        if (clock.mode() == com.otectus.runic_gods.config.MaintenanceClock.ONLINE) {
            return Math.max(0L, clock.faithCooldownEnd() - clock.onlineTicks()) * 50L;
        }
        return Math.max(0L, apostasyCooldownEndMs - nowMs);
    }

    /**
     * Whether a latent curse deadline exists at all, expired or not. Either clock
     * may hold it: an expired real-time curse carried across a switch to the
     * online clock keeps its past deadline so its expiry still runs exactly once.
     */
    public boolean hasCurseRecord() {
        return clock.curseEnd() > 0L || latentCurseEndMs > 0L;
    }

    /** Milliseconds until the latent curse ends, on whichever clock holds it. */
    public long curseRemainingMs(long nowMs) {
        if (clock.curseEnd() > 0L) {
            return Math.max(0L, clock.curseEnd() - clock.onlineTicks()) * 50L;
        }
        return Math.max(0L, latentCurseEndMs - nowMs);
    }

    /** Clears the curse deadline on both clocks. */
    public void clearCurseDeadline() {
        latentCurseEndMs = 0L;
        clock.setCurseEnd(0L);
    }

    public boolean hasActiveBlessings() {
        return blessingState == BlessingState.ACTIVE;
    }

    public boolean hasLatentCurse() {
        return hasCurseRecord() && curseRemainingMs(System.currentTimeMillis()) > 0L;
    }

    public OfferingHistory getOfferingHistory() {
        return offeringHistory;
    }

    // Apostasy system getters/setters
    public ScarData getScarData() {
        return scarData;
    }

    public String getLastAbandonedGodId() {
        return lastAbandonedGodId;
    }

    public void setLastAbandonedGodId(String lastAbandonedGodId) {
        this.lastAbandonedGodId = lastAbandonedGodId;
    }

    public boolean isInApostasyTrial() {
        return inApostasyTrial;
    }

    public void setInApostasyTrial(boolean inApostasyTrial) {
        this.inApostasyTrial = inApostasyTrial;
    }

    public int getCurrentTrialPhase() {
        return currentTrialPhase;
    }

    public void setCurrentTrialPhase(int currentTrialPhase) {
        this.currentTrialPhase = currentTrialPhase;
    }

    public long getTrialPhaseStartMs() {
        return trialPhaseStartMs;
    }

    public void setTrialPhaseStartMs(long trialPhaseStartMs) {
        this.trialPhaseStartMs = trialPhaseStartMs;
    }

    @org.jetbrains.annotations.Nullable
    public com.otectus.runic_gods.apostasy.TrialRecord getTrial() {
        return trial;
    }

    public void setTrial(@org.jetbrains.annotations.Nullable com.otectus.runic_gods.apostasy.TrialRecord trial) {
        this.trial = trial;
    }

    /** The live ledger of mod-applied mob effects; mutated only by the ledger. */
    public Set<String> getOwnedEffectKeys() {
        return ownedEffectKeys;
    }

    /** The live monument ability cooldown ledger; mutated only through the monument package. */
    public Map<String, Long> getMonumentCooldownEndTicks() {
        return monumentCooldownEndTicks;
    }

    /** The tick a monument ability cooldown ends on, or 0 when it has never been used. */
    public long getMonumentCooldownEndTick(String key) {
        Long end = monumentCooldownEndTicks.get(key);
        return end == null ? 0L : end;
    }

    public void setMonumentCooldownEndTick(String key, long endTick) {
        monumentCooldownEndTicks.put(key, endTick);
    }

    /** Devotion objectives, the active contract and vow, and mastery per god. */
    public com.otectus.runic_gods.devotion.DevotionState getDevotion() {
        return devotion;
    }

    /** Ritual selection, options, seeded draws and running ritual effects. */
    public com.otectus.runic_gods.monument.ritual.RitualState getRituals() {
        return rituals;
    }

    /** Server-observed evidence offering rules may ask for. */
    public EvidenceLedger getEvidence() {
        return evidence;
    }

    /** Recent accepted offering units per god and category, for diminishing returns. */
    public com.otectus.runic_gods.offering.OfferingLedger getOfferingLedger() {
        return offeringLedger;
    }

    /** Active and completed divine quest chains and pilgrimages. */
    public com.otectus.runic_gods.quest.DivineQuestState getQuests() {
        return quests;
    }

    /** Standing, ranks, and insignias across religious orders. */
    public com.otectus.runic_gods.order.OrderStandingState getOrders() {
        return orders;
    }

    /** Discovered sacred sites, pilgrimage cooldowns, and read steles. */
    public com.otectus.runic_gods.site.PilgrimageState getPilgrimages() {
        return pilgrimages;
    }

    /** Unlocked divine weapon attunement tiers per deity. */
    public com.otectus.runic_gods.item.AttunementState getAttunements() {
        return attunements;
    }

    /** Personal divine omen cooldowns and active manifestation state. */
    public com.otectus.runic_gods.omen.OmenPlayerState getOmens() {
        return omens;
    }

    /** The play-time clock and the deadlines measured on it. */
    public ClockState getClock() {
        return clock;
    }

    /** The record kept from this player's first migration, or null for data that never needed one. */
    @Nullable
    public CompoundTag getMigrationRecord() {
        return migrationRecord == null ? null : migrationRecord.copy();
    }

    /** The schema this record was read at; below CURRENT_SCHEMA means it was migrated on load. */
    public int getLoadedSchema() {
        return loadedSchema;
    }

    /** Anything a 0.2 world would have recorded: a binding, a departure or a scar. */
    public boolean hasWorshipHistory() {
        return chosenGodId != null || lastAbandonedGodId != null || scarData.getScarCount() > 0
                || blessingState != BlessingState.UNBOUND;
    }

    /** True for a record from a newer build, which this build must not modify. */
    public boolean isFutureSchema() {
        return futureRaw != null;
    }

    /** The monument this binding raised, or null for a legacy or replaced binding. */
    public HomeMonument getHomeMonument() {
        return homeMonument;
    }

    public void setHomeMonument(HomeMonument homeMonument) {
        this.homeMonument = homeMonument;
    }

    public boolean hasScars() {
        return scarData.getScarCount() > 0;
    }

    // Apostasy monument position
    public void setApostasyMonumentPos(String dimension, int x, int y, int z) {
        this.apostasyMonumentDimension = dimension;
        this.apostasyMonumentX = x;
        this.apostasyMonumentY = y;
        this.apostasyMonumentZ = z;
    }

    public String getApostasyMonumentDimension() {
        return apostasyMonumentDimension;
    }

    public int getApostasyMonumentX() {
        return apostasyMonumentX;
    }

    public int getApostasyMonumentY() {
        return apostasyMonumentY;
    }

    public int getApostasyMonumentZ() {
        return apostasyMonumentZ;
    }

    public boolean hasApostasyMonumentPos() {
        return apostasyMonumentDimension != null;
    }

    public void clearApostasyMonumentPos() {
        this.apostasyMonumentDimension = null;
        this.apostasyMonumentX = 0;
        this.apostasyMonumentY = 0;
        this.apostasyMonumentZ = 0;
    }

    // NBT serialization
    public CompoundTag save() {
        if (futureRaw != null) {
            return futureRaw.copy();
        }
        CompoundTag tag = new CompoundTag();
        tag.putInt("SchemaVersion", CURRENT_SCHEMA);
        tag.put("Clock", clock.save());
        tag.put("Evidence", evidence.save());
        tag.put("Devotion", devotion.save());
        tag.put("Rituals", rituals.save());
        tag.put("OfferingLedger", offeringLedger.save());
        tag.put("Quests", quests.save());
        tag.put("Orders", orders.save());
        tag.put("Pilgrimages", pilgrimages.save());
        tag.put("Attunements", attunements.save());
        tag.put("Omens", omens.save());
        if (migrationRecord != null) {
            tag.put("MigrationRecord", migrationRecord.copy());
        }
        if (chosenGodId != null) {
            tag.putString("ChosenGodId", chosenGodId);
        }
        tag.putFloat("Favor", favor);
        tag.putLong("LastPrayerEpochMs", lastPrayerEpochMs);
        tag.putLong("LastOfferingEpochMs", lastOfferingEpochMs);
        tag.putLong("LastFavorUpdateMs", lastFavorUpdateMs);
        tag.putLong("LastSettledEpochMs", lastSettledEpochMs);
        tag.putString("BlessingState", blessingState.name());
        tag.putString("CurrentTier", currentTier.name());
        tag.putLong("ApostasyCooldownEndMs", apostasyCooldownEndMs);
        tag.putLong("LatentCurseEndMs", latentCurseEndMs);
        tag.put("OfferingHistory", offeringHistory.save());
        tag.put("ScarData", scarData.save());
        if (lastAbandonedGodId != null) {
            tag.putString("LastAbandonedGodId", lastAbandonedGodId);
        }
        if (!ownedEffectKeys.isEmpty()) {
            ListTag owned = new ListTag();
            for (String key : ownedEffectKeys) {
                owned.add(StringTag.valueOf(key));
            }
            tag.put("OwnedEffects", owned);
        }
        if (!monumentCooldownEndTicks.isEmpty()) {
            CompoundTag cooldowns = new CompoundTag();
            for (Map.Entry<String, Long> entry : monumentCooldownEndTicks.entrySet()) {
                cooldowns.putLong(entry.getKey(), entry.getValue());
            }
            tag.put("MonumentCooldowns", cooldowns);
        }
        if (homeMonument != null) {
            tag.put("HomeMonument", homeMonument.save());
        }
        tag.putBoolean("InApostasyTrial", inApostasyTrial);
        tag.putInt("CurrentTrialPhase", currentTrialPhase);
        tag.putLong("TrialPhaseStartMs", trialPhaseStartMs);
        if (trial != null) {
            tag.put("Trial", trial.save());
        }
        if (apostasyMonumentDimension != null) {
            tag.putString("ApostasyMonumentDim", apostasyMonumentDimension);
            tag.putInt("ApostasyMonumentX", apostasyMonumentX);
            tag.putInt("ApostasyMonumentY", apostasyMonumentY);
            tag.putInt("ApostasyMonumentZ", apostasyMonumentZ);
        }
        return tag;
    }

    public void load(CompoundTag tag) {
        // A save written before the field existed is version 0, not corrupt.
        int schemaVersion = tag.contains("SchemaVersion") ? tag.getInt("SchemaVersion") : 0;
        loadedSchema = schemaVersion;
        if (schemaVersion > CURRENT_SCHEMA) {
            futureRaw = tag.copy();
            com.otectus.runic_gods.RunicGodsMod.LOGGER.error(
                    "Divinity data has schema {} but this build understands {}; keeping it unchanged and read-only."
                            + " Update Runic Gods instead of downgrading.", schemaVersion, CURRENT_SCHEMA);
        } else {
            futureRaw = null;
        }
        if (tag.contains("MigrationRecord", Tag.TAG_COMPOUND)) {
            migrationRecord = tag.getCompound("MigrationRecord").copy();
        } else if (schemaVersion < CURRENT_SCHEMA && !tag.isEmpty()) {
            migrationRecord = new CompoundTag();
            migrationRecord.putInt("FromSchema", schemaVersion);
            migrationRecord.putLong("MigratedAtEpochMs", System.currentTimeMillis());
            migrationRecord.putFloat("Favor", tag.getFloat("Favor"));
            CompoundTag original = tag.copy();
            original.remove("MigrationRecord");
            migrationRecord.put("Original", original);
        } else {
            migrationRecord = null;
        }
        if (tag.contains("Clock", Tag.TAG_COMPOUND)) {
            clock.load(tag.getCompound("Clock"));
        } else {
            // Migration 2 -> 3: every deadline a 0.2 save holds is wall-clock time.
            clock.load(new CompoundTag());
            clock.setMode(com.otectus.runic_gods.config.MaintenanceClock.REAL_TIME);
        }
        if (tag.contains("ChosenGodId")) {
            chosenGodId = tag.getString("ChosenGodId");
        } else {
            chosenGodId = null;
        }
        setFavor(tag.getFloat("Favor"));
        lastPrayerEpochMs = tag.getLong("LastPrayerEpochMs");
        lastOfferingEpochMs = tag.getLong("LastOfferingEpochMs");
        lastFavorUpdateMs = tag.getLong("LastFavorUpdateMs");
        if (lastFavorUpdateMs == 0L) {
            lastFavorUpdateMs = System.currentTimeMillis();
        }
        // Migration 0 -> 1: a 0.2.0 save has no settlement marker, and the last
        // favor update is exactly the instant decay was last accounted for.
        lastSettledEpochMs = schemaVersion >= 1 && tag.contains("LastSettledEpochMs")
                ? tag.getLong("LastSettledEpochMs")
                : lastFavorUpdateMs;
        if (lastSettledEpochMs <= 0L) {
            lastSettledEpochMs = lastFavorUpdateMs;
        }
        try {
            blessingState = BlessingState.valueOf(tag.getString("BlessingState"));
        } catch (IllegalArgumentException e) {
            blessingState = BlessingState.UNBOUND;
        }
        try {
            currentTier = DivineTier.valueOf(tag.getString("CurrentTier"));
        } catch (IllegalArgumentException e) {
            currentTier = DivineTier.NONE;
        }
        apostasyCooldownEndMs = tag.getLong("ApostasyCooldownEndMs");
        latentCurseEndMs = tag.getLong("LatentCurseEndMs");
        if (tag.contains("OfferingHistory")) {
            offeringHistory.load(tag.getCompound("OfferingHistory"));
        }
        evidence.load(tag.getCompound("Evidence"));
        devotion.load(tag.getCompound("Devotion"));
        rituals.load(tag.getCompound("Rituals"));
        offeringLedger.load(tag.getCompound("OfferingLedger"));
        quests.load(tag.getCompound("Quests"));
        orders.load(tag.getCompound("Orders"));
        pilgrimages.load(tag.getCompound("Pilgrimages"));
        attunements.load(tag.getCompound("Attunements"));
        omens.load(tag.getCompound("Omens"));
        if (schemaVersion < 3 && chosenGodId != null && offeringHistory.size() > 0) {
            // Migration 2 -> 3: the last day's offering clicks seed the ledger,
            // one count per click under each item's own category.
            long now = System.currentTimeMillis();
            for (var entry : offeringHistory.countsByItem().entrySet()) {
                offeringLedger.record(com.otectus.runic_gods.offering.OfferingLedger.key(chosenGodId,
                        "item:" + entry.getKey()), entry.getValue(), now, 12L * 3_600_000L);
            }
            offeringHistory.clear();
        }
        if (schemaVersion < 3 && chosenGodId != null && currentTier == DivineTier.ASCENDANT
                && futureRaw == null) {
            // Migration 2 -> 3: an Ascendant from before feats existed keeps the status earned.
            String godKey = com.otectus.runic_gods.util.RunicIds.tryResolve(chosenGodId, "runic_gods")
                    .map(Object::toString).orElse(chosenGodId);
            devotion.mastery(godKey).unlockFeat(System.currentTimeMillis(), true);
        }
        if (tag.contains("ScarData")) {
            scarData.load(tag.getCompound("ScarData"));
        }
        if (tag.contains("LastAbandonedGodId")) {
            lastAbandonedGodId = tag.getString("LastAbandonedGodId");
        } else {
            lastAbandonedGodId = null;
        }
        ownedEffectKeys.clear();
        if (tag.contains("OwnedEffects", Tag.TAG_LIST)) {
            ListTag owned = tag.getList("OwnedEffects", Tag.TAG_STRING);
            for (int i = 0; i < owned.size(); i++) {
                ownedEffectKeys.add(owned.getString(i));
            }
        }
        monumentCooldownEndTicks.clear();
        // A 0.2.0 save owned this on the block entity and has no key here: an absent
        // compound means no cooldown, not a corrupt one.
        if (tag.contains("MonumentCooldowns", Tag.TAG_COMPOUND)) {
            CompoundTag cooldowns = tag.getCompound("MonumentCooldowns");
            for (String key : cooldowns.getAllKeys()) {
                monumentCooldownEndTicks.put(key, cooldowns.getLong(key));
            }
        }
        homeMonument = tag.contains("HomeMonument", Tag.TAG_COMPOUND)
                ? HomeMonument.load(tag.getCompound("HomeMonument")) : null;
        inApostasyTrial = tag.getBoolean("InApostasyTrial");
        currentTrialPhase = tag.getInt("CurrentTrialPhase");
        trialPhaseStartMs = tag.getLong("TrialPhaseStartMs");
        trial = tag.contains("Trial", Tag.TAG_COMPOUND)
                ? com.otectus.runic_gods.apostasy.TrialRecord.load(tag.getCompound("Trial")) : null;
        if (tag.contains("ApostasyMonumentDim")) {
            apostasyMonumentDimension = tag.getString("ApostasyMonumentDim");
            apostasyMonumentX = tag.getInt("ApostasyMonumentX");
            apostasyMonumentY = tag.getInt("ApostasyMonumentY");
            apostasyMonumentZ = tag.getInt("ApostasyMonumentZ");
        } else {
            apostasyMonumentDimension = null;
        }
    }

    public void copyFrom(PlayerDivinityData other) {
        this.chosenGodId = other.chosenGodId;
        this.favor = other.favor;
        this.lastPrayerEpochMs = other.lastPrayerEpochMs;
        this.lastOfferingEpochMs = other.lastOfferingEpochMs;
        this.lastFavorUpdateMs = other.lastFavorUpdateMs;
        this.lastSettledEpochMs = other.lastSettledEpochMs;
        this.blessingState = other.blessingState;
        this.currentTier = other.currentTier;
        this.apostasyCooldownEndMs = other.apostasyCooldownEndMs;
        this.latentCurseEndMs = other.latentCurseEndMs;
        this.offeringHistory.load(other.offeringHistory.save());
        this.scarData.copyFrom(other.scarData);
        this.lastAbandonedGodId = other.lastAbandonedGodId;
        this.ownedEffectKeys.clear();
        this.ownedEffectKeys.addAll(other.ownedEffectKeys);
        this.monumentCooldownEndTicks.clear();
        this.monumentCooldownEndTicks.putAll(other.monumentCooldownEndTicks);
        this.homeMonument = other.homeMonument;
        this.clock.copyFrom(other.clock);
        this.evidence.copyFrom(other.evidence);
        this.devotion.copyFrom(other.devotion);
        this.rituals.copyFrom(other.rituals);
        this.offeringLedger.copyFrom(other.offeringLedger);
        this.quests.copyFrom(other.quests);
        this.orders.copyFrom(other.orders);
        this.pilgrimages.copyFrom(other.pilgrimages);
        this.attunements.copyFrom(other.attunements);
        this.omens.copyFrom(other.omens);
        this.loadedSchema = other.loadedSchema;
        this.futureRaw = other.futureRaw == null ? null : other.futureRaw.copy();
        this.migrationRecord = other.migrationRecord == null ? null : other.migrationRecord.copy();
        this.inApostasyTrial = other.inApostasyTrial;
        this.currentTrialPhase = other.currentTrialPhase;
        this.trialPhaseStartMs = other.trialPhaseStartMs;
        this.trial = other.trial == null ? null : com.otectus.runic_gods.apostasy.TrialRecord.load(other.trial.save());
        this.apostasyMonumentDimension = other.apostasyMonumentDimension;
        this.apostasyMonumentX = other.apostasyMonumentX;
        this.apostasyMonumentY = other.apostasyMonumentY;
        this.apostasyMonumentZ = other.apostasyMonumentZ;
    }

    public void reset() {
        this.chosenGodId = null;
        this.favor = 0.0f;
        this.lastPrayerEpochMs = 0L;
        this.lastOfferingEpochMs = 0L;
        this.lastFavorUpdateMs = System.currentTimeMillis();
        this.lastSettledEpochMs = this.lastFavorUpdateMs;
        this.blessingState = BlessingState.UNBOUND;
        this.currentTier = DivineTier.NONE;
        this.apostasyCooldownEndMs = 0L;
        this.latentCurseEndMs = 0L;
        this.offeringHistory.clear();
        this.offeringLedger.clear();
        this.devotion.endBinding();
        this.rituals.endBinding();
        // Note: scarData is NOT reset - scars are permanent, and neither are the
        // monument cooldowns: unbinding must not hand back a spent ability.
        this.lastAbandonedGodId = null;
        this.homeMonument = null;
        this.clock.resetWorship();
        this.inApostasyTrial = false;
        this.currentTrialPhase = 0;
        this.trialPhaseStartMs = 0L;
        this.trial = null;
        this.apostasyMonumentDimension = null;
        this.apostasyMonumentX = 0;
        this.apostasyMonumentY = 0;
        this.apostasyMonumentZ = 0;
    }

    /**
     * Full reset including scars (admin/debug only).
     */
    public void fullReset() {
        reset();
        devotion.clearAll();
        rituals.clearAll();
        quests.clearAll();
        orders.clearAll();
        pilgrimages.clearAll();
        attunements.clearAll();
        omens.clearAll();
        scarData.clear();
        monumentCooldownEndTicks.clear();
    }
}
