package com.otectus.runic_gods.boss.encounter;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.ability.BossAbilityProfile;
import com.otectus.runic_gods.boss.ability.BossAbilityRegistry;
import com.otectus.runic_gods.boss.ability.BossAction;
import com.otectus.runic_gods.boss.telemetry.EncounterTelemetry;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

import com.otectus.runic_gods.content.TemporaryBossBlock;

import java.util.List;
import java.util.UUID;

/**
 * The encounter brain. It owns the {@link EncounterState} machine, decides when
 * an action fires, and gates every goal through {@link #permits(GoalKind)} so
 * the AI layer can only act in the windows the fight opens for it.
 */
public class BossEncounterController {

    private static final UUID SCALING_HEALTH_UUID = UUID.fromString("a1b2c3d4-0e5f-4a6b-8c7d-9e0f1a2b3c4d");
    private static final UUID SCALING_DAMAGE_UUID = UUID.fromString("b2c3d4e5-1f6a-4b7c-9d8e-0f1a2b3c4d5e");

    /** How long REPOSITION holds open, matched to the reposition goal's own window. */
    private static final int REPOSITION_WINDOW_TICKS = 15;
    /** Grace ticks the shield goal gets to pick up a DEFENSIVE window before it lapses. */
    private static final int DEFENSIVE_GRACE_TICKS = 10;

    private final GodBossEntity boss;
    private final ActionRunner runner;
    private final EncounterMemory memory = new EncounterMemory();

    private EncounterState state = EncounterState.DORMANT;
    private int ticksInState;
    private int phaseIndex;
    private int scaledPlayerCount = 1;
    private int stateTimer;
    private int targetLostTicks;

    @Nullable private EncounterTelemetry telemetry;

    public BossEncounterController(GodBossEntity boss) {
        this.boss = boss;
        this.runner = new ActionRunner(boss);
    }

    // --- Read-only state ---

    public EncounterState state() {
        return state;
    }

    public int ticksInState() {
        return ticksInState;
    }

    public int phaseIndex() {
        return phaseIndex;
    }

    public int scaledPlayerCount() {
        return scaledPlayerCount;
    }

    @Nullable
    public EncounterTelemetry telemetry() {
        return telemetry;
    }

    /** The per-fight scratch space the profile's rules keep their state in. */
    public EncounterMemory memory() {
        return memory;
    }

    /** The snapshot the profile hooks read, built around the boss's live target. */
    public EncounterContext context() {
        return context(boss.getTarget());
    }

    /** This boss's domain profile. */
    public BossAbilityProfile profile() {
        GodDefinition god = boss.getGodDefinition();
        return BossAbilityRegistry.get(god != null
                ? god.boss().abilityProfile()
                : GodDefinition.BossDefinition.DEFAULT_ABILITY_PROFILE);
    }

    /** Drops the encounter into a state without walking the machine. Tests only. */
    public void forceStateForTests(EncounterState forced) {
        this.state = forced;
        this.ticksInState = 0;
    }

    // --- Profile routing ---

    /** Lets the profile reshape damage before the boss takes it. */
    public float modifyIncomingDamage(DamageSource source, float amount) {
        return profile().modifyIncomingDamage(context(), source, amount);
    }

    /** Reports damage the boss landed, from the melee swing or from its arrows. */
    public void onBossDealtDamage(LivingEntity target, float amount) {
        profile().onBossDealtDamage(context(), target, amount);
    }

    /** Reports one of the boss's projectiles striking something. */
    public void onProjectileImpact(Projectile projectile, HitResult hit) {
        profile().onProjectileImpact(context(), projectile, hit);
    }

    /**
     * Takes back every block this fight raised. Called whenever the encounter
     * stops running, so an arena is never left with a boss's furniture in it.
     */
    public void clearTemporaryBlocks() {
        if (boss.level() instanceof ServerLevel level) {
            for (BlockPos pos : memory.tempBlocks()) {
                TemporaryBossBlock.clear(level, pos);
            }
        }
        memory.tempBlocks().clear();
        memory.candlePositions().clear();
    }

