package com.otectus.runic_gods.item.ability;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.item.DivineWeaponItem;
import com.otectus.runic_gods.vfx.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Bounded, server-only primitives shared by every weapon ability. */
public final class AbilitySupport {
    private AbilitySupport() {}

    public static String text(JsonObject json, String key, String fallback) {
        var value = json.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? value.getAsString() : fallback;
    }

    public static boolean flag(JsonObject json, String key, boolean fallback) {
        var value = json.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()
                ? value.getAsBoolean() : fallback;
    }

    public static double number(JsonObject json, String key, double fallback, double min, double max) {
        if (!json.has(key)) return fallback;
        try {
            double value = json.get(key).getAsDouble();
            return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : fallback;
        } catch (RuntimeException ex) { return fallback; }
    }

    /**
     * The one targeting policy every weapon ability, summon and special arrow
     * uses. A wielder may strike hostile creatures, players only where PvP and
     * teams allow it, and other creatures only while they are attacking the
     * wielder. Never: themselves, allies, anyone's tamed animal or weapon
     * summon, villagers, golems, armor stands, or invulnerable entities.
     */
    public static boolean canHit(Player owner, LivingEntity target) {
        // Alliance is asked both ways: mods such as Recruits declare it on the follower's side.
        if (target == owner || !target.isAlive() || target.isSpectator() || target.isInvulnerable()
                || owner.isAlliedTo(target) || target.isAlliedTo(owner)) {
            return false;
        }
        if (target instanceof Player other) {
            return !other.isCreative() && owner.canHarmPlayer(other)
                    && !com.otectus.runic_gods.compat.FtbTeamsCompat.areSameTeam(owner.getUUID(), other.getUUID());
        }
        if (target instanceof net.minecraft.world.entity.decoration.ArmorStand
                || com.otectus.runic_gods.compat.ModEntityRelations.isFriendlyCitizen(target, owner)
                || com.otectus.runic_gods.compat.ModEntityRelations.isProtectedCompanion(owner, target)) {
            return false;
        }
        if (target instanceof net.minecraft.world.entity.monster.Enemy) {
            return true;
        }
        // A neutral or passive creature only once it has turned on the wielder.
        return target instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() == owner;
    }

    /**
     * For a projectile the wielder aimed: anything {@link #canHit} allows, plus
     * a creature the wielder deliberately shot. Still never a villager, golem,
     * pet, prop, summon or protected player - aiming does not bypass those.
     */
    public static boolean canAffectAimed(Player owner, LivingEntity target) {
        if (canHit(owner, target)) {
            return true;
        }
        if (target == owner || !target.isAlive() || target.isInvulnerable() || target instanceof Player
                || owner.isAlliedTo(target) || target.isAlliedTo(owner)) {
            return false;
        }
        return target instanceof net.minecraft.world.entity.Mob
                && !com.otectus.runic_gods.compat.ModEntityRelations.isFriendlyCitizen(target, owner)
                && !com.otectus.runic_gods.compat.ModEntityRelations.isProtectedCompanion(owner, target);
    }

    /** Whom a support effect may reach: the wielder's team, other players they cannot harm, pets, villagers, golems. */
    public static boolean isAlly(Player owner, LivingEntity target) {
        if (target == owner || !target.isAlive() || target.isSpectator()) {
            return false;
        }
        if (target instanceof Player other) {
            return owner.isAlliedTo(other) || !owner.canHarmPlayer(other)
                    || com.otectus.runic_gods.compat.FtbTeamsCompat.areSameTeam(owner.getUUID(), other.getUUID())
                    || com.otectus.runic_gods.devotion.DevotionService.isLegitimateAlly(other);
        }
        return !(target instanceof net.minecraft.world.entity.monster.Enemy)
                && !com.otectus.runic_gods.util.PersistentData.hasUUID(target, WeaponSummons.OWNER)
                && com.otectus.runic_gods.devotion.DevotionService.isLegitimateAlly(target);
    }

    /**
     * Moves the wielder like any other teleport: other mods, claims and vows hear
     * an {@link net.neoforged.neoforge.event.entity.EntityTeleportEvent} first and may refuse.
     */
    public static boolean teleport(ServerPlayer player, Vec3 destination) {
        Vec3 permitted = permitTeleport(player, destination);
        if (permitted == null) {
            return false;
        }
        player.teleportTo(permitted.x, permitted.y, permitted.z);
        return true;
    }

    /** Asks first, moves nothing: the destination a listener allows, or null when one refused. */
    @org.jetbrains.annotations.Nullable
    public static Vec3 permitTeleport(ServerPlayer player, Vec3 destination) {
        var event = new net.neoforged.neoforge.event.entity.EntityTeleportEvent(player,
                destination.x, destination.y, destination.z);
        if (net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled()) {
            return null;
        }
        return new Vec3(event.getTargetX(), event.getTargetY(), event.getTargetZ());
    }

