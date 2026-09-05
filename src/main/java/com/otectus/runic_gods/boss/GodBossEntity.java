package com.otectus.runic_gods.boss;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.advancement.ModCriteria;
import com.otectus.runic_gods.boss.ai.*;
import com.otectus.runic_gods.boss.ai.CombatStyle;
import com.otectus.runic_gods.boss.archetype.BossArchetypeRegistry;
import com.otectus.runic_gods.boss.encounter.BossEncounterController;
import com.otectus.runic_gods.boss.encounter.EncounterState;
import com.otectus.runic_gods.compat.IronsSpellsCompat;
import com.otectus.runic_gods.compat.ModCompatHandler;
import com.otectus.runic_gods.compat.ModIntegrationLayer;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.item.DeitySigilItem;
import com.otectus.runic_gods.util.DomainColors;
import com.otectus.runic_gods.worldstate.BossProgress;
import com.otectus.runic_gods.worldstate.GodWorldState;
import net.minecraft.core.particles.ParticleTypes;
import com.otectus.runic_gods.network.BossVisualEffectPacket;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.*;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class GodBossEntity extends Monster implements GeoEntity {

    /** Y offset from structure center to the safe standing position above the altar. */
    public static final double ALTAR_STANDING_Y_OFFSET = 3.0;

    private static final EntityDataAccessor<String> DATA_GOD_ID =
            SynchedEntityData.defineId(GodBossEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> DATA_EMERGING =
            SynchedEntityData.defineId(GodBossEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_CASTING =
            SynchedEntityData.defineId(GodBossEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_ENRAGED =
            SynchedEntityData.defineId(GodBossEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_SHIELDING =
            SynchedEntityData.defineId(GodBossEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_LEAPING =
            SynchedEntityData.defineId(GodBossEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> DATA_PHASE =
            SynchedEntityData.defineId(GodBossEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_COMBO_STEP =
            SynchedEntityData.defineId(GodBossEntity.class, EntityDataSerializers.BYTE);

    /**
     * Per-god action clips on the shared rig. Registered as triggerable animations on the
     * "action" controller so the server can fire them with {@link #playAction(String)}.
     */
    private static final List<String> ACTION_CLIPS = List.of(
            "enrage_transition",
            "aurex_raise_construct",
            "chronyx_echo_cast",
            "khelr_war_shout",
            "khelr_finisher",
            "meridian_decree",
            "mortyss_mark_cast",
            "nyxara_glyph_bolt",
            "nyxara_glyph_orb",
            "nyxara_glyph_rift",
            "umbriel_sequence_reveal",
            "viren_plant_bloom");

    /** Gods that ship a looping {@code idle_<path>} clip; everyone else uses the shared idle. */
    private static final Set<String> IDLE_VARIANTS = Set.of("chronyx", "khelr", "nyxara", "viren");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    @Nullable
    private ServerBossEvent bossEvent;
    private BossPhase currentPhase = BossPhase.IDLE;
    private int spellCooldown = 0;
    private boolean statsApplied = false;
    private boolean needsInitialHealth = true;
    private boolean pendingLoadReconcile = false;
    private float savedHealthPercent = -1f;
    private boolean enrageAnnounced = false;
    private boolean enrageAnimPlayed = false;
    private boolean idleVariantPlaying = false;
    private String lastAction = "";

    // Combo animation state
    private CombatStyle combatStyle = CombatStyle.SWORD;
    private int comboStep = 0;
    private int comboResetTimer = 0;
    private static final int DEFAULT_COMBO_RESET_TICKS = 40;

    // Cross-goal references for reactive behavior
    @Nullable private BossRepositionGoal repositionGoal;
    @Nullable private BossStrafeGoal strafeGoal;
    @Nullable private BossMeleeGoal meleeGoal;
    @Nullable private BossShieldGoal shieldGoal;
    private boolean combatGoalsInitialized = false;

    /** The encounter state machine that gates every goal below it. */
    private final BossEncounterController encounterController = new BossEncounterController(this);
    /** Set while either arena-return goal is walking the boss home. */
    private boolean returningToArena = false;

    // Movement smoothing state
    private int moveTicks = 0;
    private boolean wasMoving = false;
    private static final int ACCEL_TICKS = 5;
    private static final UUID ENRAGE_SPEED_UUID = UUID.fromString("c5e3a7b2-1d4f-4e8a-9b6c-3f2d1e0a5b7c");
    private static final UUID ENRAGE_DAMAGE_UUID = UUID.fromString("d6f4b8c3-2e5a-4f9b-8c7d-4a3e2f1b6c8d");

    /** Version of the persisted stat block; bumped when save keys change meaning. */
    private static final int STATS_SCHEMA_VERSION = 1;

    public GodBossEntity(EntityType<? extends GodBossEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.xpReward = 500;
    }

    // --- Entity Data ---

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_GOD_ID, "");
        this.entityData.define(DATA_EMERGING, false);
        this.entityData.define(DATA_CASTING, false);
        this.entityData.define(DATA_ENRAGED, false);
        this.entityData.define(DATA_SHIELDING, false);
        this.entityData.define(DATA_LEAPING, false);
        this.entityData.define(DATA_PHASE, (byte) 0);
        this.entityData.define(DATA_COMBO_STEP, (byte) -1);
    }

    public String getGodId() {
        return this.entityData.get(DATA_GOD_ID);
    }

    public void setGodId(String godId) {
        this.entityData.set(DATA_GOD_ID, godId);
    }

    public boolean isEmerging() {
        return this.entityData.get(DATA_EMERGING);
    }

    public void setEmerging(boolean emerging) {
        this.entityData.set(DATA_EMERGING, emerging);
    }

    public boolean isCasting() {
        return this.entityData.get(DATA_CASTING);
    }

    public void setCasting(boolean casting) {
        this.entityData.set(DATA_CASTING, casting);
    }

    public boolean isShielding() {
        return this.entityData.get(DATA_SHIELDING);
    }

    public void setShielding(boolean shielding) {
        this.entityData.set(DATA_SHIELDING, shielding);
    }

    public boolean isLeaping() {
        return this.entityData.get(DATA_LEAPING);
    }

    public void setLeaping(boolean leaping) {
        this.entityData.set(DATA_LEAPING, leaping);
    }

    // --- Combo Animation State ---

    public CombatStyle getCombatStyle() {
        return combatStyle;
    }

    public void setCombatStyle(CombatStyle style) {
        this.combatStyle = style;
    }

    public byte getComboStep() {
        if (this.level().isClientSide()) {
            return this.entityData.get(DATA_COMBO_STEP);
        }
        return (byte) comboStep;
    }

    /**
     * Advances to the next combo step and syncs to clients.
     * Returns the step that was just started (use for timing lookups).
     */
    public int advanceCombo() {
        int step = comboStep;
        this.entityData.set(DATA_COMBO_STEP, (byte) step);
        comboStep = (comboStep + 1) % combatStyle.getComboLength();
        GodDefinition god = getGodDefinition();
        int resetTicks = god != null ? god.boss().comboResetTicks() : DEFAULT_COMBO_RESET_TICKS;
        comboResetTimer = resetTicks;
        return step;
    }

    public void resetCombo() {
        comboStep = 0;
        this.entityData.set(DATA_COMBO_STEP, (byte) -1);
        comboResetTimer = 0;
    }

    /**
     * Clears the combo animation display without resetting the step counter.
     * Used between combo hits so the next attack continues the chain.
     */
    public void clearComboAnimation() {
        this.entityData.set(DATA_COMBO_STEP, (byte) -1);
    }

    @Nullable
    public GodDefinition getGodDefinition() {
        String id = getGodId();
        if (id.isEmpty()) return null;
        return RunicGodsDataManager.getGods().get(new ResourceLocation(id));
    }

    /**
     * Returns rendering-relevant god data, usable on both client and server.
     * On singleplayer/server: derives from the full GodDefinition.
     * On dedicated server client: falls back to the synced ClientGodDataCache.
     */
    @Nullable
    public com.otectus.runic_gods.data.GodRenderData getGodRenderData() {
        String id = getGodId();
        if (id.isEmpty()) return null;
        ResourceLocation rl = new ResourceLocation(id);

        // Try full definition first (works in singleplayer and on server)
        GodDefinition god = RunicGodsDataManager.getGods().get(rl);
        if (god != null) {
            return com.otectus.runic_gods.data.GodRenderData.from(god);
        }

        // Fall back to the synced client cache; only a client ever has one, and the
        // reference must stay behind DistExecutor so common code never loads the class.
        if (!this.level().isClientSide()) return null;
        return net.minecraftforge.fml.DistExecutor.unsafeCallWhenOn(
                net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> com.otectus.runic_gods.client.ClientGodDataCache.get(rl));
    }

    /**
     * Returns a gendered title + display name as a translatable component, e.g. "Goddess Nyxara".
     * Falls back to "Divine Boss" if no god definition is available.
     */
    public Component getTitledName() {
        GodDefinition god = getGodDefinition();
        if (god == null) return Component.literal("Divine Boss");
        String genderKey = switch (god.gender().toLowerCase()) {
            case "female" -> "female";
            case "male" -> "male";
            default -> "other";
        };
        return Component.translatable("entity.runic_gods.god_boss.title." + genderKey,
                Component.literal(god.displayName()));
    }

    @Override
    public Component getName() {
        GodDefinition god = getGodDefinition();
        if (god != null) {
            return getTitledName();
        }
        return super.getName();
    }

    // --- Goal Accessors ---

    @Nullable
    public BossRepositionGoal getRepositionGoal() {
        return repositionGoal;
    }

    @Nullable
    public BossStrafeGoal getStrafeGoal() {
        return strafeGoal;
    }

    /** Combat archetypes install their goals through this selector. */
    public GoalSelector combatGoalSelector() {
        return this.goalSelector;
    }

    public void setRepositionGoal(BossRepositionGoal goal) {
        this.repositionGoal = goal;
    }

    public void setStrafeGoal(BossStrafeGoal goal) {
        this.strafeGoal = goal;
    }

    public void setMeleeGoal(BossMeleeGoal goal) {
        this.meleeGoal = goal;
    }

    public void setShieldGoal(BossShieldGoal goal) {
        this.shieldGoal = goal;
    }

    /** The encounter brain. Never null, and safe to query on either side. */
    public BossEncounterController getEncounterController() {
        return encounterController;
    }

    /** True while an arena-return goal has the boss walking back inside its leash. */
    public boolean isReturningToArena() {
        return returningToArena;
    }

    public void setReturningToArena(boolean returning) {
        this.returningToArena = returning;
    }

    /** Whether the shield goal would raise a barrier if the controller opened a window. */
    public boolean wantsDefensive() {
        return shieldGoal != null && shieldGoal.isReady();
    }

    // --- Attributes ---

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 300.0)
                .add(Attributes.ARMOR, 8.0)
                .add(Attributes.ATTACK_DAMAGE, 10.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.5)
                .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    /**
     * Binds this boss to a god and applies its stats at full health.
     * The only entry point for a first-time spawn.
     */
    public void initializeForGod(String godId) {
        setGodId(godId);
        applyGodStats(true);
        this.statsApplied = true;
        this.needsInitialHealth = false;
    }

    /**
     * Applies the bound god's stats to this entity's attributes.
     *
     * @param initializeHealth {@code true} for a first spawn (start at full health);
     *                         {@code false} to preserve the current health percentage
     *                         across the attribute rebuild (world reload)
     */
    public void applyGodStats(boolean initializeHealth) {
        GodDefinition god = getGodDefinition();
        if (god == null) {
            RunicGodsMod.LOGGER.debug("applyGodStats: no god definition for '{}'", getGodId());
            return;
        }
        GodDefinition.BossDefinition bossDef = god.boss();
        double difficultyMul = RunicGodsConfig.COMMON.bossDifficultyMultiplier.get();

        // Capture the health fraction before any attribute is touched
        float preservedPercent = -1f;
        if (!initializeHealth) {
            float oldMax = this.getMaxHealth();
            if (oldMax > 0.0F) {
                preservedPercent = this.getHealth() / oldMax;
            }
        }

        var healthAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (healthAttr != null) {
            healthAttr.setBaseValue(bossDef.maxHealth() * difficultyMul);
        }
        var armorAttr = this.getAttribute(Attributes.ARMOR);
        if (armorAttr != null) armorAttr.setBaseValue(bossDef.armor());

        var attackAttr = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attackAttr != null) attackAttr.setBaseValue(bossDef.attackDamage() * difficultyMul);

        var speedAttr = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speedAttr != null) speedAttr.setBaseValue(bossDef.movementSpeed());

        var kbAttr = this.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) kbAttr.setBaseValue(bossDef.knockbackResistance());

        // Equip weapon
        ItemStack weapon = ModIntegrationLayer.getWeaponForGod(bossDef);
        this.setItemSlot(EquipmentSlot.MAINHAND, weapon);
        // Prevent weapon from dropping on death (boss drops are handled separately)
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);

        // Set combat style from weapon type, with optional per-god override
        this.combatStyle = CombatStyle.fromWeaponId(bossDef.weaponId().toString());
        String styleOverride = bossDef.combatStyleOverride();
        if (!styleOverride.isEmpty()) {
            try {
                this.combatStyle = CombatStyle.valueOf(styleOverride.toUpperCase());
            } catch (IllegalArgumentException e) {
                RunicGodsMod.LOGGER.warn("Invalid combat_style_override '{}' for god '{}'",
                        styleOverride, god.displayName());
            }
        }

        RunicGodsMod.LOGGER.debug("Applied stats for god '{}': HP={}, ATK={}, weapon={}",
                god.displayName(), bossDef.maxHealth(), bossDef.attackDamage(),
                weapon.getItem().getDescriptionId());

        // Late-register the combat goals the god's archetype asks for
        if (!combatGoalsInitialized) {
            BossArchetypeRegistry.get(bossDef.combatArchetype())
                    .registerCombatGoals(this, this.goalSelector);
            combatGoalsInitialized = true;
        }

        if (initializeHealth) {
            this.setHealth(this.getMaxHealth());
        } else {
            // Rebuild transient buffs first so the max health is final before restoring
            if (currentPhase == BossPhase.ENRAGED) {
                applyEnrageStats();
            }
            if (preservedPercent >= 0.0F) {
                this.setHealth(preservedPercent * this.getMaxHealth());
            }
        }

        this.statsApplied = true;
    }

    // --- AI Goals ---

    @Override
    protected void registerGoals() {
        // Priority 0: Don't drown
        this.goalSelector.addGoal(0, new FloatGoal(this));
        // Priority 1: Stay within arena bounds (hard leash, teleports if too far)
        this.goalSelector.addGoal(1, new ArenaLeashGoal(this));
        // Priorities 2-7 belong to the god's combat archetype, installed by
        // applyGodStats once the boss knows which god it is.
        // Priority 8: Idle wander within arena
        this.goalSelector.addGoal(8, new BossIdleWanderGoal(this));
        // Priority 9: Soft return to arena center
        this.goalSelector.addGoal(9, new ReturnToArenaGoal(this));
        // Priority 10-11: Ambient
        this.goalSelector.addGoal(10, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(11, new RandomLookAroundGoal(this));

        // Target selectors
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // --- Boss Bar ---

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (!isEmerging()) {
            ensureBossEvent();
            if (bossEvent != null) {
                bossEvent.addPlayer(player);
            }
        }
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        if (bossEvent != null) {
            bossEvent.removePlayer(player);
        }
    }

    private void ensureBossEvent() {
        if (bossEvent != null) return;
        GodDefinition god = getGodDefinition();
        Component name = getTitledName();

        BossEvent.BossBarColor color = BossEvent.BossBarColor.PURPLE;
        BossEvent.BossBarOverlay overlay = BossEvent.BossBarOverlay.PROGRESS;

        if (god != null) {
            color = parseBossBarColor(god.boss().bossBarColor());
            overlay = parseBossBarOverlay(god.boss().bossBarOverlay());
        }

        bossEvent = new ServerBossEvent(name, color, overlay);
        bossEvent.setVisible(true);
    }

    private static BossEvent.BossBarColor parseBossBarColor(String name) {
        try {
            return BossEvent.BossBarColor.byName(name);
        } catch (Exception e) {
            return BossEvent.BossBarColor.PURPLE;
        }
    }

    private static BossEvent.BossBarOverlay parseBossBarOverlay(String name) {
        return switch (name) {
            case "notched_6" -> BossEvent.BossBarOverlay.NOTCHED_6;
            case "notched_10" -> BossEvent.BossBarOverlay.NOTCHED_10;
            case "notched_12" -> BossEvent.BossBarOverlay.NOTCHED_12;
            case "notched_20" -> BossEvent.BossBarOverlay.NOTCHED_20;
            default -> BossEvent.BossBarOverlay.PROGRESS;
        };
    }

    // --- Tick ---

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();

        if (!statsApplied && !getGodId().isEmpty()) {
            applyGodStats(false);
            if (pendingLoadReconcile) {
                reconcilePhaseAfterLoad();
            }
        }

        encounterController.tick();

        // Safety: if boss was emerging when saved but animation handler lost it, finalize.
        // The tickCount > 5 guard prevents this from firing during the first few ticks,
        // giving BossSpawnAnimationHandler time to register the sequence.
        if (isEmerging() && this.tickCount > 5 && !BossSpawnAnimationHandler.hasActiveSequence(this)) {
            setEmerging(false);
            setNoAi(false);
            setInvulnerable(false);
            removeEffect(MobEffects.INVISIBILITY);
        }

        // Show boss bar once emergence completes
        if (!isEmerging() && bossEvent == null && !getGodId().isEmpty()) {
            ensureBossEvent();
            if (bossEvent != null && this.level() instanceof ServerLevel serverLevel) {
                for (ServerPlayer player : serverLevel.players()) {
                    if (player.distanceToSqr(this) < 4096) { // 64 blocks (tracking range)
                        bossEvent.addPlayer(player);
                    }
                }
            }
        }

        if (bossEvent != null) {
            bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
        }

        if (spellCooldown > 0) spellCooldown--;

        // Combo reset: if no attack within the window, restart from step 0
        if (comboResetTimer > 0) {
            comboResetTimer--;
        } else if (comboStep != 0) {
            resetCombo();
        }

        updatePhase();

        // Movement smoothing
        applySpeedSmoothing();

        // Death sequence: escalating domain particles
        if (this.isDeadOrDying() && this.level() instanceof ServerLevel serverLevel) {
            GodDefinition god = getGodDefinition();
            String domain = god != null ? god.divineDomain() : "";
            if (this.deathTime % 3 == 0) {
                int count = 2 + (this.deathTime * 2);
                double spread = 0.5 + this.deathTime * 0.1;
                serverLevel.sendParticles(DomainColors.getDomainParticle(domain),
                        this.getX(), this.getY() + 1.0, this.getZ(),
                        count, spread, 0.8, spread, 0.05);
            }
            // Final burst at deathTime == 19 (just before removal at 20)
            if (this.deathTime == 19) {
                serverLevel.sendParticles(DomainColors.getDomainParticle(domain),
                        this.getX(), this.getY() + 1.0, this.getZ(),
                        60, 2.0, 1.5, 2.0, 0.1);
                serverLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER,
                        this.getX(), this.getY() + 1.0, this.getZ(),
                        3, 0, 0, 0, 0);
                this.playSound(SoundEvents.ENDER_DRAGON_DEATH, 1.5F, 1.4F);
            }
        }

        // School-themed ambient particles during combat phases
        if (currentPhase.isInCombat() && this.level() instanceof ServerLevel serverLevel) {
            GodDefinition god = getGodDefinition();
            String domain = god != null ? god.divineDomain() : "";
            if (currentPhase == BossPhase.ENRAGED) {
                // Enraged: every 5 ticks, 3-5 particles at higher intensity
                if (this.tickCount % 5 == 0) {
                    serverLevel.sendParticles(DomainColors.getDomainParticle(domain),
                            this.getX(), this.getY() + 1.0, this.getZ(),
                            3 + this.random.nextInt(3), 0.4, 0.5, 0.4, 0.03);
                }
            } else {
                // Combat: every 15 ticks, 1-2 particles
                if (this.tickCount % 15 == 0) {
                    serverLevel.sendParticles(DomainColors.getDomainParticle(domain),
                            this.getX(), this.getY() + 1.0, this.getZ(),
                            1 + this.random.nextInt(2), 0.3, 0.4, 0.3, 0.01);
                }
            }
        }
    }

    private void applySpeedSmoothing() {
        Vec3 delta = this.getDeltaMovement();
        double horizSpeed = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        boolean movingNow = horizSpeed > 0.01;

        if (movingNow && !wasMoving) {
            moveTicks = 0;
        }
        if (movingNow) {
            moveTicks++;
        } else {
            moveTicks = 0;
        }
        wasMoving = movingNow;

        // Quadratic ease-in: smoothly ramp from 50% to 100% speed over ACCEL_TICKS
        if (movingNow && moveTicks < ACCEL_TICKS) {
            double fraction = (double) moveTicks / ACCEL_TICKS;
            double smoothFraction = fraction * fraction;
            double scale = 0.5 + 0.5 * smoothFraction;
            this.setDeltaMovement(delta.x * scale, delta.y, delta.z * scale);
        }
    }

    /**
     * Thin adapter: the controller owns the fight, and the legacy phase enum plus
     * its synced flags are only a view onto that state for the goals and the client.
     */
    private void updatePhase() {
        BossPhase phase;
        if (encounterController.phaseIndex() == 1) {
            phase = BossPhase.ENRAGED;
        } else if (encounterController.state().isCombat()) {
            phase = BossPhase.COMBAT;
        } else {
            phase = BossPhase.IDLE;
        }
        if (phase == currentPhase) return;

        currentPhase = phase;
        this.entityData.set(DATA_PHASE, (byte) phase.ordinal());
        this.entityData.set(DATA_ENRAGED, phase == BossPhase.ENRAGED);
        if (phase == BossPhase.IDLE) {
            enrageAnimPlayed = false;
        }
    }

    /** Attribute and sync half of the final phase, run once when the marker state passes. */
    public void onFinalPhaseEntered() {
        applyEnrageStats();
        this.entityData.set(DATA_ENRAGED, true);
        this.entityData.set(DATA_PHASE, (byte) BossPhase.ENRAGED.ordinal());
    }

    /** Announcement, particles, sound and screen flash for the final-phase transition. */
    public void playPhaseTransitionPresentation() {
        playEnragePresentation(getGodDefinition());
    }

    /**
     * Chat announcement, particles, sound and screen-flash packets for a live
     * enrage transition. Never called when re-entering the phase on load.
     */
    private void playEnragePresentation(@Nullable GodDefinition god) {
        if (enrageAnnounced) return;
        enrageAnnounced = true;
        Component name = getTitledName();
        Component enrageMsg = Component.translatable("runic_gods.boss.enraged", name)
                .withStyle(style -> style.withColor(0xFF4444).withBold(true));

        for (Player player : this.level().players()) {
            if (player.distanceToSqr(this) < 2500) { // 50 blocks
                player.sendSystemMessage(enrageMsg);
            }
        }

        // Dramatic effects
        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER,
                    this.getX(), this.getY() + 1.0, this.getZ(),
                    1, 0, 0, 0, 0);
            this.playSound(ModSounds.phase(godResource()), 1.0F, 1.2F);

            // Screen effects for nearby players (domain-colored flash)
            String enrageSchool = god != null ? god.divineDomain() : "";
            BossVisualEffectPacket packet = new BossVisualEffectPacket(
                    BossVisualEffectPacket.EffectType.ENRAGE_FLASH,
                    this.getX(), this.getY(), this.getZ(), enrageSchool);
            for (ServerPlayer sp : serverLevel.players()) {
                if (sp.distanceToSqr(this) < 2500) {
                    ModNetwork.sendToPlayer(sp, packet);
                }
            }
        }
    }

    /**
     * Restores the phase after a world reload: attributes and synced flags only,
     * with no announcement, particles, sound or packets.
     */
    private void reconcilePhaseAfterLoad() {
        GodDefinition god = getGodDefinition();
        double enrageThreshold = god != null ? god.boss().enrageHealthPercent() : 0.25;
        float pct = savedHealthPercent >= 0.0F
                ? savedHealthPercent
                : (this.getMaxHealth() > 0.0F ? this.getHealth() / this.getMaxHealth() : 1.0F);

        if (currentPhase == BossPhase.ENRAGED || encounterController.phaseIndex() == 1
                || pct <= enrageThreshold) {
            currentPhase = BossPhase.ENRAGED;
            this.entityData.set(DATA_PHASE, (byte) BossPhase.ENRAGED.ordinal());
            this.entityData.set(DATA_ENRAGED, true);
            enrageAnnounced = true; // the enrage already happened before the save
            applyEnrageStats();
        } else {
            this.entityData.set(DATA_PHASE, (byte) currentPhase.ordinal());
            this.entityData.set(DATA_ENRAGED, false);
        }

        // Party scaling is transient, so rebuild it from the saved head count
        if (encounterController.scaledPlayerCount() > 1) {
            encounterController.applyScaling(encounterController.scaledPlayerCount());
        }

        if (savedHealthPercent >= 0.0F) {
            this.setHealth(savedHealthPercent * this.getMaxHealth());
        }
        savedHealthPercent = -1f;
        pendingLoadReconcile = false;
    }

    /** Idempotent attribute half of the enrage transition. */
    private void applyEnrageStats() {
        GodDefinition god = getGodDefinition();
        if (god == null) return;

        // A multiplier of exactly 1.0 means "no second pressure axis"; only legacy
        // datapacks that still raise damage or speed get a modifier at all.
        double speedMul = god.boss().enrageSpeedMultiplier() - 1.0; // Convert multiplier to bonus fraction
        var speedAttr = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speedMul != 0.0 && speedAttr != null && speedAttr.getModifier(ENRAGE_SPEED_UUID) == null) {
            speedAttr.addTransientModifier(new AttributeModifier(
                    ENRAGE_SPEED_UUID, "Enrage speed boost", speedMul,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }

        double dmgMul = god.boss().enrageDamageMultiplier() - 1.0;
        var atkAttr = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmgMul != 0.0 && atkAttr != null && atkAttr.getModifier(ENRAGE_DAMAGE_UUID) == null) {
            atkAttr.addTransientModifier(new AttributeModifier(
                    ENRAGE_DAMAGE_UUID, "Enrage damage boost", dmgMul,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    public static UUID enrageDamageModifierId() {
        return ENRAGE_DAMAGE_UUID;
    }

    public static UUID enrageSpeedModifierId() {
        return ENRAGE_SPEED_UUID;
    }

    // --- Damage & Death ---

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // Reduce damage from non-player sources (prevent cheese with lava, cacti etc.)
        if (source.getEntity() != null && !(source.getEntity() instanceof Player)) {
            amount *= 0.25f;
        }
        // Immune to falling (for leap attack)
        if (source.equals(this.damageSources().fall())) {
            return false;
        }
        // The domain profile gets the last word on what a hit is worth
        amount = encounterController.modifyIncomingDamage(source, amount);

        boolean result = super.hurt(source, amount);

        // Reactive dodge: 40% chance to trigger strafe dodge when hit by a player
        if (result && strafeGoal != null && source.getEntity() instanceof Player) {
            if (ThreadLocalRandom.current().nextFloat() < 0.4f) {
                strafeGoal.requestDodge();
            }
        }

        return result;
    }

    /** The boss plants its feet for the whole final-phase transition. */
    @Override
    public void knockback(double strength, double x, double z) {
        if (encounterController.state() == EncounterState.PHASE_TRANSITION) return;
        super.knockback(strength, x, z);
    }

    @Override
    public void heal(float amount) {
        super.heal(amount);
        if (!this.level().isClientSide() && encounterController.telemetry() != null) {
            encounterController.telemetry().recordBossHealing(amount);
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!this.level().isClientSide()) {
            encounterController.notifyDefeated();
        }
        if (!this.level().isClientSide()) {
            if (bossEvent != null) {
                bossEvent.removeAllPlayers();
                bossEvent = null;
            }

            if (this.getServer() != null && !getGodId().isEmpty()) {
                GodWorldState state = GodWorldState.get(this.getServer());
                GodDefinition god = getGodDefinition();
                int respawnDelay = god != null ? god.boss().respawnDelayTicks() : 72000;
                state.markBossKilled(getGodId(), this.level().getGameTime(), respawnDelay);

                // Announce death
                Component name = getTitledName();
                Component deathMsg = Component.translatable("runic_gods.boss.defeated", name)
                        .withStyle(style -> style.withColor(0xFFD700).withBold(true));
                for (Player player : this.level().players()) {
                    if (player.distanceToSqr(this) < 10000) { // 100 blocks
                        player.sendSystemMessage(deathMsg);
                    }
                }

                // Domain-colored loot pillar VFX (death flash packet)
                String deathSchool = god != null ? god.divineDomain() : "";
                BossVisualEffectPacket deathPacket = new BossVisualEffectPacket(
                        BossVisualEffectPacket.EffectType.DEATH_FLASH,
                        this.getX(), this.getY(), this.getZ(), deathSchool);
                for (ServerPlayer sp : ((ServerLevel) this.level()).players()) {
                    if (sp.distanceToSqr(this) < 10000) {
                        ModNetwork.sendToPlayer(sp, deathPacket);
                    }
                }
            }
        }
    }

    /**
     * Each god owns one authoritative table; unbound bosses fall back to the
     * generic one so vanilla never resolves an empty table for us.
     */
    @Override
    protected ResourceLocation getDefaultLootTable() {
        GodDefinition god = getGodDefinition();
        return god != null
                ? god.boss().lootTable()
                : new ResourceLocation(RunicGodsMod.MODID, "entities/god_boss");
    }

    /**
     * Everything the JSON table cannot express: the Iron's Spells scroll, the
     * one-per-player first-kill sigil, and the signature weapon with its pity
     * counter. Participation is shared by everyone inside the leash radius.
     */
    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        if (this.level().isClientSide() || this.getServer() == null) return;

        GodDefinition god = getGodDefinition();
        if (god == null) return;

        // Iron's Spells scroll, unchanged from the old programmatic drop path
        if (ModCompatHandler.IRONS_SPELLS_LOADED
                && this.random.nextDouble() < RunicGodsConfig.COMMON.dropIronsScrollChance.get()) {
            try {
                IronsSpellsCompat.dropSchoolScroll(this, god.boss().spellPool());
            } catch (Exception e) {
                RunicGodsMod.LOGGER.debug("Could not drop Iron's Spells scroll: {}", e.getMessage());
            }
        }

        Player killer = resolveKiller(source);
        List<Player> participants = collectParticipants(god, killer);
        if (participants.isEmpty()) return;

        GodWorldState state = GodWorldState.get(this.getServer());
        ResourceLocation godId = god.id();

        // First-kill sigil: one per participant who has never put this god down
        for (Player participant : participants) {
            BossProgress progress = state.getProgress(participant.getUUID(), godId);
            if (progress.kills() == 0) {
                dropAt(participant, DeitySigilItem.createForGod(godId));
                if (participant instanceof ServerPlayer sp) {
                    onGodDefeated(sp, godId, true);
                }
            } else if (participant instanceof ServerPlayer sp) {
                onGodDefeated(sp, godId, false);
            }
        }

        rollSignatureWeapon(state, god, killer, participants);

        for (Player participant : participants) {
            UUID id = participant.getUUID();
            state.setProgress(id, godId, state.getProgress(id, godId).withKill());
        }
        state.setDirty();
    }

    /** Kill credit first, then the damage source, then whoever last hit us. */
    @Nullable
    private Player resolveKiller(DamageSource source) {
        if (this.getKillCredit() instanceof Player player) return player;
        if (source.getEntity() instanceof Player player) return player;
        if (this.getLastHurtByMob() instanceof Player player) return player;
        return null;
    }

    /** Everyone inside the leash radius, plus the killer wherever they ended up. */
    private List<Player> collectParticipants(GodDefinition god, @Nullable Player killer) {
        double radius = god.boss().leashRadius();
        List<Player> participants = new ArrayList<>(
                this.level().getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(radius)));
        if (killer != null && !participants.contains(killer)) {
            participants.add(killer);
        }
        return participants;
    }

    /**
     * One roll per kill, made against the killer's record: guaranteed on their
     * first kill, otherwise the repeat chance or an expired pity counter. A
     * miss costs every participant a point of pity.
     */
    private void rollSignatureWeapon(GodWorldState state, GodDefinition god,
                                     @Nullable Player killer, List<Player> participants) {
        Player roller = killer != null ? killer : nearestParticipant(participants);
        if (roller == null) return;

        ResourceLocation godId = god.id();
        BossProgress progress = state.getProgress(roller.getUUID(), godId);
        boolean drop = progress.kills() == 0
                || this.random.nextDouble() < god.boss().signatureWeaponRepeatChance()
                || progress.missesSinceWeapon() >= god.boss().signatureWeaponPity();

        if (drop) {
            this.spawnAtLocation(ModIntegrationLayer.getWeaponForGod(god.boss()));
            state.setProgress(roller.getUUID(), godId, progress.withWeaponDropped());
        } else {
            for (Player participant : participants) {
                UUID id = participant.getUUID();
                state.setProgress(id, godId, state.getProgress(id, godId).withMiss());
            }
        }
    }

    @Nullable
    private Player nearestParticipant(List<Player> participants) {
        Player nearest = null;
        double nearestDistSq = Double.MAX_VALUE;
        for (Player participant : participants) {
            double distSq = participant.distanceToSqr(this);
            if (distSq < nearestDistSq) {
                nearestDistSq = distSq;
                nearest = participant;
            }
        }
        return nearest;
    }

    /** Hook for the advancement / rematch work; deliberately empty for now. */
    protected void onGodDefeated(ServerPlayer player, ResourceLocation godId, boolean firstKill) {
        ModCriteria.GOD_DEFEATED.trigger(player, godId, firstKill);
    }

    /** Drops a stack at a participant rather than at the corpse. */
    private void dropAt(Player player, ItemStack stack) {
        ItemEntity itemEntity = new ItemEntity(this.level(),
                player.getX(), player.getY() + 0.5, player.getZ(), stack);
        itemEntity.setDefaultPickUpDelay();
        this.level().addFreshEntity(itemEntity);
    }

    @Override
    public void remove(RemovalReason reason) {
        // Only mark boss as gone for permanent removal reasons, not chunk unloads
        if (!this.level().isClientSide() && reason != RemovalReason.KILLED
                && reason != RemovalReason.UNLOADED_TO_CHUNK
                && reason != RemovalReason.UNLOADED_WITH_PLAYER) {
            if (this.getServer() != null && !getGodId().isEmpty()) {
                GodWorldState state = GodWorldState.get(this.getServer());
                state.markBossAlive(getGodId(), false);
            }
        }
        // A chunk unload keeps the arena blocks; anything else takes them back
        if (!this.level().isClientSide() && reason != RemovalReason.UNLOADED_TO_CHUNK
                && reason != RemovalReason.UNLOADED_WITH_PLAYER) {
            encounterController.clearTemporaryBlocks();
        }
        if (bossEvent != null) {
            bossEvent.removeAllPlayers();
            bossEvent = null;
        }
        super.remove(reason);
    }

    @Override
    public boolean removeWhenFarAway(double dist) {
        return false;
    }

    @Override
    public void checkDespawn() {
        // Bosses never despawn
    }

    @Override
    public boolean isOnFire() {
        // Gods don't burn -- prevents visual fire overlay
        return false;
    }

    // --- Persistence ---

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("GodId", getGodId());
        tag.putString("Phase", currentPhase.name());
        tag.putInt("SpellCooldown", spellCooldown);
        tag.putBoolean("Emerging", isEmerging());
        float max = this.getMaxHealth();
        tag.putFloat("HealthPercent", max > 0.0F ? this.getHealth() / max : 1.0F);
        tag.putInt("StatsSchema", STATS_SCHEMA_VERSION);
        encounterController.save(tag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setGodId(tag.getString("GodId"));
        try {
            currentPhase = BossPhase.valueOf(tag.getString("Phase"));
        } catch (Exception e) {
            currentPhase = BossPhase.IDLE;
        }
        this.entityData.set(DATA_ENRAGED, currentPhase == BossPhase.ENRAGED);
        spellCooldown = tag.getInt("SpellCooldown");
        setEmerging(tag.getBoolean("Emerging"));
        // Absent HealthPercent (pre-schema saves) falls back to the health vanilla restored
        savedHealthPercent = tag.contains("HealthPercent") ? tag.getFloat("HealthPercent") : -1f;
        int schema = tag.getInt("StatsSchema");
        if (schema > STATS_SCHEMA_VERSION) {
            RunicGodsMod.LOGGER.warn("Boss stat schema {} is newer than {}", schema, STATS_SCHEMA_VERSION);
        }
        encounterController.load(tag);
        needsInitialHealth = false;
        statsApplied = false; // Attributes are rebuilt on the next server tick
        pendingLoadReconcile = true;
    }

    // --- GeckoLib ---

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "movement", 5, state -> {
            if (this.isEmerging()) return PlayState.STOP;
            if (state.isMoving()) {
                return state.setAndContinue(RawAnimation.begin().thenLoop("animation.god_boss.walk"));
            }
            // Randomly play idle variants when out of combat
            if (this.getCurrentPhase() == BossPhase.IDLE && !idleVariantPlaying
                    && this.tickCount % 100 == 0 && this.random.nextFloat() < 0.3f) {
                idleVariantPlaying = true;
                String variant = this.random.nextBoolean()
                        ? "animation.god_boss.idle_look_around"
                        : "animation.god_boss.idle_flourish";
                return state.setAndContinue(RawAnimation.begin()
                        .thenPlay(variant)
                        .thenLoop(idleClip()));
            }
            idleVariantPlaying = false;
            return state.setAndContinue(RawAnimation.begin().thenLoop(idleClip()));
        }));

        controllers.add(new AnimationController<>(this, "attack", 3, state -> {
            if (this.isEmerging()) return PlayState.STOP;
            if (this.isShielding()) {
                return state.setAndContinue(RawAnimation.begin().thenPlay("animation.god_boss.shield_activate"));
            }
            if (this.isLeaping()) {
                return state.setAndContinue(RawAnimation.begin().thenPlay("animation.god_boss.leap"));
            }
            if (this.isCasting()) {
                return state.setAndContinue(RawAnimation.begin().thenPlay("animation.god_boss.attack_cast"));
            }
            // Combo-driven melee animations
            byte comboIdx = this.entityData.get(DATA_COMBO_STEP);
            if (comboIdx >= 0) {
                String animName = this.combatStyle.getAnimation(comboIdx);
                return state.setAndContinue(RawAnimation.begin().thenPlay(animName));
            }
            // Fallback for vanilla swing triggers (e.g., non-combo interactions)
            if (this.swinging) {
                return state.setAndContinue(RawAnimation.begin().thenPlay("animation.god_boss.attack_melee"));
            }
            if (this.hurtTime > 0) {
                return state.setAndContinue(RawAnimation.begin().thenPlay("animation.god_boss.hit_react"));
            }
            return PlayState.STOP;
        }));

        // Spawn emergence animation controller
        controllers.add(new AnimationController<>(this, "spawn", 0, state -> {
            if (this.isEmerging()) {
                return state.setAndContinue(
                        RawAnimation.begin().thenPlay("animation.god_boss.spawn_emerge"));
            }
            return PlayState.STOP;
        }));

        // Phase transition controller (highest priority for enrage transition)
        controllers.add(new AnimationController<>(this, "phase", 0, state -> {
            if (this.isEnraged() && !enrageAnimPlayed) {
                enrageAnimPlayed = true;
                return state.setAndContinue(
                        RawAnimation.begin().thenPlay("animation.god_boss.enrage_transition"));
            }
            return PlayState.STOP;
        }));

        // Server-triggered per-god action clips (telegraphs, finishers, casts)
        AnimationController<GodBossEntity> action =
                new AnimationController<>(this, "action", 0, state -> PlayState.STOP);
        for (String clip : ACTION_CLIPS) {
            action.triggerableAnim(clip, RawAnimation.begin().thenPlay("animation.god_boss." + clip));
        }
        controllers.add(action);
    }

    /** This boss's god id as a ResourceLocation, or null when unassigned. */
    @Nullable
    private ResourceLocation godResource() {
        String id = getGodId();
        return id.isEmpty() ? null : new ResourceLocation(id);
    }

    /**
     * Returns the looping idle clip for this god, falling back to the shared idle when the
     * god has no dedicated variant.
     */
    private String idleClip() {
        String id = getGodId();
        if (!id.isEmpty()) {
            String path = new ResourceLocation(id).getPath();
            if (IDLE_VARIANTS.contains(path)) {
                return "animation.god_boss.idle_" + path;
            }
        }
        return "animation.god_boss.idle";
    }

    /**
     * Plays one of {@link #ACTION_CLIPS} on the "action" controller. GeckoLib syncs the
     * trigger to every tracking client, so this is server-side only.
     */
    public void playAction(String clip) {
        if (!ACTION_CLIPS.contains(clip)) {
            RunicGodsMod.LOGGER.warn("[RunicGods] Unknown boss action clip '{}'", clip);
            return;
        }
        this.lastAction = clip;
        if (!this.level().isClientSide()) {
            triggerAnim("action", clip);
        }
    }

    /** Last clip passed to {@link #playAction(String)}; empty when none has played. */
    public String getLastAction() {
        return lastAction;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    // --- Spell Helpers ---

    public boolean canCastSpell() {
        return spellCooldown <= 0;
    }

    public void setSpellCooldown(int ticks) {
        this.spellCooldown = ticks;
    }

    public int getSpellCooldown() {
        return spellCooldown;
    }

    public BossPhase getCurrentPhase() {
        if (this.level().isClientSide()) {
            byte ordinal = this.entityData.get(DATA_PHASE);
            BossPhase[] values = BossPhase.values();
            return ordinal >= 0 && ordinal < values.length ? values[ordinal] : BossPhase.IDLE;
        }
        return currentPhase;
    }

    public boolean isEnraged() {
        return this.entityData.get(DATA_ENRAGED);
    }
}
