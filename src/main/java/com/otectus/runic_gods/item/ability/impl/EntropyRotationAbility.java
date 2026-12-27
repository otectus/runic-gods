package com.otectus.runic_gods.item.ability.impl;

import com.google.gson.JsonObject;
import com.otectus.runic_gods.item.ability.AbilitySupport;
import com.otectus.runic_gods.item.ability.DivineAbility;
import com.otectus.runic_gods.vfx.VfxShape;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static com.otectus.runic_gods.item.ability.AbilitySupport.canHit;
import static com.otectus.runic_gods.item.ability.AbilitySupport.number;
import static com.otectus.runic_gods.item.ability.AbilitySupport.visual;

/**
 * The Entropy Blade: a visible, seeded rotation of bounded outcomes. Each use
 * performs the outcome the blade announced and draws the next from the
 * player's own seeded sequence, never repeating the last; the next outcome is
 * shown on use and in the tooltip, so chance changes the plan but never
 * ambushes it. Frost is one outcome among five, not the whole of Chaos, and
 * nothing here changes blocks.
 */
public class EntropyRotationAbility implements DivineAbility {

    public enum Outcome {
        FROST, DISPLACE, HEX, SPARK, TEMPEST;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private static final String KEY = "runic_gods_entropy";

    @Override
    public boolean execute(ServerLevel level, ServerPlayer player, ItemStack weapon, JsonObject p) {
        double radius = number(p, "radius", 6, 1, 16);
        float damage = (float) number(p, "damage", 8, 0, 100);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius),
                e -> canHit(player, e) && e.distanceToSqr(player) <= radius * radius && player.hasLineOfSight(e));
        if (targets.isEmpty()) {
            return false;
        }
        Outcome outcome = next(player);
        switch (outcome) {
            case FROST -> targets.forEach(target -> {
                target.hurt(level.damageSources().playerAttack(player), damage);
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 3), player);
                target.setTicksFrozen(Math.max(target.getTicksFrozen(), 140));
            });
            case DISPLACE -> targets.forEach(target -> {
                target.hurt(level.damageSources().playerAttack(player), damage * 0.5f);
                Vec3 away = target.position().subtract(player.position()).normalize().scale(1.6);
                target.setDeltaMovement(target.getDeltaMovement().add(away.x, 0.5, away.z));
                target.hurtMarked = true;
            });
            case HEX -> targets.forEach(target -> {
                target.hurt(level.damageSources().playerAttack(player), damage * 0.5f);
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 160, 1), player);
                target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 160, 0), player);
            });
            case SPARK -> {
                targets.sort(Comparator.comparingDouble(player::distanceToSqr));
                for (int i = 0; i < Math.min(3, targets.size()); i++) {
                    LivingEntity target = targets.get(i);
                    if (target.hurt(level.damageSources().playerAttack(player), i == 0 ? damage * 1.5f : damage * 0.6f)) {
                        visual(level, player, weapon, outcome.key(), com.otectus.runic_gods.vfx.VfxEvent.WEAPON,
                                VfxShape.LINE, player.getEyePosition(), target.getEyePosition(), .15);
                    }
                }
            }
            case TEMPEST -> targets.forEach(target -> {
                target.hurt(level.damageSources().playerAttack(player), damage * 0.5f);
                target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 30, 0), player);
            });
        }
        advance(player, outcome);
        syncToWeapon(player, weapon);
        visual(level, player, weapon, outcome.key(), com.otectus.runic_gods.vfx.VfxEvent.WEAPON,
                VfxShape.RING, player.position(), player.position(), radius);
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0f, 0.6f);
        player.displayClientMessage(Component.translatable("runic_gods.weapon.entropy.performed",
                Component.translatable("runic_gods.weapon.entropy." + outcome.key()),
                Component.translatable("runic_gods.weapon.entropy." + next(player).key())).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return true;
    }

    /** Mirrors the player's next seeded outcome onto the blade's display component for client tooltips. */
    public static void syncToWeapon(Player player, ItemStack weapon) {
        if (weapon.isEmpty()) return;
        String nextKey = next(player).key();
        if (!nextKey.equals(com.otectus.runic_gods.util.ItemDataUtil.getEntropyNext(weapon))) {
            com.otectus.runic_gods.util.ItemDataUtil.setEntropyNext(weapon, nextKey);
        }
    }

    /** The outcome the blade will perform next for this player. */
    public static Outcome next(Player player) {
        CompoundTag data = com.otectus.runic_gods.util.PersistentData.peekCompound(player, KEY);
        if (data != null && data.contains("Next")) {
            try {
                return Outcome.valueOf(data.getString("Next"));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return draw(player.getUUID(), data == null ? 0 : data.getInt("Draws"), null);
    }

    private static void advance(Player player, Outcome performed) {
        CompoundTag data = player.getPersistentData().getCompound(KEY);
        int draws = data.getInt("Draws") + 1;
        data.putInt("Draws", draws);
        data.putString("Next", draw(player.getUUID(), draws, performed).name());
        player.getPersistentData().put(KEY, data);
    }

    /** Seeded by the player and the draw count: the same sequence after a relog, never the same outcome twice running. */
    static Outcome draw(UUID player, int draws, Outcome last) {
        RandomSource random = RandomSource.create(player.getMostSignificantBits() ^ (long) draws * 0x9E3779B97F4A7C15L);
        Outcome[] all = Outcome.values();
        Outcome pick = all[random.nextInt(all.length)];
        if (pick == last) {
            pick = all[(pick.ordinal() + 1 + random.nextInt(all.length - 1)) % all.length];
        }
        return pick;
    }

    public static void copy(Player original, Player clone) {
        CompoundTag data = com.otectus.runic_gods.util.PersistentData.peekCompound(original, KEY);
        if (data != null) {
            clone.getPersistentData().put(KEY, data.copy());
        }
    }

    @Override
    public String getType() {
        return "entropy_rotation";
    }
}
