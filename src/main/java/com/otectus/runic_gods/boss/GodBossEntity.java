package com.otectus.runic_gods.boss;

import com.otectus.runic_gods.util.SafeEnums;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.advancement.ModCriteria;
import com.otectus.runic_gods.boss.ai.*;
import com.otectus.runic_gods.boss.ai.CombatStyle;
import com.otectus.runic_gods.boss.archetype.BossArchetypeRegistry;
import com.otectus.runic_gods.boss.encounter.BossEncounterController;
import com.otectus.runic_gods.boss.encounter.EncounterState;
import com.otectus.runic_gods.compat.BrassAmberBattletowersCompat;
import com.otectus.runic_gods.compat.IronsSpellsCompat;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.compat.ModCompatHandler;
import com.otectus.runic_gods.compat.ModIntegrationLayer;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.item.DeitySigilItem;

import com.otectus.runic_gods.worldstate.BossProgress;
import com.otectus.runic_gods.worldstate.GodWorldState;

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

import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.GoalSelector;


import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.*;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;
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
    private boolean idleVariantPlaying = false;
    private int nextIdleVariantTick = 100;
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
    private final ParticipationLedger participation = new ParticipationLedger();
    /** Set while either arena-return goal is walking the boss home. */
    private boolean returningToArena = false;
    /** Server ticks spent engaged with players during the current encounter. */
    private int combatTicks = 0;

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

    /** The arena this avatar belongs to; resolved from the world state for bosses saved before 0.3. */
    @Nullable
    private String arenaId;

    @Nullable
    public String getArenaId() {
        if (arenaId == null && !this.level().isClientSide() && this.getServer() != null) {
            arenaId = GodWorldState.get(this.getServer()).arenaForBoss(this.getUUID())
                    .map(com.otectus.runic_gods.worldstate.TowerAssignment::arenaId).orElse(null);
        }
        return arenaId;
    }

    public void setArenaId(@Nullable String arenaId) {
        this.arenaId = arenaId;
    }

    /** This avatar's arena record, if it still has one. */
    public java.util.Optional<com.otectus.runic_gods.worldstate.TowerAssignment> arena() {
        if (this.getServer() == null) {
            return java.util.Optional.empty();
        }
        String id = getArenaId();
        return id == null ? java.util.Optional.empty() : GodWorldState.get(this.getServer()).getArena(id);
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

    private com.otectus.runic_gods.data.DataSnapshot cachedDefinitionSnapshot;
    private String cachedDefinitionId = "";
    private ResourceLocation cachedGodLocation;
    private GodDefinition cachedGodDefinition;
    private com.otectus.runic_gods.data.GodRenderData cachedRenderDefinition;

    @Nullable
    public GodDefinition getGodDefinition() {
        String id = getGodId();
        var snapshot = RunicGodsDataManager.getSnapshot();
        if (cachedDefinitionSnapshot != snapshot || !id.equals(cachedDefinitionId)) {
            cachedDefinitionSnapshot = snapshot;
            cachedDefinitionId = id;
            cachedGodLocation = ResourceLocation.tryParse(id);
            cachedGodDefinition = cachedGodLocation == null ? null : snapshot.gods().get(cachedGodLocation);
            cachedRenderDefinition = cachedGodDefinition == null ? null
                    : com.otectus.runic_gods.data.GodRenderData.from(cachedGodDefinition);
        }
        return cachedGodDefinition;
    }

    /**
     * Returns rendering-relevant god data, usable on both client and server.
     * On singleplayer/server: derives from the full GodDefinition.
     * On dedicated server client: falls back to the synced ClientGodDataCache.
     */
    @Nullable
    public com.otectus.runic_gods.data.GodRenderData getGodRenderData() {
        // Client render data must come from the current server's sync. An old
        // integrated-server snapshot may remain in this JVM after disconnect.
        GodDefinition god = getGodDefinition();
        if (!this.level().isClientSide() && god != null) {
            return cachedRenderDefinition;
        }

        // Fall back to the synced client cache; only a client ever has one, and the
        // reference must stay behind DistExecutor so common code never loads the class.
        if (!this.level().isClientSide() || cachedGodLocation == null) return null;
        return net.minecraftforge.fml.DistExecutor.unsafeCallWhenOn(
                net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> com.otectus.runic_gods.client.ClientGodDataCache.get(cachedGodLocation));
    }

    /**
     * Returns a gendered title + display name as a translatable component, e.g. "Goddess Nyxara".
     * A client reads the name and gender the server synchronized; with neither, the entity's
     * own localized name.
     */
    public Component getTitledName() {
        GodDefinition god = getGodDefinition();
        String name = god != null ? god.displayName() : null;
        String gender = god != null ? god.gender() : null;
        if (god == null && this.level().isClientSide()) {
            ResourceLocation id = ResourceLocation.tryParse(getGodId());
            com.otectus.runic_gods.data.GodRenderData render = id == null ? null
                    : net.minecraftforge.fml.DistExecutor.unsafeCallWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> com.otectus.runic_gods.client.ClientGodDataCache.get(id));
            if (render != null) {
                name = render.displayName();
                gender = render.gender();
            }
        }
        if (name == null) return Component.translatable("entity.runic_gods.god_boss");
        String genderKey = switch (String.valueOf(gender).toLowerCase(java.util.Locale.ROOT)) {
            case "female" -> "female";
            case "male" -> "male";
            default -> "other";
        };
        return Component.translatable("entity.runic_gods.god_boss.title." + genderKey, Component.literal(name));
    }

    @Override
    public Component getName() {
        GodDefinition god = getGodDefinition();
        if (god != null) {
            return getTitledName();
        }
        return super.getName();
    }

    /**
     * Name shown on the boss bar. Each god resolves a per-god key ({@code runic_gods.bossbar.<god>})
     * so resource packs can give every god its own bar art; the key falls back to the titled name
     * ("Goddess Nyxara"), which is also what chat announcements keep using.
     */
    public Component getBossBarName() {
        GodDefinition god = getGodDefinition();
        if (god == null) return getTitledName();
        return Component.translatableWithFallback("runic_gods.bossbar." + god.id().getPath(), "%s", getTitledName());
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
            // Fallback is the weapon-derived style resolved just above.
            this.combatStyle = SafeEnums.parse(CombatStyle.class, styleOverride, this.combatStyle);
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
        // The encounter controller owns threat and target hysteresis. Independent
        // vanilla selectors would overwrite its committed target every AI tick.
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
        Component name = getBossBarName();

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
    public void tick() {
        long profileStarted = encounterController.metrics().beginTick();
        try {
            super.tick();
        } finally {
            var memory = encounterController.memory();
            encounterController.metrics().endTick(profileStarted, memory.summons().size(),
                    memory.hazards().size(), memory.tempBlocks().size());
        }
    }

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

        if (this.isAlive() && (encounterController.state().isCombat() || !participation.isEmpty() || this.getTarget() != null)) {
            combatTicks++;
        }

        // Presence: a second of arena time for everyone fighting in it.
        if (this.tickCount % 20 == 0 && encounterController.state().isCombat()) {
            long now = this.level().getGameTime();
            for (Player present : encounterController.playersInArena()) {
                participation.recordPresence(present.getUUID(), 20, now);
            }
        }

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
            com.otectus.runic_gods.vfx.EncounterVfx.send(this,
                    com.otectus.runic_gods.vfx.VfxEvent.ENRAGE, com.otectus.runic_gods.vfx.VfxShape.RING,
                    "enrage", position(), position(), 3, 40, false);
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
            encounterController.syncPhaseAfterLoad(1);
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

    /**
     * The encounter resets after everyone has left or fallen: first phase, full
     * health, contributions forgotten. A Challenge Rite avatar departs instead,
     * which releases its arena and returns the token to its summoner.
     */
    public void resetEncounter() {
        if (this.level().isClientSide()) return;
        var arena = arena();
        if (arena.isPresent() && arena.get().source() == com.otectus.runic_gods.worldstate.TowerAssignment.Source.RITE) {
            if (this.level() instanceof ServerLevel serverLevel) {
                com.otectus.runic_gods.vfx.CosmeticBursts.burst(serverLevel,
                        com.otectus.runic_gods.vfx.CosmeticCategory.DEPARTURE, this.getId(),
                        net.minecraft.core.particles.ParticleTypes.END_ROD, this.position().add(0, 1.5, 0), 40, 0.8, 0.05);
            }
            this.discard();
            return;
        }
        encounterController.resetPhase();
        var speedAttr = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speedAttr != null) speedAttr.removeModifier(ENRAGE_SPEED_UUID);
        var atkAttr = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atkAttr != null) atkAttr.removeModifier(ENRAGE_DAMAGE_UUID);
        enrageAnnounced = false;
        currentPhase = BossPhase.IDLE;
        this.entityData.set(DATA_PHASE, (byte) BossPhase.IDLE.ordinal());
        this.entityData.set(DATA_ENRAGED, false);
        encounterController.applyScaling(1);
        this.setHealth(this.getMaxHealth());
        participation.clear();
        combatTicks = 0;
        victoryResolved = false;
        RunicGodsMod.LOGGER.debug("Encounter for {} reset after its arena emptied", getGodId());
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
        // Reduce damage from non-player and environmental sources (e.g. lava, cactus) while letting
        // player-credited summons, pets, and recruits deal full damage.
        if (!source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) && creditedPlayer(source) == null) {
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

    /**
     * The participation hook. Vanilla only reaches here for a hit that is really
     * being applied, and it does so before the death pass runs, so the killing
     * blow lands in the ledger in time for the drops to see it.
     */
    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        if (!this.level().isClientSide() && amount > 0) encounterController.onDamage(source, amount);
        // Credit whoever is behind the hit: projectile shooters, pet owners and summoners included
        if (!this.level().isClientSide() && amount > 0) {
            Player attacker = creditedPlayer(source);
            if (attacker != null) {
                participation.record(attacker.getUUID(), amount);
                if (participation.presenceTicks(attacker.getUUID()) == 0
                        && encounterController.targeting().valid(attacker)) {
                    participation.recordPresence(attacker.getUUID(), 20, this.level().getGameTime());
                }
            }
        }
        super.actuallyHurt(source, amount);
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
        // A listener may have cancelled the death inside super.die; nothing is
        // committed unless the entity really went down.
        if (!this.isDeadOrDying() && !this.isRemoved()) return;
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
                // 0: no tower heard of this defeat; 1: its vault opened; 2: and it is falling.
                int conquestToAnnounce = 0;
                if (getArenaId() != null) {
                    // A BrassAmber tower must hear that its guardian fell, or its vault stays locked
                    // and it never collapses. A tower that comes down is given up: its god may claim
                    // another, and no avatar returns to empty air.
                    var arena = state.getArena(getArenaId()).orElse(null);
                    var conquest = arena == null ? null
                            : BrassAmberBattletowersCompat.conquer((ServerLevel) this.level(), arena);
                    if (conquest != null && conquest.found()) {
                        if (conquest.firstNotice()) conquestToAnnounce = conquest.collapses() ? 2 : 1;
                        if (conquest.collapses()) {
                            state.removeArena(getArenaId());
                        } else {
                            state.markBossKilled(getArenaId(), this.level().getGameTime(), respawnDelay);
                        }
                    } else {
                        state.markBossKilled(getArenaId(), this.level().getGameTime(), respawnDelay);
                    }
                }

                // Announce death
                Component name = getTitledName();
                Component deathMsg = Component.translatable("runic_gods.boss.defeated", name)
                        .withStyle(style -> style.withColor(0xFFD700).withBold(true));
                for (Player player : this.level().players()) {
                    if (player.distanceToSqr(this) < 10000) { // 100 blocks
                        player.sendSystemMessage(deathMsg);
                    }
                }
                if (conquestToAnnounce > 0) announceConquest(conquestToAnnounce == 2);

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

                // Only now, with the record written, does the outside world hear
                ServerPlayer killer = resolveKiller(source) instanceof ServerPlayer sp ? sp : null;
                MinecraftForge.EVENT_BUS.post(
                        new RunicGodsEvents.BossDefeatedEvent(getGodId(), killer, this.getUUID(), getArenaId(), lastVictors));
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
     * Everything the JSON table cannot express: the Iron's Spells scroll, and
     * the unique rewards - each eligible victor's first-victory sigil and
     * signature weapon - which are claims in the world's reward ledger rather
     * than items dropped into the arena. Ordinary loot stays in the loot table,
     * so loot modifiers can never duplicate a guaranteed reward.
     */
    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        if (this.level().isClientSide() || this.getServer() == null) return;

        dropGuardianLoot(source, recentlyHit);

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
        resolveVictory(source, god);
    }

    /**
     * The drop of the BrassAmber golem this avatar replaced - the guardian eye
     * the next tower's monolith asks for - rolled from the golem's own loot
     * table with this death's context, once per tower. Without it a tower held
     * by a god ended BABT's progression there.
     */
    private void dropGuardianLoot(DamageSource source, boolean recentlyHit) {
        if (getArenaId() == null || !(this.level() instanceof ServerLevel serverLevel)) return;
        var arena = GodWorldState.get(serverLevel.getServer()).getArena(getArenaId()).orElse(null);
        if (arena == null) return;
        BrassAmberBattletowersCompat.pendingGuardianLoot(serverLevel, arena).ifPresent(tableId -> {
            LootTable table = serverLevel.getServer().getLootData().getLootTable(tableId);
            LootParams.Builder params = new LootParams.Builder(serverLevel)
                    .withParameter(LootContextParams.THIS_ENTITY, this)
                    .withParameter(LootContextParams.ORIGIN, this.position())
                    .withParameter(LootContextParams.DAMAGE_SOURCE, source)
                    .withOptionalParameter(LootContextParams.KILLER_ENTITY, source.getEntity())
                    .withOptionalParameter(LootContextParams.DIRECT_KILLER_ENTITY, source.getDirectEntity());
            if (recentlyHit && this.lastHurtByPlayer != null) {
                params = params.withParameter(LootContextParams.LAST_DAMAGE_PLAYER, this.lastHurtByPlayer)
                        .withLuck(this.lastHurtByPlayer.getLuck());
            }
            table.getRandomItems(params.create(LootContextParamSets.ENTITY), this.getLootTableSeed(),
                    this::spawnAtLocation);
        });
    }

    /** The tower's vault has opened: say so to everyone who fought here, and whether the god stays. */
    private void announceConquest(boolean collapses) {
        Component line = Component.translatable(collapses ? "runic_gods.tower.conquered.collapse"
                : "runic_gods.tower.conquered.stands", getTitledName())
                .withStyle(net.minecraft.ChatFormatting.GOLD);
        for (Player player : this.level().players()) {
            if (player.distanceToSqr(this) < 10000) {
                player.sendSystemMessage(line);
            }
        }
    }

    /** Set once the victory has been resolved, so a repeated death callback grants nothing twice. */
    private boolean victoryResolved;
    /** Who the victory credited, for the defeat event that follows it. */
    private List<UUID> lastVictors = List.of();

    private void resolveVictory(DamageSource source, GodDefinition god) {
        if (victoryResolved) return;
        victoryResolved = true;

        GodWorldState state = GodWorldState.get(this.getServer());
        ResourceLocation godId = god.id();
        long now = this.level().getGameTime();
        UUID encounter = this.getUUID();
        Player killer = resolveKiller(source);
        // The eligible set is frozen once, here.
        List<UUID> victors = eligibleVictors(killer);
        lastVictors = List.copyOf(victors);
        if (victors.isEmpty()) return;

        com.otectus.runic_gods.config.RewardMode mode = rewardMode();
        UUID sharedRoller = null;
        if (mode == com.otectus.runic_gods.config.RewardMode.SHARED) {
            sharedRoller = killer != null && victors.contains(killer.getUUID()) ? killer.getUUID() : topContributor(victors);
        }
        for (UUID id : victors) {
            BossProgress progress = state.getProgress(id, godId);
            boolean firstVictory = progress.kills() == 0;
            if (firstVictory) {
                state.rewards().grant(com.otectus.runic_gods.worldstate.RewardLedger.rewardId(encounter, id, "sigil"),
                        id, godId.toString(), com.otectus.runic_gods.worldstate.RewardLedger.Kind.SIGIL,
                        DeitySigilItem.createForGod(godId), now);
            }
            // PERSONAL: everyone rolls their own weapon on their own pity. SHARED: only the roller does.
            if (mode == com.otectus.runic_gods.config.RewardMode.PERSONAL || id.equals(sharedRoller)) {
                boolean drop = firstVictory
                        || this.random.nextDouble() < god.boss().signatureWeaponRepeatChance()
                        || progress.missesSinceWeapon() >= god.boss().signatureWeaponPity();
                if (drop) {
                    state.rewards().grant(com.otectus.runic_gods.worldstate.RewardLedger.rewardId(encounter, id, "weapon"),
                            id, godId.toString(), com.otectus.runic_gods.worldstate.RewardLedger.Kind.WEAPON,
                            ModIntegrationLayer.getWeaponForGod(god.boss()), now);
                    progress = progress.withWeaponDropped();
                } else {
                    progress = progress.withMiss();
                }
            }
            state.setProgress(id, godId, progress.withKill());

            ServerPlayer online = this.getServer().getPlayerList().getPlayer(id);
            if (online != null) {
                onGodDefeated(online, godId, firstVictory);
                com.otectus.runic_gods.devotion.DevotionService.recordAvatarVictory(online, godId.toString(),
                        participation.takenBy(id) <= 0.0f);
                com.otectus.runic_gods.worldstate.RewardDelivery.deliver(online);
            }
        }
        state.setDirty();
        String arenaId = getArenaId();
        com.otectus.runic_gods.rivalry.RivalryService.onAvatarDefeated(this.getServer(),
                arenaId == null ? null : state.getArena(arenaId).orElse(null), victors, godId);
    }

    /**
     * Clamps the configured presence requirement to the actual fight duration (with a
     * one-second floor) so fast kills by strong fighters fighting in the arena still reward them.
     */
    static int effectiveRequiredPresence(int configuredPresence, int combatTicks) {
        if (configuredPresence <= 0) {
            return 0;
        }
        return Math.min(configuredPresence, Math.max(20, combatTicks));
    }

    /**
     * Everyone the ledger says took part: damage or support over the bar, enough
     * time in the arena, and playing rather than spectating or building in
     * creative. An established participant who disconnected shortly before the
     * victory keeps their place and receives their rewards as claims.
     */
    private List<UUID> eligibleVictors(@Nullable Player killer) {
        float maxHealth = this.getMaxHealth();
        float fraction = damageFraction();
        int presence = effectiveRequiredPresence(presenceTicksRequired(), this.combatTicks);
        long now = this.level().getGameTime();
        long grace = reconnectGraceTicks();
        List<UUID> victors = new ArrayList<>();
        for (UUID id : participation.candidates()) {
            if (!participation.eligible(id, maxHealth, fraction, presence)) continue;
            ServerPlayer player = this.getServer().getPlayerList().getPlayer(id);
            if (player != null) {
                if (player.isSpectator() || player.getAbilities().instabuild) continue;
                if (player.level() != this.level() && now - participation.lastSeen(id) > grace) continue;
            } else if (now - participation.lastSeen(id) > grace) {
                continue;
            }
            victors.add(id);
        }
        // The killer still has to have taken part: a last hit alone earns nothing.
        if (killer != null && !victors.contains(killer.getUUID()) && !killer.isSpectator()
                && !killer.getAbilities().instabuild
                && participation.eligible(killer.getUUID(), maxHealth, fraction, presence)) {
            victors.add(killer.getUUID());
        }
        return victors;
    }

    @Nullable
    private UUID topContributor(List<UUID> victors) {
        UUID best = null;
        float bestDamage = -1f;
        for (UUID id : victors) {
            float dealt = participation.damageBy(id) + participation.supportBy(id);
            if (dealt > bestDamage) {
                bestDamage = dealt;
                best = id;
            }
        }
        return best;
    }

    /** Kill credit first, then the damage source, then whoever last hit us. */
    @Nullable
    private Player resolveKiller(DamageSource source) {
        if (this.getKillCredit() instanceof Player player) return player;
        Player credited = creditedPlayer(source);
        if (credited != null) return credited;
        if (this.getLastHurtByMob() instanceof Player player) return player;
        return null;
    }

    /** The player behind a hit: the attacker, a projectile's shooter, a pet's owner or a summon's owner. */
    @Nullable
    private Player creditedPlayer(DamageSource source) {
        net.minecraft.world.entity.Entity attacker = source.getEntity();
        if (attacker instanceof Player player) return player;
        return com.otectus.runic_gods.compat.ModEntityRelations.playerOwner(attacker, this.getServer());
    }

    /** Fought or supported hard enough, and neither spectating nor in creative. */
    private boolean rewardable(Player player, float maxHealth) {
        return participation.isRewardable(player.getUUID(), maxHealth,
                player.isSpectator(), player.getAbilities().instabuild);
    }

    private static com.otectus.runic_gods.config.RewardMode rewardMode() {
        try {
            return RunicGodsConfig.SERVER.rewardMode.get();
        } catch (RuntimeException e) {
            return com.otectus.runic_gods.config.RewardMode.PERSONAL;
        }
    }

    private static float damageFraction() {
        try {
            return RunicGodsConfig.SERVER.participationDamageFraction.get().floatValue();
        } catch (RuntimeException e) {
            return ParticipationLedger.DEFAULT_DAMAGE_FRACTION;
        }
    }

    private static int presenceTicksRequired() {
        try {
            return RunicGodsConfig.SERVER.participationPresenceSeconds.get() * 20;
        } catch (RuntimeException e) {
            return 200;
        }
    }

    private static long reconnectGraceTicks() {
        try {
            return RunicGodsConfig.SERVER.reconnectGraceSeconds.get() * 20L;
        } catch (RuntimeException e) {
            return 2400L;
        }
    }

    /** Damage this fight has taken from each player. */
    public ParticipationLedger participation() {
        return participation;
    }

    /** The first-victory advancement and its recipe unlocks. */
    protected void onGodDefeated(ServerPlayer player, ResourceLocation godId, boolean firstKill) {
        ModCriteria.GOD_DEFEATED.trigger(player, godId, firstKill);
    }

    @Override
    public void remove(RemovalReason reason) {
        // Only mark boss as gone for permanent removal reasons, not chunk unloads
        if (!this.level().isClientSide() && reason != RemovalReason.KILLED
                && reason != RemovalReason.UNLOADED_TO_CHUNK
                && reason != RemovalReason.UNLOADED_WITH_PLAYER) {
            if (this.getServer() != null && !getGodId().isEmpty()) {
                GodWorldState state = GodWorldState.get(this.getServer());
                // Not a kill: give the god a deadline instead of leaving it lost
                GodDefinition god = getGodDefinition();
                var arena = arena();
                if (arena.isPresent()) {
                    com.otectus.runic_gods.arena.ChallengeRite.onAvatarLost(this, arena.get());
                    state.markBossLost(arena.get().arenaId(), this.level().getGameTime(),
                            god != null ? god.boss().respawnDelayTicks() : 72000);
                }
            }
        }
        // Loaded owned objects are released on removal; clear transient shield absorption too so chunk
        // unloads never persist the +20 shield barrier onto the boss permanently.
        if (!this.level().isClientSide() && reason != RemovalReason.KILLED) {
            if (isShielding() && shieldGoal != null) {
                shieldGoal.stop();
            }
            encounterController.releaseOwnedObjects();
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

    /**
     * Gods do not drown. An Ocean Battletower's guardian room lies underwater
     * (its own golem breathes water and swims), and an avatar there would
     * otherwise lose its fight to its air supply.
     */
    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    // --- Persistence ---

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("GodId", getGodId());
        if (arenaId != null) {
            tag.putString("ArenaId", arenaId);
        }
        tag.putString("Phase", currentPhase.name());
        tag.putInt("SpellCooldown", spellCooldown);
        tag.putBoolean("Emerging", isEmerging());
        float max = this.getMaxHealth();
        tag.putFloat("HealthPercent", max > 0.0F ? this.getHealth() / max : 1.0F);
        tag.putInt("StatsSchema", STATS_SCHEMA_VERSION);
        tag.putInt("CombatTicks", combatTicks);
        participation.save(tag);
        encounterController.save(tag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setGodId(tag.getString("GodId"));
        arenaId = tag.contains("ArenaId") ? tag.getString("ArenaId") : null;
        currentPhase = SafeEnums.parse(BossPhase.class, tag.getString("Phase"), BossPhase.IDLE);
        this.entityData.set(DATA_ENRAGED, currentPhase == BossPhase.ENRAGED);
        spellCooldown = tag.getInt("SpellCooldown");
        setEmerging(tag.getBoolean("Emerging"));
        // Absent HealthPercent (pre-schema saves) falls back to the health vanilla restored
        savedHealthPercent = tag.contains("HealthPercent") ? tag.getFloat("HealthPercent") : -1f;
        int schema = tag.getInt("StatsSchema");
        if (schema > STATS_SCHEMA_VERSION) {
            RunicGodsMod.LOGGER.warn("Boss stat schema {} is newer than {}", schema, STATS_SCHEMA_VERSION);
        }
        participation.load(tag);
        combatTicks = Math.max(0, tag.getInt("CombatTicks"));
        encounterController.load(tag);
        needsInitialHealth = false;
        statsApplied = false; // Attributes are rebuilt on the next server tick
        pendingLoadReconcile = true;
    }

    // --- GeckoLib ---

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        AnimationController<GodBossEntity> action =
                new AnimationController<>(this, "action", 2, state -> PlayState.STOP);
        for (String clip : ACTION_CLIPS) {
            action.triggerableAnim(clip, RawAnimation.begin().thenPlay("animation.god_boss." + clip));
        }

        // One controller owns the body pose. Server-triggered actions take ownership
        // explicitly, so locomotion, hit reactions and casting cannot fight action clips.
        controllers.add(new AnimationController<>(this, "movement", 3, state -> {
            state.setControllerSpeed(1);
            if (!this.isAlive() || action.isPlayingTriggeredAnimation()) {
                idleVariantPlaying = false;
                return PlayState.STOP;
            }
            if (this.isEmerging()) return state.setAndContinue(BossAnimationLibrary.SPAWN);
            if (this.isShielding()) return state.setAndContinue(BossAnimationLibrary.SHIELD);
            if (this.isLeaping()) return state.setAndContinue(BossAnimationLibrary.LEAP);
            if (this.isCasting()) return state.setAndContinue(BossAnimationLibrary.CAST);
            if (this.isUsingItem()) return state.setAndContinue(BossAnimationLibrary.CAST);
            byte combo = this.entityData.get(DATA_COMBO_STEP);
            if (combo >= 0) return state.setAndContinue(BossAnimationLibrary.combo(this.combatStyle, combo));
            if (this.swinging) return state.setAndContinue(BossAnimationLibrary.MELEE);
            if (this.hurtTime > 0) return state.setAndContinue(BossAnimationLibrary.HURT);
            if (state.isMoving() && state.getLimbSwingAmount() > 0.015f) {
                idleVariantPlaying = false;
                state.setControllerSpeed(Math.max(0.55f, Math.min(1.6f, state.getLimbSwingAmount() * 4f)));
                return state.setAndContinue(BossAnimationLibrary.WALK);
            }
            if (idleVariantPlaying) {
                if (this.getCurrentPhase() == BossPhase.IDLE
                        && !state.isCurrentAnimationStage("animation.god_boss.idle")) return PlayState.CONTINUE;
                idleVariantPlaying = false;
            }
            // Evaluate once per interval, never every render frame on the same game tick.
            if (this.getCurrentPhase() == BossPhase.IDLE && this.tickCount >= nextIdleVariantTick) {
                nextIdleVariantTick = this.tickCount + 120 + Math.floorMod(this.getId(), 60);
                if (this.random.nextFloat() < 0.3f) {
                    idleVariantPlaying = true;
                    return state.setAndContinue(this.random.nextBoolean()
                            ? BossAnimationLibrary.LOOK : BossAnimationLibrary.FLOURISH);
                }
            }
            return state.setAndContinue(BossAnimationLibrary.IDLE);
        }));
        // Phase transitions are triggered once by the authoritative encounter.
        controllers.add(action);
        controllers.add(new AnimationController<>(this, "death", 2, state ->
                this.isAlive() ? PlayState.STOP : state.setAndContinue(BossAnimationLibrary.DEATH)));
    }
    /** This boss's god id as a ResourceLocation, or null when unassigned. */
    @Nullable
    private ResourceLocation godResource() {
        String id = getGodId();
        return id.isEmpty() ? null : new ResourceLocation(id);
    }

    /** The looping idle clip, which every rig defines under the shared clip namespace. */
    private String idleClip() {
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
