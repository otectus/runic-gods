package com.otectus.runic_gods.apostasy;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.capability.ScarData;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.worship.WorshipCause;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

/**
 * Atonement: devotion repairs what a departure broke. Every completed
 * devotion objective and every kept vow is one step; after
 * {@code atonementCompletions} steps the latent curse ends, or - with no curse
 * - the most recent scar's penalties are cleansed (the scar itself remains as
 * a mark). Progress is kept on the scar record and only counts while there is
 * something to atone for.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class Atonement {

    /** What one atonement achieved. */
    public enum Outcome { NOTHING_TO_ATONE, PROGRESS, CURSE_LIFTED, SCAR_CLEANSED, DISABLED }

    private Atonement() {
    }

    @SubscribeEvent
    public static void onDevotion(RunicGodsEvents.DevotionCompletedEvent event) {
        credit(event.getPlayer());
    }

    @SubscribeEvent
    public static void onVow(RunicGodsEvents.VowEndedEvent event) {
        if (event.getOutcome() == RunicGodsEvents.VowEndedEvent.Outcome.KEPT) {
            credit(event.getPlayer());
        }
    }

    public static int required() {
        try {
            return RunicGodsConfig.SERVER.atonementCompletions.get();
        } catch (RuntimeException e) {
            return 3;
        }
    }

    private static boolean enabled() {
        try {
            return RunicGodsConfig.SERVER.atonementEnabled.get();
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** Whether the player carries anything atonement can mend. */
    public static boolean hasSomethingToAtone(PlayerDivinityData data) {
        return data.hasLatentCurse() || data.getScarData().getActiveScarCount() > 0;
    }

    /** One step of atonement. */
    public static Outcome credit(ServerPlayer player) {
        if (!enabled()) {
            return Outcome.DISABLED;
        }
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        ScarData scars = data.getScarData();
        if (!hasSomethingToAtone(data)) {
            scars.setAtonementProgress(0);
            return Outcome.NOTHING_TO_ATONE;
        }
        int progress = scars.getAtonementProgress() + 1;
        int needed = required();
        if (progress < needed) {
            scars.setAtonementProgress(progress);
            player.displayClientMessage(Component.translatable("runic_gods.atonement.progress", progress, needed)
                    .withStyle(ChatFormatting.AQUA), true);
            return Outcome.PROGRESS;
        }
        scars.setAtonementProgress(0);
        Outcome outcome;
        if (data.hasLatentCurse()) {
            LatentCurseManager.endCurse(player, WorshipCause.RECONCILIATION);
            player.sendSystemMessage(Component.translatable("runic_gods.atonement.curse_lifted")
                    .withStyle(ChatFormatting.AQUA));
            outcome = Outcome.CURSE_LIFTED;
        } else {
            ScarData.ScarRecord scar = scars.cleanseMostRecent();
            ScarEffectHandler.recomputeScarEffects(player);
            player.sendSystemMessage(Component.translatable("runic_gods.atonement.scar_cleansed",
                    ApostasyHandler.displayName(scar == null ? null : scar.sourceGodId()))
                    .withStyle(ChatFormatting.AQUA));
            outcome = Outcome.SCAR_CLEANSED;
        }
        NeoForge.EVENT_BUS.post(new RunicGodsEvents.AtonementEvent(player, outcome.name().toLowerCase(java.util.Locale.ROOT)));
        RunicGodsMod.LOGGER.info("Player {} atoned: {}", player.getName().getString(), outcome);
        return outcome;
    }
}
