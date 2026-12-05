package com.otectus.runic_gods.boss.telemetry;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Feeds the two encounter counters that only the world can report: damage a boss
 * lands on players, and players who die inside an arena.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class EncounterTelemetryEvents {

    /** How far around a dead player we look for the boss that was fighting them. */
    private static final double DEATH_SEARCH_RADIUS = 64.0;

    private EncounterTelemetryEvents() {
    }

    @SubscribeEvent
    public static void onPlayerHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player)) return;
        if (!(event.getSource().getEntity() instanceof GodBossEntity boss)) return;

        EncounterTelemetry telemetry = boss.getEncounterController().telemetry();
        if (telemetry != null) {
            telemetry.recordDamageToPlayer(event.getAmount());
        }
    }

    @SubscribeEvent
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide()) return;

        List<GodBossEntity> nearby = player.level().getEntitiesOfClass(GodBossEntity.class,
                player.getBoundingBox().inflate(DEATH_SEARCH_RADIUS));
        for (GodBossEntity boss : nearby) {
            EncounterTelemetry telemetry = boss.getEncounterController().telemetry();
            if (telemetry != null) {
                telemetry.recordPlayerDeath();
                return;
            }
        }
    }
}
