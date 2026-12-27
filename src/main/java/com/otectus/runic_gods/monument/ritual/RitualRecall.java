package com.otectus.runic_gods.monument.ritual;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The away-from-the-monument half of rituals, triggered by sneak-using the
 * ritual relic (a deity sigil or the god's locator) in the air: return to a
 * Timeline Swap or Ledger Mark anchor once, or end a Wild Pact early.
 *
 * Returns are real teleports: they post {@link EntityTeleportEvent} so claims,
 * vows and other mods can refuse them, and they only land on a standing spot
 * that is clear. Inventory and world are never touched. Also keeps the short
 * health history Rewind Tax reads.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class RitualRecall {

    /** Thirty one-second samples of each player's health, for Rewind Tax. */
    private static final int HISTORY = 30;
    private static final Map<UUID, float[]> HEALTH = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> CURSOR = new ConcurrentHashMap<>();

    private RitualRecall() {
    }

    /**
     * Handles a sneak-use of the relic in the air. Returns true when it did
     * something, so the item's own use (locating, summoning) does not also run.
     */
    public static boolean tryUse(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null) {
            return false;
        }
        RitualState state = data.getRituals();
        long now = player.serverLevel().getServer().overworld().getGameTime();
        if (state.pact() != null) {
            endPact(player, state, true);
            return true;
        }
        RitualState.Anchor anchor = state.anchor();
        if (anchor == null || now > anchor.expiresTick()) {
            if (anchor != null) {
                state.setAnchor(null);
            }
            return false;
        }
        if (anchor.armed()) {
            player.displayClientMessage(Component.translatable("runic_gods.ritual.ledger_mark.armed")
                    .withStyle(ChatFormatting.GRAY), true);
            return true;
        }
        if (!player.level().dimension().location().toString().equals(anchor.dimension())) {
            player.displayClientMessage(Component.translatable("runic_gods.ritual.recall.other_dimension")
                    .withStyle(ChatFormatting.RED), true);
            return true;
        }
        Vec3 spot = safeSpot(player.serverLevel(), player, new Vec3(anchor.x(), anchor.y(), anchor.z()));
        if (spot == null) {
            player.displayClientMessage(Component.translatable("runic_gods.ritual.recall.unsafe")
                    .withStyle(ChatFormatting.RED), true);
            return true;
        }
        EntityTeleportEvent teleport = new EntityTeleportEvent(player, spot.x, spot.y, spot.z);
        if (NeoForge.EVENT_BUS.post(teleport).isCanceled()) {
            player.displayClientMessage(Component.translatable("runic_gods.ritual.recall.blocked")
                    .withStyle(ChatFormatting.RED), true);
            return true;
        }
        state.setAnchor(null);
        player.teleportTo(teleport.getTargetX(), teleport.getTargetY(), teleport.getTargetZ());
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT,
                SoundSource.PLAYERS, 0.8f, 1.2f);
        player.displayClientMessage(Component.translatable(anchor.kind() == RitualState.Anchor.Kind.TIMELINE
                ? "runic_gods.ritual.timeline_swap.returned" : "runic_gods.ritual.ledger_mark.returned")
                .withStyle(ChatFormatting.AQUA), true);
        return true;
    }

    /** The first clear standing spot at or near {@code target}, searching up and down a few blocks. */
    @Nullable
    static Vec3 safeSpot(ServerLevel level, ServerPlayer player, Vec3 target) {
        BlockPos base = BlockPos.containing(target);
        if (!level.getWorldBorder().isWithinBounds(base)) {
            return null;
        }
        level.getChunk(base);
        for (int dy = 0; dy <= 8; dy++) {
            for (int sign : new int[]{1, -1}) {
                BlockPos feet = base.above(dy * sign);
                if (feet.getY() <= level.getMinBuildHeight() || feet.getY() >= level.getMaxBuildHeight() - 2) {
                    continue;
                }
                Vec3 at = new Vec3(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
                AABB box = player.getDimensions(player.getPose()).makeBoundingBox(at);
                boolean floor = level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), net.minecraft.core.Direction.UP);
                if (floor && level.noCollision(player, box) && !level.containsAnyLiquid(box)) {
                    return at;
                }
                if (dy == 0) {
                    break;
                }
            }
        }
        return null;
    }

    static void endPact(ServerPlayer player, RitualState state, boolean early) {
        RitualState.Pact pact = state.pact();
        state.setPact(null);
        if (pact == null) {
            return;
        }
        for (String entry : pact.effects()) {
            String[] parts = entry.split("@");
            ResourceLocation id = ResourceLocation.tryParse(parts[0]);
            var holderOpt = id == null ? java.util.Optional.<net.minecraft.core.Holder.Reference<MobEffect>>empty()
                    : BuiltInRegistries.MOB_EFFECT.getHolder(id);
            MobEffectInstance active = holderOpt.map(player::getEffect).orElse(null);
            if (active != null && parts.length == 2 && active.getAmplifier() == Integer.parseInt(parts[1])) {
                player.removeEffect(holderOpt.get());
            }
        }
        if (early) {
            player.displayClientMessage(Component.translatable("runic_gods.ritual.wild_pact.ended")
                    .withStyle(ChatFormatting.GRAY), true);
        }
    }

    /** Ledger Mark: the armed mark records where its bearer falls. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        RitualState.Anchor anchor = data.getRituals().anchor();
        long now = player.serverLevel().getServer().overworld().getGameTime();
        if (anchor != null && anchor.kind() == RitualState.Anchor.Kind.LEDGER && anchor.armed() && now <= anchor.expiresTick()) {
            data.getRituals().setAnchor(new RitualState.Anchor(RitualState.Anchor.Kind.LEDGER,
                    player.level().dimension().location().toString(), player.getX(), player.getY(), player.getZ(),
                    now + 20L * 600L, false));
        }
        data.getRituals().setPact(null);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || player.tickCount % 20 != 0) {
            return;
        }
        float[] history = HEALTH.computeIfAbsent(player.getUUID(), id -> new float[HISTORY]);
        int cursor = CURSOR.merge(player.getUUID(), 1, (a, b) -> (a + b) % HISTORY);
        history[cursor] = player.getHealth();

        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        long now = player.serverLevel().getServer().overworld().getGameTime();
        RitualState state = data.getRituals();
        if (state.pact() != null && now >= state.pact().endsTick()) {
            endPact(player, state, false);
        }
        if (state.anchor() != null && now > state.anchor().expiresTick()) {
            state.setAnchor(null);
        }
        if (state.task() != null && now > state.task().deadlineTick()) {
            player.sendSystemMessage(Component.translatable("runic_gods.ritual.task.expired")
                    .withStyle(ChatFormatting.GRAY));
            state.setTask(null);
        }
    }

    /** The highest health this player had in the last thirty seconds. */
    static float recentPeakHealth(ServerPlayer player) {
        float[] history = HEALTH.get(player.getUUID());
        float peak = player.getHealth();
        if (history != null) {
            for (float value : history) {
                peak = Math.max(peak, value);
            }
        }
        return Math.min(peak, player.getMaxHealth());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        HEALTH.remove(event.getEntity().getUUID());
        CURSOR.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        HEALTH.clear();
        CURSOR.clear();
    }
}