    /** Which goals may act right now. Everything outside this table stands down. */
    public boolean permits(GoalKind kind) {
        return switch (state) {
            // The soft return goal is the idle partner of the wander goal
            case DORMANT -> kind == GoalKind.WANDER || kind == GoalKind.RETURN;
            case ENGAGE, REPOSITION -> isArchetypeGoal(kind);
            case ATTACK_SELECT -> isArchetypeGoal(kind) || kind == GoalKind.SPELL;
            case DEFENSIVE -> kind == GoalKind.SHIELD;
            case LEASH_RETURN -> kind == GoalKind.RETURN;
            default -> false;
        };
    }

    private static boolean isArchetypeGoal(GoalKind kind) {
        return kind == GoalKind.MELEE || kind == GoalKind.LEAP || kind == GoalKind.STRAFE
                || kind == GoalKind.REPOSITION || kind == GoalKind.RANGED;
    }

    /**
     * Divides an action's tick budget by the final phase's action rate. The only
     * pressure axis the final phase changes on its own.
     */
    public int scaleTicks(int ticks) {
        if (phaseIndex != 1) return ticks;
        double rate = actionRateMultiplier();
        if (rate <= 0.0) return ticks;
        return Math.max(1, (int) Math.round(ticks / rate));
    }

    public double actionRateMultiplier() {
        return bossDef().finalPhaseActionRateMultiplier();
    }

    // --- Tick ---

    public void tick() {
        if (state == EncounterState.DEFEATED) return;
        if (boss.isDeadOrDying()) {
            transitionTo(EncounterState.DEFEATED, boss.getTarget());
            return;
        }

        ticksInState++;
        LivingEntity target = boss.getTarget();

        if (state.isCombat()) {
            if (telemetry != null) telemetry.tick();
            profile().tickArena(context(target));

            if (boss.isReturningToArena()) {
                transitionTo(EncounterState.LEASH_RETURN, target);
                return;
            }
            if (target == null || !target.isAlive()) {
                if (++targetLostTicks >= disengageTicks()) {
                    transitionTo(EncounterState.DORMANT, null);
                    return;
                }
            } else {
                targetLostTicks = 0;
            }
        }

        switch (state) {
            case DORMANT -> {
                if (target != null && target.isAlive()) {
                    transitionTo(EncounterState.ENGAGE, target);
                }
            }
            case ENGAGE -> {
                if (!checkPhaseThreshold(target)) {
                    transitionTo(EncounterState.ATTACK_SELECT, target);
                }
            }
            case ATTACK_SELECT -> tickAttackSelect(target);
            case TELEGRAPH -> tickTelegraph(target);
            case EXECUTE -> {
                runner.release();
                stateTimer = scaleTicks(runner.recoveryTicks());
                runner.finish(scaleTicks(bossDef().spellCooldownTicks()));
                transitionTo(EncounterState.RECOVERY, target);
            }
            case RECOVERY -> {
                if (--stateTimer <= 0 && !checkPhaseThreshold(target)) {
                    transitionTo(EncounterState.REPOSITION, target);
                }
            }
            case REPOSITION -> {
                if (ticksInState >= REPOSITION_WINDOW_TICKS) {
                    transitionTo(EncounterState.ATTACK_SELECT, target);
                }
            }
            case DEFENSIVE -> {
                if (!boss.isShielding() && ticksInState >= DEFENSIVE_GRACE_TICKS) {
                    stateTimer = 0;
                    transitionTo(EncounterState.RECOVERY, target);
                }
            }
            case PHASE_TRANSITION -> {
                if (--stateTimer <= 0) {
                    transitionTo(EncounterState.ENRAGED, target);
                }
            }
            case ENRAGED -> {
                // One-tick marker: the final phase is live from here on
                phaseIndex = 1;
                boss.onFinalPhaseEntered();
                transitionTo(EncounterState.ATTACK_SELECT, target);
            }
            case LEASH_RETURN -> {
                if (!boss.isReturningToArena()) {
                    profile().onLeashReturn(context(target));
                    transitionTo(EncounterState.ATTACK_SELECT, target);
                }
            }
            default -> {
            }
        }
    }

