package com.otectus.runic_gods.boss.encounter;

import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.ability.ActionContext;
import com.otectus.runic_gods.boss.ability.BossAction;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.particle.DivineGlyphs;
import com.otectus.runic_gods.registry.ModSounds;
import com.otectus.runic_gods.util.DomainColors;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Executes one {@link BossAction} as the controller walks it through
 * TELEGRAPH, EXECUTE and RECOVERY. The runner owns the beat's presentation;
 * the controller owns the timing and the state machine.
 */
public class ActionRunner {

    /** What the telegraph beat asks the controller to do next. */
    public enum Beat { TELEGRAPHING, RELEASE, ABORT }

    /** Telegraph length used when an action leaves {@code telegraph_ticks} at 0 or below. */
    private static final int MIN_TELEGRAPH_TICKS = 1;

    private final GodBossEntity boss;

    @Nullable private BossAction action;
    @Nullable private LivingEntity target;
    private Vec3 lockedPos = Vec3.ZERO;
    private int telegraphLength = MIN_TELEGRAPH_TICKS;
    private int timer;
    private int hurtTimeAtStart;
    private boolean aborted;

    public ActionRunner(GodBossEntity boss) {
        this.boss = boss;
    }

    @Nullable
    public BossAction action() {
        return action;
    }

    public boolean isAborted() {
        return aborted;
    }

    /** Starts the telegraph: locks the aim point, plays the cue and holds the boss still. */
    public void begin(BossAction action, @Nullable LivingEntity target, int telegraphTicks) {
        this.action = action;
        this.target = target;
        this.telegraphLength = Math.max(MIN_TELEGRAPH_TICKS, telegraphTicks);
        this.timer = telegraphLength;
        this.aborted = false;
        this.hurtTimeAtStart = boss.hurtTime;
        this.lockedPos = target != null ? target.position() : boss.position();

        boss.getNavigation().stop();
        boss.setCasting(true);

        if (action.animation() != null) {
            boss.playAction(action.animation());
        }
        if (boss.level() instanceof ServerLevel serverLevel) {
            ResourceLocation godId = godResource();
            boss.playSound(ModSounds.telegraph(godId), 1.0F, 1.0F);
            DivineGlyphs.spawn(serverLevel, boss.position().add(0.0, 1.5, 0.0), godId, 6, 0.8);
        }
    }

    /** One telegraph tick: look, spin up the VFX, and break on an interrupting hit. */
    public Beat tickTelegraph() {
        if (action == null) return Beat.ABORT;
        if (target != null) {
            boss.getLookControl().setLookAt(target, 30.0F, 30.0F);
        }
        spawnCastingVFX();

        // An interruptible cast is broken by any hit taken during the telegraph
        if (action.interruptible() && boss.hurtTime > hurtTimeAtStart) {
            aborted = true;
            return Beat.ABORT;
        }

        timer--;
        return timer <= 0 ? Beat.RELEASE : Beat.TELEGRAPHING;
    }

    /** Fires the action. Returns {@code false} when the release conditions failed. */
    public boolean release() {
        if (action == null || target == null) {
            aborted = true;
            return false;
        }
        if (action.requiresLosAtRelease() && !boss.hasLineOfSight(target)) {
            aborted = true;
            return false;
        }
        if (!(boss.level() instanceof ServerLevel serverLevel)) {
            aborted = true;
            return false;
        }

        GodDefinition god = boss.getGodDefinition();
        String domain = god != null ? god.divineDomain() : "";
        Vec3 impactPos = resolveAimPos();
        action.execute().accept(new ActionContext(
                boss, serverLevel, target, impactPos, god, domain));
        // The rules that answer an action - Chronyx's echoes - hang off this beat
        boss.getEncounterController().profile()
                .onActionExecuted(boss.getEncounterController().context(), action, impactPos);

        // Cast-completion burst in domain color
        Vector3f color = DomainColors.getDomainColor(domain);
        serverLevel.sendParticles(new DustParticleOptions(color, 2.0f),
                boss.getX(), boss.getY() + 1.5, boss.getZ(),
                20, 0.8, 0.8, 0.8, 0.1);

        boss.level().playSound(null, boss.blockPosition(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 0.6F,
                1.2F + (float) (Math.random() * 0.4 - 0.2));
        return true;
    }

    public int recoveryTicks() {
        return action != null ? Math.max(0, action.recoveryTicks()) : 0;
    }

    /**
     * Closes the beat: an aborted action costs half the cooldown, and the boss
     * always looks for a tactical reposition afterwards.
     */
    public void finish(int cooldownTicks) {
        boss.setCasting(false);
        boss.setSpellCooldown(aborted ? cooldownTicks / 2 : cooldownTicks);
        if (boss.getRepositionGoal() != null) {
            boss.getRepositionGoal().triggerReposition();
        }
        action = null;
        target = null;
    }

    /** Resolves the point the action fires at from its tracking mode. */
    private Vec3 resolveAimPos() {
        String tracking = action != null ? action.tracking() : GodDefinition.SpellEntry.TRACKING_TARGET;
        if (GodDefinition.SpellEntry.TRACKING_LOCKED_POSITION.equals(tracking)) {
            return lockedPos;
        }
        if (GodDefinition.SpellEntry.TRACKING_NONE.equals(tracking)) {
            return boss.position();
        }
        return target != null ? target.position() : lockedPos;
    }

    @Nullable
    private ResourceLocation godResource() {
        String id = boss.getGodId();
        return id.isEmpty() ? null : new ResourceLocation(id);
    }

    /** Expanding domain-colored spiral that tightens as the release approaches. */
    private void spawnCastingVFX() {
        if (!(boss.level() instanceof ServerLevel serverLevel)) return;

        GodDefinition god = boss.getGodDefinition();
        if (god == null) return;

        Vector3f color = DomainColors.getDomainColor(god.divineDomain());
        DustParticleOptions dust = new DustParticleOptions(color, 1.2f);

        double cx = boss.getX();
        double cy = boss.getY() + 1.5;
        double cz = boss.getZ();

        float progress = 1.0f - ((float) timer / telegraphLength);
        int particlesPerTick = 4 + (int) (progress * 8);
        double radius = 0.5 + progress * 1.5;
        double baseAngle = boss.tickCount * 0.3;

        for (int i = 0; i < particlesPerTick; i++) {
            double angle = baseAngle + (i / (double) particlesPerTick) * Math.PI * 2;
            serverLevel.sendParticles(dust,
                    cx + Math.cos(angle) * radius, cy + progress * 0.8, cz + Math.sin(angle) * radius,
                    1, 0.02, 0.02, 0.02, 0.0);
        }

        if (progress > 0.5) {
            serverLevel.sendParticles(ParticleTypes.ENCHANT, cx, cy, cz, 3, 0.2, 0.3, 0.2, 0.5);
        }
    }
}
