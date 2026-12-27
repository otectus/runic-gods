package com.otectus.runic_gods.effect;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.config.RunicGodsConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * CHRONYX - cooldown reduction for an explicit allowlist of vanilla items.
 *
 * 0.2 ticked the whole vanilla cooldown manager faster, which shortened every
 * mod's item cooldown along with the ones the blessing meant. Now a configured
 * item with a known base cooldown is re-timed exactly once, on the tick after
 * its use started the cooldown: a 0.8 multiplier on a 20-tick ender pearl is a
 * 16-tick cooldown. Items that are not listed are never touched. Runic Gods'
 * own abilities apply the multiplier when their cooldown starts.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class VanillaCooldownReduction {

    private static final Map<UUID, Set<Item>> PENDING = new ConcurrentHashMap<>();

    private static volatile List<? extends String> parsedFrom = null;
    private static volatile Map<Item, Integer> baseTicks = Map.of();

    private VanillaCooldownReduction() {
    }

    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Item item = event.getItemStack().getItem();
        if (allowlist().containsKey(item) && multiplier(player) < 1.0f) {
            PENDING.computeIfAbsent(player.getUUID(), id -> new HashSet<>()).add(item);
        }
    }

    /** Consumables such as Chorus Fruit start their cooldown on finishUsingItem, not on initial right-click. */
    @SubscribeEvent
    public static void onUseFinish(LivingEntityUseItemEvent.Finish event) {
        if (event.getEntity().level().isClientSide() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Item item = event.getItem().getItem();
        if (allowlist().containsKey(item) && multiplier(player) < 1.0f) {
            PENDING.computeIfAbsent(player.getUUID(), id -> new HashSet<>()).add(item);
        }
    }

    public static void clearAll() {
        PENDING.clear();
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.side != LogicalSide.SERVER
                || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        Set<Item> used = PENDING.remove(player.getUUID());
        if (used == null) {
            return;
        }
        float multiplier = multiplier(player);
        for (Item item : used) {
            Integer base = allowlist().get(item);
            if (base == null || !player.getCooldowns().isOnCooldown(item)) {
                continue;
            }
            // A fresh cooldown reads as (nearly) full; anything else was not ours to re-time.
            if (player.getCooldowns().getCooldownPercent(item, 0.0f) < 0.9f) {
                continue;
            }
            player.getCooldowns().removeCooldown(item);
            player.getCooldowns().addCooldown(item, reducedTicks(base, multiplier));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        PENDING.remove(event.getEntity().getUUID());
    }

    /** {@code base x multiplier}, rounded, never below one tick. */
    public static int reducedTicks(int base, float multiplier) {
        if (!Float.isFinite(multiplier) || multiplier >= 1.0f) {
            return base;
        }
        return Math.max(1, Math.round(base * Math.max(0.2f, multiplier)));
    }

    static float multiplier(ServerPlayer player) {
        EffectProfile profile = EffectProfileCache.get(player);
        if (profile == null) return 1.0f;
        float multiplier = profile.getMultiplier(EffectType.COOLDOWN_MODIFIER);
        return Float.isFinite(multiplier) && multiplier > 0f ? Math.min(1.0f, multiplier) : 1.0f;
    }

    /** {@code "minecraft:ender_pearl=20"} entries, parsed once per config value. */
    static Map<Item, Integer> allowlist() {
        List<? extends String> raw;
        try {
            raw = RunicGodsConfig.SERVER.cooldownReducibleItems.get();
        } catch (RuntimeException e) {
            return Map.of();
        }
        if (raw == parsedFrom) {
            return baseTicks;
        }
        Map<Item, Integer> parsed = new HashMap<>();
        for (String entry : raw) {
            int eq = entry.lastIndexOf('=');
            if (eq <= 0) continue;
            ResourceLocation id = ResourceLocation.tryParse(entry.substring(0, eq).trim());
            if (id == null || !ForgeRegistries.ITEMS.containsKey(id)) continue;
            try {
                int ticks = Integer.parseInt(entry.substring(eq + 1).trim());
                if (ticks > 0 && ticks <= 72000) parsed.put(ForgeRegistries.ITEMS.getValue(id), ticks);
            } catch (NumberFormatException ignored) {
                // Malformed entries are skipped; the config validator already rejects them.
            }
        }
        baseTicks = Map.copyOf(parsed);
        parsedFrom = raw;
        return baseTicks;
    }
}
