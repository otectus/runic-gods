package com.otectus.runic_gods.compat;

import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/**
 * Custom events fired by Runic Gods for mod compatibility.
 * Other mods (KubeJS, FTB Quests, etc.) can listen to these events.
 */
public class RunicGodsEvents {

    /**
     * Fired when a player binds to a god.
     */
    public static class PlayerBoundEvent extends Event {
        private final ServerPlayer player;
        private final GodDefinition god;

        public PlayerBoundEvent(ServerPlayer player, GodDefinition god) {
            this.player = player;
            this.god = god;
        }

        public ServerPlayer getPlayer() { return player; }
        public GodDefinition getGod() { return god; }
        public String getGodId() { return god.id().toString(); }
    }

    /**
     * Fired after a monument was raised and its binding committed. A replacement
     * monument for a god the player already worships fires this event alone; a
     * first binding also fires {@link PlayerBoundEvent}.
     */
    public static class MonumentRaisedEvent extends Event {
        private final ServerPlayer player;
        private final GodDefinition god;
        private final net.minecraft.core.BlockPos pos;
        private final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
        private final boolean replacement;

        public MonumentRaisedEvent(ServerPlayer player, GodDefinition god, net.minecraft.core.BlockPos pos,
                                   net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension,
                                   boolean replacement) {
            this.player = player;
            this.god = god;
            this.pos = pos;
            this.dimension = dimension;
            this.replacement = replacement;
        }

        public ServerPlayer getPlayer() { return player; }
        public GodDefinition getGod() { return god; }
        public net.minecraft.core.BlockPos getPos() { return pos; }
        public net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> getDimension() { return dimension; }
        public boolean isReplacement() { return replacement; }
    }

    /**
     * Fired when a player's divine tier changes.
     */
    public static class TierChangeEvent extends Event {
        private final ServerPlayer player;
        private final DivineTier oldTier;
        private final DivineTier newTier;
        private final GodDefinition god;

        public TierChangeEvent(ServerPlayer player, DivineTier oldTier, DivineTier newTier, GodDefinition god) {
            this.player = player;
            this.oldTier = oldTier;
            this.newTier = newTier;
            this.god = god;
        }

        public ServerPlayer getPlayer() { return player; }
        public DivineTier getOldTier() { return oldTier; }
        public DivineTier getNewTier() { return newTier; }
        public GodDefinition getGod() { return god; }
        public boolean isPromotion() { return newTier.ordinal() > oldTier.ordinal(); }
        public boolean isDemotion() { return newTier.ordinal() < oldTier.ordinal(); }
    }

    /**
     * Fired when a player completes apostasy.
     */
    public static class ApostasyCompleteEvent extends Event {
        private final ServerPlayer player;
        private final String abandonedGodId;
        private final int scarCount;

        public ApostasyCompleteEvent(ServerPlayer player, String abandonedGodId, int scarCount) {
            this.player = player;
            this.abandonedGodId = abandonedGodId;
            this.scarCount = scarCount;
        }

        public ServerPlayer getPlayer() { return player; }
        public String getAbandonedGodId() { return abandonedGodId; }
        public int getScarCount() { return scarCount; }
    }

    /**
     * Fired when a player fails apostasy trials.
     */
    public static class ApostasyFailedEvent extends Event {
        private final ServerPlayer player;
        private final String godId;
        private final int failedPhase;

        public ApostasyFailedEvent(ServerPlayer player, String godId, int failedPhase) {
            this.player = player;
            this.godId = godId;
            this.failedPhase = failedPhase;
        }

        public ServerPlayer getPlayer() { return player; }
        public String getGodId() { return godId; }
        public int getFailedPhase() { return failedPhase; }
    }

    /**
     * Fired when a player completes a prayer.
     */
    public static class PrayerCompleteEvent extends Event {
        private final ServerPlayer player;
        private final GodDefinition god;
        private final float favorGained;

        public PrayerCompleteEvent(ServerPlayer player, GodDefinition god, float favorGained) {
            this.player = player;
            this.god = god;
            this.favorGained = favorGained;
        }

        public ServerPlayer getPlayer() { return player; }
        public GodDefinition getGod() { return god; }
        public float getFavorGained() { return favorGained; }
    }

    /**
     * Fired when a player makes an offering.
     * Can be cancelled to reject the offering.
     */
    @Cancelable
    public static class OfferingEvent extends Event {
        private final ServerPlayer player;
        private final GodDefinition god;
        private final net.minecraft.world.item.ItemStack offering;
        private float favorValue;

        public OfferingEvent(ServerPlayer player, GodDefinition god, net.minecraft.world.item.ItemStack offering, float favorValue) {
            this.player = player;
            this.god = god;
            this.offering = offering;
            this.favorValue = favorValue;
        }

