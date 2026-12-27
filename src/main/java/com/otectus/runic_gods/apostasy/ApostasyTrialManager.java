package com.otectus.runic_gods.apostasy;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.config.TrialLogoutPolicy;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.data.ApostasyDefinition;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.effect.OwnedEffectLedger;
import com.otectus.runic_gods.util.RunicIds;
import com.otectus.runic_gods.worship.FaithPolicy;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * The departure trial: three phases, persisted on the player as a
 * {@link TrialRecord}.
 *
 * Phase 1 marks the apostate, phase 2 sends the god's pursuers, and phase 3 is
 * the god's own {@link TrialFinale}: mend a construct, run a route, survive a
 * duel, keep an edict, escort a soul, speak a sequence, take a gamble or
 * restore a grove. The Classic profile keeps the 0.2 finale (the data's
 * pursuer, a Warden for the built-ins) as its hardcore preset.
 *
 * Time advances only while the trial is active and its player online. Every
 * phase opens with a telegraph before anything can hurt. A logout pauses the
 * trial (or, under the visible hardcore policy, fails it), removes its summons
 * and restarts the phase on return; a dimension change restarts the phase
 * where the player arrives; a death restarts it under Adventurer and fails the
 * trial under Classic. Summons are owned and tagged: one left in the world
 * after a restart is refused the moment it loads. A trial whose god or phase
 * can no longer run waits for recovery and never costs the player their god.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public class ApostasyTrialManager {

    public static final String SUMMON_OWNER = "runic_gods_trial_owner";
    public static final String SUMMON_TRIAL = "runic_gods_trial_id";
    /** Five seconds of warning before a phase's dangers begin. */
    public static final int TELEGRAPH_TICKS = 100;
    /** How often {@link #tick} runs, in ticks. */
    public static final int TICK_INTERVAL = 20;

    static final int ROUTE_WAYPOINTS = 3;
    private static final int ROUTE_LEG = 28;
    private static final double REACH_SQR = 4.0 * 4.0;
    private static final int DUEL_RING = 24;
    private static final int ESCORT_DISTANCE = 36;
    static final int SEQUENCE_LENGTH = 5;
    static final int GROVE_PLANTINGS = 6;
    private static final float CONSTRUCT_START_HEALTH = 25.0f;
    /** No trial summon lands within this many blocks of another player or their monument. */
    private static final int NEIGHBOUR_RADIUS = 24;
    private static final List<String> SEQUENCE_STEPS = List.of("north", "east", "south", "west", "up", "down");

    /**
     * Summons of trial phases that are running right now. In memory on purpose:
     * after a restart it is empty, so every summon left in the world by a crash
     * or a pause is refused as its chunk loads.
     */
    private static final Set<UUID> LIVE_SUMMONS = ConcurrentHashMap.newKeySet();
    /** The player behind each live trial, for owners a test fixture keeps off the player list. */
    private static final Map<UUID, ServerPlayer> OWNERS = new ConcurrentHashMap<>();

    private ApostasyTrialManager() {
    }

    // --- Starting ----------------------------------------------------------------------------

    /** The finale this god's trial would end with under the running profile. */
    public static TrialFinale finaleFor(GodDefinition god) {
        if (FaithPolicy.current().classicDepartures()) {
            return TrialFinale.LEGACY;
        }
        TrialFinale named = TrialFinale.parse(god.apostasy().trials().finale());
        return named == null ? TrialFinale.LEGACY : named;
    }

    /** Whether all three phases are defined with a real duration. */
    public static boolean canRun(GodDefinition god) {
        for (int phase = 1; phase <= 3; phase++) {
            ApostasyDefinition.PhaseConfig config = god.apostasy().trials().getPhase(phase);
            if (config == null || config.durationSeconds() <= 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * Starts a trial after checking that it can run, and only then marks the
     * player as in one. @return the record, or null when nothing was started
     */
    @Nullable
    public static TrialRecord startTrials(ServerPlayer player, GodDefinition god, @Nullable MonumentBlockEntity monument) {
        if (!canRun(god)) {
            return null;
        }
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        TrialRecord record = new TrialRecord(UUID.randomUUID(), god.id().toString(),
                monument == null ? null : player.level().dimension().location().toString(),
                monument == null ? null : monument.getBlockPos(), RunicGodsDataManager.getSnapshot().generation(),
                finaleFor(god));
        record.enterPhase(1, TELEGRAPH_TICKS);
        data.setTrial(record);
        syncFlags(data, record);
        announcePhase(player, god, record);
        RunicGodsMod.LOGGER.info("Started apostasy trial {} for player {}, god {}, finale {}", record.trialId(),
                player.getName().getString(), god.id(), record.finale().key());
        return record;
    }

    // --- Ticking -----------------------------------------------------------------------------

    /** Once a second while the trial is active. */
    public static void tick(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        TrialRecord record = data.getTrial();
        if (record == null || record.status() != TrialRecord.Status.ACTIVE) {
            return;
        }
        GodDefinition god = resolve(record.abandonedGodId());
        if (god == null) {
            suspend(player, data, record, "god_missing");
            return;
        }
        ApostasyDefinition.PhaseConfig config = god.apostasy().trials().getPhase(record.phase());
        if (config == null || config.durationSeconds() <= 0) {
            suspend(player, data, record, "phase_missing");
            return;
        }
        boolean warming = record.warmupTicks() > 0;
        record.tick(TICK_INTERVAL);
        if (!warming && record.elapsedActiveTicks() % 200L == 0L) {
            com.otectus.runic_gods.capability.CapabilityHandler.syncToClient(player);
        }
        if (warming) {
            if (record.warmupTicks() == 0) {
                beginDangers(player, god, record, config);
            }
            return;
        }
        if (record.phase() == 3) {
            String setback = tickFinale(player, record);
            if (setback != null) {
                restart(player, god, record, "runic_gods.trial.setback." + setback);
                return;
            }
            if (finaleWon(player, record)) {
                completeTrial(player, true);
                return;
            }
        }
        if (record.elapsedActiveTicks() >= config.durationSeconds() * 20L) {
            if (record.phase() < 3) {
                advance(player, god, record);
            } else if (record.finale().survival() || record.data().getBoolean("Endure")
                    || record.data().getInt("SeededAttempts") >= 1) {
                completeTrial(player, true);
            } else {
                // An unfinished objective is tried once more; enduring that attempt is enough.
                record.data().putInt("SeededAttempts", record.data().getInt("SeededAttempts") + 1);
                restart(player, god, record, "runic_gods.trial.finale.retry");
            }
        }
    }

    /** Every tick, for gesture/movement finales (sequence crouch and fast-moving route/escort checks). */
    public static void playerTick(ServerPlayer player) {
        TrialRecord record = PlayerDivinityCapability.getOrCreate(player).getTrial();
        if (record == null || record.status() != TrialRecord.Status.ACTIVE || record.phase() != 3
                || record.warmupTicks() > 0 || !record.data().getBoolean("FinaleBegun")) {
            return;
        }
        if (record.finale() == TrialFinale.ROUTE && player.tickCount % 5 == 0) {
            long[] route = record.data().getLongArray("SeededRoute");
            int next = record.objectiveProgress();
            if (next < route.length
                    && player.level().dimension().location().toString().equals(record.data().getString("SeededRouteDim"))) {
                BlockPos waypoint = BlockPos.of(route[next]);
                double dx = waypoint.getX() + 0.5 - player.getX();
                double dz = waypoint.getZ() + 0.5 - player.getZ();
                if (dx * dx + dz * dz <= REACH_SQR) {
                    record.addProgress(1);
                    announceWaypoint(player, record);
                    if (finaleWon(player, record)) {
                        completeTrial(player, true);
                    }
                }
            }
            return;
        }
        if (record.finale() != TrialFinale.SEQUENCE) {
            return;
        }
        boolean sneaking = player.isShiftKeyDown();
        if (sneaking == record.data().getBoolean("WasSneaking")) {
            return;
        }
        record.data().putBoolean("WasSneaking", sneaking);
        if (sneaking) {
            speak(player, record, facing(player));
        }
    }

    /** One crouch of the arcane sequence, facing {@code direction}. */
    public static void speak(ServerPlayer player, TrialRecord record, String direction) {
        String[] steps = record.data().getString("SeededSequence").split(",");
        int at = record.objectiveProgress();
        if (at >= steps.length) {
            return;
        }
        if (steps[at].equals(direction)) {
            record.addProgress(1);
            player.displayClientMessage(Component.translatable("runic_gods.trial.sequence.step",
                    record.objectiveProgress(), steps.length).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        } else {
            record.resetProgress();
            player.displayClientMessage(Component.translatable("runic_gods.trial.sequence.wrong")
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    private static void advance(ServerPlayer player, GodDefinition god, TrialRecord record) {
        clearPhase(player, record);
        record.enterPhase(record.phase() + 1, TELEGRAPH_TICKS);
        syncFlags(PlayerDivinityCapability.getOrCreate(player), record);
        player.sendSystemMessage(Component.translatable("runic_gods.trial.phase_complete"));
        announcePhase(player, god, record);
    }

    /** The current phase starts over, its seeds kept, after a telegraph. */
    private static void restart(ServerPlayer player, GodDefinition god, TrialRecord record, String reasonKey) {
        clearPhase(player, record);
        record.restartPhase(TELEGRAPH_TICKS);
        player.sendSystemMessage(Component.translatable(reasonKey).withStyle(ChatFormatting.GOLD));
        announcePhase(player, god, record);
    }

    private static void clearPhase(ServerPlayer player, TrialRecord record) {
        cleanupSummons(player, record);
        OwnedEffectLedger.releaseAll(player, OwnedEffectLedger.SOURCE_TRIAL);
    }

    // --- Ending ------------------------------------------------------------------------------

    /** Ends the trial once, however many times it is called. */
    public static void completeTrial(ServerPlayer player, boolean success) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        TrialRecord record = data.getTrial();
        if (record == null) {
            return;
        }
        List<UUID> summons = List.copyOf(record.ownedSummons());
        if (!record.finish(success ? TrialRecord.Status.SUCCEEDED : TrialRecord.Status.FAILED,
                (success ? "succeeded:" : "failed:") + record.trialId())) {
            return;
        }
        record.ownedSummons().addAll(summons);
        clearPhase(player, record);
        data.setTrial(null);
        if (success) {
            player.sendSystemMessage(Component.translatable("runic_gods.trial.complete"));
            ApostasyHandler.completeApostasy(player);
        } else {
            ApostasyHandler.failApostasy(player);
        }
    }

    /** Whether the running trial may still be given up: only before its finale. */
    public static boolean cancellable(@Nullable TrialRecord record) {
        return record != null && record.status().live() && record.phase() < 3;
    }

    /**
     * Gives up a trial in its first two phases: the player stays bound, takes
     * no scar or curse, and the departure token is not returned.
     */
    public static Component cancel(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        TrialRecord record = data.getTrial();
        if (record == null || !record.status().live()) {
            return Component.translatable("runic_gods.trial.cancel.none").withStyle(ChatFormatting.RED);
        }
        if (!cancellable(record)) {
            return Component.translatable("runic_gods.trial.cancel.too_late").withStyle(ChatFormatting.RED);
        }
        clearPhase(player, record);
        record.finish(TrialRecord.Status.CANCELED, "canceled:" + record.trialId());
        WorshipService.submit(WorshipRequest.clearTrial(player, WorshipCause.TRIAL_CANCEL));
        data.setLastAbandonedGodId(null);
        RunicGodsMod.LOGGER.info("Player {} canceled apostasy trial {}", player.getName().getString(), record.trialId());
        return Component.translatable("runic_gods.trial.canceled").withStyle(ChatFormatting.GRAY);
    }

    /** The trial can no longer run: suspend it, keep the god, explain the way out. */
    private static void suspend(ServerPlayer player, PlayerDivinityData data, TrialRecord record, String reason) {
        clearPhase(player, record);
        record.requireRecovery(reason);
        data.setInApostasyTrial(false);
        player.sendSystemMessage(Component.translatable("runic_gods.trial.recovery_required",
                Component.translatable("runic_gods.trial.recovery." + reason)).withStyle(ChatFormatting.RED));
        RunicGodsMod.LOGGER.warn("Apostasy trial {} of {} needs recovery: {}", record.trialId(),
                player.getName().getString(), reason);
    }

    /**
     * Drops a suspended or broken trial and keeps everything else: the god, the
     * favor, the scars. The player's own way out of RECOVERY_REQUIRED, and the
     * operator's for any trial. @return whether there was anything to drop
     */
    public static boolean recover(ServerPlayer player, boolean operator) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        TrialRecord record = data.getTrial();
        if (record == null && !data.isInApostasyTrial()) {
            return false;
        }
        if (!operator && record != null && record.status() != TrialRecord.Status.RECOVERY_REQUIRED) {
            return false;
        }
        if (record != null) {
            clearPhase(player, record);
            record.finish(TrialRecord.Status.CANCELED, "recovered:" + record.trialId());
        }
        WorshipService.submit(WorshipRequest.clearTrial(player,
                operator ? WorshipCause.ADMIN_COMMAND : WorshipCause.FAITH_RELEASE));
        data.setLastAbandonedGodId(null);
        player.sendSystemMessage(Component.translatable("runic_gods.trial.orphan_cleared"));
        RunicGodsMod.LOGGER.info("Recovered the apostasy trial of {} ({})", player.getName().getString(),
                operator ? "operator" : "player");
        return true;
    }

    // --- Phase content -----------------------------------------------------------------------

    private static void announcePhase(ServerPlayer player, GodDefinition god, TrialRecord record) {
        ApostasyDefinition.PhaseConfig phase = god.apostasy().trials().getPhase(record.phase());
        int seconds = phase == null ? 0 : phase.durationSeconds();
        if (record.phase() == 3) {
            player.sendSystemMessage(Component.translatable("runic_gods.trial.finale." + record.finale().key(),
                    god.displayName(), seconds).withStyle(ChatFormatting.RED));
        } else {
            player.sendSystemMessage(Component.translatable("runic_gods.trial.phase" + record.phase() + ".start", seconds)
                    .withStyle(ChatFormatting.RED));
        }
        player.sendSystemMessage(Component.translatable("runic_gods.trial.telegraph", record.warmupTicks() / 20)
                .withStyle(ChatFormatting.GRAY));
        // The HUD counts the phase down from here.
        com.otectus.runic_gods.capability.CapabilityHandler.syncToClient(player);
    }

    private static void beginDangers(ServerPlayer player, GodDefinition god, TrialRecord record,
                                     ApostasyDefinition.PhaseConfig config) {
        int remaining = (int) Math.max(20L, config.durationSeconds() * 20L - record.elapsedActiveTicks());
        switch (record.phase()) {
            case 1 -> {
                OwnedEffectLedger.apply(player, OwnedEffectLedger.SOURCE_TRIAL,
                        new MobEffectInstance(MobEffects.GLOWING, remaining, 0, true, false, true));
                OwnedEffectLedger.apply(player, OwnedEffectLedger.SOURCE_TRIAL,
                        new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, remaining, 0, true, false, true));
            }
            case 2 -> {
                EntityType<?> pursuer = entityType(config.pursuerType());
                int spawned = 0;
                for (int i = 0; pursuer != null && i < config.pursuerCount(); i++) {
                    if (spawnOne(player, record, pursuer, 8 + i * 2, null, null) != null) spawned++;
                }
                if (pursuer != null && config.pursuerCount() > 0 && spawned == 0) {
                    player.sendSystemMessage(Component.translatable("runic_gods.trial.no_room").withStyle(ChatFormatting.GRAY));
                }
            }
            case 3 -> beginFinale(player, god, record, config, remaining);
            default -> {
            }
        }
    }

    private static void beginFinale(ServerPlayer player, GodDefinition god, TrialRecord record,
                                    ApostasyDefinition.PhaseConfig config, int remaining) {
        RandomSource seeded = RandomSource.create(record.trialId().getLeastSignificantBits());
        switch (record.finale()) {
            case MEND -> keep(player, record, "Construct", spawnOne(player, record, EntityType.IRON_GOLEM, 4,
                    Component.translatable("runic_gods.trial.construct_name", god.displayName()), entity -> {
                        IronGolem golem = (IronGolem) entity;
                        golem.setPlayerCreated(true);
                        golem.setNoAi(true);
                        golem.setHealth(CONSTRUCT_START_HEALTH);
                    }));
            case ROUTE -> {
                if (!record.data().contains("SeededRoute")) {
                    double angle = seeded.nextDouble() * Math.PI * 2;
                    int x = player.getBlockX();
                    int z = player.getBlockZ();
                    long[] route = new long[ROUTE_WAYPOINTS];
                    for (int i = 0; i < ROUTE_WAYPOINTS; i++) {
                        angle += (seeded.nextDouble() - 0.5) * Math.PI * 0.9;
                        x += (int) Math.round(Math.cos(angle) * ROUTE_LEG);
                        z += (int) Math.round(Math.sin(angle) * ROUTE_LEG);
                        route[i] = BlockPos.asLong(x, 0, z);
                    }
                    record.data().putLongArray("SeededRoute", route);
                    record.data().putString("SeededRouteDim", player.level().dimension().location().toString());
                }
                announceWaypoint(player, record);
            }
            case DUEL -> {
                record.data().putInt("RingX", player.getBlockX());
                record.data().putInt("RingZ", player.getBlockZ());
                keep(player, record, "Champion", spawnOne(player, record, EntityType.VINDICATOR, 10,
                        Component.translatable("runic_gods.trial.champion", god.displayName()), null));
            }
            case EDICT -> {
            }
            case ESCORT -> {
                String dim = player.level().dimension().location().toString();
                if (!record.data().contains("SeededRestX")
                        || !dim.equals(record.data().getString("SeededRestDim"))) {
                    double angle = seeded.nextDouble() * Math.PI * 2;
                    record.data().putInt("SeededRestX", player.getBlockX() + (int) Math.round(Math.cos(angle) * ESCORT_DISTANCE));
                    record.data().putInt("SeededRestZ", player.getBlockZ() + (int) Math.round(Math.sin(angle) * ESCORT_DISTANCE));
                    record.data().putString("SeededRestDim", dim);
                }
                keep(player, record, "Soul", spawnOne(player, record, EntityType.ALLAY, 2,
                        Component.translatable("runic_gods.trial.soul_name"), entity -> {
                            if (entity instanceof Allay allay) {
                                allay.getBrain().setMemory(MemoryModuleType.LIKED_PLAYER, player.getUUID());
                            }
                        }));
                player.sendSystemMessage(Component.translatable("runic_gods.trial.escort.rest",
                        record.data().getInt("SeededRestX"), record.data().getInt("SeededRestZ"))
                        .withStyle(ChatFormatting.AQUA));
            }
            case SEQUENCE -> {
                if (!record.data().contains("SeededSequence")) {
                    List<String> steps = new ArrayList<>();
                    for (int i = 0; i < SEQUENCE_LENGTH; i++) {
                        steps.add(SEQUENCE_STEPS.get(seeded.nextInt(SEQUENCE_STEPS.size())));
                    }
                    record.data().putString("SeededSequence", String.join(",", steps));
                }
                record.data().putBoolean("WasSneaking", player.isShiftKeyDown());
                MutableComponent shown = Component.empty();
                String[] steps = record.data().getString("SeededSequence").split(",");
                for (int i = 0; i < steps.length; i++) {
                    if (i > 0) shown.append(", ");
                    shown.append(Component.translatable("runic_gods.trial.direction." + steps[i]));
                }
                player.sendSystemMessage(Component.translatable("runic_gods.trial.sequence.show", shown)
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            }
            case GAMBLE -> {
                if (!record.data().contains("SeededHeads")) {
                    record.data().putBoolean("SeededHeads", seeded.nextBoolean());
                }
                if (record.data().getBoolean("SeededHeads")) {
                    record.data().putBoolean("Won", true);
                    player.sendSystemMessage(Component.translatable("runic_gods.trial.gamble.heads").withStyle(ChatFormatting.GOLD));
                } else {
                    player.sendSystemMessage(Component.translatable("runic_gods.trial.gamble.tails", remaining / 20)
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
                    OwnedEffectLedger.apply(player, OwnedEffectLedger.SOURCE_TRIAL,
                            new MobEffectInstance(MobEffects.WEAKNESS, remaining, 0, true, true, true));
                    OwnedEffectLedger.apply(player, OwnedEffectLedger.SOURCE_TRIAL,
                            new MobEffectInstance(MobEffects.HUNGER, remaining, 0, true, true, true));
                }
            }
            case GROVE -> {
            }
            case LEGACY -> keep(player, record, "Champion", spawnOne(player, record, entityType(config.pursuerType()), 10,
                    Component.translatable("runic_gods.trial.boss_name", god.displayName()), null));
        }
        record.data().putBoolean("FinaleBegun", true);
    }

    /** Remembers a finale's one summon, or - when there was nowhere safe for it - lets the ordeal be endured. */
    private static void keep(ServerPlayer player, TrialRecord record, String key, @Nullable UUID id) {
        if (id != null) {
            record.data().putUUID(key, id);
        } else {
            record.data().putBoolean("Endure", true);
            player.sendSystemMessage(Component.translatable("runic_gods.trial.no_room").withStyle(ChatFormatting.GRAY));
        }
    }

    /** @return the reason the finale must start over, or null while it is still on course */
    @Nullable
    private static String tickFinale(ServerPlayer player, TrialRecord record) {
        if (!record.data().getBoolean("FinaleBegun") || record.data().getBoolean("Endure")) {
            return null;
        }
        switch (record.finale()) {
            case MEND -> {
                LivingEntity construct = summon(player, record, "Construct");
                if (construct == null || !construct.isAlive()) return "construct_lost";
                player.displayClientMessage(Component.translatable("runic_gods.trial.mend.progress",
                        (int) construct.getHealth(), (int) construct.getMaxHealth()).withStyle(ChatFormatting.GOLD), true);
            }
            case ROUTE -> {
                long[] route = record.data().getLongArray("SeededRoute");
                int next = record.objectiveProgress();
                if (next >= route.length
                        || !player.level().dimension().location().toString().equals(record.data().getString("SeededRouteDim"))) {
                    return null;
                }
                BlockPos waypoint = BlockPos.of(route[next]);
                double dx = waypoint.getX() + 0.5 - player.getX();
                double dz = waypoint.getZ() + 0.5 - player.getZ();
                if (dx * dx + dz * dz <= REACH_SQR) {
                    record.addProgress(1);
                    announceWaypoint(player, record);
                } else {
                    player.displayClientMessage(Component.translatable("runic_gods.trial.route.hint",
                            next + 1, route.length, (int) Math.sqrt(dx * dx + dz * dz),
                            Component.translatable("runic_gods.trial.compass." + compass(dx, dz)))
                            .withStyle(ChatFormatting.YELLOW), true);
                }
            }
            case DUEL -> {
                double dx = player.getX() - record.data().getInt("RingX");
                double dz = player.getZ() - record.data().getInt("RingZ");
                if (dx * dx + dz * dz > DUEL_RING * DUEL_RING && !record.data().getBoolean("ChampionFell")) {
                    return "fled";
                }
            }
            case EDICT -> {
                if (record.data().getBoolean("EdictBroken")) return "edict_broken";
            }
            case ESCORT -> {
                LivingEntity soul = summon(player, record, "Soul");
                if (soul == null || !soul.isAlive()) return "soul_lost";
                if (soul instanceof Allay allay) {
                    allay.getBrain().setMemory(MemoryModuleType.LIKED_PLAYER, player.getUUID());
                }
                double dx = record.data().getInt("SeededRestX") + 0.5 - soul.getX();
                double dz = record.data().getInt("SeededRestZ") + 0.5 - soul.getZ();
                player.displayClientMessage(Component.translatable("runic_gods.trial.escort.hint",
                        (int) Math.sqrt(dx * dx + dz * dz),
                        Component.translatable("runic_gods.trial.compass." + compass(dx, dz)))
                        .withStyle(ChatFormatting.AQUA), true);
            }
            case GROVE -> player.displayClientMessage(Component.translatable("runic_gods.trial.grove.progress",
                    planted(player.serverLevel(), record), GROVE_PLANTINGS).withStyle(ChatFormatting.GREEN), true);
            case SEQUENCE, GAMBLE, LEGACY -> {
            }
        }
        return null;
    }

    static boolean finaleWon(ServerPlayer player, TrialRecord record) {
        if (!record.data().getBoolean("FinaleBegun")) {
            return false;
        }
        return switch (record.finale()) {
            case MEND -> {
                LivingEntity construct = summon(player, record, "Construct");
                yield construct != null && construct.isAlive() && construct.getHealth() >= construct.getMaxHealth() - 0.01f;
            }
            case ROUTE -> record.objectiveProgress() >= ROUTE_WAYPOINTS;
            case DUEL, LEGACY -> record.data().getBoolean("ChampionFell");
            case ESCORT -> {
                LivingEntity soul = summon(player, record, "Soul");
                if (soul == null || !soul.isAlive()) yield false;
                String restDim = record.data().getString("SeededRestDim");
                if (!restDim.isEmpty() && !restDim.equals(soul.level().dimension().location().toString())) {
                    yield false;
                }
                double dx = record.data().getInt("SeededRestX") + 0.5 - soul.getX();
                double dz = record.data().getInt("SeededRestZ") + 0.5 - soul.getZ();
                yield dx * dx + dz * dz <= REACH_SQR;
            }
            case SEQUENCE -> record.objectiveProgress() >= SEQUENCE_LENGTH;
            case GAMBLE -> record.data().getBoolean("Won");
            case GROVE -> planted(player.serverLevel(), record) >= GROVE_PLANTINGS;
            case EDICT -> false;
        };
    }

    private static void announceWaypoint(ServerPlayer player, TrialRecord record) {
        long[] route = record.data().getLongArray("SeededRoute");
        int next = record.objectiveProgress();
        if (next >= route.length) return;
        BlockPos waypoint = BlockPos.of(route[next]);
        player.sendSystemMessage(Component.translatable("runic_gods.trial.route.waypoint", next + 1, route.length,
                waypoint.getX(), waypoint.getZ()).withStyle(ChatFormatting.YELLOW));
    }

    /** Saplings and flowers planted during the grove finale that still grow where they were set. */
    static int planted(ServerLevel level, TrialRecord record) {
        int count = 0;
        for (Tag tag : record.data().getList("Planted", Tag.TAG_LONG)) {
            BlockState state = level.getBlockState(BlockPos.of(((LongTag) tag).getAsLong()));
            if (state.is(BlockTags.SAPLINGS) || state.is(BlockTags.FLOWERS) || state.is(BlockTags.LOGS)) {
                count++;
            }
        }
        return count;
    }

    /** Remembers one planting; the same spot planted twice still counts once. */
    public static void notePlanting(TrialRecord record, BlockPos pos) {
        ListTag list = record.data().getList("Planted", Tag.TAG_LONG);
        LongTag entry = LongTag.valueOf(pos.asLong());
        if (!list.contains(entry) && list.size() < 32) {
            list.add(entry);
            record.data().put("Planted", list);
        }
    }

    static String facing(ServerPlayer player) {
        if (player.getXRot() <= -45f) return "up";
        if (player.getXRot() >= 45f) return "down";
        return player.getDirection().getName();
    }

    /** One of eight compass points, for a hint toward {@code (dx, dz)}. */
    static String compass(double dx, double dz) {
        double degrees = Math.toDegrees(Math.atan2(dx, -dz));
        int sector = Math.floorMod((int) Math.round(degrees / 45.0), 8);
        return List.of("n", "ne", "e", "se", "s", "sw", "w", "nw").get(sector);
    }

    // --- Summons -----------------------------------------------------------------------------

    @Nullable
    private static EntityType<?> entityType(@Nullable String id) {
        ResourceLocation key = id == null ? null : ResourceLocation.tryParse(id);
        if (key == null) {
            return null;
        }
        if (!BuiltInRegistries.ENTITY_TYPE.containsKey(key)) {
            RunicGodsMod.LOGGER.warn("Unknown trial summon type: {}", id);
            return null;
        }
        return BuiltInRegistries.ENTITY_TYPE.get(key);
    }

    @Nullable
    private static UUID spawnOne(ServerPlayer player, TrialRecord record, @Nullable EntityType<?> type, int distance,
                                 @Nullable Component name, @Nullable Consumer<Entity> setup) {
        if (type == null || record.ownedSummons().size() >= TrialRecord.MAX_SUMMONS) {
            return null;
        }
        ServerLevel level = player.serverLevel();
        RandomSource random = RandomSource.create(record.trialId().getMostSignificantBits()
                + record.phase() * 31L + record.deaths() * 7L + record.ownedSummons().size());
        BlockPos at = spawnPosition(player, distance, random);
        Entity entity = at == null ? null : type.create(level);
        if (entity == null) {
            return null;
        }
        entity.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, random.nextFloat() * 360f, 0f);
        entity.addTag("runic_gods_trial_summon");
        entity.getPersistentData().putUUID(SUMMON_OWNER, player.getUUID());
        entity.getPersistentData().putUUID(SUMMON_TRIAL, record.trialId());
        if (entity instanceof Mob mob) {
            mob.setPersistenceRequired();
            if (name != null) {
                mob.setCustomName(name);
                mob.setCustomNameVisible(true);
            }
        }
        if (setup != null) {
            setup.accept(entity);
        }
        // Owned before it joins, so the join check below recognises it.
        record.addSummon(entity.getUUID());
        LIVE_SUMMONS.add(entity.getUUID());
        OWNERS.put(player.getUUID(), player);
        if (!level.addFreshEntity(entity)) {
            record.ownedSummons().remove(entity.getUUID());
            LIVE_SUMMONS.remove(entity.getUUID());
            return null;
        }
        if (entity instanceof Mob mob && !(entity instanceof IronGolem) && !(entity instanceof Allay)) {
            mob.setTarget(player);
        }
        return entity.getUUID();
    }

    /**
     * A standing spot near the player: entity-ticking, inside the border, open to the
     * player (not spawn protection), clear of other players and of another
     * player's monument, with sturdy ground under two open blocks. Searched
     * around the player's own height, so it works underground as well.
     */
    @Nullable
    static BlockPos spawnPosition(ServerPlayer player, int distance, RandomSource random) {
        ServerLevel level = player.serverLevel();
        BlockPos origin = player.blockPosition();
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2;
            int x = origin.getX() + (int) Math.round(Math.cos(angle) * distance);
            int z = origin.getZ() + (int) Math.round(Math.sin(angle) * distance);
            for (int dy : new int[]{0, 1, -1, 2, -2, 3, -3, 4, -4}) {
                BlockPos pos = new BlockPos(x, origin.getY() + dy, z);
                // Entity-ticking, not merely loaded: a summon placed in a border chunk
                // would stand frozen and invisible to the trial until the chunk woke.
                if (!level.isPositionEntityTicking(pos) || !level.getWorldBorder().isWithinBounds(pos)
                        || !level.mayInteract(player, pos)) {
                    break;
                }
                if (level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                        && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                        && level.getFluidState(pos).isEmpty()
                        && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
                    if (!neighbouring(level, player, pos)) {
                        return pos;
                    }
                    break;
                }
            }
        }
        return null;
    }

    private static boolean neighbouring(ServerLevel level, ServerPlayer player, BlockPos pos) {
        int radiusSqr = NEIGHBOUR_RADIUS * NEIGHBOUR_RADIUS;
        for (ServerPlayer other : level.players()) {
            if (other != player && !other.isSpectator() && other.blockPosition().distSqr(pos) < radiusSqr) {
                return true;
            }
        }
        int chunkX = pos.getX() >> 4;
        int chunkZ = pos.getZ() >> 4;
        for (int cx = chunkX - 2; cx <= chunkX + 2; cx++) {
            for (int cz = chunkZ - 2; cz <= chunkZ + 2; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    if (blockEntity instanceof MonumentBlockEntity monument && monument.getOwner() != null
                            && !monument.getOwner().equals(player.getUUID())
                            && monument.getBlockPos().distSqr(pos) < radiusSqr) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Nullable
    private static LivingEntity summon(ServerPlayer player, TrialRecord record, String key) {
        if (!record.data().hasUUID(key)) return null;
        Entity entity = player.serverLevel().getEntity(record.data().getUUID(key));
        return entity instanceof LivingEntity living ? living : null;
    }

    /** Removes this trial's summons, wherever they are, and nothing else. */
    private static void cleanupSummons(ServerPlayer player, TrialRecord record) {
        MinecraftServer server = player.getServer();
        for (UUID id : List.copyOf(record.ownedSummons())) {
            LIVE_SUMMONS.remove(id);
            if (server == null) continue;
            for (ServerLevel level : server.getAllLevels()) {
                Entity entity = level.getEntity(id);
                if (entity != null) {
                    entity.discard();
                    break;
                }
            }
        }
        record.ownedSummons().clear();
    }

    /** A trial summon that outlived its phase - a restart, a pause, a crash - is refused as it loads. */
    @SubscribeEvent
    public static void onSummonJoin(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();
        if (!event.getLevel().isClientSide()
                && com.otectus.runic_gods.util.PersistentData.hasUUID(entity, SUMMON_OWNER)
                && !LIVE_SUMMONS.contains(entity.getUUID())) {
            event.setCanceled(true);
        }
    }

    /** Whether this entity is a summon of a trial phase that is running now. */
    public static boolean isLiveSummon(Entity entity) {
        return LIVE_SUMMONS.contains(entity.getUUID());
    }

    @Nullable
    private static ServerPlayer ownerOf(@Nullable MinecraftServer server, UUID ownerId) {
        ServerPlayer online = server == null ? null : server.getPlayerList().getPlayer(ownerId);
        if (online != null) {
            return online;
        }
        ServerPlayer tracked = OWNERS.get(ownerId);
        return tracked != null && !tracked.isRemoved() ? tracked : null;
    }

    @SubscribeEvent
    public static void onServerStopping(net.neoforged.neoforge.event.server.ServerStoppingEvent event) {
        LIVE_SUMMONS.clear();
        OWNERS.clear();
    }

    // --- Player lifecycle --------------------------------------------------------------------

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            restoreTrial(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            pauseForLogout(player);
            OWNERS.remove(player.getUUID());
        }
    }

    /** What a logout does to a running trial, under the configured policy. */
    public static void pauseForLogout(ServerPlayer player) {
        TrialRecord record = PlayerDivinityCapability.getOrCreate(player).getTrial();
        if (record == null || record.status() != TrialRecord.Status.ACTIVE) return;
        if (logoutPolicy() == TrialLogoutPolicy.FAIL) {
            completeTrial(player, false);
            return;
        }
        clearPhase(player, record);
        record.pause();
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        TrialRecord record = PlayerDivinityCapability.getOrCreate(player).getTrial();
        GodDefinition god = record == null ? null : resolve(record.abandonedGodId());
        if (record != null && god != null && record.status() == TrialRecord.Status.ACTIVE) {
            // Clear dimension-bound finale coordinates so ROUTE and ESCORT re-seed in the new dimension.
            record.data().remove("SeededRoute");
            record.data().remove("SeededRouteDim");
            record.data().remove("SeededRestX");
            record.data().remove("SeededRestZ");
            record.data().remove("SeededRestDim");
            restart(player, god, record, "runic_gods.trial.setback.dimension");
        }
    }

    /**
     * A login resumes a paused trial at the start of its phase, after a
     * telegraph (an ACTIVE record means the server stopped without a logout,
     * which is treated the same); turns a 0.2 trial flag into a paused record;
     * and clears a flag nothing can be rebuilt from, keeping god and favor.
     */
    public static void restoreTrial(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        TrialRecord record = data.getTrial();
        if (record == null && data.isInApostasyTrial()) {
            GodDefinition legacyGod = resolveTrialGod(data);
            if (legacyGod != null && classify(data, legacyGod, System.currentTimeMillis()) == TrialRestore.RESTORED) {
                record = new TrialRecord(UUID.randomUUID(), legacyGod.id().toString(), null, null,
                        RunicGodsDataManager.getSnapshot().generation(), finaleFor(legacyGod));
                record.enterPhase(data.getCurrentTrialPhase(), TELEGRAPH_TICKS);
                record.pause();
                data.setTrial(record);
                RunicGodsMod.LOGGER.info("Migrated the 0.2 apostasy trial of {} at phase {}",
                        player.getName().getString(), record.phase());
            }
        }
        if (record == null) {
            if (data.isInApostasyTrial()) {
                WorshipService.submit(WorshipRequest.clearTrial(player, WorshipCause.LOGIN));
                player.sendSystemMessage(Component.translatable("runic_gods.trial.orphan_cleared"));
                RunicGodsMod.LOGGER.warn("Cleared orphaned apostasy trial for player {}; god and favor kept",
                        player.getName().getString());
            }
            return;
        }
        if (record.status() == TrialRecord.Status.ACTIVE) {
            record.pause();
        }
        GodDefinition god = resolve(record.abandonedGodId());
        if (god == null || !canRun(god)) {
            if (record.status().live()) {
                suspend(player, data, record, god == null ? "god_missing" : "phase_missing");
            }
            return;
        }
        if (record.status() == TrialRecord.Status.PAUSED) {
            record.resume(TELEGRAPH_TICKS);
            syncFlags(data, record);
            player.sendSystemMessage(Component.translatable("runic_gods.trial.resumed", record.phase()));
            announcePhase(player, god, record);
        } else if (record.status() == TrialRecord.Status.RECOVERY_REQUIRED) {
            player.sendSystemMessage(Component.translatable("runic_gods.trial.recovery_required",
                    Component.translatable("runic_gods.trial.recovery.god_missing")).withStyle(ChatFormatting.RED));
        }
    }

    /** A real death - one no totem or revival cancelled - during an active trial. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.isCanceled()) return;
        LivingEntity victim = event.getEntity();
        if (victim instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            onPlayerDeath(player);
            return;
        }
        UUID summonOwner = com.otectus.runic_gods.util.PersistentData.getUUID(victim, SUMMON_OWNER);
        if (summonOwner == null) return;
        ServerPlayer owner = ownerOf(victim.level().getServer(), summonOwner);
        TrialRecord record = owner == null ? null : PlayerDivinityCapability.getOrCreate(owner).getTrial();
        if (record != null && record.status() == TrialRecord.Status.ACTIVE && record.phase() == 3
                && record.data().hasUUID("Champion") && record.data().getUUID("Champion").equals(victim.getUUID())) {
            record.data().putBoolean("ChampionFell", true);
        }
    }

    public static void onPlayerDeath(ServerPlayer player) {
        TrialRecord record = PlayerDivinityCapability.getOrCreate(player).getTrial();
        if (record == null || record.status() != TrialRecord.Status.ACTIVE) return;
        if (FaithPolicy.current().classicDepartures()) {
            completeTrial(player, false);
            return;
        }
        // Adventurer: the phase starts over after the respawn, behind a longer telegraph.
        record.died();
        clearPhase(player, record);
        record.restartPhase(TELEGRAPH_TICKS * 2);
        player.sendSystemMessage(Component.translatable("runic_gods.trial.death_restart").withStyle(ChatFormatting.GRAY));
    }

    // --- Finale objectives -------------------------------------------------------------------

    @Nullable
    private static TrialRecord finaleOf(@Nullable Entity entity, TrialFinale finale) {
        if (!(entity instanceof ServerPlayer player) || player instanceof FakePlayer) return null;
        TrialRecord record = PlayerDivinityCapability.getOrCreate(player).getTrial();
        if (record == null || record.status() != TrialRecord.Status.ACTIVE || record.phase() != 3
                || record.warmupTicks() > 0 || record.finale() != finale
                || !record.data().getBoolean("FinaleBegun")) return null;
        return record;
    }

    /** Viren's grove: each distinct sapling or flower set in soil counts once. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled()) return;
        TrialRecord record = finaleOf(event.getEntity(), TrialFinale.GROVE);
        if (record == null) return;
        BlockState placed = event.getPlacedBlock();
        BlockState below = event.getLevel().getBlockState(event.getPos().below());
        if ((placed.is(BlockTags.SAPLINGS) || placed.is(BlockTags.FLOWERS))
                && (below.is(BlockTags.DIRT) || below.is(NaturalGroundTag.KEY))) {
            notePlanting(record, event.getPos());
        }
    }

    /** Lazy holder so unit tests that touch ApostasyTrialManager before Bootstrap do not initialize Registries. */
    private static final class NaturalGroundTag {
        static final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> KEY =
                net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
                        ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "natural_ground"));
    }

    /**
     * Meridian's edict: during the finale, striking anything that has not
     * struck you (or is not hunting you) breaks it. The escorted soul and the
     * mended construct are also safe from their own escort's swing.
     */
    @SubscribeEvent
    public static void onAttack(LivingIncomingDamageEvent event) {
        Entity attacker = event.getSource().getEntity();
        LivingEntity target = event.getEntity();
        UUID summonOwner = attacker instanceof ServerPlayer && (target instanceof Allay || target instanceof IronGolem)
                ? com.otectus.runic_gods.util.PersistentData.getUUID(target, SUMMON_OWNER)
                : null;
        if (attacker instanceof ServerPlayer owner && summonOwner != null && summonOwner.equals(owner.getUUID())) {
            event.setCanceled(true);
            return;
        }
        TrialRecord record = finaleOf(attacker, TrialFinale.EDICT);
        if (record == null) return;
        ServerPlayer player = (ServerPlayer) attacker;
        boolean provoked = player.getLastHurtByMob() == target
                || (target instanceof Mob mob && mob.getTarget() == player);
        if (!provoked) {
            record.data().putBoolean("EdictBroken", true);
        }
    }

    // --- Shared ------------------------------------------------------------------------------

    private static void syncFlags(PlayerDivinityData data, TrialRecord record) {
        data.setInApostasyTrial(record.status().live());
        data.setCurrentTrialPhase(record.phase());
        data.setTrialPhaseStartMs(System.currentTimeMillis());
    }

    @Nullable
    static GodDefinition resolve(@Nullable String godId) {
        if (godId == null) return null;
        return RunicIds.tryResolve(godId, RunicGodsMod.MODID).map(id -> RunicGodsDataManager.getGods().get(id)).orElse(null);
    }

    public static TrialLogoutPolicy logoutPolicy() {
        try {
            return RunicGodsConfig.SERVER.trialLogoutPolicy.get();
        } catch (RuntimeException e) {
            return TrialLogoutPolicy.PAUSE;
        }
    }

    /** What a persisted 0.2 trial flag can still be turned back into. */
    public enum TrialRestore {
        /** No trial flag is set. */
        NONE,
        /** Enough survived to rebuild the live record. */
        RESTORED,
        /** The flag names a trial nothing can finish. */
        ORPHANED
    }

    /**
     * Decides what a persisted trial flag means. A live 0.3 record decides for
     * itself; a bare 0.2 flag must name a god and a phase that still exist.
     */
    public static TrialRestore classify(PlayerDivinityData data, @Nullable GodDefinition god, long nowMs) {
        if (data.getTrial() != null && data.getTrial().status().live()) {
            return god == null ? TrialRestore.ORPHANED : TrialRestore.RESTORED;
        }
        if (!data.isInApostasyTrial()) {
            return TrialRestore.NONE;
        }
        if (god == null) {
            return TrialRestore.ORPHANED;
        }
        int phase = data.getCurrentTrialPhase();
        if (phase < 1 || phase > 3 || god.apostasy().trials().getPhase(phase) == null) {
            return TrialRestore.ORPHANED;
        }
        long startMs = data.getTrialPhaseStartMs();
        if (startMs <= 0L || startMs > nowMs) {
            return TrialRestore.ORPHANED;
        }
        return TrialRestore.RESTORED;
    }

    /** The god a trial belongs to: the record's, else the one being abandoned, else the binding. */
    @Nullable
    public static GodDefinition resolveTrialGod(PlayerDivinityData data) {
        if (data.getTrial() != null) {
            return resolve(data.getTrial().abandonedGodId());
        }
        return resolve(data.getLastAbandonedGodId() != null ? data.getLastAbandonedGodId() : data.getChosenGodId());
    }

    /** Whether the online player with this id has a trial running right now. */
    public static boolean isInTrial(UUID playerId) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        ServerPlayer player = server == null ? null : server.getPlayerList().getPlayer(playerId);
        return player != null && isInTrial(player);
    }

    public static boolean isInTrial(ServerPlayer player) {
        TrialRecord record = PlayerDivinityCapability.getOrCreate(player).getTrial();
        return record != null && record.status() == TrialRecord.Status.ACTIVE;
    }

    public static int getCurrentPhase(ServerPlayer player) {
        TrialRecord record = PlayerDivinityCapability.getOrCreate(player).getTrial();
        return record == null ? 0 : record.phase();
    }

    /** Trials of the players online now. */
    public static int getActiveTrialCount(MinecraftServer server) {
        int count = 0;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (isInTrial(player)) count++;
        }
        return count;
    }
}
