package com.otectus.runic_gods.boss.encounter;

import com.otectus.runic_gods.boss.GodBossEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/**
 * The encounter snapshot handed to an ability profile's arena hooks.
 *
 * @param level        the server level, or null on the (never ticked) client side
 * @param phaseIndex   0 before the final phase, 1 after it
 * @param ticksInState how long the controller has held {@code state}
 */
public record EncounterContext(
        GodBossEntity boss,
        @Nullable ServerLevel level,
        @Nullable LivingEntity target,
        EncounterState state,
        int phaseIndex,
        int ticksInState,
        int playersInArena
) {
}
