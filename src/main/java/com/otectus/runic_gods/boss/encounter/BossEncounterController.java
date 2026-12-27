package com.otectus.runic_gods.boss.encounter;

import com.otectus.runic_gods.util.SafeEnums;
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
import net.minecraft.world.entity.Entity;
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

    private static final net.minecraft.resources.ResourceLocation SCALING_HEALTH_ID =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.otectus.runic_gods.RunicGodsMod.MODID, "party_scaling_health");
    private static final net.minecraft.resources.ResourceLocation SCALING_DAMAGE_ID =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.otectus.runic_gods.RunicGodsMod.MODID, "party_scaling_damage");

    /** How long REPOSITION holds open, matched to the reposition goal's own window. */
    private static final int REPOSITION_WINDOW_TICKS = 15;
    /** Grace ticks the shield goal gets to pick up a DEFENSIVE window before it lapses. */
    private static final int DEFENSIVE_GRACE_TICKS = 10;

    private final GodBossEntity boss;
    private final ActionRunner runner;
    private final EncounterMemory memory = new EncounterMemory();
    private final EncounterTargeting targeting;
    private final com.otectus.runic_gods.boss.telemetry.EncounterMetrics metrics =
            new com.otectus.runic_gods.boss.telemetry.EncounterMetrics();
    @Nullable private GoalKind committedGoal;

    private EncounterState state = EncounterState.DORMANT;
    /** Ticks spent dormant since the last fight; drives the reset after everyone has gone. */
    private int dormantTicks;
    private int ticksInState;
    private int phaseIndex;
    private int scaledPlayerCount = 1;
    private int stateTimer;
    private int targetLostTicks;

    @Nullable private EncounterTelemetry telemetry;

    public BossEncounterController(GodBossEntity boss) {
        this.boss = boss;
        this.runner = new ActionRunner(boss);
        this.targeting = new EncounterTargeting(boss);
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

    public EncounterTargeting targeting() {
        return targeting;
    }

    public com.otectus.runic_gods.boss.telemetry.EncounterMetrics metrics() { return metrics; }

    /** One weapon action owns selection until its server contact and recovery have completed. */
    public boolean tryBeginGoalAction(GoalKind kind) {
        if (state != EncounterState.ATTACK_SELECT || committedGoal != null) return false;
        committedGoal = kind;
        return true;
    }

    public boolean hasCommittedAction() {
        return committedGoal != null || state == EncounterState.TELEGRAPH || state == EncounterState.EXECUTE;
    }

    public void finishGoalAction(GoalKind kind, int recovery) {
        if (committedGoal != kind) return;
        committedGoal = null;
        stateTimer = CombatTiming.recovery(recovery);
        transitionTo(EncounterState.RECOVERY, boss.getTarget());
    }

    public void onDamage(DamageSource source, float amount) {
        runner.onDamage();
        profile().onDamageTaken(context(), source, amount);
        if (source.getEntity() instanceof Player player) targeting.recordDamage(player, amount);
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

    /** Synchronizes the controller phase after a world reload without replaying transition presentation. */
    public void syncPhaseAfterLoad(int restoredPhase) {
        this.phaseIndex = Math.max(0, Math.min(1, restoredPhase));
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
        if (boss.level() instanceof ServerLevel level
                && (memory.dimension().isEmpty()
                    || memory.dimension().equals(level.dimension().location().toString()))) {
            for (BlockPos pos : memory.tempBlocks()) {
                TemporaryBossBlock.clear(level, pos);
            }
        }
        memory.tempBlocks().clear();
        memory.candlePositions().clear();
    }

    /**
     * Retires everything this fight called up. A summon that has already gone
     * is simply forgotten; anything still standing is discarded.
     */
    public void discardSummons() {
        if (boss.level() instanceof ServerLevel level) {
            for (UUID id : memory.summons()) {
                Entity summon = level.getEntity(id);
                if (summon != null) summon.discard();
            }
            for (UUID id : memory.hazards()) {
                Entity hazard = level.getEntity(id);
                if (hazard != null) hazard.discard();
            }
        }
        memory.summons().clear();
        memory.hazards().clear();
    }

    /** Everything the encounter owns and has to hand back when it stops running. */
    public void releaseOwnedObjects() {
        com.otectus.runic_gods.vfx.EncounterVfx.send(boss, com.otectus.runic_gods.vfx.VfxEvent.CLEANUP,
                com.otectus.runic_gods.vfx.VfxShape.POINT, "cleanup", boss.position(), boss.position(), 0, 1, false);
        runner.cancel();
        committedGoal = null;
        clearTemporaryBlocks();
        discardSummons();
        memory.clear();
    }

    /** Which goals may act right now. Everything outside this table stands down. */
    public boolean permits(GoalKind kind) {
        if (committedGoal != null) return kind == committedGoal;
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
        if (boss.isEmerging()) return;
        if (state == EncounterState.DEFEATED) return;
        if (boss.isDeadOrDying()) {
            transitionTo(EncounterState.DEFEATED, boss.getTarget());
            return;
        }

        ticksInState++;
        if (boss.tickCount % 40 == 0 && boss.level() instanceof ServerLevel level) {
            memory.hazards().removeIf(id -> level.getEntity(id) == null);
            memory.summons().removeIf(id -> level.getEntity(id) == null);
            memory.tempBlocks().removeIf(pos -> level.hasChunkAt(pos)
                    && !(level.getBlockState(pos).getBlock() instanceof TemporaryBossBlock));
            memory.candlePositions().removeIf(pos -> level.hasChunkAt(pos)
                    && !(level.getBlockState(pos).getBlock() instanceof TemporaryBossBlock));
            if (state.isCombat()) {
                int currentPlayers = countPlayersInArena();
                if (currentPlayers > scaledPlayerCount) {
                    applyScaling(currentPlayers);
                }
            }
        }
        if (state != EncounterState.LEASH_RETURN) targeting.tick(hasCommittedAction());
        LivingEntity target = boss.getTarget();

        if (state.isCombat()) {
            if (telemetry != null) telemetry.tick();
            // Expiry and arena work run only while a participant is present.
            if (target != null && state != EncounterState.PHASE_TRANSITION && state != EncounterState.ENRAGED) {
                profile().tickArena(context(target));
            }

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
                    dormantTicks = 0;
                    transitionTo(EncounterState.ENGAGE, target);
                } else if (++dormantTicks >= resetTicks() && needsReset()) {
                    // Everyone left or fell: after the grace the encounter starts over.
                    dormantTicks = 0;
                    boss.resetEncounter();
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
                stateTimer = CombatTiming.recovery(scaleTicks(runner.recoveryTicks()));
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
                    stateTimer = CombatTiming.MIN_RECOVERY;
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
                    transitionTo(target == null ? EncounterState.DORMANT : EncounterState.ATTACK_SELECT, target);
                }
            }
            default -> {
            }
        }
    }

    private void tickAttackSelect(@Nullable LivingEntity target) {
        if (committedGoal != null || target == null || !target.isAlive()) return;
        if (!boss.getSensing().hasLineOfSight(target)) return;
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
                stateTimer = CombatTiming.recovery(runner.recoveryTicks());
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
        if (committedGoal != null || state != EncounterState.ATTACK_SELECT) return;
        LivingEntity target = boss.getTarget();
        if (!transitionTo(EncounterState.TELEGRAPH, target)) return;
        runner.begin(action, target, CombatTiming.telegraph(scaleTicks(action.telegraphTicks())));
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
                com.otectus.runic_gods.vfx.EncounterVfx.send(boss, com.otectus.runic_gods.vfx.VfxEvent.AGGRO,
                        com.otectus.runic_gods.vfx.VfxShape.POINT, "engage", boss.position(), boss.position(), 2, 25, false);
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
                releaseOwnedObjects();
                boss.setTarget(null);
                if (telemetry != null) telemetry.recordLeashReset();
            }
            case DORMANT -> {
                targetLostTicks = 0;
                releaseOwnedObjects();
                targeting.clear();
                endTelemetry(telemetry != null && telemetry.playerDeaths() > 0
                        ? EncounterTelemetry.OUTCOME_WIPE
                        : EncounterTelemetry.OUTCOME_DISENGAGE);
            }
            case DEFEATED -> {
                profile().onDefeated(context(target));
                releaseOwnedObjects();
                com.otectus.runic_gods.vfx.EncounterVfx.send(boss, com.otectus.runic_gods.vfx.VfxEvent.DEFEAT,
                        com.otectus.runic_gods.vfx.VfxShape.RING, "defeat", boss.position(), boss.position(), 5, 50, false);
                endTelemetry(EncounterTelemetry.OUTCOME_KILL);
            }
            default -> {
            }
        }
    }

    // --- Multiplayer scaling ---

    /** Every player inside the leash radius, never fewer than one. */
    /** Players inside the arena who count: alive, not spectating, not in creative. */
    public List<Player> playersInArena() {
        return boss.level().getEntitiesOfClass(
                Player.class, new net.minecraft.world.phys.AABB(targeting.anchor(), targeting.anchor())
                        .inflate(targeting.radius()), targeting::valid);
    }

    private boolean needsReset() {
        return boss.getHealth() < boss.getMaxHealth() || phaseIndex == 1 || !boss.participation().isEmpty();
    }

    private static int resetTicks() {
        try {
            return RunicGodsConfig.COMMON.resetAfterSeconds.get() * 20;
        } catch (RuntimeException e) {
            return 2400;
        }
    }

    /** Back to the first phase; the boss restores its own attributes and health. */
    public void resetPhase() {
        phaseIndex = 0;
        targetLostTicks = 0;
        releaseOwnedObjects();
        targeting.clear();
    }

    public int countPlayersInArena() {
        List<Player> players = boss.level().getEntitiesOfClass(
                Player.class, new net.minecraft.world.phys.AABB(targeting.anchor(), targeting.anchor())
                        .inflate(targeting.radius()), targeting::valid);
        return Math.max(1, players.size());
    }

    /**
     * Rebuilds the party-size modifiers for {@code playerCount}, preserving the
     * boss's health fraction across the max-health change. Public so tests and
     * the load reconcile can drive it directly.
     */
    public void applyScaling(int playerCount) {
        if (!RunicGodsConfig.COMMON.multiplayerScalingEnabled.get()) playerCount = 1;

        scaledPlayerCount = Math.max(1, playerCount);
        double healthMul = EncounterScaling.healthMultiplier(scaledPlayerCount,
                RunicGodsConfig.COMMON.scalingHealthCoefficient.get(),
                RunicGodsConfig.COMMON.scalingHealthExponent.get());
        double damageMul = EncounterScaling.damageMultiplier(scaledPlayerCount,
                RunicGodsConfig.COMMON.scalingDamageCoefficient.get(),
                RunicGodsConfig.COMMON.scalingHealthExponent.get());

        float max = boss.getMaxHealth();
        float preserved = max > 0.0F ? boss.getHealth() / max : 1.0F;

        replaceModifier(boss.getAttribute(Attributes.MAX_HEALTH), SCALING_HEALTH_ID,
                healthMul - 1.0);
        replaceModifier(boss.getAttribute(Attributes.ATTACK_DAMAGE), SCALING_DAMAGE_ID,
                damageMul - 1.0);

        boss.setHealth(preserved * boss.getMaxHealth());
    }

    private static void replaceModifier(@Nullable AttributeInstance attribute,
                                        net.minecraft.resources.ResourceLocation id,
                                        double amount) {
        if (attribute == null) return;
        attribute.removeModifier(id);
        if (amount == 0.0) return;
        attribute.addTransientModifier(new AttributeModifier(
                id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    public static net.minecraft.resources.ResourceLocation scalingHealthModifierId() {
        return SCALING_HEALTH_ID;
    }

    public static net.minecraft.resources.ResourceLocation scalingDamageModifierId() {
        return SCALING_DAMAGE_ID;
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
        targeting.save(tag);
        memory.save(tag);
    }

    /**
     * Restores the machine. A state that needs a live action comes back as
     * ATTACK_SELECT, because the action itself was never saved.
     */
    public void load(CompoundTag tag) {
        // absent or unknown state: start dormant
        EncounterState restored = SafeEnums.parse(
                EncounterState.class, tag.getString("EncounterState"), EncounterState.DORMANT);
        if (restored == EncounterState.TELEGRAPH || restored == EncounterState.EXECUTE
                || restored == EncounterState.RECOVERY || restored == EncounterState.PHASE_TRANSITION
                || restored == EncounterState.ENRAGED) {
            restored = EncounterState.ATTACK_SELECT;
        }
        state = restored;
        ticksInState = Math.max(0, Math.min(12000, tag.getInt("EncounterTicks")));
        phaseIndex = Math.max(0, Math.min(1, tag.getInt("PhaseIndex")));
        scaledPlayerCount = Math.max(1, Math.min(256, tag.getInt("ScaledPlayerCount")));
        stateTimer = 0;
        targetLostTicks = 0;
        memory.load(tag);
        // The original clients' telegraphs do not survive a save/load. Preserve
        // owned objects for cleanup, but never resume invisible delayed damage.
        memory.clearTimedMarks();
        targeting.load(tag);
        runner.cancel();
        committedGoal = null;
        // The owner index is memory-only, so the saved positions rebuild it
        if (boss.level() instanceof ServerLevel level
                && (memory.dimension().isEmpty()
                    || memory.dimension().equals(level.dimension().location().toString()))) {
            TemporaryBossBlock.reindex(level, memory.tempBlocks(), boss.getUUID());
        }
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
