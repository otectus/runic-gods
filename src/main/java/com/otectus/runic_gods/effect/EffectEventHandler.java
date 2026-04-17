package com.otectus.runic_gods.effect;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.effect.effects.*;
import com.otectus.runic_gods.favor.FavorCalculator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerXpEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;

import java.util.Random;

@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID)
public class EffectEventHandler {

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // Update favor and state first
            FavorCalculator.updateOnLogin(player);
            // Then recompute effects
            EffectProfileCache.recompute(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // Restore retained items from death
            CompoundTag persistentData = player.getPersistentData();
            if (persistentData.contains("runic_gods:retained_items", Tag.TAG_LIST)) {
                ListTag retainedItems = persistentData.getList("runic_gods:retained_items", Tag.TAG_COMPOUND);
                for (int i = 0; i < retainedItems.size(); i++) {
                    ItemStack stack = ItemStack.of(retainedItems.getCompound(i));
                    if (!stack.isEmpty() && !player.getInventory().add(stack)) {
                        // Inventory full - drop remaining items at player's feet
                        player.drop(stack, false);
                    }
                }
                persistentData.remove("runic_gods:retained_items");
            }

            // Recompute effects after respawn
            EffectProfileCache.recompute(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // Clean up cache entry
            EffectProfileCache.invalidate(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // Reapply effects after dimension change
            EffectProfileCache.recompute(player);
        }
    }

    public static void onTierChange(ServerPlayer player) {
        EffectProfileCache.recompute(player);
    }

    public static void onBlessingStateChange(ServerPlayer player) {
        EffectProfileCache.recompute(player);
    }

    // ==================== COMBAT EFFECTS (Khelr - Pressure) ====================

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onPlayerDamaged(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        EffectProfile profile = EffectProfileCache.get(player);
        if (profile == null) {
            return;
        }

        // Apply conditional combat damage resistance
        for (TierEffect effect : profile.getActiveEffects()) {
            if (effect instanceof ConditionalCombatEffect combatEffect) {
                if (combatEffect.isConditionMet(player)) {
                    float resistance = combatEffect.getDamageResistance();
                    if (resistance > 0) {
                        float newDamage = event.getAmount() * (1f - resistance);
                        event.setAmount(newDamage);
                    }
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onPlayerAttack(LivingDamageEvent event) {
        DamageSource source = event.getSource();
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        EffectProfile profile = EffectProfileCache.get(player);
        if (profile == null) {
            return;
        }

        // Apply conditional combat damage bonus
        for (TierEffect effect : profile.getActiveEffects()) {
            if (effect instanceof ConditionalCombatEffect combatEffect) {
                if (combatEffect.isConditionMet(player)) {
                    float bonus = combatEffect.getDamageBonus();
                    if (bonus > 0) {
                        float newDamage = event.getAmount() * (1f + bonus);
                        event.setAmount(newDamage);
                    }
                }
            }

            // Nyxara transgression combat effects
            if (effect instanceof TransgressionEffect transgression) {
                switch (transgression.getTransgressionType()) {
                    case SOUL_LEECH -> {
                        // Heal attacker for a fraction of damage dealt
                        float healAmount = event.getAmount() * 0.15f * (1 + transgression.getAmplifier());
                        player.heal(healAmount);
                    }
                    case VOID_TOUCH -> {
                        // Bonus damage but self-recoil
                        float bonusMult = 0.2f * (1 + transgression.getAmplifier());
                        event.setAmount(event.getAmount() * (1f + bonusMult));
                        player.hurt(player.damageSources().magic(), transgression.getSideEffectIntensity());
                    }
                    default -> {}
                }
            }
        }
    }

    // ==================== DEATH EFFECTS (Mortyss - Finality) ====================

    private static final Random RANDOM = new Random();

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        EffectProfile profile = EffectProfileCache.get(player);
        if (profile == null) {
            return;
        }

        // Store death penalty effects for use in drops event
        for (TierEffect effect : profile.getActiveEffects()) {
            if (effect instanceof DeathPenaltyReductionEffect deathEffect) {
                // Store in player's persistent data for respawn handling
                player.getPersistentData().putFloat("runic_gods:xp_retention", deathEffect.getXpRetentionPercent());
                player.getPersistentData().putFloat("runic_gods:item_retention", deathEffect.getItemRetentionChance());
                player.getPersistentData().putBoolean("runic_gods:keep_hotbar", deathEffect.shouldKeepHotbar());
                player.getPersistentData().putBoolean("runic_gods:keep_armor", deathEffect.shouldKeepArmor());
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlayerDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        float itemRetention = player.getPersistentData().getFloat("runic_gods:item_retention");
        boolean keepHotbar = player.getPersistentData().getBoolean("runic_gods:keep_hotbar");
        boolean keepArmor = player.getPersistentData().getBoolean("runic_gods:keep_armor");

        if (itemRetention > 0 || keepHotbar || keepArmor) {
            ListTag retainedItems = new ListTag();

            event.getDrops().removeIf(itemEntity -> {
                ItemStack stack = itemEntity.getItem();

                if (RANDOM.nextFloat() < itemRetention) {
                    // Serialize item for restoration on respawn
                    retainedItems.add(stack.save(new CompoundTag()));
                    return true;
                }
                return false;
            });

            if (!retainedItems.isEmpty()) {
                player.getPersistentData().put("runic_gods:retained_items", retainedItems);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerXpDrop(PlayerXpEvent.XpChange event) {
        Player player = event.getEntity();
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }

        // Check if this is XP loss from death (negative change)
        if (event.getAmount() < 0) {
            float xpRetention = serverPlayer.getPersistentData().getFloat("runic_gods:xp_retention");
            if (xpRetention > 0) {
                // Reduce XP loss
                int reduced = (int) (event.getAmount() * (1f - xpRetention));
                event.setAmount(reduced);
            }
        }
    }

    // ==================== LOOT EFFECTS (Umbriel - Volatility) ====================

    @SubscribeEvent
    public static void onMobDrops(LivingDropsEvent event) {
        DamageSource source = event.getSource();
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        EffectProfile profile = EffectProfileCache.get(player);
        if (profile == null) {
            return;
        }

        for (TierEffect effect : profile.getActiveEffects()) {
            if (effect instanceof LuckManipulationEffect luckEffect) {
                float bonusChance = luckEffect.getBonusDropChance();
                if (bonusChance > 0 && RANDOM.nextFloat() < bonusChance) {
                    // Duplicate random drops
                    event.getDrops().forEach(drop -> {
                        if (RANDOM.nextFloat() < 0.5f) {
                            ItemStack bonus = drop.getItem().copy();
                            drop.getItem().grow(bonus.getCount());
                        }
                    });
                }
            }
        }
    }

    // ==================== COOLDOWN EFFECTS (Chronyx - Momentum) ====================

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (event.side != LogicalSide.SERVER) return;
        if (!(event.player instanceof ServerPlayer player)) return;

        // Only check every 5 ticks for performance
        if (player.tickCount % 5 != 0) return;

        EffectProfile profile = EffectProfileCache.get(player);
        if (profile == null) return;

        // Chronyx cooldown acceleration: tick down item cooldowns faster
        float cooldownMult = profile.getMultiplier(EffectType.COOLDOWN_MODIFIER);
        if (cooldownMult < 1.0f) {
            // At 0.70x multiplier, extra tick calls = 30% faster cooldown recovery
            int extraTicks = (int) ((1.0f - cooldownMult) * 5);
            for (int i = 0; i < extraTicks; i++) {
                player.getCooldowns().tick();
            }
        }
    }

    // ==================== DURABILITY EFFECTS (Aurex - Permanence) ====================

    // Durability multiplier is stored in EffectProfile.getMultiplier(EffectType.DURABILITY_MULTIPLIER).
    // Full integration requires a mixin into ItemStack.hurtAndBreak() to apply the multiplier.
    // The multiplier value is retrievable via: EffectProfileCache.get(player).getMultiplier(EffectType.DURABILITY_MULTIPLIER)
    // TODO: Add mixin for complete durability protection
}
