package com.otectus.runic_gods.effect;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.apostasy.ScarEffectHandler;
import com.otectus.runic_gods.effect.effects.DeathPenaltyReductionEffect;
import com.otectus.runic_gods.util.PersistentData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameRules;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mortyss's death retention, through the lifecycle of one real death.
 *
 * Only a death that actually happened is considered: the drop and experience
 * events below fire after every cancellation and revival mechanic (totems, mods
 * cancelling {@code LivingDeathEvent}) has already had its say, so nothing is
 * decided from a death that was then averted. {@code keepInventory} keeps
 * everything already, so retention steps aside.
 *
 * Retained items leave the drop list - so a grave mod listening later never
 * also receives them - and are written, with their exact NBT, into the
 * persisted subtag Forge carries onto the respawned player. Retained
 * experience is subtracted from the orbs the death drops and restored to the
 * new player. Both are delivered exactly once, keyed by a death id, and the
 * record is cleared on delivery so a later death or an XP purchase inherits
 * nothing.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class DeathRetention {

    private static final String TAG = "runic_gods:death_retention";
    private static final String DEATH_ID = "DeathId";
    private static final String ITEMS = "Items";
    private static final String XP = "Experience";
    private static final String DELIVERED = "Delivered";
    private static final String CARRIED_ITEMS = "CarriedItems";
    private static final String CARRIED_XP = "CarriedExperience";
    /** Transient per-death identity set of hotbar/armor stacks marked for guaranteed retention. */
    private static final Map<UUID, Set<ItemStack>> GUARANTEED_SLOTS = new ConcurrentHashMap<>();

    private DeathRetention() {
    }

    public static void clearTransient() {
        GUARANTEED_SLOTS.clear();
    }

    public static void forget(UUID playerId) {
        GUARANTEED_SLOTS.remove(playerId);
    }

    /** Retention as the player's live profile declares it right now; scars reduce it. */
    static float itemRetention(ServerPlayer player) {
        DeathPenaltyReductionEffect effect = effectFor(player);
        float base = effect == null ? 0f : effect.getItemRetentionChance();
        return Math.max(0f, base * (1f - scarPenalty(player)));
    }

    static float xpRetention(ServerPlayer player) {
        DeathPenaltyReductionEffect effect = effectFor(player);
        float base = effect == null ? 0f : effect.getXpRetentionPercent();
        return Math.max(0f, Math.min(1f, base * (1f - scarPenalty(player))));
    }

    private static float scarPenalty(ServerPlayer player) {
        return Math.max(0f, Math.min(0.9f, ScarEffectHandler.getDeathPenalty(player)));
    }

    private static DeathPenaltyReductionEffect effectFor(ServerPlayer player) {
        EffectProfile profile = EffectProfileCache.get(player);
        if (profile == null) return null;
        for (TierEffect effect : profile.getActiveEffects()) {
            if (effect instanceof DeathPenaltyReductionEffect death) {
                return death;
            }
        }
        return null;
    }

    private static boolean keepInventory(ServerPlayer player) {
        return player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY);
    }

    /** Snapshots hotbar and armor stack identities right before death drops are built. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        GUARANTEED_SLOTS.remove(player.getUUID());
        if (keepInventory(player)) {
            return;
        }
        DeathPenaltyReductionEffect effect = effectFor(player);
        if (effect == null || (!effect.shouldKeepHotbar() && !effect.shouldKeepArmor())) {
            return;
        }
        Set<ItemStack> keep = Collections.newSetFromMap(new IdentityHashMap<>());
        if (effect.shouldKeepHotbar()) {
            var items = player.getInventory().items;
            int hotbar = Math.min(9, items.size());
            for (int i = 0; i < hotbar; i++) {
                ItemStack stack = items.get(i);
                if (!stack.isEmpty() && !hasVanishing(stack)) {
                    keep.add(stack);
                }
            }
        }
        if (effect.shouldKeepArmor()) {
            for (ItemStack stack : player.getInventory().armor) {
                if (!stack.isEmpty() && !hasVanishing(stack)) {
                    keep.add(stack);
                }
            }
        }
        if (!keep.isEmpty()) {
            GUARANTEED_SLOTS.put(player.getUUID(), keep);
        }
    }

    private static boolean hasVanishing(ItemStack stack) {
        return EnchantmentHelper.has(stack, net.minecraft.world.item.enchantment.EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP);
    }

    static boolean shouldRetainDrop(ItemStack stack, @Nullable Set<ItemStack> guaranteed, float chance, float randomRoll) {
        if (stack.isEmpty() || hasVanishing(stack)) {
            return false;
        }
        if (guaranteed != null && guaranteed.contains(stack)) {
            return true;
        }
        return chance > 0f && randomRoll < chance;
    }

    /** Runs early so a grave mod collecting the drops later never sees a retained stack. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Set<ItemStack> guaranteed = GUARANTEED_SLOTS.remove(player.getUUID());
        if (keepInventory(player)) {
            return;
        }
        float chance = itemRetention(player);
        if (chance <= 0f && (guaranteed == null || guaranteed.isEmpty())) {
            return;
        }
        CompoundTag record = recordForThisDeath(player);
        ListTag retained = new ListTag();
        Iterator<ItemEntity> drops = event.getDrops().iterator();
        while (drops.hasNext()) {
            ItemEntity drop = drops.next();
            ItemStack stack = drop.getItem();
            if (!shouldRetainDrop(stack, guaranteed, chance, player.getRandom().nextFloat())) {
                continue;
            }
            retained.add(stack.save(player.registryAccess()));
            drops.remove();
        }
        if (!retained.isEmpty()) {
            record.put(ITEMS, retained);
        }
    }

    /** The orbs a death drops lose the retained share; the share waits for the respawned player. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onExperienceDrop(LivingExperienceDropEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || keepInventory(player)) {
            return;
        }
        float share = xpRetention(player);
        float penalty = scarPenalty(player);
        int dropped = event.getDroppedExperience();
        int total = Math.max(0, player.totalExperience);
        int kept = Math.round(total * share);
        // Scars make the death cost more: fewer orbs survive to be picked back up.
        int orbs = Math.max(0, Math.round(dropped * (1f - share) * (1f - penalty)));
        event.setDroppedExperience(orbs);
        if (kept > 0) {
            recordForThisDeath(player).putInt(XP, kept);
        }
    }

    /**
     * Delivered once, on the respawned player. Nothing is delivered on a clone
     * that was not a death, and a record already delivered is never replayed.
     */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.isEndConquered()) {
            return;
        }
        GUARANTEED_SLOTS.remove(player.getUUID());
        CompoundTag persisted = PersistentData.peekCompound(player, Player.PERSISTED_NBT_TAG);
        if (persisted == null || !persisted.contains(TAG, Tag.TAG_COMPOUND)) {
            return;
        }
        CompoundTag record = persisted.getCompound(TAG);
        persisted.remove(TAG);
        if (record.getBoolean(DELIVERED)) {
            return;
        }
        int xp = record.getInt(XP) + record.getInt(CARRIED_XP);
        if (xp > 0) {
            player.giveExperiencePoints(xp);
        }
        ListTag items = record.getList(ITEMS, Tag.TAG_COMPOUND).copy();
        items.addAll(record.getList(CARRIED_ITEMS, Tag.TAG_COMPOUND));
        for (int i = 0; i < items.size(); i++) {
            ItemStack stack = ItemStack.parseOptional(player.registryAccess(), items.getCompound(i));
            if (!stack.isEmpty() && !player.getInventory().add(stack)) {
                // Inventory full: at the player's feet, owned by them for pickup.
                ItemEntity dropped = player.drop(stack, false);
                if (dropped != null) {
                    dropped.setTarget(player.getUUID());
                }
            }
        }
    }

    /**
     * The record of the death happening this tick. Experience drops before items
     * within one death, so both land in the same record. A record an earlier
     * death left undelivered (its respawn never came, e.g. a respawn that was
     * an End return) is carried into the new one, so no retained stack is ever
     * dropped from the books.
     */
    private static CompoundTag recordForThisDeath(ServerPlayer player) {
        long tick = player.level().getGameTime();
        CompoundTag persisted = persisted(player);
        CompoundTag carried = null;
        if (persisted.contains(TAG, Tag.TAG_COMPOUND)) {
            CompoundTag existing = persisted.getCompound(TAG);
            if (existing.getLong("Tick") == tick && !existing.getBoolean(DELIVERED)) {
                return existing;
            }
            if (!existing.getBoolean(DELIVERED)) {
                carried = existing;
            }
        }
        CompoundTag record = new CompoundTag();
        record.putUUID(DEATH_ID, UUID.randomUUID());
        record.putLong("Tick", tick);
        if (carried != null) {
            record.put(CARRIED_ITEMS, carried.getList(ITEMS, Tag.TAG_COMPOUND).copy());
            ListTag older = carried.getList(CARRIED_ITEMS, Tag.TAG_COMPOUND);
            for (int i = 0; i < older.size(); i++) {
                record.getList(CARRIED_ITEMS, Tag.TAG_COMPOUND).add(older.getCompound(i).copy());
            }
            record.putInt(CARRIED_XP, carried.getInt(XP) + carried.getInt(CARRIED_XP));
        }
        persisted.put(TAG, record);
        return record;
    }

    /** Forge copies this subtag onto the new player of a death clone. */
    private static CompoundTag persisted(Player player) {
        CompoundTag root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) {
            root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }

    /** What a pending restoration holds, for the status screen and tests. */
    public static int pendingItems(Player player) {
        CompoundTag persisted = PersistentData.peekCompound(player, Player.PERSISTED_NBT_TAG);
        if (persisted == null || !persisted.contains(TAG, Tag.TAG_COMPOUND)) return 0;
        CompoundTag record = persisted.getCompound(TAG);
        return record.getList(ITEMS, Tag.TAG_COMPOUND).size() + record.getList(CARRIED_ITEMS, Tag.TAG_COMPOUND).size();
    }

    public static int pendingExperience(Player player) {
        CompoundTag persisted = PersistentData.peekCompound(player, Player.PERSISTED_NBT_TAG);
        if (persisted == null || !persisted.contains(TAG, Tag.TAG_COMPOUND)) return 0;
        CompoundTag record = persisted.getCompound(TAG);
        return record.getInt(XP) + record.getInt(CARRIED_XP);
    }
}
