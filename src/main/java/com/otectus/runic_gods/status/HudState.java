package com.otectus.runic_gods.status;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.apostasy.Atonement;
import com.otectus.runic_gods.apostasy.LatentCurseManager;
import com.otectus.runic_gods.apostasy.TrialRecord;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.data.ApostasyDefinition;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.favor.FavorCalculator;
import com.otectus.runic_gods.util.RunicIds;
import com.otectus.runic_gods.worship.FaithClock;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * The few live values the HUD shows, sent with every divinity sync. Times are
 * remaining amounts at the moment of sending; the client counts them down
 * until the next sync corrects it.
 *
 * @param trialStatus 0 none, 1 active, 2 paused, 3 waiting for recovery
 */
public record HudState(long curseRemainingMs, int trialStatus, int trialPhase, long trialRemainingTicks,
                       int trialWarmupTicks, String trialFinale, int activeScars, int atonement, int atonementNeeded,
                       long graceRemainingMs, long prayerWaitSeconds,
                       int sanguinePactTicks, String entropyNext, String questSummary, String activeOmen) {

    public static final HudState NONE = new HudState(0L, 0, 0, 0L, 0, "", 0, 0, 0, 0L, 0L, 0, "", "", "");

    /** Backwards-compatible 11-arg constructor for existing unit tests. */
    public HudState(long curseRemainingMs, int trialStatus, int trialPhase, long trialRemainingTicks,
                    int trialWarmupTicks, String trialFinale, int activeScars, int atonement, int atonementNeeded,
                    long graceRemainingMs, long prayerWaitSeconds) {
        this(curseRemainingMs, trialStatus, trialPhase, trialRemainingTicks, trialWarmupTicks, trialFinale,
                activeScars, atonement, atonementNeeded, graceRemainingMs, prayerWaitSeconds, 0, "", "", "");
    }

    public static HudState of(ServerPlayer player, PlayerDivinityData data) {
        GodDefinition god = RunicIds.tryResolve(data.getChosenGodId(), RunicGodsMod.MODID)
                .map(id -> RunicGodsDataManager.getGods().get(id)).orElse(null);
        TrialRecord trial = data.getTrial();
        int status = 0;
        long trialLeft = 0L;
        if (trial != null) {
            status = switch (trial.status()) {
                case ACTIVE -> 1;
                case PAUSED -> 2;
                case RECOVERY_REQUIRED -> 3;
                default -> 0;
            };
            GodDefinition trialGod = RunicIds.tryResolve(trial.abandonedGodId(), RunicGodsMod.MODID)
                    .map(id -> RunicGodsDataManager.getGods().get(id)).orElse(null);
            ApostasyDefinition.PhaseConfig phase = trialGod == null ? null : trialGod.apostasy().trials().getPhase(trial.phase());
            trialLeft = phase == null ? 0L : Math.max(0L, phase.durationSeconds() * 20L - trial.elapsedActiveTicks());
        }
        int pactTicks = 0;
        var main = player.getMainHandItem();
        if (main.hasTag() && main.getTag().contains("DivineFlags")) {
            long exp = main.getTag().getCompound("DivineFlags").getLong("SanguinePact_expiry");
            long now = com.otectus.runic_gods.item.DivineCooldowns.now(player);
            if (exp > now) {
                pactTicks = (int) Math.min(72000L, exp - now);
            }
        }
        String entropyNext = com.otectus.runic_gods.item.ability.impl.EntropyRotationAbility.next(player).key();
        String questSummary = com.otectus.runic_gods.quest.DivineQuestManager.hudSummary(data);
        long serverTick = player.getServer() == null ? 0L : player.getServer().overworld().getGameTime();
        String activeOmen = data.getOmens().hasActiveOmen(serverTick) ? String.valueOf(data.getOmens().activeOmenId()) : "";

        return new HudState(
                LatentCurseManager.hasCurse(player) ? Math.max(0L, LatentCurseManager.getRemainingCurseMs(player)) : 0L,
                status, trial == null ? 0 : trial.phase(), trialLeft, trial == null ? 0 : trial.warmupTicks(),
                trial == null ? "" : trial.finale().key(),
                data.getScarData().getActiveScarCount(),
                data.getScarData().getAtonementProgress(),
                Atonement.hasSomethingToAtone(data) ? Atonement.required() : 0,
                god == null ? 0L : Math.max(0L, FavorCalculator.graceRemainingMs(data, god, System.currentTimeMillis())),
                god == null ? 0L : Math.max(0L, FaithClock.prayerCooldownRemainingSeconds(data, god)),
                pactTicks, entropyNext, questSummary, activeOmen);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarLong(curseRemainingMs);
        buf.writeByte(trialStatus);
        buf.writeByte(trialPhase);
        buf.writeVarLong(trialRemainingTicks);
        buf.writeVarInt(trialWarmupTicks);
        buf.writeUtf(trialFinale, 32);
        buf.writeVarInt(activeScars);
        buf.writeVarInt(atonement);
        buf.writeVarInt(atonementNeeded);
        buf.writeVarLong(graceRemainingMs);
        buf.writeVarLong(prayerWaitSeconds);
        buf.writeVarInt(Math.max(0, sanguinePactTicks));
        buf.writeUtf(entropyNext == null ? "" : entropyNext, 24);
        buf.writeUtf(questSummary == null ? "" : questSummary, 96);
        buf.writeUtf(activeOmen == null ? "" : activeOmen, 96);
    }

    public static HudState decode(FriendlyByteBuf buf) {
        return new HudState(Math.max(0L, buf.readVarLong()), clamp(buf.readByte(), 0, 3), clamp(buf.readByte(), 0, 3),
                Math.max(0L, buf.readVarLong()), Math.max(0, buf.readVarInt()), buf.readUtf(32),
                clamp(buf.readVarInt(), 0, 10000), clamp(buf.readVarInt(), 0, 1000), clamp(buf.readVarInt(), 0, 1000),
                Math.max(0L, buf.readVarLong()), Math.max(0L, buf.readVarLong()),
                clamp(buf.readVarInt(), 0, 72000), buf.readUtf(24), buf.readUtf(96), buf.readUtf(96));
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
