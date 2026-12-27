package com.otectus.runic_gods.item;

import com.otectus.runic_gods.util.PersistentData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/** Persisted ability deadlines. Vanilla cooldowns mirror melee only, because they block all item use. */
public final class DivineCooldowns {
    private static final String PLAYER_KEY = "runic_gods_weapon_cooldowns";
    private static final String STACK_KEY = "runic_gods_ability_ready";
    private DivineCooldowns() {}

    public static long now(Player player) {
        return player.getServer() == null ? player.level().getGameTime()
                : player.getServer().overworld().getGameTime();
    }

    public static boolean active(Player player, ItemStack stack, int maximum) {
        int remaining = remainingTicks(player, stack, maximum);
        if (remaining > 0 && usesVanillaCooldown(stack.getItem()) && !player.getCooldowns().isOnCooldown(stack.getItem())) {
            player.getCooldowns().addCooldown(stack.getItem(), remaining);
        }
        return remaining > 0 || player.getCooldowns().isOnCooldown(stack.getItem());
    }

    public static boolean usesVanillaCooldown(net.minecraft.world.item.Item item) {
        return !(item instanceof DivineBowItem) && !(item instanceof DivineCrossbowItem);
    }

    public static int remainingTicks(Player player, ItemStack stack, int maximum) {
        String key = ForgeRegistries.ITEMS.getKey(stack.getItem()).toString();
        CompoundTag deadlines = PersistentData.peekCompound(player, PLAYER_KEY);
        long now = now(player);
        long expiry = Math.max(deadlines != null ? deadlines.getLong(key) : 0L,
                stack.hasTag() ? stack.getTag().getLong(STACK_KEY) : 0L);
        return remaining(expiry, now, maximum);
    }

    public static void showRemaining(Player player, ItemStack stack, int maximum, String abilityName) {
        showRemaining(player, stack, maximum, net.minecraft.network.chat.Component.literal(abilityName));
    }

    public static void showRemaining(Player player, ItemStack stack, int maximum, net.minecraft.network.chat.Component ability) {
        int ticks = remainingTicks(player, stack, maximum);
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("runic_gods.weapon.cooling",
                ability, (ticks + 19) / 20).withStyle(net.minecraft.ChatFormatting.GRAY), true);
    }

    public static int remaining(long expiry, long now, int maximum) {
        if (expiry <= now) return 0;
        // Compare before subtracting to avoid malformed long overflow.
        if (now > Long.MAX_VALUE - maximum || expiry > now + maximum) return maximum;
        return (int) (expiry - now);
    }

    public static void start(Player player, ItemStack stack, int ticks) {
        int duration = Math.max(1, Math.min(72000, ticks));
        String key = ForgeRegistries.ITEMS.getKey(stack.getItem()).toString();
        CompoundTag deadlines = player.getPersistentData().getCompound(PLAYER_KEY);
        long now = now(player);
        deadlines.getAllKeys().removeIf(id -> deadlines.getLong(id) <= now);
        deadlines.putLong(key, now + duration);
        player.getPersistentData().put(PLAYER_KEY, deadlines);
        stack.getOrCreateTag().putLong(STACK_KEY, now + duration);
        if (usesVanillaCooldown(stack.getItem())) player.getCooldowns().addCooldown(stack.getItem(), duration);
    }

    /**
     * Starts an ability cooldown with the wielder's blessing applied: a 0.8
     * cooldown_reduction multiplier makes a 300-tick ability a 240-tick one.
     * The multiplier is applied once, here, so the cooldown is exact and needs
     * no per-tick acceleration.
     */
    public static void startAbility(Player player, ItemStack stack, int ticks) {
        int attunement = DivineAttunement.activeTier(player, godOf(stack));
        float multiplier = attunement > 0
                ? (float) DivineAttunement.cooldownMultiplier(attunement)
                : (affinity(player, stack) ? AFFINITY_COOLDOWN : 1.0f);
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            var profile = com.otectus.runic_gods.effect.EffectProfileCache.get(serverPlayer);
            if (profile != null) {
                float value = profile.getMultiplier(com.otectus.runic_gods.effect.EffectType.COOLDOWN_MODIFIER);
                if (Float.isFinite(value) && value > 0f) multiplier *= Math.min(1.0f, Math.max(0.2f, value));
            }
        }
        // Hard combined floor prevents attunement + blessing multipliers from stacking into ability spam.
        multiplier = Math.max(0.50f, multiplier);
        start(player, stack, Math.max(1, Math.round(ticks * multiplier)));
    }

    /** Worshippers of a weapon's own god recover its ability this much sooner. */
    public static final float AFFINITY_COOLDOWN = 0.9f;

    /**
     * Patron affinity: the wielder is bound to the god whose weapon this is.
     * Every weapon works for everyone; affinity is a modest bonus, never a lock.
     */
    public static boolean affinity(Player player, ItemStack stack) {
        String weaponGod = godOf(stack);
        if (weaponGod == null) return false;
        var data = com.otectus.runic_gods.capability.PlayerDivinityCapability.get(player).orElse(null);
        String bound = data == null ? null : com.otectus.runic_gods.devotion.DevotionService.godKey(data);
        return bound != null && bound.equals(weaponGod)
                && data.getBlessingState() == com.otectus.runic_gods.capability.BlessingState.ACTIVE;
    }

    @org.jetbrains.annotations.Nullable
    public static String godOf(ItemStack stack) {
        if (stack.getItem() instanceof DivineWeaponItem weapon) {
            String id = weapon.getGodId();
            return id.contains(":") ? id : "runic_gods:" + id;
        }
        if (stack.getItem() instanceof DivineBowItem || stack.getItem() instanceof DivineCrossbowItem) {
            return "runic_gods:viren";
        }
        return null;
    }

    /**
     * Deadlines that have passed since the last check, for the "ability ready"
     * notice: each is reported and forgotten once.
     */
    public static java.util.List<String> takeExpired(Player player) {
        CompoundTag deadlines = PersistentData.peekCompound(player, PLAYER_KEY);
        if (deadlines == null || deadlines.isEmpty()) return java.util.List.of();
        long now = now(player);
        java.util.List<String> expired = new java.util.ArrayList<>();
        for (String id : java.util.List.copyOf(deadlines.getAllKeys())) {
            if (deadlines.getLong(id) <= now) {
                expired.add(id);
                deadlines.remove(id);
            }
        }
        if (!expired.isEmpty()) player.getPersistentData().put(PLAYER_KEY, deadlines);
        return expired;
    }

    public static void copy(Player original, Player clone) {
        CompoundTag deadlines = PersistentData.peekCompound(original, PLAYER_KEY);
        if (deadlines != null) {
            clone.getPersistentData().put(PLAYER_KEY, deadlines.copy());
        }
    }

}