    public static void effects(JsonObject parameters, String key, LivingEntity target) {
        effects(parameters, key, target, null);
    }

    public static void effects(JsonObject parameters, String key, LivingEntity target,
                               @org.jetbrains.annotations.Nullable net.minecraft.world.entity.Entity source) {
        if (!parameters.has(key) || !parameters.get(key).isJsonArray()) return;
        JsonArray array = parameters.getAsJsonArray(key);
        for (int i = 0; i < Math.min(16, array.size()); i++) {
            if (!array.get(i).isJsonObject()) continue;
            JsonObject entry = array.get(i).getAsJsonObject();
            if (!entry.has("id")) continue;
            ResourceLocation id = ResourceLocation.tryParse(text(entry, "id", ""));
            var holderOpt = id == null ? java.util.Optional.<net.minecraft.core.Holder.Reference<net.minecraft.world.effect.MobEffect>>empty()
                    : BuiltInRegistries.MOB_EFFECT.getHolder(id);
            if (holderOpt.isPresent()) {
                MobEffectInstance instance = new MobEffectInstance(holderOpt.get(),
                        (int) number(entry, "duration", 100, 1, 72000),
                        (int) number(entry, "amplifier", 0, 0, 127));
                if (source != null) {
                    target.addEffect(instance, source);
                } else {
                    target.addEffect(instance);
                }
            }
        }
    }

    /**
     * Sweeps the whole body along {@code direction} in half-block steps and stops
     * before the first step that would leave loaded chunks, the build height or
     * the world border, collide, or enter a block the player may not use. The
     * result must also stand within three blocks of solid ground - a dash never
     * ends over a void - so it backs off along the path until it does.
     */
    public static Vec3 safeDestination(ServerLevel level, ServerPlayer player, Vec3 direction, double distance) {
        Vec3 start = player.position();
        java.util.List<Vec3> path = new java.util.ArrayList<>();
        int steps = Math.min(128, (int) Math.ceil(distance * 2));
        for (int i = 1; i <= steps; i++) {
            Vec3 next = start.add(direction.scale(distance * i / steps));
            var box = player.getBoundingBox().move(next.subtract(start));
            if (box.minY < level.getMinBuildHeight() || box.maxY > level.getMaxBuildHeight()
                    || !level.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ),
                         BlockPos.containing(box.maxX, box.maxY, box.maxZ))
                    || !level.getWorldBorder().isWithinBounds(box)
                    || !level.noCollision(player, box)
                    || !level.mayInteract(player, BlockPos.containing(next))) break;
            path.add(next);
        }
        for (int i = path.size() - 1; i >= 0; i--) {
            if (grounded(level, path.get(i))) {
                return path.get(i);
            }
        }
        return start;
    }

    private static boolean grounded(ServerLevel level, Vec3 at) {
        BlockPos feet = BlockPos.containing(at);
        for (int down = 1; down <= 3; down++) {
            BlockPos below = feet.below(down);
            if (!level.getBlockState(below).getCollisionShape(level, below).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public static void visual(ServerLevel level, ServerPlayer player, ItemStack stack,
                              VfxShape shape, Vec3 origin, Vec3 target, double radius) {
        visual(level, player, stack, "", VfxEvent.WEAPON, shape, origin, target, radius);
    }

    /** A confirmed impact, distinct from the cast/path cue. Call only after the action is accepted. */
    public static void impact(ServerLevel level, ServerPlayer player, ItemStack stack, Vec3 at, double radius) {
        visual(level, player, stack, "", VfxEvent.IMPACT, radius > 1 ? VfxShape.RING : VfxShape.POINT, at, at, radius);
    }

    public static void visual(ServerLevel level, ServerPlayer player, ItemStack stack, String variant,
                              VfxEvent event, VfxShape shape, Vec3 origin, Vec3 target, double radius) {
        String id = stack.getItem() instanceof DivineWeaponItem weapon ? weapon.getGodId() : "viren";
        ResourceLocation godId = ResourceLocation.tryParse(id.contains(":") ? id : "runic_gods:" + id);
        var god = godId == null ? null : RunicGodsDataManager.getGods().get(godId);
        ResourceLocation item = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String cue = "weapon/" + (item.getNamespace().equals("runic_gods") ? item.getPath() : item.toString());
        if (!variant.isEmpty()) cue += "/" + variant;
        if (cue.length() > 128) cue = "weapon";
        EncounterVfx.send(level, player.getId(), godId == null ? "" : godId.toString(),
                god == null ? "" : god.divineDomain(), cue, "ACTIVE", event,
                shape, origin, target, radius, event == VfxEvent.IMPACT ? 10 : 16, false);
    }
}
