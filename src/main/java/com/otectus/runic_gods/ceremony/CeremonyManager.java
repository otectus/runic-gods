package com.otectus.runic_gods.ceremony;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.animation.PlayerAnimationType;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.content.SacredBrazierBlock;
import com.otectus.runic_gods.network.CeremonySyncPacket;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.network.PlayerAnimationPacket;
import com.otectus.runic_gods.vfx.CosmeticBursts;
import com.otectus.runic_gods.vfx.CosmeticCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative staged in-world ceremony engine.
 * Gives rituals, consecrated offerings, weapon attunements, and sanctuary rites
 * a tactile, deliberate in-world sequence: orbiting offering visuals, sequential
 * nearby brazier ignition, ascending harmonic chimes, and playerAnimator poses,
 * with clean cancellation and zero duplication on movement, disconnect, or death.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class CeremonyManager {

    private static final double MAX_DISTANCE_SQ = 6.5 * 6.5;

    public record ActiveCeremony(
            String key,
            UUID playerId,
            ResourceKey<Level> dimension,
            BlockPos altarPos,
            String godId,
            ItemStack displayStack,
            int totalTicks,
            List<BlockPos> braziers,
            Runnable onComplete,
            @Nullable Runnable onCancel
    ) {
    }

    private static final class Running {
        final ActiveCeremony spec;
        final WeakReference<ServerPlayer> playerRef;
        int elapsed;
        int stageSent;

        Running(ActiveCeremony spec, ServerPlayer player) {
            this.spec = spec;
            this.playerRef = new WeakReference<>(player);
        }
    }

    private static final Map<String, Running> BY_ALTAR = new ConcurrentHashMap<>();
    private static final Map<UUID, String> BY_PLAYER = new ConcurrentHashMap<>();

    private CeremonyManager() {
    }

    public static String altarKey(ResourceKey<Level> dim, BlockPos pos) {
        return dim.location() + "|" + pos.asLong();
    }

    public static int configuredDurationTicks() {
        try {
            return Math.max(0, RunicGodsConfig.SERVER.ceremonyDurationTicks.get());
        } catch (RuntimeException e) {
            return 60;
        }
    }

    public static boolean isBusy(ResourceKey<Level> dim, BlockPos pos) {
        return BY_ALTAR.containsKey(altarKey(dim, pos));
    }

    public static boolean isPlayerInCeremony(UUID playerId) {
        return BY_PLAYER.containsKey(playerId);
    }

    /**
     * Begins a staged in-world ceremony at {@code altarPos}. When configured duration
     * is 0 (instant mode), completes synchronously immediately.
     */
    public static boolean begin(ServerPlayer player, BlockPos altarPos, String godId,
                                ItemStack displayStack, int durationTicks,
                                Runnable onComplete, @Nullable Runnable onCancel) {
        ServerLevel level = player.serverLevel();
        String key = altarKey(level.dimension(), altarPos);
        if (BY_ALTAR.containsKey(key)) {
            player.displayClientMessage(Component.translatable("runic_gods.ceremony.altar_busy")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        if (BY_PLAYER.containsKey(player.getUUID())) {
            player.displayClientMessage(Component.translatable("runic_gods.ceremony.already_active")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        if (durationTicks <= 0) {
            onComplete.run();
            return true;
        }
        List<BlockPos> braziers = findBraziers(level, altarPos, 6);
        ActiveCeremony spec = new ActiveCeremony(key, player.getUUID(), level.dimension(), altarPos.immutable(),
                godId, displayStack.copyWithCount(1), durationTicks, braziers, onComplete, onCancel);
        Running running = new Running(spec, player);
        BY_ALTAR.put(key, running);
        BY_PLAYER.put(player.getUUID(), key);

        broadcast(level, spec, 0, true);
        ModNetwork.sendToTrackingAndSelf(player, new PlayerAnimationPacket(
                player.getUUID(), PlayerAnimationType.OFFERING_PRESENT, PlayerAnimationPacket.Action.PLAY));
        level.playSound(null, altarPos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8f, 0.9f);
        player.displayClientMessage(Component.translatable("runic_gods.ceremony.begun")
                .withStyle(ChatFormatting.GOLD), true);
        return true;
    }

    public static void cancelForAltar(Level level, BlockPos pos) {
        Running running = BY_ALTAR.remove(altarKey(level.dimension(), pos));
        if (running == null) return;
        BY_PLAYER.remove(running.spec.playerId());
        if (level instanceof ServerLevel serverLevel) {
            broadcast(serverLevel, running.spec, running.elapsed, false);
        }
        if (running.spec.onCancel() != null) {
            running.spec.onCancel().run();
        }
    }

    public static void cancelForPlayer(UUID playerId, @Nullable MinecraftServer server) {
        String key = BY_PLAYER.remove(playerId);
        if (key == null) return;
        Running running = BY_ALTAR.remove(key);
        if (running == null) return;
        if (server != null) {
            ServerLevel level = server.getLevel(running.spec.dimension());
            if (level != null) {
                broadcast(level, running.spec, running.elapsed, false);
            }
        }
        if (running.spec.onCancel() != null) {
            running.spec.onCancel().run();
        }
    }

    public static void clearAll() {
        BY_ALTAR.clear();
        BY_PLAYER.clear();
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || BY_ALTAR.isEmpty()) return;
        MinecraftServer server = event.getServer();
        Iterator<Map.Entry<String, Running>> it = BY_ALTAR.entrySet().iterator();
        while (it.hasNext()) {
            Running running = it.next().getValue();
            ActiveCeremony spec = running.spec;
            ServerLevel level = server.getLevel(spec.dimension());
            ServerPlayer player = server.getPlayerList().getPlayer(spec.playerId());
            if (player == null) {
                ServerPlayer fallback = running.playerRef.get();
                if (fallback != null && !fallback.isRemoved() && fallback.isAlive() && fallback.level() == level) {
                    player = fallback;
                }
            }
            if (level == null || player == null || !player.isAlive()
                    || player.level() != level
                    || !level.isLoaded(spec.altarPos())
                    || !isCeremonyAnchor(level, spec.altarPos())
                    || player.position().distanceToSqr(Vec3.atCenterOf(spec.altarPos())) > MAX_DISTANCE_SQ) {
                it.remove();
                BY_PLAYER.remove(spec.playerId());
                if (level != null) {
                    broadcast(level, spec, running.elapsed, false);
                }
                if (player != null && player.isAlive()) {
                    player.displayClientMessage(Component.translatable("runic_gods.ceremony.interrupted")
                            .withStyle(ChatFormatting.RED), true);
                }
                if (spec.onCancel() != null) {
                    spec.onCancel().run();
                }
                continue;
            }

            running.elapsed++;
            int stage = (running.elapsed * 4) / Math.max(1, spec.totalTicks());
            if (stage > running.stageSent && stage <= 3) {
                running.stageSent = stage;
                igniteStageBrazier(level, spec, stage - 1);
                float pitch = 0.95f + stage * 0.15f;
                level.playSound(null, spec.altarPos(), SoundEvents.AMETHYST_BLOCK_CHIME,
                        SoundSource.BLOCKS, 0.7f, pitch);
                CosmeticBursts.burst(level, CosmeticCategory.RITUAL, spec.altarPos().hashCode() + stage,
                        ParticleTypes.END_ROD, Vec3.atCenterOf(spec.altarPos()).add(0, 1.3, 0), 8, 0.6, 0.03);
                broadcast(level, spec, running.elapsed, true);
            }

            if (running.elapsed >= spec.totalTicks()) {
                it.remove();
                BY_PLAYER.remove(spec.playerId());
                broadcast(level, spec, spec.totalTicks(), false);
                CosmeticBursts.burst(level, CosmeticCategory.RITUAL, spec.altarPos().hashCode(),
                        ParticleTypes.ENCHANT, Vec3.atCenterOf(spec.altarPos()).add(0, 1.4, 0), 22, 0.8, 0.06);
                level.playSound(null, spec.altarPos(), SoundEvents.BEACON_POWER_SELECT,
                        SoundSource.BLOCKS, 0.75f, 1.35f);
                try {
                    spec.onComplete().run();
                } catch (RuntimeException e) {
                    RunicGodsMod.LOGGER.error("Ceremony completion failed at {}", spec.altarPos(), e);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelForPlayer(player.getUUID(), player.getServer());
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelForPlayer(player.getUUID(), player.getServer());
        }
    }

    @SubscribeEvent
    public static void onPlayerDeath(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelForPlayer(player.getUUID(), player.getServer());
        }
    }

    private static boolean isCeremonyAnchor(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.isAir()) return false;
        var block = state.getBlock();
        return block instanceof com.otectus.runic_gods.content.SacredAltarBlock
                || block instanceof com.otectus.runic_gods.content.MonumentBlock;
    }

    private static List<BlockPos> findBraziers(ServerLevel level, BlockPos center, int radius) {
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-radius, -2, -radius), center.offset(radius, 2, radius))) {
            if (level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof SacredBrazierBlock) {
                found.add(pos.immutable());
                if (found.size() >= 8) break;
            }
        }
        return found;
    }

    private static void igniteStageBrazier(ServerLevel level, ActiveCeremony spec, int index) {
        if (spec.braziers().isEmpty()) return;
        for (int i = index; i < spec.braziers().size(); i += 3) {
            BlockPos pos = spec.braziers().get(i);
            if (!level.isLoaded(pos)) continue;
            var state = level.getBlockState(pos);
            if (state.getBlock() instanceof SacredBrazierBlock brazier) {
                brazier.ignite(level, pos, state);
            }
        }
    }

    private static void broadcast(ServerLevel level, ActiveCeremony spec, int elapsed, boolean active) {
        CeremonySyncPacket pkt = new CeremonySyncPacket(
                spec.altarPos(), spec.godId(), spec.displayStack(), elapsed, spec.totalTicks(), active);
        for (ServerPlayer watcher : level.players()) {
            if (watcher.blockPosition().distSqr(spec.altarPos()) <= 64 * 64) {
                ModNetwork.sendToPlayer(watcher, pkt);
            }
        }
    }
}
