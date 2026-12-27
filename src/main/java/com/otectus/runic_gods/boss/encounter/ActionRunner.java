package com.otectus.runic_gods.boss.encounter;

import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.ability.ActionContext;
import com.otectus.runic_gods.boss.ability.BossAction;
import com.otectus.runic_gods.data.GodDefinition;

import com.otectus.runic_gods.registry.ModSounds;



import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import com.otectus.runic_gods.vfx.EncounterVfx;
import com.otectus.runic_gods.vfx.VfxEvent;
import com.otectus.runic_gods.vfx.VfxShape;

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
    private boolean interrupted;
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
        this.telegraphLength = CombatTiming.telegraph(telegraphTicks);
        this.timer = telegraphLength;
        this.aborted = false;
        this.interrupted = false;
        this.lockedPos = target != null ? target.position() : boss.position();

        boss.getNavigation().stop();
        boss.setCasting(true);

        if (action.animation() != null) {
            boss.playAction(action.animation());
        }
        if (boss.level() instanceof ServerLevel serverLevel) {
            ResourceLocation godId = godResource();
            boss.playSound(ModSounds.telegraph(godId), 1.0F, 1.0F);
        }
        present(VfxEvent.TELEGRAPH, telegraphLength);
    }

    /** One telegraph tick: look, spin up the VFX, and break on an interrupting hit. */
    public Beat tickTelegraph() {
        if (action == null) return Beat.ABORT;
        if (target != null) {
            Vec3 aim = lockedPos.add(0, 1, 0);
            boss.getLookControl().setLookAt(aim.x, aim.y, aim.z, 30.0F, 30.0F);
        }

        // An interruptible cast is broken by any hit taken during the telegraph
        if (action.interruptible() && interrupted) {
            aborted = true;
            return Beat.ABORT;
        }

        timer--;
        return timer <= 0 ? Beat.RELEASE : Beat.TELEGRAPHING;
    }

    /** Fires the action. Returns {@code false} when the release conditions failed. */
    public boolean release() {
        if (action == null || (GodDefinition.SpellEntry.TRACKING_TARGET.equals(action.tracking())
                && (target == null || !target.isAlive() || target.isRemoved()
                    || target.level() != boss.level()))) {
            aborted = true;
            return false;
        }
        if (action.requiresLosAtRelease() && (target == null || !boss.getSensing().hasLineOfSight(target))) {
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
        present(VfxEvent.ATTACK, 12);

        boss.level().playSound(null, boss.blockPosition(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 0.6F,
                1.0F + boss.getRandom().nextFloat() * 0.4F);
        return true;
    }

    public int recoveryTicks() {
        return CombatTiming.recovery(action != null ? action.recoveryTicks() : 0);
    }

    /** Called for an actual server damage event; hurtTime is not a monotonic hit counter. */
    public void onDamage() {
        interrupted = true;
    }

    /** Clears client pose and entity references on every forced encounter exit. */
    public void cancel() {
        if (action != null) present(VfxEvent.INTERRUPT, 8);
        boss.setCasting(false);
        action = null;
        target = null;
        timer = 0;
        aborted = true;
    }

    /**
     * Closes the beat: an aborted action costs half the cooldown, and the boss
     * always looks for a tactical reposition afterwards.
     */
    public void finish(int cooldownTicks) {
        if (aborted) present(VfxEvent.INTERRUPT, 8);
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
        // Target identity remains committed, but the visible aim point is fixed
        // for this cast. A target may dodge the advertised line before release.
        return lockedPos;
    }

    private void present(VfxEvent event, int duration) {
        if (action == null) return;
        String path = action.id().getPath();
        GodDefinition god = boss.getGodDefinition();
        var definition = god == null ? GodDefinition.BossDefinition.defaultBoss() : god.boss();
        double radius = switch (path) {
            case "life/roots", "chaos/upheaval", "creation/knockup", "creation/raise_wall",
                 "war/finisher", "chaos/entropy_slash", "arcana/rift" -> 3;
            case "time/slow_zone", "creation/shockwave", "death/wither_pulse", "default/nova",
                 "chaos/entropy_burst" -> 4;
            case "time/chrono_zone" -> definition.getEncounterDouble("slow_zone_radius", 4);
            case "order/suppression_zone" -> 4.5;
            case "war/shockwave", "war/shout" -> 5;
            default -> 0;
        };
        boolean self = GodDefinition.SpellEntry.TRACKING_NONE.equals(action.tracking())
                || "war/finisher".equals(path) || "chaos/entropy_slash".equals(path);
        Vec3 center = self ? boss.position() : lockedPos;
        VfxShape shape = radius > 0 ? VfxShape.RING : self ? VfxShape.POINT : VfxShape.LINE;
        EncounterVfx.send(boss, event, shape, action.id().toString(),
                shape == VfxShape.LINE ? boss.getEyePosition() : center,
                lockedPos.add(0, shape == VfxShape.LINE ? 1 : 0, 0), radius, duration, action.interruptible());
    }

    @Nullable
    private ResourceLocation godResource() {
        String id = boss.getGodId();
        return id.isEmpty() ? null : ResourceLocation.parse(id);
    }

}
