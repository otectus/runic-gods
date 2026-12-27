package com.otectus.runic_gods.monument.ritual;

import net.neoforged.neoforge.event.tick.ServerTickEvent;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Ritual areas with an owner, a centre, a radius and an expiry: Anoint
 * Workshop, Banner of Strife, an Edict. Every second each live aura refreshes
 * short effects on the owner's allies inside it (never on strangers), applies
 * its rule, and draws its boundary so the radius is visible.
 *
 * Auras are session state: a server restart ends them early rather than
 * restoring an effect nobody can see the origin of. One aura per owner and
 * ritual; a new one replaces the old.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class RitualAuras {

    /** What an aura does besides refreshing its effects. */
    public enum Rule {
        NONE,
        /** Hostile creatures inside glow, so allies can see what approaches. */
        VIGIL,
        /** No hostile creature spawns naturally inside. */
        SANCTUARY
    }

    public record Aura(UUID owner, String ritual, ResourceKey<Level> dimension, Vec3 center, double radius,
                       long expiresTick, List<MobEffectInstance> effects, Rule rule, @Nullable BlockPos monument,
                       ParticleOptions particle) {
    }

    private static final int MAX_AURAS = 64;
    private static final List<Aura> AURAS = new CopyOnWriteArrayList<>();

    private RitualAuras() {
    }

    public static void add(Aura aura) {
        AURAS.removeIf(existing -> existing.owner().equals(aura.owner()) && existing.ritual().equals(aura.ritual()));
        if (AURAS.size() >= MAX_AURAS) {
            AURAS.remove(0);
        }
        AURAS.add(aura);
    }

    public static List<Aura> active() {
        return List.copyOf(AURAS);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (AURAS.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getServer();
        long now = server.overworld().getGameTime();
        if (now % 20L != 0L) {
            return;
        }
        List<Aura> expired = new ArrayList<>();
        for (Aura aura : AURAS) {
            if (now >= aura.expiresTick()) {
                expired.add(aura);
                continue;
            }
            ServerLevel level = server.getLevel(aura.dimension());
            ServerPlayer owner = server.getPlayerList().getPlayer(aura.owner());
            if (level == null || !level.isLoaded(BlockPos.containing(aura.center()))) {
                continue;
            }
            MonumentBlockEntity monument = aura.monument() != null
                    && level.getBlockEntity(aura.monument()) instanceof MonumentBlockEntity found ? found : null;
            if (owner != null && owner.level() == level) {
                for (ServerPlayer ally : RitualTargets.allies(owner, monument, aura.center(), aura.radius())) {
                    for (MobEffectInstance effect : aura.effects()) {
                        // Short and refreshed: leaving the area ends the benefit within seconds.
                        ally.addEffect(new MobEffectInstance(effect.getEffect(), 60, effect.getAmplifier(),
                                true, true, true));
                    }
                }
            }
            if (aura.rule() == Rule.VIGIL) {
                AABB box = new AABB(aura.center(), aura.center()).inflate(aura.radius());
                for (LivingEntity hostile : level.getEntitiesOfClass(LivingEntity.class, box,
                        entity -> entity instanceof Enemy && entity.isAlive())) {
                    hostile.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, true, false, false));
                }
            }
            if (now % 40L == 0L) {
                ring(level, aura);
            }
        }
        AURAS.removeAll(expired);
    }

    /**
     * One ring packet per aura: each client draws it under its own settings and
     * budget, and keeps the area marked with a dashed line when it draws no particles.
     */
    private static void ring(ServerLevel level, Aura aura) {
        int points = (int) Math.min(48, Math.max(12, aura.radius() * 2));
        com.otectus.runic_gods.vfx.CosmeticBursts.ring(level, com.otectus.runic_gods.vfx.CosmeticCategory.AURA,
                aura.owner().hashCode() * 31 + aura.ritual().hashCode(), aura.particle(), aura.center().add(0, 0.3, 0),
                aura.radius(), points);
    }

    /** Sanctuary: hostile creatures do not spawn naturally inside the edict. */
    @SubscribeEvent
    public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        if (AURAS.isEmpty() || !(event.getEntity() instanceof Enemy)) {
            return;
        }
        MobSpawnType type = event.getSpawnType();
        if (type != MobSpawnType.NATURAL && type != MobSpawnType.PATROL && type != MobSpawnType.REINFORCEMENT) {
            return;
        }
        Level level = event.getEntity().level();
        long now = level.getServer() != null ? level.getServer().overworld().getGameTime() : level.getGameTime();
        Vec3 at = new Vec3(event.getX(), event.getY(), event.getZ());
        for (Aura aura : AURAS) {
            if (aura.rule() == Rule.SANCTUARY && now < aura.expiresTick()
                    && aura.dimension() == level.dimension()
                    && aura.center().distanceToSqr(at) <= aura.radius() * aura.radius()) {
                event.setSpawnCancelled(true);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        AURAS.clear();
    }

    /** Test seam. */
    public static void clearForTests() {
        AURAS.clear();
    }

    static ResourceKey<Level> dimension(String id) {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(id));
    }

    @Nullable
    static MobEffect effect(String id) {
        return net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(ResourceLocation.tryParse(id));
    }
}
