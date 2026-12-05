package com.otectus.runic_gods.worldstate;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.BossSpawnAnimationHandler;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.compat.BrassAmberBattletowersCompat;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.compat.TowerType;
import com.otectus.runic_gods.monument.MonumentGestures;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID)
public class RespawnTickHandler {
    private static int tickCounter = 0;
    private static final int CHECK_INTERVAL = 200; // Every 10 seconds

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (++tickCounter < CHECK_INTERVAL) return;
        tickCounter = 0;

        if (!RunicGodsConfig.COMMON.bossesEnabled.get()) return;

        MinecraftServer server = event.getServer();
        if (server == null) return;

        GodWorldState state = GodWorldState.get(server);

        for (TowerAssignment record : List.copyOf(state.getAllArenas())) {
            if (record.bossAlive() || !record.respawns()) continue;

            // Each tower runs on its own dimension's clock, not the overworld's
            ServerLevel recordLevel = resolveLevel(server, record);
            if (recordLevel == null) continue;
            long gameTime = recordLevel.getGameTime();

            // A tower whose avatar already fell but whose BrassAmber obelisk never heard of it
            // (any 0.3.0 world, or an obelisk not loaded at the time) is told now, before its
            // avatar is allowed back.
            if (record.lastKilledTime() > 0 && record.source() == TowerAssignment.Source.BATTLETOWER
                    && ModList.get().isLoaded(TowerType.BABT_MODID)) {
                // The obelisk shares the summit's chunk column. Until that chunk's entities are in,
                // a missing obelisk proves nothing, and the avatar must not come back early.
                if (!recordLevel.areEntitiesLoaded(ChunkPos.asLong(record.center()))) continue;
                if (settlePastConquest(state, recordLevel, record)) continue;
            }

            // Phase 1: Respawn timer elapsed — mark as awaiting player proximity
            if (!record.awaitingPlayerSpawn()
                    && record.respawnDueTime() > 0
                    && gameTime >= record.respawnDueTime()) {
                state.putArena(record.withAwaitingPlayerSpawn(true));
                RunicGodsMod.LOGGER.debug("Arena {} ({}) is now awaiting player proximity to spawn",
                        record.arenaId(), record.godId());
                continue;
            }

            // Phase 2: Awaiting player — check if a player is near the tower
            if (record.awaitingPlayerSpawn()) {
                tryTriggerSpawn(state, recordLevel, record);
            }
        }
    }

    /**
     * The level a tower record lives in, or null when the id is malformed or
     * that dimension is not loaded on this server.
     */
    @Nullable
    public static ServerLevel resolveLevel(MinecraftServer server, TowerAssignment record) {
        ResourceLocation dimId = RunicIds.tryResolve(record.dimension(), "minecraft").orElse(null);
        if (dimId == null) {
            RunicGodsMod.LOGGER.warn("Tower assignment has malformed dimension id: {}", record.dimension());
            return null;
        }
        ResourceKey<Level> dimKey = ResourceKey.create(Registries.DIMENSION, dimId);
        return server.getLevel(dimKey);
    }

    /**
     * Tells a defeated tower's obelisk of the defeat once a challenger is near,
     * hands that player the guardian drop the tower never gave, and retires the
     * arena if the tower comes down.
     *
     * @return true when the arena was retired
     */
    private static boolean settlePastConquest(GodWorldState state, ServerLevel level, TowerAssignment record) {
        if (record.source() != TowerAssignment.Source.BATTLETOWER || !level.isLoaded(record.center())) return false;
        ServerPlayer challenger = challengerNear(level, record.center());
        if (challenger == null) return false;
        return settlePastConquest(state, level, record, challenger);
    }

    /** {@link #settlePastConquest(GodWorldState, ServerLevel, TowerAssignment)} for a known challenger. */
    public static boolean settlePastConquest(GodWorldState state, ServerLevel level, TowerAssignment record,
                                             ServerPlayer challenger) {
        if (record.source() != TowerAssignment.Source.BATTLETOWER || record.lastKilledTime() <= 0) return false;
        BrassAmberBattletowersCompat.Conquest conquest = BrassAmberBattletowersCompat.conquer(level, record);
        if (!conquest.found()) return false;
        if (conquest.firstNotice() && conquest.tower() != null) {
            Item eye = ForgeRegistries.ITEMS.getValue(conquest.tower().guardianEyeItem());
            if (eye != null && eye != Items.AIR) {
                ItemStack stack = new ItemStack(eye);
                if (!challenger.getInventory().add(stack)) challenger.drop(stack, false);
            }
            challenger.sendSystemMessage(Component.translatable(conquest.collapses()
                            ? "runic_gods.tower.conquered.collapse" : "runic_gods.tower.conquered.stands",
                    MonumentGestures.godName(record.godId())).withStyle(ChatFormatting.GOLD));
        }
        if (conquest.collapses()) {
            if (state.getArena(record.arenaId()).isPresent()) {
                state.removeArena(record.arenaId());
                RunicGodsMod.LOGGER.info("[RunicGods] Arena {} ({}) retired: its tower was conquered",
                        record.arenaId(), record.godId());
            }
            return true;
        }
        return false;
    }

    /** A survival or adventure player within the spawn trigger range of {@code center}, or null. */
    @Nullable
    private static ServerPlayer challengerNear(ServerLevel level, BlockPos center) {
        double triggerRange = RunicGodsConfig.COMMON.bossSpawnTriggerRange.get();
        double triggerRangeSq = triggerRange * triggerRange;
        for (ServerPlayer player : level.players()) {
            // Spectators and creative players watch; they do not call an avatar down.
            if (!player.isAlive() || player.isSpectator() || player.isCreative()) continue;
            if (player.blockPosition().distSqr(center) <= triggerRangeSq) return player;
        }
        return null;
    }

    private static void tryTriggerSpawn(GodWorldState state, ServerLevel level,
                                        TowerAssignment record) {
        BlockPos center = record.center();
        if (!level.isLoaded(center)) return;

        if (challengerNear(level, center) == null) return;

        // Verify god definition still exists
        GodDefinition god = RunicIds.tryResolve(record.godId(), RunicGodsMod.MODID)
                .map(id -> RunicGodsDataManager.getGods().get(id))
                .orElse(null);
        if (god == null) {
            RunicGodsMod.LOGGER.warn("Cannot spawn boss for {}: god definition not found", record.godId());
            return;
        }

        // Begin the dramatic spawn sequence; only commit if the boss really joined.
        Optional<UUID> bossUUID = BossSpawnAnimationHandler.beginSpawnSequence(level, record);
        if (bossUUID.isEmpty()) {
            // Leave awaitingPlayerSpawn set so the next interval retries.
            RunicGodsMod.LOGGER.warn("Boss spawn for {} failed to join the level; will retry",
                    record.godId());
            return;
        }
        state.putArena(record.markAlive(bossUUID.get()));
        MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.BossSpawnedEvent(record.godId(), center));
    }
}
