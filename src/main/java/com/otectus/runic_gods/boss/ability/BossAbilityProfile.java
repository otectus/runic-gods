package com.otectus.runic_gods.boss.ability;

import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.encounter.EncounterContext;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * A domain's table of native boss actions, used whenever Iron's Spellbooks is
 * absent or declines a cast.
 */
public interface BossAbilityProfile {

    ResourceLocation id();

    /** The actions this profile can fire. Never empty. */
    List<BossAction> actions();

    /**
     * Picks the action that stands in for a spell entry: the entry's declared
     * {@code fallback_ability} when it resolves, otherwise a random action from
     * this profile's own table.
     */
    @Nullable
    default BossAction resolveFallback(GodDefinition.SpellEntry entry, GodBossEntity boss) {
        if (entry != null && entry.fallbackAbility() != null) {
            BossAction declared = BossAbilityRegistry.findAction(entry.fallbackAbility());
            if (declared != null) {
                return declared.withTiming(entry);
            }
        }
        List<BossAction> actions = actions();
        if (actions.isEmpty()) return null;
        BossAction picked = actions.get(ThreadLocalRandom.current().nextInt(actions.size()));
        return picked.withTiming(entry);
    }

    // --- Encounter hooks ---
    // The controller calls these; a profile only overrides the beats it cares about.

    /** The action to open next, or {@code null} to leave the window to the goals. */
    @Nullable
    default BossAction selectAction(EncounterContext ctx) {
        return null;
    }

    /** The boss has just acquired a target and the encounter is starting. */
    default void onEngage(EncounterContext ctx) {
    }

    /** The final-phase transition has begun; lasts the whole transition window. */
    default void onPhaseTransition(EncounterContext ctx) {
    }

    /** Called every tick the encounter spends in a combat state. */
    default void tickArena(EncounterContext ctx) {
    }

    /** The boss has gone down; the last chance to clean up arena state. */
    default void onDefeated(EncounterContext ctx) {
    }

    /** The boss has finished walking back into its arena. */
    default void onLeashReturn(EncounterContext ctx) {
    }

    /** Reshapes damage on its way into the boss, e.g. a punishable recovery window. */
    default float modifyIncomingDamage(EncounterContext ctx, DamageSource source, float amount) {
        return amount;
    }

    /** A hit was accepted by the server, after invulnerability and damage cancellation. */
    default void onDamageTaken(EncounterContext ctx, DamageSource source, float amount) {
    }

    /**
     * An action has just run its {@code execute}. {@code impactPos} is the point
     * the action resolved at: the target, the locked position, or the boss itself.
     */
    default void onActionExecuted(EncounterContext ctx, BossAction action, Vec3 impactPos) {
    }

    /** The boss (or one of its arrows) has just landed damage on {@code target}. */
    default void onBossDealtDamage(EncounterContext ctx, LivingEntity target, float amount) {
    }

    /** One of the boss's projectiles has struck a block or an entity. */
    default void onProjectileImpact(EncounterContext ctx, Projectile projectile, HitResult hit) {
    }
}
