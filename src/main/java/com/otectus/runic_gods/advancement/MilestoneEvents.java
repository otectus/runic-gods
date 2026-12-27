package com.otectus.runic_gods.advancement;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

/**
 * Turns the faith path's events into {@code runic_gods:milestone} criteria.
 * Every producer is a post-commit event, so an advancement can only follow
 * something that actually happened.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class MilestoneEvents {

    private MilestoneEvents() {
    }

    private static void fire(ServerPlayer player, String milestone, String god, String tier) {
        if (player != null && player.getServer() != null) {
            ModCriteria.MILESTONE.trigger(player, milestone, god, tier);
        }
    }

    @SubscribeEvent
    public static void onBound(RunicGodsEvents.PlayerBoundEvent event) {
        fire(event.getPlayer(), "bound", event.getGodId(), null);
    }

    @SubscribeEvent
    public static void onTier(RunicGodsEvents.TierChangeEvent event) {
        if (event.isPromotion() && event.getGod() != null) {
            fire(event.getPlayer(), "tier", event.getGod().id().toString(), event.getNewTier().getTierKey());
        }
    }

    @SubscribeEvent
    public static void onOffering(RunicGodsEvents.OfferingEvent.Post event) {
        fire(event.getPlayer(), "offering", event.getGod() == null ? null : event.getGod().id().toString(), null);
    }

    @SubscribeEvent
    public static void onPrayer(RunicGodsEvents.PrayerCompleteEvent event) {
        fire(event.getPlayer(), "prayer", event.getGod() == null ? null : event.getGod().id().toString(), null);
    }

    @SubscribeEvent
    public static void onDevotion(RunicGodsEvents.DevotionCompletedEvent event) {
        fire(event.getPlayer(), event.isContract() ? "contract" : "devotion", event.getGodId(), null);
    }

    @SubscribeEvent
    public static void onVow(RunicGodsEvents.VowEndedEvent event) {
        if (event.getOutcome() == RunicGodsEvents.VowEndedEvent.Outcome.KEPT) {
            fire(event.getPlayer(), "vow_kept", event.getGodId(), null);
        }
    }

    @SubscribeEvent
    public static void onFeat(RunicGodsEvents.AscendantFeatEvent event) {
        fire(event.getPlayer(), "feat", event.getGodId(), null);
    }

    @SubscribeEvent
    public static void onDeparture(RunicGodsEvents.ApostasyCompleteEvent event) {
        fire(event.getPlayer(), "departed", event.getAbandonedGodId(), null);
    }

    @SubscribeEvent
    public static void onReturn(RunicGodsEvents.FaithReturnEvent event) {
        fire(event.getPlayer(), "returned", event.getGodId(), null);
    }

    @SubscribeEvent
    public static void onAtonement(RunicGodsEvents.AtonementEvent event) {
        fire(event.getPlayer(), "atoned", null, null);
    }

    @SubscribeEvent
    public static void onContest(RunicGodsEvents.RivalContestEvent event) {
        if (event.isCounted()) {
            fire(event.getPlayer(), "rival_victory", event.getPatronGodId(), null);
        }
    }

    @SubscribeEvent
    public static void onReconciliation(RunicGodsEvents.ReconciliationEvent event) {
        fire(event.getFirst(), "reconciled", event.getFirstGodId(), null);
        fire(event.getSecond(), "reconciled", event.getSecondGodId(), null);
    }
}
