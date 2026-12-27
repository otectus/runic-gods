package com.otectus.runic_gods.boss.ability.profile;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.ability.ActionContext;
import com.otectus.runic_gods.boss.ability.BossAbilityProfile;
import com.otectus.runic_gods.boss.ability.BossAction;
import com.otectus.runic_gods.boss.encounter.EncounterContext;
import com.otectus.runic_gods.boss.encounter.EncounterMemory;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.particle.DivineGlyphOptions;
import com.otectus.runic_gods.particle.DivineGlyphs;
import com.otectus.runic_gods.registry.ModSounds;
import com.otectus.runic_gods.util.DomainColors;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Nyxara's domain: raw magic and misdirection. The displacement is the whole
 * point - it moves a player out of position without ever touching their health.
 */
public class ArcanaProfile implements BossAbilityProfile {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "arcana");
    public static final ResourceLocation MAGIC_BOLT = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "arcana/magic_bolt");
    public static final ResourceLocation DISPLACE = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "arcana/displace");
    public static final ResourceLocation BOLT = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "arcana/bolt");
    public static final ResourceLocation ORB = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "arcana/orb");
    public static final ResourceLocation RIFT = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "arcana/rift");

    private static final double BOLT_DAMAGE_FRACTION = 1.0;
    private static final double DISPLACE_DISTANCE = 6.0;

    /**
     * Glyph sprites the three schools announce themselves with: distinct indices
     * into {@link DivineGlyphOptions#GLYPH_ORDER}, so the shape on screen names
     * the cast before it lands.
     */
    private static final int BOLT_GLYPH = 5;
    private static final int ORB_GLYPH = 1;
    private static final int RIFT_GLYPH = 6;

    /** How far behind the target the rift opens. */
    private static final double RIFT_BEHIND_DISTANCE = 2.0;
    /** Reach of the slash the rift arrives with. */
    private static final double RIFT_SLASH_RANGE = 3.0;
    /** Ticks with no sight of the target before an orb gives up. */
    private static final int ORB_BLIND_LIMIT = 20;
    /** Sideways spacing of the three glyphs in a revealed sequence. */
    private static final double REVEAL_SPACING = 0.6;

    /** Which row of the cast table this fight is on. */
    private static final String SEQUENCE_ROW = "arcana_sequence_row";
    /** How far into the current row the fight is. */
    private static final String SEQUENCE_STEP = "arcana_sequence_step";
    /** Game time the current row was revealed. */
    private static final String LAST_SEQUENCE_TICK = "last_arcana_sequence_tick";

    private final List<BossAction> actions = List.of(
            BossAction.of(MAGIC_BOLT, 15, 0, ArcanaProfile::castMagicBolt),
            BossAction.of(DISPLACE, 20, 0, ArcanaProfile::castDisplace)
    );

    /**
     * The three sequence casts. Rule-driven rather than part of the fallback
     * table, so a spell fallback never rolls one out of its sequence.
     */
    private final BossAction bolt = BossAction.of(BOLT, 12, 0, ArcanaProfile::castBolt)
            .withAnimation("nyxara_glyph_bolt");
    private final BossAction orb = BossAction.of(ORB, 15, 0, ArcanaProfile::castOrb)
            .withAnimation("nyxara_glyph_orb");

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
    public void onEngage(EncounterContext ctx) {
        ServerLevel level = ctx.level();
        if (level == null) return;

        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        memory.putInt(SEQUENCE_ROW, 0);
        beginSequence(ctx, level, memory, level.getGameTime());
    }

    @Override
    @Nullable
    public BossAction selectAction(EncounterContext ctx) {
        ServerLevel level = ctx.level();
        if (level == null || ctx.target() == null) return null;

        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        long now = level.getGameTime();
        int interval = ProfileSupport.encounterInt(ctx, "sequence_interval_ticks", 200);

        if (memory.getInt(SEQUENCE_STEP) >= ArcanaSequenceTable.ROW_LENGTH) {
            if (now - memory.getLong(LAST_SEQUENCE_TICK) < interval) return null;
            memory.putInt(SEQUENCE_ROW, memory.getInt(SEQUENCE_ROW) + 1);
            beginSequence(ctx, level, memory, now);
        }

        List<String> row = currentRow(ctx, memory);
        int step = memory.getInt(SEQUENCE_STEP);
        String school = row.get(step);

        // Final phase: an orb behind a bolt leaves with the bolt's telegraph
        if (ctx.phaseIndex() == 1
                && ProfileSupport.bossDef(ctx).getEncounterString("phase2_double_cast", "true")
                        .equals("true")
                && ArcanaSequenceTable.BOLT.equals(school)
                && step + 1 < row.size() && ArcanaSequenceTable.ORB.equals(row.get(step + 1))) {
            memory.putInt(SEQUENCE_STEP, step + 2);
            return new BossAction(BOLT, 18, 16, GodDefinition.SpellEntry.TRACKING_TARGET,
                    false, false, action -> {
                        castBolt(action);
                        castOrb(action);
                    }, "nyxara_glyph_bolt");
        } else {
            memory.putInt(SEQUENCE_STEP, step + 1);
        }

        return actionFor(ctx, level, school);
    }

    @Override
    public void tickArena(EncounterContext ctx) {
        ServerLevel level = ctx.level();
        if (level == null) return;
        tickOrbs(ctx, level, ctx.boss().getEncounterController().memory(), level.getGameTime());
    }

    /** Shows the row about to be cast, one glyph per school, left to right. */
    private static void beginSequence(EncounterContext ctx, ServerLevel level, EncounterMemory memory,
                                      long now) {
        memory.putInt(SEQUENCE_STEP, 0);
        memory.putLong(LAST_SEQUENCE_TICK, now);

        List<String> row = currentRow(ctx, memory);
        Vec3 above = ctx.boss().position().add(0.0, ctx.boss().getBbHeight() + 0.6, 0.0);
        int color = DomainColors.getVfxShadeRGB(domain(ctx));
        for (int i = 0; i < row.size(); i++) {
            Vec3 at = above.add((i - 1) * REVEAL_SPACING, 0.0, 0.0);
            DivineGlyphs.spawn(level, at,
                    new DivineGlyphOptions(glyphOf(row.get(i)), color), 4, 0.1);
        }

        ctx.boss().playAction("nyxara_glyph_bolt");
        level.playSound(null, ctx.boss().blockPosition(), ModSounds.telegraph(godId(ctx)),
                SoundSource.HOSTILE, 1.0F, 1.4F);
    }

    /** The row this fight is on, from the god's own table. */
    private static List<String> currentRow(EncounterContext ctx, EncounterMemory memory) {
        List<List<String>> table = ArcanaSequenceTable.parse(ProfileSupport.bossDef(ctx)
                .getEncounterString("sequence_table", ArcanaSequenceTable.DEFAULT_TABLE));
        return ArcanaSequenceTable.row(table, memory.getInt(SEQUENCE_ROW));
    }

    /** The action a school casts, with the rift's marker drawn as its telegraph opens. */
    private BossAction actionFor(EncounterContext ctx, ServerLevel level, String school) {
        if (ArcanaSequenceTable.ORB.equals(school)) return orb;
        if (ArcanaSequenceTable.RIFT.equals(school)) {
            Vec3 spot = riftSpot(ctx, level, ctx.target());
            if (spot == null) {
                return bolt;
            }
            // The marker is the counterplay: it says where Nyxara will land
            DivineGlyphs.spawn(level, spot.add(0.0, 0.3, 0.0),
                    new DivineGlyphOptions(RIFT_GLYPH,
                            DomainColors.getVfxShadeRGB(domain(ctx))), 6, 0.3);
            int telegraph = ProfileSupport.encounterInt(ctx, "rift_telegraph_ticks", 20);
            com.otectus.runic_gods.vfx.EncounterVfx.send(ctx.boss(),
                    com.otectus.runic_gods.vfx.VfxEvent.TELEGRAPH, com.otectus.runic_gods.vfx.VfxShape.RING,
                    "arcana/rift_landing", spot, spot, RIFT_SLASH_RANGE, telegraph, false);
            return new BossAction(RIFT, telegraph, 0,
                    GodDefinition.SpellEntry.TRACKING_LOCKED_POSITION, false, false,
                    action -> castRift(action, spot), "nyxara_glyph_rift");
        }
        return bolt;
    }

    /** The glyph sprite a school announces itself with. */
    private static int glyphOf(String school) {
        if (ArcanaSequenceTable.ORB.equals(school)) return ORB_GLYPH;
        if (ArcanaSequenceTable.RIFT.equals(school)) return RIFT_GLYPH;
        return BOLT_GLYPH;
    }

    /** The floor spot two blocks behind the target, along its own look vector, verified inside arena and clear. */
    @Nullable
    private static Vec3 riftSpot(EncounterContext ctx, ServerLevel level, @Nullable LivingEntity target) {
        if (target == null) return null;
        Vec3 look = target.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        if (flat.lengthSqr() < 1.0E-4) return null;

        Vec3 behind = target.position().subtract(flat.normalize().scale(RIFT_BEHIND_DISTANCE));
        Vec3 safe = ProfileSupport.findSafeSpot(level, behind.x, target.getY(), behind.z);
        if (safe == null || !ctx.boss().getEncounterController().targeting().inside(safe)
                || !level.hasChunkAt(net.minecraft.core.BlockPos.containing(safe))
                || !level.noCollision(ctx.boss(), ctx.boss().getBoundingBox().move(safe.subtract(ctx.boss().position())))) {
            return null;
        }
        return safe;
    }

    /**
     * Walks every live orb one step towards the target. An orb that loses sight
     * of its mark for a second gives up - breaking the line is the counterplay.
     */
    private static void tickOrbs(EncounterContext ctx, ServerLevel level, EncounterMemory memory,
                                 long now) {
        List<EncounterMemory.TimedMark> orbs = memory.marks(EncounterMemory.ORBS);
        if (orbs.isEmpty()) return;

        orbs.removeIf(orb -> orb.due() <= now);
        LivingEntity target = ctx.target();
        if (target == null) return;

        double speed = ProfileSupport.encounterDouble(ctx, "orb_speed", 0.22);
        double hitRadius = ProfileSupport.encounterDouble(ctx, "orb_hit_radius", 1.2);
        float damage = ProfileSupport.damage(ctx,
                ProfileSupport.encounterDouble(ctx, "orb_damage_mult", 0.8));

        orbs.removeIf(orb -> stepOrb(ctx, level, orb, target, speed, hitRadius, damage));
    }

    /** One orb step. Returns true when the orb is spent and should be dropped. */
    private static boolean stepOrb(EncounterContext ctx, ServerLevel level,
                                   EncounterMemory.TimedMark orb, LivingEntity target,
                                   double speed, double hitRadius, float damage) {
        Vec3 aim = target.getEyePosition();
        Vec3 heading = aim.subtract(orb.pos());
        if (heading.lengthSqr() > 1.0E-6) {
            Vec3 next = orb.pos().add(heading.normalize().scale(Math.min(speed, heading.length())));
            if (!level.hasChunkAt(net.minecraft.core.BlockPos.containing(next))
                    || level.clip(new ClipContext(orb.pos(), next, ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, ctx.boss())).getType() != HitResult.Type.MISS) return true;
            orb.setPos(next);
        }
        if (ctx.boss().tickCount % 5 == 0) {
            com.otectus.runic_gods.vfx.EncounterVfx.send(ctx.boss(),
                    com.otectus.runic_gods.vfx.VfxEvent.HAZARD, com.otectus.runic_gods.vfx.VfxShape.POINT,
                    "orb", orb.pos(), aim, hitRadius, 6, false);
        }

        if (orb.pos().distanceTo(aim) <= hitRadius && level.clip(new ClipContext(orb.pos(), aim,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.boss())).getType() == HitResult.Type.MISS) {
            target.hurt(ctx.boss().damageSources().magic(), damage);
            ProfileSupport.burst(ctx, orb.pos(), ParticleTypes.ENCHANT, 16);
            return true;
        }

        boolean sighted = level.clip(new ClipContext(orb.pos(), aim,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.boss()))
                .getType() == HitResult.Type.MISS;
        orb.setCounter(sighted ? 0 : orb.counter() + 1);
        return orb.counter() >= ORB_BLIND_LIMIT;
    }

    /** This boss's domain, for the glyph colour. */
    private static String domain(EncounterContext ctx) {
        return ctx.boss().getGodDefinition() != null
                ? ctx.boss().getGodDefinition().divineDomain() : "";
    }

    /** This boss's god id, or null when it is unbound. */
    @Nullable
    private static ResourceLocation godId(EncounterContext ctx) {
        String id = ctx.boss().getGodId();
        return id.isEmpty() ? null : ResourceLocation.parse(id);
    }

    /** The bolt school: a straight arcane line, glyph and chime and all. */
    private static void castBolt(ActionContext ctx) {
        ServerLevel level = ctx.level();
        double fraction = ctx.god() != null
                ? ctx.god().boss().getEncounterDouble("bolt_damage_mult", 1.0) : 1.0;

        LivingEntity hit = ProfileSupport.hitScan(ctx, 1.4f);
        if (hit != null) {
            hit.hurt(ctx.boss().damageSources().magic(), ProfileSupport.damage(ctx, fraction));
            ProfileSupport.burst(ctx, hit.position(), ParticleTypes.ENCHANT, 20);
        }

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.HOSTILE, 0.9F, 1.5F);
    }

    /** The orb school: a slow chaser that only a broken line of sight stops. */
    private static void castOrb(ActionContext ctx) {
        ServerLevel level = ctx.level();
        if (ctx.boss().getEncounterController().memory().marks(EncounterMemory.ORBS).size() >= 8) return;
        int lifetime = ctx.god() != null
                ? ctx.god().boss().getEncounterInt("orb_lifetime_ticks", 120) : 120;

        ctx.boss().getEncounterController().memory().marks(EncounterMemory.ORBS)
                .add(new EncounterMemory.TimedMark(ctx.boss().getEyePosition(),
                        level.getGameTime() + lifetime));

        ProfileSupport.burst(ctx, ctx.boss().getEyePosition(), ParticleTypes.ENCHANT, 20);
        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 0.9F, 1.1F);
    }

    /** The rift school: Nyxara steps out behind its mark and cuts on arrival. */
    private static void castRift(ActionContext ctx, @Nullable Vec3 spot) {
        LivingEntity target = ctx.target();
        if (target == null) return;

        ServerLevel level = ctx.level();
        if (spot == null || !ctx.boss().getEncounterController().targeting().inside(spot)
                || !level.hasChunkAt(net.minecraft.core.BlockPos.containing(spot))
                || !level.noCollision(ctx.boss(), ctx.boss().getBoundingBox().move(spot.subtract(ctx.boss().position())))) return;

        ProfileSupport.burst(ctx, ctx.boss().position(), ParticleTypes.PORTAL, 20);
        ctx.boss().teleportTo(spot.x, spot.y, spot.z);
        ctx.boss().lookAt(EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
        ProfileSupport.burst(ctx, spot, ParticleTypes.PORTAL, 20);

        if (ctx.boss().position().distanceTo(target.position()) <= RIFT_SLASH_RANGE
                && ctx.boss().getSensing().hasLineOfSight(target)) {
            double fraction = ctx.god() != null
                    ? ctx.god().boss().getEncounterDouble("rift_slash_mult", 0.9) : 0.9;
            target.hurt(ctx.boss().damageSources().mobAttack(ctx.boss()),
                    ProfileSupport.damage(ctx, fraction));
        }

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 1.2F);
    }

    /** Plain arcane damage, dressed in enchanting glyphs. */
    private static void castMagicBolt(ActionContext ctx) {
        ServerLevel level = ctx.level();
        LivingEntity hit = ProfileSupport.hitScan(ctx, 1.4f);
        if (hit != null) {
            hit.hurt(ctx.boss().damageSources().magic(), ProfileSupport.damage(ctx, BOLT_DAMAGE_FRACTION));
            ProfileSupport.burst(ctx, hit.position(), ParticleTypes.ENCHANT, 20);
        }

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.HOSTILE, 0.9F, 1.3F);
    }

    /** Throws the target six blocks sideways, strictly inside the arena and into a clear standing spot. */
    private static void castDisplace(ActionContext ctx) {
        LivingEntity target = ctx.target();
        if (target == null) return;

        ServerLevel level = ctx.level();
        RandomSource random = level.getRandom();
        var targeting = ctx.boss().getEncounterController().targeting();
        Vec3 destination = null;
        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double x = target.getX() + Math.cos(angle) * DISPLACE_DISTANCE;
            double z = target.getZ() + Math.sin(angle) * DISPLACE_DISTANCE;
            Vec3 candidate = ProfileSupport.findSafeSpot(level, x, target.getY(), z);
            if (candidate != null && targeting.inside(candidate)
                    && level.hasChunkAt(net.minecraft.core.BlockPos.containing(candidate))
                    && level.noCollision(target, target.getBoundingBox().move(candidate.subtract(target.position())))) {
                destination = candidate;
                break;
            }
        }
        if (destination == null) return;

        ProfileSupport.burst(ctx, target.position(), ParticleTypes.PORTAL, 24);
        target.teleportTo(destination.x, destination.y, destination.z);
        ProfileSupport.burst(ctx, destination, ParticleTypes.PORTAL, 24);

        level.playSound(null, target.blockPosition(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 1.0F);
    }
}
