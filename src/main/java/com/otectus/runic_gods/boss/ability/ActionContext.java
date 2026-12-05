package com.otectus.runic_gods.boss.ability;

import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Everything a {@link BossAction} needs at the moment it fires.
 *
 * @param lockedPos the position the action was aimed at, resolved from the
 *                  spell entry's tracking mode before execution
 */
public record ActionContext(
        GodBossEntity boss,
        ServerLevel level,
        @Nullable LivingEntity target,
        Vec3 lockedPos,
        @Nullable GodDefinition god,
        String domain
) {
}
