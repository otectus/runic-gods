package com.otectus.runic_gods.offering;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.EvidenceLedger;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.item.ability.WeaponSummons;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/**
 * Records the evidence offering rules ask for, as the server sees it happen.
 *
 * Crafting or smelting an item earns craft credit for that item id. An item
 * dropped by a hostile creature earns kill credit for the player who killed
 * it - directly, with a projectile, through a tamed pet or through one of the
 * player's own weapon summons - and one dropped by undead earns deathbound
 * credit as well. Spawner mobs, other players and anything not hostile earn
 * nothing, so a mob farm or a friendly kill is not devotion.
 *
 * Smithing-table upgrades raise no craft event in Forge 1.20.1 and so earn no
 * craft credit; Aurex's rule excludes them for that reason.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class EvidenceTracker {

    private EvidenceTracker() {
    }

    @SubscribeEvent
    public static void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            creditCrafted(player, event.getCrafting());
        }
    }

    /** Records craft-origin offering credit for non-table crafting bridges as well. */
    public static void creditCrafted(ServerPlayer player, ItemStack crafted) {
        if (!(player instanceof FakePlayer) && !crafted.isEmpty()) {
            credit(player, EvidenceLedger.Kind.CRAFTED, crafted);
        }
    }

    @SubscribeEvent
    public static void onSmelted(PlayerEvent.ItemSmeltedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            credit(player, EvidenceLedger.Kind.CRAFTED, event.getSmelting());
        }
    }

    /** Lowest priority, so only drops that survive every other listener earn credit. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDrops(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || !qualifies(victim)) {
            return;
        }
        ServerPlayer player = creditedPlayer(event.getSource(), victim);
        if (player == null) {
            return;
        }
        boolean undead = victim.getType().is(EntityTypeTags.UNDEAD);
        for (ItemEntity drop : event.getDrops()) {
            ItemStack stack = drop.getItem();
            credit(player, EvidenceLedger.Kind.KILL, stack);
            if (undead) {
                credit(player, EvidenceLedger.Kind.DEATHBOUND, stack);
            }
        }
    }

    /**
     * A hostile creature that did not come from a spawner and was not called up
     * by this mod, and never a player. A weapon's, an avatar's or a trial's
     * summon is excluded so summoning and killing it again is not a farm.
     */
    public static boolean qualifies(LivingEntity victim) {
        if (!(victim instanceof Enemy) || victim instanceof Player || isRunicSummon(victim)) {
            return false;
        }
        return !(victim instanceof Mob mob) || mob.getSpawnType() != MobSpawnType.SPAWNER;
    }

    /** Anything Runic Gods itself summoned: a divine weapon's, an avatar's or an apostasy trial's. */
    public static boolean isRunicSummon(Entity entity) {
        var data = com.otectus.runic_gods.util.PersistentData.peek(entity);
        if (data != null && (data.hasUUID(WeaponSummons.OWNER)
                || data.hasUUID(com.otectus.runic_gods.boss.ability.SummonExpiryHandler.OWNER_KEY)
                || data.hasUUID(com.otectus.runic_gods.apostasy.ApostasyTrialManager.SUMMON_OWNER))) {
            return true;
        }
        for (String tag : entity.getTags()) {
            if (tag.startsWith(com.otectus.runic_gods.boss.ability.SummonExpiryHandler.SUMMON_TAG_PREFIX)
                    || tag.equals(com.otectus.runic_gods.boss.ability.SummonExpiryHandler.TAG)
                    || tag.equals(WeaponSummons.TAG)) return true;
        }
        return false;
    }

    /**
     * The player a kill counts for: the source's attacker when that is a player
     * (projectiles report their shooter), the owner of a tamed pet or of one of
     * the player's own weapon summons, or else whoever the victim credits.
     */
    @Nullable
    public static ServerPlayer creditedPlayer(DamageSource source, LivingEntity victim) {
        ServerPlayer player = asPlayer(source.getEntity(), victim);
        if (player == null) {
            player = asPlayer(victim.getKillCredit(), victim);
        }
        return player == null || player instanceof FakePlayer ? null : player;
    }

    @Nullable
    private static ServerPlayer asPlayer(@Nullable Entity entity, LivingEntity victim) {
        if (entity instanceof ServerPlayer player) {
            return player;
        }
        return com.otectus.runic_gods.compat.ModEntityRelations.playerOwner(entity, victim.level().getServer());
    }

    private static void credit(ServerPlayer player, EvidenceLedger.Kind kind, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (key == null) {
            return;
        }
        PlayerDivinityCapability.get(player).ifPresent(data -> {
            if (!data.isFutureSchema()) {
                data.getEvidence().add(kind, key.toString(), stack.getCount());
            }
        });
    }
}
