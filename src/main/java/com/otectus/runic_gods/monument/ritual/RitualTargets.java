package com.otectus.runic_gods.monument.ritual;

import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.devotion.DevotionService;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * Who a ritual may touch. A ritual that benefits "allies" benefits the caster,
 * players on their team, players in the monument's party and players bound to
 * the same god - never a stranger or a rival who happens to stand nearby.
 */
public final class RitualTargets {

    private RitualTargets() {
    }

    public static boolean isAlly(ServerPlayer caster, ServerPlayer other, @Nullable MonumentBlockEntity monument) {
        if (other == caster) {
            return true;
        }
        if (other.isSpectator()) {
            return false;
        }
        if (caster.isAlliedTo(other)
                || com.otectus.runic_gods.compat.FtbTeamsCompat.areSameTeam(caster.getUUID(), other.getUUID())) {
            return true;
        }
        if (monument != null && monument.getParty().contains(other.getUUID())) {
            return true;
        }
        String casterGod = PlayerDivinityCapability.get(caster).map(data -> DevotionService.godKey(data)).orElse(null);
        String otherGod = PlayerDivinityCapability.get(other).map(data -> DevotionService.godKey(data)).orElse(null);
        return casterGod != null && Objects.equals(casterGod, otherGod);
    }

    public static List<ServerPlayer> allies(ServerPlayer caster, @Nullable MonumentBlockEntity monument, Vec3 center,
                                            double radius) {
        ServerLevel level = caster.serverLevel();
        AABB area = new AABB(center, center).inflate(radius);
        List<ServerPlayer> found = level.getEntitiesOfClass(ServerPlayer.class, area,
                other -> other.isAlive() && other.position().distanceToSqr(center) <= radius * radius
                        && isAlly(caster, other, monument));
        if (!found.contains(caster) && caster.position().distanceToSqr(center) <= radius * radius) {
            found.add(caster);
        }
        return found;
    }

    /** Allied players plus villagers, iron golems and tamed animals - never a hostile creature. */
    public static List<LivingEntity> livingAllies(ServerPlayer caster, @Nullable MonumentBlockEntity monument,
                                                  Vec3 center, double radius) {
        ServerLevel level = caster.serverLevel();
        AABB area = new AABB(center, center).inflate(radius);
        return level.getEntitiesOfClass(LivingEntity.class, area, entity -> entity.isAlive()
                && entity.position().distanceToSqr(center) <= radius * radius
                && (entity instanceof ServerPlayer other ? isAlly(caster, other, monument)
                : DevotionService.isLegitimateAlly(entity)));
    }
}
