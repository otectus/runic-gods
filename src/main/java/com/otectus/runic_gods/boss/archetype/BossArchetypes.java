package com.otectus.runic_gods.boss.archetype;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.ability.BossAbilityRegistry;
import com.otectus.runic_gods.boss.ability.profile.ArcanaProfile;
import com.otectus.runic_gods.boss.ability.profile.ChaosProfile;
import com.otectus.runic_gods.boss.ability.profile.CreationProfile;
import com.otectus.runic_gods.boss.ability.profile.DeathProfile;
import com.otectus.runic_gods.boss.ability.profile.DefaultProfile;
import com.otectus.runic_gods.boss.ability.profile.LifeProfile;
import com.otectus.runic_gods.boss.ability.profile.OrderProfile;
import com.otectus.runic_gods.boss.ability.profile.TimeProfile;
import com.otectus.runic_gods.boss.ability.profile.WarProfile;
import com.otectus.runic_gods.boss.ai.BossBowAttackGoal;
import com.otectus.runic_gods.boss.ai.BossCrossbowAttackGoal;
import com.otectus.runic_gods.boss.ai.BossLeapGoal;
import com.otectus.runic_gods.boss.ai.BossMeleeGoal;
import com.otectus.runic_gods.boss.ai.BossRepositionGoal;
import com.otectus.runic_gods.boss.ai.BossShieldGoal;
import com.otectus.runic_gods.boss.ai.BossStrafeGoal;
import com.otectus.runic_gods.boss.ai.SpellcastingGoal;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.goal.GoalSelector;

/**
 * The built-in combat archetypes and ability profiles. Registered once from the
 * mod constructor.
 */
public final class BossArchetypes {

    public static final ResourceLocation MELEE = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "melee");
    public static final ResourceLocation RANGED_BOW = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "ranged_bow");
    public static final ResourceLocation RANGED_CROSSBOW = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "ranged_crossbow");
    public static final ResourceLocation CASTER = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "caster");

    private BossArchetypes() {
    }

    /** Registers the built-in archetypes and every built-in ability profile. */
    public static void registerBuiltins() {
        BossArchetypeRegistry.register(MELEE, BossArchetypes::melee);
        BossArchetypeRegistry.register(RANGED_BOW, BossArchetypes::rangedBow);
        BossArchetypeRegistry.register(RANGED_CROSSBOW, BossArchetypes::rangedCrossbow);
        BossArchetypeRegistry.register(CASTER, BossArchetypes::caster);

        BossAbilityRegistry.register(new DefaultProfile());

        // One profile per divine domain, so a god never falls back outside its own theme
        BossAbilityRegistry.register(new CreationProfile());
        BossAbilityRegistry.register(new TimeProfile());
        BossAbilityRegistry.register(new WarProfile());
        BossAbilityRegistry.register(new OrderProfile());
        BossAbilityRegistry.register(new DeathProfile());
        BossAbilityRegistry.register(new ArcanaProfile());
        BossAbilityRegistry.register(new ChaosProfile());
        BossAbilityRegistry.register(new LifeProfile());
    }

    // 2 leap, 3 shield, 4 spellcasting, 5 reposition, 6 melee, 7 strafe
    private static void melee(GodBossEntity boss, GoalSelector goals) {
        goals.addGoal(2, new BossLeapGoal(boss));
        addShield(boss, goals, 3);
        goals.addGoal(4, new SpellcastingGoal(boss));
        addReposition(boss, goals, 5);
        addMelee(boss, goals, 6);
        addStrafe(boss, goals, 7, new BossStrafeGoal(boss));
    }

    // 2 leap, 3 shield, 4 spellcasting, 5 reposition, 6 bow, 7 melee, 8 strafe
    private static void rangedBow(GodBossEntity boss, GoalSelector goals) {
        goals.addGoal(2, new BossLeapGoal(boss));
        addShield(boss, goals, 3);
        goals.addGoal(4, new SpellcastingGoal(boss));
        addReposition(boss, goals, 5);
        goals.addGoal(6, new BossBowAttackGoal(boss));
        addMelee(boss, goals, 7);
        addStrafe(boss, goals, 8, new BossStrafeGoal(boss));
    }

    // 2 leap, 3 shield, 4 spellcasting, 5 reposition, 6 crossbow, 7 melee, 8 strafe
    private static void rangedCrossbow(GodBossEntity boss, GoalSelector goals) {
        goals.addGoal(2, new BossLeapGoal(boss));
        addShield(boss, goals, 3);
        goals.addGoal(4, new SpellcastingGoal(boss));
        addReposition(boss, goals, 5);
        goals.addGoal(6, new BossCrossbowAttackGoal(boss));
        addMelee(boss, goals, 7);
        addStrafe(boss, goals, 8, new BossStrafeGoal(boss));
    }

    // Casters lead with spells and keep their distance while strafing.
    private static void caster(GodBossEntity boss, GoalSelector goals) {
        goals.addGoal(2, new SpellcastingGoal(boss));
        addShield(boss, goals, 3);
        goals.addGoal(4, new BossLeapGoal(boss));
        addReposition(boss, goals, 5);
        addMelee(boss, goals, 6);
        addStrafe(boss, goals, 7, new BossStrafeGoal(boss, 9.0, 5.0, 16.0));
    }

    private static void addShield(GodBossEntity boss, GoalSelector goals, int priority) {
        BossShieldGoal shield = new BossShieldGoal(boss);
        boss.setShieldGoal(shield);
        goals.addGoal(priority, shield);
    }

    private static void addReposition(GodBossEntity boss, GoalSelector goals, int priority) {
        BossRepositionGoal reposition = new BossRepositionGoal(boss);
        boss.setRepositionGoal(reposition);
        goals.addGoal(priority, reposition);
    }

    private static void addMelee(GodBossEntity boss, GoalSelector goals, int priority) {
        BossMeleeGoal melee = new BossMeleeGoal(boss);
        boss.setMeleeGoal(melee);
        goals.addGoal(priority, melee);
    }

    private static void addStrafe(GodBossEntity boss, GoalSelector goals, int priority, BossStrafeGoal strafe) {
        boss.setStrafeGoal(strafe);
        goals.addGoal(priority, strafe);
    }
}