    private void tickAttackSelect(@Nullable LivingEntity target) {
        if (checkPhaseThreshold(target)) return;

        if (boss.wantsDefensive()) {
            transitionTo(EncounterState.DEFENSIVE, target);
            return;
        }

        BossAction selected = profile().selectAction(context(target));
        if (selected != null) {
            beginAction(selected);
            return;
        }
        // Nothing chosen: hand the window to the goals, then look again
        if (ticksInState >= goalWindowTicks()) {
            ticksInState = 0;
        }
    }

    private void tickTelegraph(@Nullable LivingEntity target) {
        switch (runner.tickTelegraph()) {
            case RELEASE -> transitionTo(EncounterState.EXECUTE, target);
            case ABORT -> {
                stateTimer = 0;
                runner.finish(scaleTicks(bossDef().spellCooldownTicks()));
                transitionTo(EncounterState.RECOVERY, target);
            }
            default -> {
            }
        }
    }

    /**
     * Hands an action to the runner and opens the telegraph beat. Called by the
     * controller's own selection and by {@code SpellcastingGoal}.
     */
    public void beginAction(BossAction action) {
        LivingEntity target = boss.getTarget();
        if (!transitionTo(EncounterState.TELEGRAPH, target)) return;
        runner.begin(action, target, scaleTicks(action.telegraphTicks()));
        if (telemetry != null) {
            telemetry.recordCast(action.id().toString());
        }
    }

    /** True when the final-phase threshold was crossed and the transition began. */
    private boolean checkPhaseThreshold(@Nullable LivingEntity target) {
        if (phaseIndex != 0 || target == null) return false;
        float max = boss.getMaxHealth();
        if (max <= 0.0F) return false;
        if (boss.getHealth() / max > (float) bossDef().enrageHealthPercent()) return false;
        return transitionTo(EncounterState.PHASE_TRANSITION, target);
    }

    /** Called from {@code die()} so the encounter closes even on an instant kill. */
    public void notifyDefeated() {
        transitionTo(EncounterState.DEFEATED, boss.getTarget());
    }

    // --- Transitions ---

    private boolean transitionTo(EncounterState next, @Nullable LivingEntity target) {
        if (!EncounterState.canTransition(state, next)) {
            RunicGodsMod.LOGGER.debug("Refused encounter transition {} -> {}", state, next);
            return false;
        }
        state = next;
        ticksInState = 0;
        onEnter(next, target);
        return true;
    }

    private void onEnter(EncounterState entered, @Nullable LivingEntity target) {
        switch (entered) {
            case ENGAGE -> {
                targetLostTicks = 0;
                beginTelemetry();
                applyScaling(countPlayersInArena());
                profile().onEngage(context(target));
            }
            case PHASE_TRANSITION -> {
                stateTimer = bossDef().phaseTransitionTicks();
                boss.getNavigation().stop();
                boss.playAction("enrage_transition");
                boss.playPhaseTransitionPresentation();
                applyScaling(countPlayersInArena());
                profile().onPhaseTransition(context(target));
            }
            case LEASH_RETURN -> {
                clearTemporaryBlocks();
                if (telemetry != null) telemetry.recordLeashReset();
            }
            case DORMANT -> {
                targetLostTicks = 0;
                clearTemporaryBlocks();
                endTelemetry(telemetry != null && telemetry.playerDeaths() > 0
                        ? EncounterTelemetry.OUTCOME_WIPE
                        : EncounterTelemetry.OUTCOME_DISENGAGE);
            }
            case DEFEATED -> {
                profile().onDefeated(context(target));
                clearTemporaryBlocks();
                endTelemetry(EncounterTelemetry.OUTCOME_KILL);
            }
            default -> {
            }
        }
    }

    // --- Multiplayer scaling ---

    /** Every player inside the leash radius, never fewer than one. */
    public int countPlayersInArena() {
        List<Player> players = boss.level().getEntitiesOfClass(
                Player.class, boss.getBoundingBox().inflate(bossDef().leashRadius()));
        return Math.max(1, players.size());
    }

