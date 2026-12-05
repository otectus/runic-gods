package com.otectus.runic_gods.item;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Forge event handler for successful divine weapon damage and kill-based passives.
 * <p>
 * Handles:
 * - Stormstrike arrow impacts (DivineBowItem): spawns lightning on hit
 * - Ensnaring bolt impacts (DivineCrossbowItem): roots + poisons target
 * - Kill passives (DivineWeaponItem): Mortyss heal-on-kill, Nyxara XP-on-kill
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID)
public class DivineWeaponEventHandler {

    private static final String LIFESTEAL_KEY = "runic_gods_lifesteal";
    /** The Sanguine Pact heals at most this much per second. */
    static final float LIFESTEAL_PER_SECOND = 6.0f;

    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void onProjectileDamage(net.minecraftforge.event.entity.living.LivingDamageEvent event) {
        if (event.getEntity().level().isClientSide() || event.getAmount() <= 0) return;
        if (!(event.getSource().getDirectEntity() instanceof AbstractArrow arrow)) return;
        LivingEntity hitEntity = event.getEntity();
        if (arrow.getOwner() instanceof Player owner
                && !com.otectus.runic_gods.item.ability.AbilitySupport.canAffectAimed(owner, hitEntity)) return;

        // Stormstrike arrow (DivineBowItem)
        if (arrow.getTags().contains("stormstrike_arrow")) {
            DivineBowItem.onStormstrikeArrowHit(arrow, hitEntity);
        }

        // Ensnaring bolt (DivineCrossbowItem)
        if (arrow.getTags().contains("ensnaring_bolt")) {
            DivineCrossbowItem.onEnsnaringBoltHit(arrow, hitEntity);
        }
    }

    /**
     * The Lifewood Bow's support mode: a Stormstrike arrow that reaches an ally
     * does no harm and heals instead. Hostile hits keep their damage and root.
     */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGH)
    public static void onStormstrikeAlly(net.minecraftforge.event.entity.living.LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide()
                || !(event.getSource().getDirectEntity() instanceof AbstractArrow arrow)
                || !arrow.getTags().contains("stormstrike_arrow")
                || !(arrow.getOwner() instanceof net.minecraft.server.level.ServerPlayer owner)
                || !com.otectus.runic_gods.item.ability.AbilitySupport.isAlly(owner, event.getEntity())) return;
        event.setCanceled(true);
        LivingEntity ally = event.getEntity();
        com.otectus.runic_gods.devotion.DevotionEvents.markHeal(ally.getUUID(), owner.getUUID(),
                owner.serverLevel().getServer().overworld().getGameTime() + 2L);
        ally.heal(4.0f);
        ally.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION, 60, 0), owner);
        arrow.removeTag("stormstrike_arrow");
        arrow.discard();
    }

    @SubscribeEvent
    public static void onStormstrikeDamage(net.minecraftforge.event.entity.living.LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide() || event.getAmount() <= 0
                || !(event.getSource().getDirectEntity() instanceof AbstractArrow arrow)
                || !arrow.getTags().contains("stormstrike_arrow")) return;
        if (arrow.getOwner() instanceof Player player
                && !com.otectus.runic_gods.item.ability.AbilitySupport.canAffectAimed(player, event.getEntity())) return;
        // One attributed damage event avoids a preliminary lightning hit consuming hurt immunity.
        event.setAmount(event.getAmount() + 6);
        // The root half of the hostile mode.
        event.getEntity().addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 40, 3), arrow.getOwner() != null ? arrow.getOwner() : arrow);
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        DamageSource source = event.getSource();
        if (!(source.getEntity() instanceof Player player)) return;

        LivingEntity killed = event.getEntity();

        // Divine melee weapon kill passives (Mortyss heal, Nyxara XP)
        if (source.getDirectEntity() == player) DivineWeaponItem.onKillWithDivineWeapon(player, killed);
    }

    @SubscribeEvent
    public static void onExperience(net.minecraftforge.event.entity.living.LivingExperienceDropEvent event) {
        Player player = event.getAttackingPlayer();
        if (player != null && player.getMainHandItem().getItem() instanceof DivineWeaponItem weapon
                && weapon.getGodId().equals("nyxara")) {
            event.setDroppedExperience(event.getDroppedExperience() + Math.round(event.getDroppedExperience() * 0.15f));
        }
    }

    @SubscribeEvent
    public static void onWeaponHurt(net.minecraftforge.event.entity.living.LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide() || !(event.getSource().getEntity() instanceof Player player)
                || event.getSource().getDirectEntity() != player || !event.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)) return;
        if (player.getMainHandItem().getItem() instanceof DivineWeaponItem weapon
                && weapon.getGodId().equals("aurex") && event.getEntity().isInvertedHealAndHarm()) {
            event.setAmount(event.getAmount() + 3);
        }
    }

    @SubscribeEvent
    public static void onWeaponDamage(net.minecraftforge.event.entity.living.LivingDamageEvent event) {
        if (event.getEntity().level().isClientSide() || event.getAmount() <= 0
                || !(event.getSource().getEntity() instanceof Player player)
                || event.getSource().getDirectEntity() != player
                || !event.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)) return;
        var stack = player.getMainHandItem();
        if (stack.getItem() instanceof DivineWeaponItem weapon && weapon.getGodId().equals("mortyss")
                && stack.hasTag() && stack.getTag().getCompound("DivineFlags").getLong("SanguinePact_expiry") > DivineCooldowns.now(player)
                && com.otectus.runic_gods.item.ability.AbilitySupport.canHit(player, event.getEntity())) {
            // Heals from damage that really landed, against a legal target, at most three hearts a second.
            float healed = Math.min(event.getAmount(), event.getEntity().getHealth()) * 0.3f;
            var data = player.getPersistentData().getCompound(LIFESTEAL_KEY);
            long now = DivineCooldowns.now(player);
            if (now - data.getLong("Since") >= 20L) {
                data.putLong("Since", now);
                data.putFloat("Healed", 0f);
            }
            float allowed = Math.max(0f, LIFESTEAL_PER_SECOND - data.getFloat("Healed"));
            float granted = Math.min(healed, allowed);
            if (granted > 0f) {
                player.heal(granted);
                data.putFloat("Healed", data.getFloat("Healed") + granted);
                player.getPersistentData().put(LIFESTEAL_KEY, data);
            }
            event.getEntity().addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WITHER, 80, 0), player);
        }
    }

    @SubscribeEvent
    public static void onPearl(net.minecraftforge.event.entity.EntityTeleportEvent.EnderPearl event) {
        Player player = event.getPlayer();
        boolean holdingChrono = (player.getMainHandItem().getItem() instanceof DivineWeaponItem main && main.getGodId().equals("chronyx"))
                || (player.getOffhandItem().getItem() instanceof DivineWeaponItem off && off.getGodId().equals("chronyx"));
        if (holdingChrono) event.setAttackDamage(0);
    }
}