        public ServerPlayer getPlayer() { return player; }
        public GodDefinition getGod() { return god; }
        public net.minecraft.world.item.ItemStack getOffering() { return offering; }
        public float getFavorValue() { return favorValue; }
        public void setFavorValue(float value) { this.favorValue = value; }

        /**
         * Fired before anything is consumed. Cancelling leaves the stack, the
         * offering history and every timestamp untouched.
         */
        @Cancelable
        public static class Pre extends OfferingEvent {
            public Pre(ServerPlayer player, GodDefinition god,
                       net.minecraft.world.item.ItemStack offering, float favorValue) {
                super(player, god, offering, favorValue);
            }
        }

        /** Fired only after the favor transaction was accepted. */
        public static class Post extends OfferingEvent {
            public Post(ServerPlayer player, GodDefinition god,
                        net.minecraft.world.item.ItemStack offering, float favorValue) {
                super(player, god, offering, favorValue);
            }
        }
    }

    /**
     * Fired when a latent curse expires.
     */
    public static class CurseExpiredEvent extends Event {
        private final ServerPlayer player;
        private final String sourceGodId;

        public CurseExpiredEvent(ServerPlayer player, String sourceGodId) {
            this.player = player;
            this.sourceGodId = sourceGodId;
        }

        public ServerPlayer getPlayer() { return player; }
        public String getSourceGodId() { return sourceGodId; }
    }

    /**
     * Fired when a god boss is defeated.
     */
    public static class BossDefeatedEvent extends Event {
        private final String godId;
        private final ServerPlayer killer;
        @org.jetbrains.annotations.Nullable
        private final java.util.UUID encounterId;
        @org.jetbrains.annotations.Nullable
        private final String arenaId;
        private final java.util.List<java.util.UUID> victors;

        public BossDefeatedEvent(String godId, ServerPlayer killer) {
            this(godId, killer, null, null, java.util.List.of());
        }

        /**
         * @param encounterId the defeated avatar's entity id, which also keys its reward claims
         * @param arenaId     the arena it held, when it held one
         * @param victors     everyone the participation ledger credited with the victory
         */
        public BossDefeatedEvent(String godId, ServerPlayer killer, @org.jetbrains.annotations.Nullable java.util.UUID encounterId,
                                 @org.jetbrains.annotations.Nullable String arenaId, java.util.List<java.util.UUID> victors) {
            this.godId = godId;
            this.killer = killer;
            this.encounterId = encounterId;
            this.arenaId = arenaId;
            this.victors = java.util.List.copyOf(victors);
        }

        public String getGodId() { return godId; }
        /** Who struck the last blow, if a player did; victory credit is {@link #getVictors()}. */
        public ServerPlayer getKiller() { return killer; }
        @org.jetbrains.annotations.Nullable
        public java.util.UUID getEncounterId() { return encounterId; }
        @org.jetbrains.annotations.Nullable
        public String getArenaId() { return arenaId; }
        public java.util.List<java.util.UUID> getVictors() { return victors; }
    }

    /**
     * Fired when a god boss spawns (initial or respawn).
     */
    public static class BossSpawnedEvent extends Event {
        private final String godId;
        private final net.minecraft.core.BlockPos location;

        public BossSpawnedEvent(String godId, net.minecraft.core.BlockPos location) {
            this.godId = godId;
            this.location = location;
        }

        public String getGodId() { return godId; }
        public net.minecraft.core.BlockPos getLocation() { return location; }
    }

    /** Fired after a devotion objective or contract completed and its favor was committed. */
    public static class DevotionCompletedEvent extends Event {
        private final ServerPlayer player;
        private final String godId;
        private final String objective;
        private final float favor;
        private final boolean contract;

        public DevotionCompletedEvent(ServerPlayer player, String godId, String objective, float favor, boolean contract) {
            this.player = player;
            this.godId = godId;
            this.objective = objective;
            this.favor = favor;
            this.contract = contract;
        }

        public ServerPlayer getPlayer() { return player; }
        public String getGodId() { return godId; }
        /** The objective's stable key, e.g. {@code runic_gods:aurex/novel_equipment}. */
        public String getObjective() { return objective; }
        public float getFavor() { return favor; }
        public boolean isContract() { return contract; }
    }

    /** Fired once when a vow ends, however it ended. */
    public static class VowEndedEvent extends Event {
        public enum Outcome { KEPT, BROKEN, RENOUNCED, ENDED_WITH_BINDING }

        private final ServerPlayer player;
        private final String godId;
        private final String vow;
        private final Outcome outcome;

