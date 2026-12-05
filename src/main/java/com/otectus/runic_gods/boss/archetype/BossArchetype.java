package com.otectus.runic_gods.boss.archetype;

import com.otectus.runic_gods.boss.GodBossEntity;
import net.minecraft.world.entity.ai.goal.GoalSelector;

/**
 * Installs the combat half of a boss's goal set. Ambient goals (float, leash,
 * wander, look) are registered by the entity itself; an archetype only owns the
 * priorities that decide how the god fights.
 */
@FunctionalInterface
public interface BossArchetype {

    /** Adds this archetype's combat goals to the boss's goal selector. */
    void registerCombatGoals(GodBossEntity boss, GoalSelector goals);
}