    /**
     * Rebuilds the party-size modifiers for {@code playerCount}, preserving the
     * boss's health fraction across the max-health change. Public so tests and
     * the load reconcile can drive it directly.
     */
    public void applyScaling(int playerCount) {
        if (!RunicGodsConfig.COMMON.multiplayerScalingEnabled.get()) return;

        scaledPlayerCount = Math.max(1, playerCount);
        double healthMul = EncounterScaling.healthMultiplier(scaledPlayerCount,
                RunicGodsConfig.COMMON.scalingHealthCoefficient.get(),
                RunicGodsConfig.COMMON.scalingHealthExponent.get());
        double damageMul = EncounterScaling.damageMultiplier(scaledPlayerCount,
                RunicGodsConfig.COMMON.scalingDamageCoefficient.get(),
                RunicGodsConfig.COMMON.scalingHealthExponent.get());

        float max = boss.getMaxHealth();
        float preserved = max > 0.0F ? boss.getHealth() / max : 1.0F;

        replaceModifier(boss.getAttribute(Attributes.MAX_HEALTH), SCALING_HEALTH_UUID,
                "Party scaling health", healthMul - 1.0);
        replaceModifier(boss.getAttribute(Attributes.ATTACK_DAMAGE), SCALING_DAMAGE_UUID,
                "Party scaling damage", damageMul - 1.0);

        boss.setHealth(preserved * boss.getMaxHealth());
    }

    private static void replaceModifier(@Nullable AttributeInstance attribute, UUID id,
                                        String name, double amount) {
        if (attribute == null) return;
        attribute.removeModifier(id);
        if (amount == 0.0) return;
        attribute.addTransientModifier(new AttributeModifier(
                id, name, amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    public static UUID scalingHealthModifierId() {
        return SCALING_HEALTH_UUID;
    }

    public static UUID scalingDamageModifierId() {
        return SCALING_DAMAGE_UUID;
    }

    // --- Telemetry ---

    private void beginTelemetry() {
        if (telemetry != null) return;
        List<Player> players = boss.level().getEntitiesOfClass(
                Player.class, boss.getBoundingBox().inflate(bossDef().leashRadius()));
        telemetry = new EncounterTelemetry(boss.getGodId(), players.size(),
                EncounterTelemetry.gearTierBucket(players));
    }

    private void endTelemetry(String outcome) {
        if (telemetry == null) return;
        telemetry.write(outcome);
        telemetry = null;
    }

    // --- Persistence ---

    public void save(CompoundTag tag) {
        tag.putString("EncounterState", state.name());
        tag.putInt("EncounterTicks", ticksInState);
        tag.putInt("PhaseIndex", phaseIndex);
        tag.putInt("ScaledPlayerCount", scaledPlayerCount);
        memory.save(tag);
    }

    /**
     * Restores the machine. A state that needs a live action comes back as
     * ATTACK_SELECT, because the action itself was never saved.
     */
    public void load(CompoundTag tag) {
        EncounterState restored = EncounterState.DORMANT;
        try {
            restored = EncounterState.valueOf(tag.getString("EncounterState"));
        } catch (IllegalArgumentException e) {
            // absent or unknown state: start dormant
        }
        if (restored == EncounterState.TELEGRAPH || restored == EncounterState.EXECUTE
                || restored == EncounterState.RECOVERY || restored == EncounterState.PHASE_TRANSITION
                || restored == EncounterState.ENRAGED) {
            restored = EncounterState.ATTACK_SELECT;
        }
        state = restored;
        ticksInState = tag.getInt("EncounterTicks");
        phaseIndex = tag.getInt("PhaseIndex");
        scaledPlayerCount = Math.max(1, tag.getInt("ScaledPlayerCount"));
        stateTimer = 0;
        targetLostTicks = 0;
        memory.load(tag);
    }

    // --- Helpers ---

    private EncounterContext context(@Nullable LivingEntity target) {
        ServerLevel level = boss.level() instanceof ServerLevel serverLevel ? serverLevel : null;
        return new EncounterContext(boss, level, target, state, phaseIndex,
                ticksInState, scaledPlayerCount);
    }

    private GodDefinition.BossDefinition bossDef() {
        GodDefinition god = boss.getGodDefinition();
        return god != null ? god.boss() : GodDefinition.BossDefinition.defaultBoss();
    }

    private int goalWindowTicks() {
        return bossDef().goalWindowTicks();
    }

    private int disengageTicks() {
        return bossDef().disengageTicks();
    }
}