        public VowEndedEvent(ServerPlayer player, String godId, String vow, Outcome outcome) {
            this.player = player;
            this.godId = godId;
            this.vow = vow;
            this.outcome = outcome;
        }

        public ServerPlayer getPlayer() { return player; }
        public String getGodId() { return godId; }
        public String getVow() { return vow; }
        public Outcome getOutcome() { return outcome; }
    }

    /** Fired when a player completes their patron's Ascendant feat (or is grandfathered into it). */
    public static class AscendantFeatEvent extends Event {
        private final ServerPlayer player;
        private final String godId;

        public AscendantFeatEvent(ServerPlayer player, String godId) {
            this.player = player;
            this.godId = godId;
        }

        public ServerPlayer getPlayer() { return player; }
        public String getGodId() { return godId; }
    }
    /** Fired when a player returns to a god they had left, restoring their ruined idol. */
    public static class FaithReturnEvent extends Event {
        private final ServerPlayer player;
        private final String godId;
        private final int scarsCleansed;

        public FaithReturnEvent(ServerPlayer player, String godId, int scarsCleansed) {
            this.player = player;
            this.godId = godId;
            this.scarsCleansed = scarsCleansed;
        }

        public ServerPlayer getPlayer() { return player; }
        public String getGodId() { return godId; }
        public int getScarsCleansed() { return scarsCleansed; }
    }

    /** Fired when an atonement completes: {@code "curse_lifted"} or {@code "scar_cleansed"}. */
    public static class AtonementEvent extends Event {
        private final ServerPlayer player;
        private final String outcome;

        public AtonementEvent(ServerPlayer player, String outcome) {
            this.player = player;
            this.outcome = outcome;
        }

        public ServerPlayer getPlayer() { return player; }
        public String getOutcome() { return outcome; }
    }
    /** Fired when a worshipper defeats the avatar of their patron's rival. */
    public static class RivalContestEvent extends Event {
        private final ServerPlayer player;
        private final String patronGodId;
        private final String rivalGodId;
        private final boolean contestRite;
        private final boolean counted;

        public RivalContestEvent(ServerPlayer player, String patronGodId, String rivalGodId, boolean contestRite,
                                 boolean counted) {
            this.player = player;
            this.patronGodId = patronGodId;
            this.rivalGodId = rivalGodId;
            this.contestRite = contestRite;
            this.counted = counted;
        }

        public ServerPlayer getPlayer() { return player; }
        public String getPatronGodId() { return patronGodId; }
        public String getRivalGodId() { return rivalGodId; }
        /** True when the player called the avatar with a contest rite at their own altar. */
        public boolean isContestRite() { return contestRite; }
        /** False when the player's daily share of regional standing was already spent. */
        public boolean isCounted() { return counted; }
    }

    /** Fired when worshippers of two rival gods reconcile by praying together. */
    public static class ReconciliationEvent extends Event {
        private final ServerPlayer first;
        private final ServerPlayer second;
        private final String firstGodId;
        private final String secondGodId;

        public ReconciliationEvent(ServerPlayer first, ServerPlayer second, String firstGodId, String secondGodId) {
            this.first = first;
            this.second = second;
            this.firstGodId = firstGodId;
            this.secondGodId = secondGodId;
        }

        public ServerPlayer getFirst() { return first; }
        public ServerPlayer getSecond() { return second; }
        public String getFirstGodId() { return firstGodId; }
        public String getSecondGodId() { return secondGodId; }
    }
    /**
     * Fired before a LEGACY rivalry event strikes the followers of a pressured
     * god. Cancel it to stop the event; a listener may also apply its own
     * consequences, for packs that want harsher faction pressure.
     */
    @net.minecraftforge.eventbus.api.Cancelable
    public static class RivalPressureEvent extends Event {
        private final String sourceGodId;
        private final String targetGodId;
        private final String type;
        private final String severity;
        private final java.util.List<java.util.UUID> affectedPlayers;

        public RivalPressureEvent(String sourceGodId, String targetGodId, String type, String severity,
                                  java.util.List<java.util.UUID> affectedPlayers) {
            this.sourceGodId = sourceGodId;
            this.targetGodId = targetGodId;
            this.type = type;
            this.severity = severity;
            this.affectedPlayers = affectedPlayers;
        }

        public String getSourceGodId() { return sourceGodId; }
        public String getTargetGodId() { return targetGodId; }
        /** omen, faith_test, divine_trial, rival_curse or divine_manifestation. */
        public String getType() { return type; }
        /** minor, moderate, major or legendary. */
        public String getSeverity() { return severity; }
        public java.util.List<java.util.UUID> getAffectedPlayers() { return affectedPlayers; }
    }
}
