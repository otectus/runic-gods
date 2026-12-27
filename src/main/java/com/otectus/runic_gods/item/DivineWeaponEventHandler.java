package com.otectus.runic_gods.item;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.ItemDataUtil;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

@EventBusSubscriber(modid = RunicGodsMod.MODID)
public class DivineWeaponEventHandler {

    private static final String LIFESTEAL_KEY = "runic_gods_lifesteal";
    static final float LIFESTEAL_PER_SECOND = 6.0f;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onProjectileDamage(LivingDamageEvent.Post event) {
        if (event.getEntity().level().isClientSide() || event.getNewDamage() <= 0) return;
        if (!(event.getSource().getDirectEntity() instanceof AbstractArrow arrow)) return;
        LivingEntity hitEntity = event.getEntity();
        if (arrow.getOwner() instanceof Player owner
                && !com.otectus.runic_gods.item.ability.AbilitySupport.canAffectAimed(owner, hitEntity)) return;

        if (arrow.getTags().contains("stormstrike_arrow")) {
            DivineBowItem.onStormstrikeArrowHit(arrow, hitEntity);
        }

        if (arrow.getTags().contains("ensnaring_bolt")) {
            DivineCrossbowItem.onEnsnaringBoltHit(arrow, hitEntity);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onStormstrikeAlly(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide()
                || !(event.getSource().getDirectEntity() instanceof AbstractArrow arrow)
                || !(arrow.getOwner() instanceof net.minecraft.server.level.ServerPlayer owner)
                || !com.otectus.runic_gods.item.ability.AbilitySupport.isAlly(owner, event.getEntity())) return;
        boolean storm = arrow.getTags().contains("stormstrike_arrow");
        boolean ensnare = arrow.getTags().contains("ensnaring_bolt");
        if (!storm && !ensnare) return;
        event.setCanceled(true);
        LivingEntity ally = event.getEntity();
        int attune = DivineAttunement.activeTier(owner, "runic_gods:viren");
        float healAmt = 4.0f + (attune >= 2 ? 2.0f : 0.0f);
        com.otectus.runic_gods.devotion.DevotionEvents.markHeal(ally.getUUID(), owner.getUUID(),
                owner.serverLevel().getServer().overworld().getGameTime() + 2L);
        ally.heal(healAmt);
        if (storm) {
            ally.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.REGENERATION, 60, 0), owner);
            arrow.removeTag("stormstrike_arrow");
        } else {
            // Verdant Mend: cleanse Poison/Wither and grant Absorption + Regeneration.
            ally.removeEffect(net.minecraft.world.effect.MobEffects.POISON);
            ally.removeEffect(net.minecraft.world.effect.MobEffects.WITHER);
            ally.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.ABSORPTION, 200, 0), owner);
            ally.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.REGENERATION, 100, 0), owner);
            arrow.removeTag("ensnaring_bolt");
        }
        arrow.discard();
    }

    @SubscribeEvent
    public static void onStormstrikeDamage(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide() || event.getNewDamage() <= 0
                || !(event.getSource().getDirectEntity() instanceof AbstractArrow arrow)
                || !arrow.getTags().contains("stormstrike_arrow")) return;
        if (arrow.getOwner() instanceof Player player
                && !com.otectus.runic_gods.item.ability.AbilitySupport.canAffectAimed(player, event.getEntity())) return;
        event.setNewDamage(event.getNewDamage() + 6);
        event.getEntity().addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 40, 3), arrow.getOwner() != null ? arrow.getOwner() : arrow);
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        DamageSource source = event.getSource();
        if (!(source.getEntity() instanceof Player player)) return;

        LivingEntity killed = event.getEntity();
        if (source.getDirectEntity() == player) DivineWeaponItem.onKillWithDivineWeapon(player, killed);
    }

    @SubscribeEvent
    public static void onExperience(LivingExperienceDropEvent event) {
        Player player = event.getAttackingPlayer();
        if (player != null && player.getMainHandItem().getItem() instanceof DivineWeaponItem weapon
                && weapon.getGodId().equals("nyxara")) {
            float bonus = DivineAttunement.activeTier(player, "nyxara") >= 1 ? 0.20f : 0.15f;
            event.setDroppedExperience(event.getDroppedExperience() + Math.round(event.getDroppedExperience() * bonus));
        }
    }

    @SubscribeEvent
    public static void onWeaponHurt(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide() || !(event.getSource().getEntity() instanceof Player player)
                || event.getSource().getDirectEntity() != player
                || !event.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)) return;
        if (!(player.getMainHandItem().getItem() instanceof DivineWeaponItem weapon)) return;

        int attune = DivineAttunement.activeTier(player, weapon.getGodId());
        boolean chargedSwing = event.getNewDamage() >= 4.0f;
        if (attune > 0 && chargedSwing) {
            event.setNewDamage(event.getNewDamage() + DivineAttunement.bonusDamage(attune));
        }

        if (weapon.getGodId().equals("aurex") && chargedSwing) {
            // Masterwork Tempering: +20% bonus (capped at +5.0) vs constructs, golems, and armored foes;
            // fortified stance (Resistance I) when Exalted+ on a 3s internal cooldown.
            LivingEntity target = event.getEntity();
            boolean armoredOrConstruct = target.getArmorValue() > 0
                    || target instanceof net.minecraft.world.entity.animal.AbstractGolem;
            if (armoredOrConstruct) {
                event.setNewDamage(event.getNewDamage() + Math.min(5.0f, event.getNewDamage() * 0.20f));
            }
            if (attune >= 2) {
                long now = DivineCooldowns.now(player);
                if (now - player.getPersistentData().getLong("runic_gods_aurex_fortify") >= 60L) {
                    player.getPersistentData().putLong("runic_gods_aurex_fortify", now);
                    player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 40, 0, true, false), player);
                }
            }
        } else if (weapon.getGodId().equals("nyxara") && chargedSwing) {
            // Veil Echo: periodic arcane pulse bonus damage on melee strike (1.5s internal cooldown).
            long now = DivineCooldowns.now(player);
            if (now - player.getPersistentData().getLong("runic_gods_veil_echo") >= 30L) {
                player.getPersistentData().putLong("runic_gods_veil_echo", now);
                event.setNewDamage(event.getNewDamage() + 3.0f + (attune >= 2 ? 2.0f : 0.0f));
                if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
                    com.otectus.runic_gods.item.ability.AbilitySupport.visual(sp.serverLevel(), sp,
                            player.getMainHandItem(), com.otectus.runic_gods.vfx.VfxShape.LINE,
                            sp.getEyePosition(), event.getEntity().getEyePosition(), 0.2);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onWeaponDamage(LivingDamageEvent.Post event) {
        if (event.getEntity().level().isClientSide() || event.getNewDamage() <= 0
                || !(event.getSource().getEntity() instanceof Player player)
                || event.getSource().getDirectEntity() != player
                || !event.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)) return;
        var stack = player.getMainHandItem();
        if (stack.getItem() instanceof DivineWeaponItem weapon && weapon.getGodId().equals("mortyss")
                && ItemDataUtil.getDivineFlagLong(stack, "SanguinePact_expiry") > DivineCooldowns.now(player)
                && com.otectus.runic_gods.item.ability.AbilitySupport.canHit(player, event.getEntity())) {
            float healed = Math.min(event.getNewDamage(), event.getEntity().getHealth()) * 0.3f;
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
    public static void onPearl(EntityTeleportEvent.EnderPearl event) {
        Player player = event.getPlayer();
        boolean holdingChrono = (player.getMainHandItem().getItem() instanceof DivineWeaponItem main && main.getGodId().equals("chronyx"))
                || (player.getOffhandItem().getItem() instanceof DivineWeaponItem off && off.getGodId().equals("chronyx"));
        if (holdingChrono) event.setAttackDamage(0);
    }
}
