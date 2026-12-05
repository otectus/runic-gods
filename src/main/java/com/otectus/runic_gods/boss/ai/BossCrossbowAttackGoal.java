package com.otectus.runic_gods.boss.ai;

import com.otectus.runic_gods.boss.GodBossEntity;

/** Crossbow timing and projectiles use the shared server weapon-action contract. */
public class BossCrossbowAttackGoal extends BossProjectileAttackGoal {
    public BossCrossbowAttackGoal(GodBossEntity boss) { super(boss, true); }
}
