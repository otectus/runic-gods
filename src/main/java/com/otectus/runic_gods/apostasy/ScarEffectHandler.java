package com.otectus.runic_gods.apostasy;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.capability.ScarData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

import java.util.UUID;

/**
 * Handles the application of permanent scar effects from apostasy.
 *
 * Only active scars carry penalties, their totals are capped in
 * {@link ScarData}, and the health penalty never takes a player below
 * {@link #HEALTH_FLOOR} maximum health whatever else lowered it. A cleansed
 * scar keeps its record and its wisps. Effects are recomputed after login,
 * respawn, a dimension change, a cleanse and a configuration reload.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public class ScarEffectHandler {

    /** No combination of scars lowers maximum health below five hearts. */
    public static final float HEALTH_FLOOR = 10.0f;

    private static final net.minecraft.resources.ResourceLocation SCAR_HEALTH_MODIFIER_ID =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "scar_health_reduction");
    private static final net.minecraft.resources.ResourceLocation SCAR_LUCK_MODIFIER_ID =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "scar_luck_reduction");

    /**
     * Apply scar effects on player login.
     */
    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            recomputeScarEffects(player);
        }
    }

    /**
     * Apply scar effects on respawn.
     */
    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            recomputeScarEffects(player);
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            recomputeScarEffects(player);
        }
    }

    /** Every online player's scars, after a configuration reload. */
    public static void recomputeAll(net.minecraft.server.MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            recomputeScarEffects(player);
        }
    }

    /**
     * Apply XP penalty from scars.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onXpChange(PlayerXpEvent.XpChange event) {
        if (event.getAmount() <= 0) {
            return; // Only affect XP gains, not losses
        }

        Player player = event.getEntity();
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }

        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(serverPlayer);
        ScarData scarData = data.getScarData();

        if (scarData.getActiveScarCount() == 0) {
            return;
        }

        float totalPenalty = scarData.getTotalXpPenalty();
        if (totalPenalty > 0) {
            int originalXp = event.getAmount();
            int reducedXp = (int) (originalXp * (1.0f - Math.min(totalPenalty, 0.9f)));
            event.setAmount(Math.max(1, reducedXp));
        }
    }

    /**
     * The extra share a death costs a scarred player: fewer experience orbs
     * survive and less is retained. Read by {@code DeathRetention} on the real
     * death; bounded so no combination makes a death take more than everything.
     */
    public static float getDeathPenalty(ServerPlayer player) {
        ScarData scarData = PlayerDivinityCapability.getOrCreate(player).getScarData();
        if (scarData.getActiveScarCount() == 0) {
            return 0f;
        }
        return Math.max(0f, Math.min(0.9f, scarData.getTotalDeathPenalty()));
    }

    /**
     * Recompute all scar effects for a player.
     */
    public static void recomputeScarEffects(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        ScarData scarData = data.getScarData();

        // Apply health reduction
        applyHealthReduction(player, scarData.getTotalHealthReduction());

        // Apply luck reduction
        applyLuckReduction(player, scarData.getTotalLuckReduction());

        if (scarData.getScarCount() > 0) {
            RunicGodsMod.LOGGER.debug("Applied scar effects for player {}: {} scars ({} active), {}% health reduction",
                    player.getName().getString(),
                    scarData.getScarCount(),
                    scarData.getActiveScarCount(),
                    (int)(scarData.getTotalHealthReduction() * 100));
        }
    }

    /**
     * Apply max health reduction from scars.
     */
    private static void applyHealthReduction(ServerPlayer player, float reduction) {
        AttributeInstance healthAttr = player.getAttribute(Attributes.MAX_HEALTH);
        if (healthAttr == null) {
            return;
        }

        // Remove existing modifier
        healthAttr.removeModifier(SCAR_HEALTH_MODIFIER_ID);

        // The share that keeps the floor: whatever else lowered maximum health,
        // scars never take it under HEALTH_FLOOR (and never touch one already there).
        float cappedReduction = allowedHealthReduction((float) healthAttr.getValue(), reduction);
        if (cappedReduction > 0) {

            // Apply as multiplicative reduction
            AttributeModifier modifier = new AttributeModifier(
                    SCAR_HEALTH_MODIFIER_ID,
                    -cappedReduction,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
            );
            healthAttr.addPermanentModifier(modifier);

            // Ensure current health doesn't exceed new max
            if (player.getHealth() > player.getMaxHealth()) {
                player.setHealth(player.getMaxHealth());
            }
        }
    }

    /**
     * The scar health reduction that may apply to a maximum health of
     * {@code maxWithoutScars}: at most 50%, and never below {@link #HEALTH_FLOOR}.
     */
    public static float allowedHealthReduction(float maxWithoutScars, float reduction) {
        if (!(reduction > 0f) || !(maxWithoutScars > HEALTH_FLOOR)) {
            return 0f;
        }
        float floorShare = 1f - HEALTH_FLOOR / maxWithoutScars;
        return Math.max(0f, Math.min(Math.min(reduction, ScarData.MAX_HEALTH_REDUCTION), floorShare));
    }

    /**
     * Apply luck reduction from scars.
     */
    private static void applyLuckReduction(ServerPlayer player, float reduction) {
        AttributeInstance luckAttr = player.getAttribute(Attributes.LUCK);
        if (luckAttr == null) {
            return;
        }

        // Remove existing modifier
        luckAttr.removeModifier(SCAR_LUCK_MODIFIER_ID);

        if (reduction > 0) {
            // Apply as flat reduction
            AttributeModifier modifier = new AttributeModifier(
                    SCAR_LUCK_MODIFIER_ID,
                    -reduction,
                    AttributeModifier.Operation.ADD_VALUE
            );
            luckAttr.addPermanentModifier(modifier);
        }
    }

    /**
     * Get the durability penalty multiplier for a player.
     * Combined with the active blessing by DurabilityDamage before vanilla Unbreaking.
     */
    public static float getDurabilityPenaltyMultiplier(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null) {
            return 1.0f;
        }
        float penalty = data.getScarData().getTotalDurabilityPenalty();
        // Return multiplier > 1 to increase durability loss
        return penalty > 0f ? 1.0f + penalty : 1.0f;
    }

    /**
     * Spawn subtle dark wisp particles on scarred players.
     * Intensity scales with scar count.
     */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 40 != 0) return; // Every 2 seconds

        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        int scarCount = data.getScarData().getScarCount();
        if (scarCount == 0) return;

        if (!(player.level() instanceof ServerLevel serverLevel)) return;

        com.otectus.runic_gods.vfx.EncounterVfx.send(serverLevel, player.getId(), data.getLastAbandonedGodId(), "death",
                "scar", "", com.otectus.runic_gods.vfx.VfxEvent.APOSTASY, com.otectus.runic_gods.vfx.VfxShape.POINT,
                player.position(), player.position(), .3 + Math.min(3, scarCount) * .05, 20, false);
    }

    /**
     * Clear all scar effects from a player (admin command).
     */
    public static void clearScarEffects(ServerPlayer player) {
        AttributeInstance healthAttr = player.getAttribute(Attributes.MAX_HEALTH);
        if (healthAttr != null) {
            healthAttr.removeModifier(SCAR_HEALTH_MODIFIER_ID);
        }

        AttributeInstance luckAttr = player.getAttribute(Attributes.LUCK);
        if (luckAttr != null) {
            luckAttr.removeModifier(SCAR_LUCK_MODIFIER_ID);
        }
    }
}
