package com.otectus.runic_gods.boss.ai;

import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.ability.BossAction;
import com.otectus.runic_gods.boss.ability.SpellBounds;
import com.otectus.runic_gods.boss.encounter.GoalKind;
import com.otectus.runic_gods.compat.ModIntegrationLayer;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;



/**
 * Picks the spell the boss casts next and hands it to the encounter controller,
 * which runs the TELEGRAPH / EXECUTE / RECOVERY beats itself. The goal only ever
 * owns the SELECT beat, and only from the ATTACK_SELECT state.
 * <p>
 * A spell entry supplies the timing; the action itself comes from Iron's
 * Spellbooks when it is loaded, and from the god's ability profile otherwise.
 */
public class SpellcastingGoal extends Goal {

    private final GodBossEntity boss;
    private LivingEntity target;
    private GodDefinition.SpellEntry chosenSpell;

    public SpellcastingGoal(GodBossEntity boss) {
        this.boss = boss;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    // --- SELECT ---

    @Override
    public boolean canUse() {
        if (!boss.getEncounterController().permits(GoalKind.SPELL)) return false;
        if (!boss.canCastSpell()) return false;

        target = boss.getTarget();
        if (target == null || !target.isAlive()) return false;
        if (!boss.getSensing().hasLineOfSight(target)) return false;

        GodDefinition god = boss.getGodDefinition();
        if (god == null) return false;

        double distSqr = boss.distanceToSqr(target);

        // Traverse the immutable pool without allocating a filtered list per selection.
        var pool = god.boss().spellPool();
        int count = Math.min(SpellBounds.MAX_POOL_ENTRIES, pool.size());
        int totalWeight = 0;
        for (int i = 0; i < count; i++) {
            GodDefinition.SpellEntry entry = pool.get(i);
            if (!entry.spellId().isBlank()) totalWeight += SpellBounds.eligibleWeight(entry.weight(), entry.range(), distSqr);
        }
        if (totalWeight <= 0) return false;

        int roll = boss.getRandom().nextInt(totalWeight);
        int cumulative = 0;
        chosenSpell = null;
        for (int i = 0; i < count; i++) {
            GodDefinition.SpellEntry entry = pool.get(i);
            if (entry.spellId().isBlank()) continue;
            cumulative += SpellBounds.eligibleWeight(entry.weight(), entry.range(), distSqr);
            if (roll < cumulative) {
                chosenSpell = entry;
                break;
            }
        }

        return chosenSpell != null && !chosenSpell.spellId().isEmpty();
    }

    /** Hands the action over; the controller owns every beat from here. */
    @Override
    public void start() {
        BossAction action = ModIntegrationLayer.buildSpellAction(boss, chosenSpell);
        if (action != null) {
            boss.getEncounterController().beginAction(action);
        }
    }

    @Override
    public boolean canContinueToUse() {
        return false;
    }

    @Override
    public void stop() {
        target = null;
        chosenSpell = null;
    }
}
