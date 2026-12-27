package com.otectus.runic_gods.boss.ability.profile;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.ability.ActionContext;
import com.otectus.runic_gods.boss.ability.BossAbilityProfile;
import com.otectus.runic_gods.boss.ability.BossAction;
import com.otectus.runic_gods.boss.encounter.EncounterContext;
import com.otectus.runic_gods.boss.encounter.EncounterMemory;
import com.otectus.runic_gods.content.TemporaryBossBlock;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.particle.DivineGlyphs;
import com.otectus.runic_gods.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Aurex's domain: the shaper of ground and form. Both actions move the fight by
 * moving the players in it rather than by burning them down.
 */
public class CreationProfile implements BossAbilityProfile {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "creation");
    public static final ResourceLocation SHOCKWAVE = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "creation/shockwave");
    public static final ResourceLocation KNOCKUP = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "creation/knockup");
    public static final ResourceLocation RAISE_WALL = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "creation/raise_wall");

    private static final double SHOCKWAVE_RADIUS = 4.0;
    private static final double SHOCKWAVE_DAMAGE_FRACTION = 0.9;
    private static final double KNOCKUP_RADIUS = 3.0;
    private static final double KNOCKUP_DAMAGE_FRACTION = 0.5;
    private static final double KNOCKUP_LIFT = 0.9;

    /** How far from an anchor the ground pulse reaches. */
    private static final double PULSE_RADIUS = 2.0;
    /** Share of attack damage an anchor pulse costs. */
    private static final double PULSE_DAMAGE_FRACTION = 0.3;
    /** How close a player has to be to a beam line to be cut by it. */
    private static final double BEAM_WIDTH = 0.8;
    /** Where along the boss-to-target lane the wall goes up. */
    private static final double WALL_LANE_FRACTION = 0.6;

    /**
     * The wall action. Rule-driven rather than part of the fallback table, so a
     * spell fallback never rolls it by accident.
     */
    private final BossAction raiseWall = new BossAction(RAISE_WALL, 20, 0,
            GodDefinition.SpellEntry.TRACKING_LOCKED_POSITION, false, false,
            CreationProfile::castRaiseWall, "aurex_raise_construct");

    private final List<BossAction> actions = List.of(
            new BossAction(SHOCKWAVE, 20, 0, GodDefinition.SpellEntry.TRACKING_LOCKED_POSITION,
                    false, false, CreationProfile::castShockwave),
            BossAction.of(KNOCKUP, 15, 0, CreationProfile::castKnockup)
    );

    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public List<BossAction> actions() {
        return actions;
    }

    // --- Encounter rules ---

    @Override
    @Nullable
    public BossAction selectAction(EncounterContext ctx) {
        if (ctx.level() == null || ctx.target() == null) return null;
        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        if (memory.getInt(EncounterMemory.PENDING_ACTION) != 1) return null;

        memory.putInt(EncounterMemory.PENDING_ACTION, 0);
        // The lane the wall will rise on, drawn on the floor as the tell
        for (BlockPos spot : laneSpots(ctx.level(), ctx.boss(), ctx.target().position(),
                ProfileSupport.encounterInt(ctx, "wall_anchor_count", 3))) {
            Vec3 center = Vec3.atCenterOf(spot);
            DivineGlyphs.spawn(ctx.level(), center, godId(ctx.boss()), 4, 0.3);
            com.otectus.runic_gods.vfx.EncounterVfx.send(ctx.boss(),
                    com.otectus.runic_gods.vfx.VfxEvent.TELEGRAPH, com.otectus.runic_gods.vfx.VfxShape.RING,
                    "creation/wall_anchor", center, center, 1.0, 20, false);
        }
        return raiseWall;
    }

    @Override
    public void tickArena(EncounterContext ctx) {
        ServerLevel level = ctx.level();
        if (level == null || ctx.target() == null) return;

        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        long now = level.getGameTime();

        scheduleWall(ctx, memory, now);
        if (ctx.boss().tickCount % 5 != 0) return;
        List<BlockPos> anchors = anchors(level, memory);
        if (anchors.isEmpty()) return;

        pulseAnchors(ctx, level, memory, anchors, now);
        if (ctx.phaseIndex() == 1) {
            linkAnchors(ctx, level, memory, anchors, now);
        }
    }

    /** Queues the next wall once the interval has run out. */
    private static void scheduleWall(EncounterContext ctx, EncounterMemory memory, long now) {
        int interval = ProfileSupport.encounterInt(ctx, "wall_interval_ticks", 240);
        long last = memory.getLong(EncounterMemory.LAST_WALL_TICK);
        if (last == 0L) {
            memory.putLong(EncounterMemory.LAST_WALL_TICK, now);
            return;
        }
        if (now - last >= interval) {
            memory.putLong(EncounterMemory.LAST_WALL_TICK, now);
            memory.putInt(EncounterMemory.PENDING_ACTION, 1);
        }
    }

    /** Every anchor of this fight that is still standing. */
    private static List<BlockPos> anchors(ServerLevel level, EncounterMemory memory) {
        List<BlockPos> standing = new ArrayList<>();
        for (BlockPos pos : memory.tempBlocks()) {
            if (level.hasChunkAt(pos) && level.getBlockState(pos).is(ModBlocks.CONSTRUCT_ANCHOR.get())) {
                standing.add(pos);
            }
        }
        return standing;
    }

    /** Anchors heave anyone standing next to them off the ground. */
    private static void pulseAnchors(EncounterContext ctx, ServerLevel level, EncounterMemory memory,
                                     List<BlockPos> anchors, long now) {
        int interval = Math.max(30, ProfileSupport.encounterInt(ctx, "pulse_interval_ticks", 80));
        long last = memory.getLong(EncounterMemory.LAST_PULSE_TICK);
        if (last == 0) {
            memory.putLong(EncounterMemory.LAST_PULSE_TICK, now);
            return;
        }
        if (now - last >= interval - 20 && memory.getLong("creation_pulse_warned") != last) {
            memory.putLong("creation_pulse_warned", last);
            for (BlockPos anchor : anchors) {
                Vec3 center = Vec3.atCenterOf(anchor);
                com.otectus.runic_gods.vfx.EncounterVfx.send(ctx.boss(),
                        com.otectus.runic_gods.vfx.VfxEvent.TELEGRAPH, com.otectus.runic_gods.vfx.VfxShape.RING,
                        "anchor_pulse", center, center, PULSE_RADIUS, 20, false);
            }
        }
        if (now - last < interval) return;
        memory.putLong(EncounterMemory.LAST_PULSE_TICK, now);

        double lift = ProfileSupport.encounterDouble(ctx, "pulse_lift", 2.5);
        float damage = ProfileSupport.damage(ctx, PULSE_DAMAGE_FRACTION);
        for (BlockPos anchor : anchors) {
            Vec3 center = Vec3.atCenterOf(anchor);
            AABB area = new AABB(center, center).inflate(PULSE_RADIUS);
            for (Player player : level.getEntitiesOfClass(Player.class, area,
                    p -> p.isAlive() && !p.isSpectator() && !p.isCreative()
                            && p.position().distanceToSqr(center) <= PULSE_RADIUS * PULSE_RADIUS)) {
                player.hurt(ctx.boss().damageSources().mobAttack(ctx.boss()), damage);
                Vec3 motion = player.getDeltaMovement();
                player.setDeltaMovement(motion.x, lift, motion.z);
                player.hurtMarked = true;
            }
            ProfileSupport.ring(ctx, center, PULSE_RADIUS, ParticleTypes.END_ROD, 12);
        }
    }

    /** Final phase: the anchors wire themselves together and cut the lanes between them. */
    private static void linkAnchors(EncounterContext ctx, ServerLevel level, EncounterMemory memory,
                                    List<BlockPos> anchors, long now) {
        int interval = ProfileSupport.encounterInt(ctx, "beam_interval_ticks", 10);
        if (now - memory.getLong(EncounterMemory.LAST_BEAM_TICK) < interval) return;
        memory.putLong(EncounterMemory.LAST_BEAM_TICK, now);

        double range = ProfileSupport.encounterDouble(ctx, "beam_link_range", 6.0);
        float damage = ProfileSupport.damage(ctx,
                ProfileSupport.encounterDouble(ctx, "beam_damage_mult", 0.5));

        for (int i = 0; i < anchors.size(); i++) {
            for (int j = i + 1; j < anchors.size(); j++) {
                Vec3 a = Vec3.atCenterOf(anchors.get(i)).add(0.0, 0.5, 0.0);
                Vec3 b = Vec3.atCenterOf(anchors.get(j)).add(0.0, 0.5, 0.0);
                if (a.distanceTo(b) > range) continue;

                com.otectus.runic_gods.vfx.EncounterVfx.send(ctx.boss(),
                        com.otectus.runic_gods.vfx.VfxEvent.HAZARD, com.otectus.runic_gods.vfx.VfxShape.LINE,
                        "anchor_link", a, b, BEAM_WIDTH, Math.max(10, interval + 2), false);
                AABB span = new AABB(a, b).inflate(BEAM_WIDTH + 1.0);
                for (Player player : level.getEntitiesOfClass(Player.class, span,
                        p -> p.isAlive() && !p.isSpectator() && !p.isCreative())) {
                    if (ProfileSupport.distanceToSegment(player.position().add(0.0, 0.9, 0.0), a, b)
                            < BEAM_WIDTH) {
                        player.hurt(ctx.boss().damageSources().mobAttack(ctx.boss()), damage);
                    }
                }
            }
        }
    }

    /**
     * The floor spots a wall would occupy: a line perpendicular to the boss's
     * lane, set at {@link #WALL_LANE_FRACTION} of the way to the target.
     */
    private static List<BlockPos> laneSpots(ServerLevel level, GodBossEntity boss, Vec3 targetPos,
                                            int count) {
        List<BlockPos> spots = new ArrayList<>();
        Vec3 lane = targetPos.subtract(boss.position());
        Vec3 flat = new Vec3(lane.x, 0.0, lane.z);
        if (flat.lengthSqr() < 1.0E-4) return spots;

        Vec3 direction = flat.normalize();
        Vec3 perpendicular = new Vec3(-direction.z, 0.0, direction.x);
        Vec3 center = boss.position().add(direction.scale(flat.length() * WALL_LANE_FRACTION));

        for (int i = 0; i < count; i++) {
            double offset = i - (count - 1) / 2.0;
            Vec3 at = center.add(perpendicular.scale(offset));
            BlockPos spot = ProfileSupport.floorSpot(level, at.x, targetPos.y, at.z);
            if (spot != null) {
                spots.add(spot);
            }
        }
        return spots;
    }

    /** Raises the wall itself: anchors on the floor, only where there was nothing. */
    private static void castRaiseWall(ActionContext ctx) {
        ServerLevel level = ctx.level();
        int count = ctx.god() != null ? ctx.god().boss().getEncounterInt("wall_anchor_count", 3) : 3;
        int ttl = ctx.god() != null ? ctx.god().boss().getEncounterInt("anchor_ttl_ticks", 400) : 400;

        int raised = 0;
        for (BlockPos spot : laneSpots(level, ctx.boss(), ctx.lockedPos(), count)) {
            if (TemporaryBossBlock.place(level, spot, ModBlocks.CONSTRUCT_ANCHOR.get(), ttl, ctx.boss())) {
                raised++;
                ProfileSupport.burst(ctx, Vec3.atCenterOf(spot),
                        ProfileSupport.dust(ctx.domain(), 1.4f), 10);
            }
        }
        if (raised > 0) {
            level.playSound(null, ctx.boss().blockPosition(),
                    SoundEvents.STONE_PLACE, SoundSource.HOSTILE, 1.0F, 0.7F);
        }
    }

    /** This boss's god id, or null when it is unbound. */
    @Nullable
    private static ResourceLocation godId(GodBossEntity boss) {
        String id = boss.getGodId();
        return id.isEmpty() ? null : ResourceLocation.parse(id);
    }

    /** Ground ring at the aimed spot: hurts and shoves every player standing in it. */
    private static void castShockwave(ActionContext ctx) {
        ServerLevel level = ctx.level();
        Vec3 center = ctx.lockedPos();

        BlockParticleOption stone = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState());
        ProfileSupport.ring(ctx, center, SHOCKWAVE_RADIUS, stone, 40);
        ProfileSupport.ring(ctx, center, SHOCKWAVE_RADIUS * 0.5,
                ProfileSupport.dust(ctx.domain(), 1.6f), 20);

        float damage = ProfileSupport.damage(ctx, SHOCKWAVE_DAMAGE_FRACTION);
        AABB area = new AABB(center, center).inflate(SHOCKWAVE_RADIUS);
        for (Player player : level.getEntitiesOfClass(Player.class, area,
                p -> p.isAlive() && !p.isSpectator() && !p.isCreative()
                        && p.position().distanceToSqr(center) <= SHOCKWAVE_RADIUS * SHOCKWAVE_RADIUS)) {
            player.hurt(ctx.boss().damageSources().mobAttack(ctx.boss()), damage);
            Vec3 push = player.position().subtract(center);
            player.knockback(0.9, -push.x, -push.z);
        }

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.5F, 0.8F);
    }

    /** Heaves everyone near the target off the floor. */
    private static void castKnockup(ActionContext ctx) {
        ServerLevel level = ctx.level();
        Vec3 center = ProfileSupport.center(ctx);

        float damage = ProfileSupport.damage(ctx, KNOCKUP_DAMAGE_FRACTION);
        for (LivingEntity victim : ProfileSupport.livingAround(ctx, center, KNOCKUP_RADIUS)) {
            victim.hurt(ctx.boss().damageSources().mobAttack(ctx.boss()), damage);
            Vec3 motion = victim.getDeltaMovement();
            victim.setDeltaMovement(motion.x, KNOCKUP_LIFT, motion.z);
            victim.hurtMarked = true;
            ProfileSupport.burst(ctx, victim.position(),
                    ProfileSupport.dust(ctx.domain(), 1.4f), 14);
        }

        ProfileSupport.ring(ctx, center, KNOCKUP_RADIUS, ParticleTypes.END_ROD, 24);
        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.6F, 1.4F);
    }
}
