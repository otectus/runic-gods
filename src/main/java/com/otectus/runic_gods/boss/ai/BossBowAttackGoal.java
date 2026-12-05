package com.otectus.runic_gods.boss.ai;

import com.otectus.runic_gods.boss.GodBossEntity;

/** Bow timing and projectiles use the shared server weapon-action contract. */
public class BossBowAttackGoal extends BossProjectileAttackGoal {
    public BossBowAttackGoal(GodBossEntity boss) { super(boss, false); }
}
