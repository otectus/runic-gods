package com.otectus.runic_gods.boss.ability.profile;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.ability.ActionContext;
import com.otectus.runic_gods.boss.ability.BossAbilityProfile;
import com.otectus.runic_gods.boss.ability.BossAction;
import com.otectus.runic_gods.boss.encounter.EncounterContext;
import com.otectus.runic_gods.boss.encounter.EncounterMemory;
import com.otectus.runic_gods.data.GodDefinition;

import com.otectus.runic_gods.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Meridian's domain: judgement rather than force. Its actions take capability
 * away from the players instead of stacking damage on them.
 */
public class OrderProfile implements BossAbilityProfile {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "order");
    public static final ResourceLocation SUPPRESSION_ZONE =
            ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "order/suppression_zone");
    public static final ResourceLocation DECREE_BOLT =
            ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "order/decree_bolt");

    private static final float ZONE_RADIUS = 4.5F;
    private static final int ZONE_DURATION = 160;
    private static final double BOLT_DAMAGE_FRACTION = 0.9;
    private static final int BOLT_WEAKNESS_TICKS = 80;

    /** How long the weakness on a trespasser lasts before the rule refreshes it. */
    private static final int TRESPASS_WEAKNESS_TICKS = 60;
    /** How far along each half-axis the boundary is drawn. */
    private static final double BOUNDARY_LENGTH = 12.0;
    /** Spacing of the glyphs along a boundary axis. */
    private static final double BOUNDARY_STEP = 1.5;

    /** Packed centre of the decreed arena, taken when the fight opens. */
    private static final String ARENA_CENTER = "order_arena_center";
    /** Game time the current decree was handed down. */
    private static final String LAST_DECREE_TICK = "last_decree_tick";
    /** The quadrant currently declared illegal, 0-3. */
    private static final String ILLEGAL_QUADRANT = "illegal_quadrant";
    /** The suppressed category, stored as its ordinal plus one; 0 is none. */
    private static final String SUPPRESSED_CATEGORY = "suppressed_category";
    /** Game time the suppression lapses at. */
    private static final String SUPPRESSION_EXPIRY = "suppression_expiry";

    /** How Meridian files an attack. The suppression only ever answers one of these. */
    public enum Category {
        MELEE("message.runic_gods.meridian.category.melee"),
        PROJECTILE("message.runic_gods.meridian.category.projectile"),
        MAGIC("message.runic_gods.meridian.category.magic"),
        OTHER("message.runic_gods.meridian.category.other");

        private final String nameKey;

        Category(String nameKey) {
            this.nameKey = nameKey;
        }

        public String nameKey() {
            return nameKey;
        }
    }

    private final List<BossAction> actions = List.of(
            new BossAction(SUPPRESSION_ZONE, 20, 0, GodDefinition.SpellEntry.TRACKING_LOCKED_POSITION,
                    false, false, OrderProfile::castSuppressionZone),
            BossAction.of(DECREE_BOLT, 15, 0, OrderProfile::castDecreeBolt)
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

    /** The arena is judged from wherever Meridian stood when the fight opened. */
    @Override
    public void onEngage(EncounterContext ctx) {
        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        memory.putLong(ARENA_CENTER, ctx.boss().blockPosition().asLong());
        memory.putInt(ILLEGAL_QUADRANT, 0);
        memory.putLong(LAST_DECREE_TICK, 0L);
    }

    @Override
    public void tickArena(EncounterContext ctx) {
        ServerLevel level = ctx.level();
        if (level == null) return;

        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        long now = level.getGameTime();

        rotateDecree(ctx, level, memory, now);
        drawBoundary(ctx, level, memory, now);
        if (ctx.boss().tickCount % 5 == 0) judgeTrespassers(ctx, memory, now);
    }

    /**
     * Reads the attack, answers a repeated one. Three attacks of the same kind in
     * a row and Meridian rules against that kind for everyone at once.
     */
    @Override
    public float modifyIncomingDamage(EncounterContext ctx, DamageSource source, float amount) {
        if (!(source.getEntity() instanceof Player attacker)) return amount;

        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        long now = ctx.boss().level().getGameTime();
        Category category = classify(source);

        float reduced = amount;
        if (memory.getInt(SUPPRESSED_CATEGORY) == category.ordinal() + 1
                && memory.getLong(SUPPRESSION_EXPIRY) > now) {
            reduced = (float) (amount
                    * (1.0 - ProfileSupport.encounterDouble(ctx, "suppression_resist", 0.5)));
        }

        return reduced;
    }

    @Override
    public void onDamageTaken(EncounterContext ctx, DamageSource source, float amount) {
        if (amount > 0 && source.getEntity() instanceof Player attacker) {
            recordStreak(ctx, ctx.boss().getEncounterController().memory(), attacker,
                    classify(source), ctx.boss().level().getGameTime());
        }
    }

    /**
     * Files this source. Magic is anything the game itself calls magic - the
     * {@code magic} and {@code indirect_magic} types, which every mod spell and
     * this mod's own bolts deal - plus the types witches shrug off, which is the
     * vanilla tag for "this was a potion or a spell".
     */
    public static Category classify(DamageSource source) {
        if (source.is(DamageTypeTags.IS_PROJECTILE)) return Category.PROJECTILE;
        if (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC)
                || source.is(DamageTypeTags.WITCH_RESISTANT_TO)) {
            return Category.MAGIC;
        }
        if (source.getEntity() instanceof Player && source.getDirectEntity() == source.getEntity()) {
            return Category.MELEE;
        }
        return Category.OTHER;
    }

    /** Forces the decreed quadrant without waiting out an interval. Tests only. */
    public static void setIllegalQuadrantForTests(EncounterContext ctx, int index) {
        EncounterMemory memory = ctx.boss().getEncounterController().memory();
        memory.putInt(ILLEGAL_QUADRANT, Math.floorMod(index, 4));
        memory.putLong(LAST_DECREE_TICK, ctx.boss().level().getGameTime());
    }

    /** Counts one attack towards a player's streak and rules when it is long enough. */
    private static void recordStreak(EncounterContext ctx, EncounterMemory memory, Player attacker,
                                     Category category, long now) {
        String lastKey = "supp_last_" + attacker.getUUID();
        String runKey = "supp_run_" + attacker.getUUID();

        int run = memory.getInt(lastKey) == category.ordinal() + 1 ? memory.getInt(runKey) + 1 : 1;
        memory.putInt(lastKey, category.ordinal() + 1);
        memory.putInt(runKey, run);

        if (run < ProfileSupport.encounterInt(ctx, "suppression_streak", 3)) return;

        memory.putInt(runKey, 0);
        memory.putInt(SUPPRESSED_CATEGORY, category.ordinal() + 1);
        memory.putLong(SUPPRESSION_EXPIRY, now
                + ProfileSupport.encounterInt(ctx, "suppression_duration_ticks", 100));

        Component suppressedMsg = Component.translatable(
                "message.runic_gods.meridian.suppressed",
                Component.translatable(category.nameKey()));
        List<Player> fighters = ProfileSupport.arenaPlayers(ctx);
        if (fighters.isEmpty()) {
            attacker.displayClientMessage(suppressedMsg, true);
        } else {
            for (Player fighter : fighters) {
                fighter.displayClientMessage(suppressedMsg, true);
            }
        }
        if (!ctx.boss().getEncounterController().hasCommittedAction()) ctx.boss().playAction("meridian_decree");
        ctx.boss().playSound(ModSounds.telegraph(godId(ctx)), 1.0F, 0.8F);
    }

    /** Hands down the next decree once the interval has run out. */
    private static void rotateDecree(EncounterContext ctx, ServerLevel level, EncounterMemory memory,
                                     long now) {
        int interval = ProfileSupport.encounterInt(ctx, "quadrant_interval_ticks", 400);
        long last = memory.getLong(LAST_DECREE_TICK);
        if (last == 0L) {
            memory.putLong(LAST_DECREE_TICK, now);
            return;
        }
        if (now - last < interval) return;

        memory.putLong(LAST_DECREE_TICK, now);
        // The cycle is fixed so a party can learn which quarter falls next
        memory.putInt(ILLEGAL_QUADRANT, (memory.getInt(ILLEGAL_QUADRANT) + 1) % 4);

        if (!ctx.boss().getEncounterController().hasCommittedAction()) ctx.boss().playAction("meridian_decree");
        level.playSound(null, ctx.boss().blockPosition(), ModSounds.telegraph(godId(ctx)),
                SoundSource.HOSTILE, 1.0F, 1.0F);
    }

    /** Marks the illegal ground out with glyphs along the axes that bound it. */
    private static void drawBoundary(EncounterContext ctx, ServerLevel level, EncounterMemory memory,
                                     long now) {
        int interval = ProfileSupport.encounterInt(ctx, "quadrant_boundary_particle_interval", 10);
        if (interval <= 0 || now % interval != 0L) return;

        Vec3 center = arenaCenter(ctx, memory);
        double boundaryLength = Math.max(BOUNDARY_LENGTH, Math.min(28.0, ProfileSupport.bossDef(ctx).leashRadius()));
        for (int quadrant : illegalQuadrants(ctx, memory)) {
            int signX = quadrant == 0 || quadrant == 1 ? 1 : -1;
            int signZ = quadrant == 0 || quadrant == 3 ? 1 : -1;
            com.otectus.runic_gods.vfx.EncounterVfx.send(ctx.boss(),
                    com.otectus.runic_gods.vfx.VfxEvent.HAZARD, com.otectus.runic_gods.vfx.VfxShape.LINE,
                    "decree_boundary", center, center.add(signX * boundaryLength, 0, 0), 0.15,
                    Math.max(10, interval + 2), false);
            com.otectus.runic_gods.vfx.EncounterVfx.send(ctx.boss(),
                    com.otectus.runic_gods.vfx.VfxEvent.HAZARD, com.otectus.runic_gods.vfx.VfxShape.LINE,
                    "decree_boundary", center, center.add(0, 0, signZ * boundaryLength), 0.15,
                    Math.max(10, interval + 2), false);
        }
    }

    /** Weakens, then wears down, anyone standing where the decree forbids. */
    private static void judgeTrespassers(EncounterContext ctx, EncounterMemory memory, long now) {
        Vec3 center = arenaCenter(ctx, memory);
        double leash = ProfileSupport.bossDef(ctx).leashRadius();
        List<Integer> illegal = illegalQuadrants(ctx, memory);
        float damage = (float) ProfileSupport.encounterDouble(ctx, "quadrant_damage_per_second", 2.0);
        int grace = ProfileSupport.encounterInt(ctx, "quadrant_grace_ticks", 40);

        for (Player player : ProfileSupport.arenaPlayers(ctx)) {
            String key = "quadrant_ticks_" + player.getUUID();
            Vec3 offset = player.position().subtract(center);
            if (offset.horizontalDistance() > leash || !illegal.contains(quadrantOf(offset))) {
                memory.putInt(key, 0);
                continue;
            }

            int standing = memory.addInt(key, 5);
            if (standing <= grace) continue;

            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, TRESPASS_WEAKNESS_TICKS, 0));
            if (Math.floorDiv(standing - grace, 20) > Math.floorDiv(standing - grace - 5, 20)) {
                player.hurt(ctx.boss().damageSources().magic(), damage);
            }
        }
    }

    /** The quadrants the decree forbids: one, or two neighbours in the final phase. */
    private static List<Integer> illegalQuadrants(EncounterContext ctx, EncounterMemory memory) {
        int first = Math.floorMod(memory.getInt(ILLEGAL_QUADRANT), 4);
        if (ctx.phaseIndex() != 1) return List.of(first);

        int count = Math.max(1, Math.min(4,
                ProfileSupport.encounterInt(ctx, "phase2_quadrant_count", 2)));
        List<Integer> quadrants = new java.util.ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            quadrants.add((first + i) % 4);
        }
        return quadrants;
    }

    /** Quadrant of an offset from the centre: 0 (+x+z), 1 (+x-z), 2 (-x-z), 3 (-x+z). */
    private static int quadrantOf(Vec3 offset) {
        if (offset.x >= 0.0) {
            return offset.z >= 0.0 ? 0 : 1;
        }
        return offset.z >= 0.0 ? 3 : 2;
    }

    /** The decreed centre, falling back to the boss itself before the fight opens. */
    private static Vec3 arenaCenter(EncounterContext ctx, EncounterMemory memory) {
        long packed = memory.getLong(ARENA_CENTER);
        return packed == 0L ? ctx.boss().position() : Vec3.atCenterOf(BlockPos.of(packed));
    }

    /** This boss's god id, or null when it is unbound. */
    private static ResourceLocation godId(EncounterContext ctx) {
        String id = ctx.boss().getGodId();
        return id.isEmpty() ? null : ResourceLocation.parse(id);
    }

    /** Marks off a stretch of ground where nothing anyone does works properly. */
    private static void castSuppressionZone(ActionContext ctx) {
        ServerLevel level = ctx.level();
        Vec3 center = ctx.lockedPos();

        ProfileSupport.spawnZone(ctx, center, ZONE_RADIUS, ZONE_DURATION,
                new MobEffectInstance(MobEffects.WEAKNESS, ZONE_DURATION, 0),
                new MobEffectInstance(MobEffects.DIG_SLOWDOWN, ZONE_DURATION, 0));
        ProfileSupport.ring(ctx, center, ZONE_RADIUS, ProfileSupport.dust(ctx.domain(), 1.6f), 36);

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 0.8F, 1.0F);
    }

    /** A single ruling, delivered: damage plus the strength to answer it. */
    private static void castDecreeBolt(ActionContext ctx) {
        ServerLevel level = ctx.level();
        LivingEntity hit = ProfileSupport.hitScan(ctx, 1.4f);
        if (hit != null) {
            hit.hurt(ctx.boss().damageSources().magic(), ProfileSupport.damage(ctx, BOLT_DAMAGE_FRACTION));
            hit.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, BOLT_WEAKNESS_TICKS, 0));
            ProfileSupport.burst(ctx, hit.position(), ProfileSupport.dust(ctx.domain(), 1.4f), 18);
        }

        level.playSound(null, ctx.boss().blockPosition(),
                SoundEvents.EVOKER_PREPARE_ATTACK, SoundSource.HOSTILE, 0.9F, 1.2F);
    }
}
