package com.otectus.runic_gods.effect.effects;

import com.otectus.runic_gods.effect.EffectType;
import com.otectus.runic_gods.effect.TierEffect;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * KHELR - Pressure
 * Combat buffs that scale with danger. Stronger when low health, outnumbered, etc.
 * The condition type determines when the buff activates.
 */
public class ConditionalCombatEffect implements TierEffect {
    public enum Condition {
        LOW_HEALTH,      // Below 50% health
        CRITICAL_HEALTH, // Below 25% health
        OUTNUMBERED,     // Multiple hostile mobs nearby
        BLOODIED,          // Recently took damage
        IN_NATURAL_BIOME,  // Natural biome and either open sky or natural ground underfoot
        LAST_STAND         // Below 20% health and in combat
    }

    private final Condition condition;
    private final float damageBonus;
    private final float damageResistance;
    private final float speedBonus;
    private final String effectId;

    public ConditionalCombatEffect(Condition condition, float damageBonus, float damageResistance, float speedBonus) {
        this.condition = condition;
        this.damageBonus = damageBonus;
        this.damageResistance = damageResistance;
        this.speedBonus = speedBonus;
        this.effectId = "conditional_combat_" + condition.name().toLowerCase();
    }

    @Override
    public EffectType getType() {
        return EffectType.CONDITIONAL_COMBAT;
    }

    @Override
    public void apply(ServerPlayer player) {
        // Applied via combat event hooks
    }

    @Override
    public void remove(ServerPlayer player) {
        // Nothing to remove - event-based
    }

    @Override
    public String getEffectId() {
        return effectId;
    }

    public Condition getCondition() {
        return condition;
    }

    public float getDamageBonus() {
        return damageBonus;
    }

    public float getDamageResistance() {
        return damageResistance;
    }

    public float getSpeedBonus() {
        return speedBonus;
    }

    /** Biomes Viren counts as wild. Defaults to every overworld biome; packs extend or narrow it. */
    public static final TagKey<Biome> NATURAL_BIOMES = TagKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath("runic_gods", "natural_biomes"));
    /** Ground that counts as living soil indoors or underground: grass, dirt, moss, leaves, logs and similar. */
    public static final TagKey<Block> NATURAL_GROUND = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("runic_gods", "natural_ground"));

    /** Short-lived answers for the two spatial conditions, so a burst of hits does one query. */
    private static final Map<UUID, long[]> CACHE = new ConcurrentHashMap<>();
    private static final int CACHE_TICKS = 10;

    public boolean isConditionMet(ServerPlayer player) {
        return switch (condition) {
            case LOW_HEALTH -> player.getHealth() < player.getMaxHealth() * 0.5f;
            case CRITICAL_HEALTH -> player.getHealth() < player.getMaxHealth() * 0.25f;
            case LAST_STAND -> player.getHealth() < player.getMaxHealth() * 0.2f && isInCombat(player);
            case OUTNUMBERED -> cached(player, 0, () -> countNearbyHostiles(player) >= 3);
            case BLOODIED -> player.hurtTime > 0;
            case IN_NATURAL_BIOME -> cached(player, 1, () -> isInNaturalBiome(player));
        };
    }

    /**
     * Natural ground for a life god, with documented semantics: the biome is in
     * {@code #runic_gods:natural_biomes}, and either the sky is open above the
     * player or the block underfoot (or the one beneath it) is in
     * {@code #runic_gods:natural_ground}. An indoor garden on grass counts, a
     * lush cave on moss counts, a bare stone tunnel does not.
     */
    public static boolean isInNaturalBiome(ServerPlayer player) {
        BlockPos feet = player.blockPosition();
        if (!player.level().getBiome(feet).is(NATURAL_BIOMES)) {
            return false;
        }
        if (player.level().canSeeSky(feet)) {
            return true;
        }
        return player.level().getBlockState(feet.below()).is(NATURAL_GROUND)
                || player.level().getBlockState(feet.below(2)).is(NATURAL_GROUND)
                || player.level().getBlockState(feet).is(NATURAL_GROUND);
    }

    /** slot 0 = outnumbered, 1 = natural ground; each answer lives for {@link #CACHE_TICKS}. */
    private static boolean cached(ServerPlayer player, int slot, java.util.function.BooleanSupplier compute) {
        long now = player.level().getGameTime();
        long[] entry = CACHE.computeIfAbsent(player.getUUID(), id -> new long[]{-1, 0, -1, 0});
        int base = slot * 2;
        if (entry[base] >= 0 && now - entry[base] < CACHE_TICKS) {
            return entry[base + 1] != 0;
        }
        boolean value = compute.getAsBoolean();
        entry[base] = now;
        entry[base + 1] = value ? 1 : 0;
        return value;
    }

    /** Server stop and logout: the cache never outlives the player it describes. */
    public static void forget(UUID playerId) {
        CACHE.remove(playerId);
    }

    public static void clearCache() {
        CACHE.clear();
    }

    private boolean isInCombat(ServerPlayer player) {
        return player.getLastHurtByMob() != null &&
               player.tickCount - player.getLastHurtByMobTimestamp() < 200; // 10 seconds
    }

    private int countNearbyHostiles(ServerPlayer player) {
        return (int) player.level().getEntitiesOfClass(
                net.minecraft.world.entity.Mob.class,
                player.getBoundingBox().inflate(16),
                mob -> mob.getTarget() == player
        ).size();
    }
}
