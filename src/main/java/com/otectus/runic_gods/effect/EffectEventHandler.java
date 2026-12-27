package com.otectus.runic_gods.effect;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.effect.effects.ConditionalCombatEffect;
import com.otectus.runic_gods.effect.effects.ExperienceBonusEffect;
import com.otectus.runic_gods.effect.effects.HarvestBonusEffect;
import com.otectus.runic_gods.effect.effects.LuckManipulationEffect;
import com.otectus.runic_gods.effect.effects.NourishmentEffect;
import com.otectus.runic_gods.effect.effects.PassiveRegenEffect;
import com.otectus.runic_gods.effect.effects.ReactiveEffectsEffect;
import com.otectus.runic_gods.effect.effects.TransgressionEffect;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerXpEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;

/**
 * The event-driven half of the blessing effects: everything a compiled profile
 * grants that is not a held attribute or leased potion. Each handler reads the
 * player's cached profile, which reconciliation rebuilds whenever tier, state or
 * content changes, so no handler re-derives a blessing from JSON.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID)
public class EffectEventHandler {

    /** Drops a bonus roll must never copy: boss rewards, relics and progression items. */
    public static final TagKey<Item> NEVER_DUPLICATE = TagKey.create(Registries.ITEM,
            new ResourceLocation(RunicGodsMod.MODID, "never_duplicate"));

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // Settle decay and grace first, then recompute from the settled state
            WorshipService.settle(player, WorshipCause.LOGIN);
            EffectProfileCache.recompute(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            EffectProfileCache.recompute(player);
            if (!event.isEndConquered()) {
                EffectProfile profile = EffectProfileCache.get(player);
                if (profile != null) {
                    for (TierEffect effect : profile.getActiveEffects()) {
                        if (effect instanceof ReactiveEffectsEffect reactive
                                && reactive.trigger() == ReactiveEffectsEffect.Trigger.RESPAWN) {
                            reactive.fire(player);
                        }
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            EffectProfileCache.invalidate(player);
            ReactiveEffectsEffect.forget(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            EffectProfileCache.recompute(player);
        }
    }

    public static void onTierChange(ServerPlayer player) {
        EffectProfileCache.recompute(player);
    }

    public static void onBlessingStateChange(ServerPlayer player) {
        EffectProfileCache.recompute(player);
    }

    // ==================== COMBAT EFFECTS ====================

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onPlayerDamaged(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        EffectProfile profile = EffectProfileCache.get(player);
        if (profile == null) {
            return;
        }
        for (TierEffect effect : profile.getActiveEffects()) {
            if (effect instanceof ConditionalCombatEffect combatEffect && combatEffect.getDamageResistance() > 0
                    && combatEffect.isConditionMet(player)) {
                event.setAmount(event.getAmount() * (1f - combatEffect.getDamageResistance()));
            }
            if (effect instanceof ReactiveEffectsEffect reactive && event.getAmount() > 0
                    && reactive.trigger() == ReactiveEffectsEffect.Trigger.HURT) {
                reactive.fire(player);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onPlayerAttack(LivingDamageEvent event) {
        DamageSource source = event.getSource();
        if (!(source.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer || event.getEntity() == player) {
            return;
        }
        EffectProfile profile = EffectProfileCache.get(player);
        if (profile == null) {
            return;
        }
        for (TierEffect effect : profile.getActiveEffects()) {
            if (effect instanceof ConditionalCombatEffect combatEffect && combatEffect.getDamageBonus() > 0
                    && combatEffect.isConditionMet(player)) {
                event.setAmount(event.getAmount() * (1f + combatEffect.getDamageBonus()));
            }
            if (effect instanceof TransgressionEffect transgression) {
                switch (transgression.getTransgressionType()) {
                    case SOUL_LEECH -> player.heal(Math.min(event.getAmount(), event.getEntity().getHealth())
                            * 0.15f * (1 + transgression.getAmplifier()));
                    case VOID_TOUCH -> {
                        event.setAmount(event.getAmount() * (1f + 0.2f * (1 + transgression.getAmplifier())));
                        player.hurt(player.damageSources().magic(), transgression.getSideEffectIntensity());
                    }
                    default -> {
                    }
                }
            }
        }
    }

    // ==================== LOOT EFFECTS (Umbriel - Volatility) ====================

    /**
     * A bonus roll may add one more of an ordinary stackable drop. It never
     * touches a god's drops, a summoned or spawner-farmed mob's drops, an item in
     * {@code #runic_gods:never_duplicate}, or anything that does not stack - so
     * sigils, weapons, relics and quest tokens cannot be copied.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onMobDrops(LivingDropsEvent event) {
        DamageSource source = event.getSource();
        if (!(source.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer || event.getEntity() instanceof ServerPlayer) {
            return;
        }
        if (event.getEntity() instanceof GodBossEntity || isFarmedOrSummoned(event.getEntity())) {
            return;
        }
        EffectProfile profile = EffectProfileCache.get(player);
        if (profile == null) {
            return;
        }
        float chance = 0f;
        for (TierEffect effect : profile.getActiveEffects()) {
            if (effect instanceof LuckManipulationEffect luck) {
                chance = Math.max(chance, luck.getBonusDropChance());
            }
        }
        if (chance <= 0f || player.getRandom().nextFloat() >= chance) {
            return;
        }
        for (ItemEntity drop : event.getDrops()) {
            ItemStack stack = drop.getItem();
            if (stack.isEmpty() || !stack.isStackable() || stack.is(NEVER_DUPLICATE)
                    || stack.getCount() >= stack.getMaxStackSize()) {
                continue;
            }
            stack.grow(1);
            break;
        }
    }

    static boolean isFarmedOrSummoned(net.minecraft.world.entity.LivingEntity entity) {
        if (com.otectus.runic_gods.util.PersistentData.contains(entity, "runic_gods_summon_expire")
                || com.otectus.runic_gods.util.PersistentData.hasUUID(entity, "runic_gods_weapon_owner")) {
            return true;
        }
        return entity instanceof Mob mob && mob.getSpawnType() == MobSpawnType.SPAWNER;
    }

    // ==================== HARVEST (Viren - Sustainability) ====================

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHarvest(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || player instanceof FakePlayer || event.isCanceled()
                || !(event.getState().getBlock() instanceof CropBlock crop) || !crop.isMaxAge(event.getState())) {
            return;
        }
        EffectProfile profile = EffectProfileCache.get(player);
        if (profile == null) {
            return;
        }
        float chance = 0f;
        for (TierEffect effect : profile.getActiveEffects()) {
            if (effect instanceof HarvestBonusEffect bonus) {
                chance = Math.max(chance, bonus.chance());
            }
        }
        if (chance <= 0f || player.getRandom().nextFloat() >= chance) {
            return;
        }
        var drops = Block.getDrops(event.getState(), player.serverLevel(), event.getPos(), null, player, player.getMainHandItem());
        if (drops.isEmpty()) {
            return;
        }
        ItemStack seedItem = crop.getCloneItemStack(player.serverLevel(), event.getPos(), event.getState());
        ItemStack chosen = drops.get(0);
        for (ItemStack candidate : drops) {
            if (!candidate.isEmpty() && !ItemStack.isSameItem(candidate, seedItem)) {
                chosen = candidate;
                break;
            }
        }
        ItemStack bonus = chosen.copy();
        bonus.setCount(1);
        Block.popResource(player.serverLevel(), event.getPos(), bonus);
    }

    // ==================== EXPERIENCE (Nyxara - Arcane study) ====================

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onXpGain(PlayerXpEvent.XpChange event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer || event.getAmount() <= 0) {
            return;
        }
        EffectProfile profile = EffectProfileCache.get(player);
        if (profile == null) {
            return;
        }
        float bonus = 0f;
        for (TierEffect effect : profile.getActiveEffects()) {
            if (effect instanceof ExperienceBonusEffect xp) {
                bonus = Math.max(bonus, xp.fraction());
            }
        }
        if (bonus > 0f) {
            event.setAmount(Math.round(event.getAmount() * (1f + bonus)));
        }
    }

    // ==================== TICKED EFFECTS ====================

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (event.side != LogicalSide.SERVER) return;
        if (!(event.player instanceof ServerPlayer player)) return;

        // Five-tick cadence, staggered by entity id so players do not all tick together.
        if ((player.tickCount + player.getId()) % PassiveRegenEffect.INTERVAL_TICKS != 0) return;

        EffectProfile profile = EffectProfileCache.get(player);
        if (profile == null || profile.isEmpty()) return;

        PassiveRegenEffect.healFromProfile(player, profile);
        NourishmentEffect.nourishFromProfile(player, profile);

        if ((player.tickCount + player.getId()) % OwnedEffectLedger.LEASE_REFRESH_TICKS
                < PassiveRegenEffect.INTERVAL_TICKS) {
            for (TierEffect effect : profile.getActiveEffects()) {
                if (effect instanceof TierEffect.Leased) {
                    effect.apply(player);
                }
            }
        }
    }

    /** True for a server level; keeps the client side out of every handler above. */
    static boolean isServer(net.minecraft.world.level.Level level) {
        return level instanceof ServerLevel;
    }
}
