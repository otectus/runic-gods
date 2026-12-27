package com.otectus.runic_gods.rivalry;

import net.minecraft.core.registries.BuiltInRegistries;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.effect.OwnedEffectLedger;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Executes LEGACY divine events and manages their effects on players.
 *
 * Every debuff is an {@link OwnedEffectLedger} lease under
 * {@link OwnedEffectLedger#SOURCE_RIVALRY}, released when the event expires,
 * so a potion the player drank is never removed with it. A faith test applies
 * the pressuring god's authored {@code rival_pressure} effects when it has
 * any. Bad Omen, which would start a raid, is only ever applied when
 * {@code legacyRaidOmen} is on. A cancellable {@link RunicGodsEvents.RivalPressureEvent}
 * fires first, so a pack can veto, soften or extend an event.
 */
public class EventExecutor {

    // Track active effects per event for cleanup
    private static final Map<UUID, EventEffects> activeEffects = new ConcurrentHashMap<>();

    private record EventEffects(DivineEvent event) {}

    /**
     * Execute a divine event, applying its effects to affected players.
     */
    public static void execute(MinecraftServer server, DivineEvent event) {
        if (NeoForge.EVENT_BUS.post(new RunicGodsEvents.RivalPressureEvent(event.sourceGodId().toString(),
                event.targetGodId().toString(), event.type().name().toLowerCase(Locale.ROOT),
                event.severity().name().toLowerCase(Locale.ROOT), List.copyOf(event.affectedPlayers()))).isCanceled()) {
            RunicGodsMod.LOGGER.info("Divine event {} was cancelled by a listener", event.eventId());
            return;
        }
        RunicGodsMod.LOGGER.info("Executing divine event: {} (type: {}, severity: {})",
                event.eventId(), event.type(), event.severity());

        GodDefinition sourceGod = RunicGodsDataManager.getGods().get(event.sourceGodId());
        GodDefinition targetGod = RunicGodsDataManager.getGods().get(event.targetGodId());

        String sourceGodName = sourceGod != null ? sourceGod.displayName() : event.sourceGodId().toString();
        String targetGodName = targetGod != null ? targetGod.displayName() : event.targetGodId().toString();

        for (UUID playerId : event.affectedPlayers()) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player != null) {
                executeForPlayer(player, event, sourceGod, sourceGodName, targetGodName);
            }
        }

        activeEffects.put(event.eventId(), new EventEffects(event));
    }

    private static void executeForPlayer(ServerPlayer player, DivineEvent event,
                                          GodDefinition sourceGod, String sourceGodName, String targetGodName) {
        float intensity = event.severity().getIntensity();
        int durationTicks = (int) Math.max(20L, (event.expiresTimeMs() - System.currentTimeMillis()) / 50);

        switch (event.type()) {
            case OMEN -> {
                announce(player, "omen", Component.translatable("runic_gods.rivalry.omen."
                        + event.severity().name().toLowerCase(Locale.ROOT), sourceGodName, targetGodName),
                        severityColor(event.severity()));
                playOmenSound(player, event.severity());
                spawnEventParticles(player, sourceGod, event);
            }

            case FAITH_TEST -> {
                announce(player, "faith_test", Component.translatable("runic_gods.rivalry.faith_test", sourceGodName),
                        ChatFormatting.YELLOW);
                playOmenSound(player, event.severity());
                spawnEventParticles(player, sourceGod, event);
                List<MobEffectInstance> authored = authoredEffects(sourceGod, durationTicks);
                if (authored.isEmpty()) {
                    lease(player, new MobEffectInstance(MobEffects.WEAKNESS, durationTicks, (int) (intensity * 2), true, true, true));
                } else {
                    authored.forEach(effect -> lease(player, effect));
                }
            }

            case DIVINE_TRIAL -> {
                announce(player, "trial", Component.translatable("runic_gods.rivalry.trial", sourceGodName),
                        ChatFormatting.RED);
                playDramaticSound(player);
                spawnEventParticles(player, sourceGod, event);
                // Apply multiple debuffs based on severity
                int amplifier = (int) (intensity * 3);
                lease(player, new MobEffectInstance(MobEffects.WEAKNESS, durationTicks, amplifier, true, true, true));
                if (intensity >= 0.3f) {
                    lease(player, new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, durationTicks, 0, true, true, true));
                }
                if (intensity >= 0.5f) {
                    lease(player, new MobEffectInstance(MobEffects.UNLUCK, durationTicks, 0, true, true, true));
                }
            }

            case RIVAL_CURSE -> {
                announce(player, "curse", Component.translatable("runic_gods.rivalry.curse", sourceGodName),
                        ChatFormatting.LIGHT_PURPLE);
                playDramaticSound(player);
                spawnEventParticles(player, sourceGod, event);
                int amplifier = (int) (intensity * 2);
                lease(player, new MobEffectInstance(MobEffects.UNLUCK, durationTicks, amplifier, true, true, true));
                if (raidOmen()) {
                    lease(player, new MobEffectInstance(MobEffects.BAD_OMEN, durationTicks, 0, true, true, true));
                }
            }

            case DIVINE_MANIFESTATION -> {
                announce(player, "manifestation", Component.translatable("runic_gods.rivalry.manifestation", sourceGodName),
                        ChatFormatting.WHITE);
                playDramaticSound(player);
                spawnEventParticles(player, sourceGod, event);
                lease(player, new MobEffectInstance(MobEffects.GLOWING, durationTicks / 2, 0, true, true, true));
            }
        }
    }

    /** A god's authored {@code rival_pressure.primary.effects}, for its faith tests; Bad Omen only when allowed. */
    public static List<MobEffectInstance> authoredEffects(GodDefinition god, int maxTicks) {
        List<MobEffectInstance> effects = new ArrayList<>();
        if (god == null || god.rivalPressure() == null || !god.rivalPressure().has("primary")
                || !god.rivalPressure().get("primary").isJsonObject()) {
            return effects;
        }
        JsonObject primary = god.rivalPressure().getAsJsonObject("primary");
        if (!primary.has("effects") || !primary.get("effects").isJsonArray()) {
            return effects;
        }
        JsonArray array = primary.getAsJsonArray("effects");
        for (int i = 0; i < Math.min(8, array.size()); i++) {
            JsonElement element = array.get(i);
            if (!element.isJsonObject()) continue;
            JsonObject entry = element.getAsJsonObject();
            ResourceLocation id = entry.has("effect_id") ? ResourceLocation.tryParse(entry.get("effect_id").getAsString()) : null;
            var holderOpt = id == null ? java.util.Optional.<net.minecraft.core.Holder.Reference<MobEffect>>empty()
                    : BuiltInRegistries.MOB_EFFECT.getHolder(id);
            if (holderOpt.isEmpty() || (holderOpt.get().is(MobEffects.BAD_OMEN) && !raidOmen())) continue;
            int amplifier = entry.has("amplifier") ? Math.max(0, Math.min(4, entry.get("amplifier").getAsInt())) : 0;
            int ticks = entry.has("duration_seconds") ? Math.max(20, entry.get("duration_seconds").getAsInt() * 20) : maxTicks;
            effects.add(new MobEffectInstance(holderOpt.get(), Math.min(ticks, Math.max(20, maxTicks)), amplifier, true, true, true));
        }
        return effects;
    }

    private static void lease(ServerPlayer player, MobEffectInstance effect) {
        OwnedEffectLedger.apply(player, OwnedEffectLedger.SOURCE_RIVALRY, effect);
    }

    static boolean raidOmen() {
        try {
            return RunicGodsConfig.SERVER.legacyRaidOmen.get();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static ChatFormatting severityColor(DivineEvent.EventSeverity severity) {
        return switch (severity) {
            case MINOR -> ChatFormatting.GRAY;
            case MODERATE -> ChatFormatting.YELLOW;
            case MAJOR -> ChatFormatting.GOLD;
            case LEGENDARY -> ChatFormatting.RED;
        };
    }

    private static void announce(ServerPlayer player, String kind, Component message, ChatFormatting color) {
        player.sendSystemMessage(Component.translatable("runic_gods.rivalry.prefix." + kind)
                .withStyle(ChatFormatting.LIGHT_PURPLE)
                .append(message.copy().withStyle(color)));
    }

    private static void spawnEventParticles(ServerPlayer player, GodDefinition sourceGod, DivineEvent event) {
        if (!(player.level() instanceof ServerLevel level)) return;
        com.otectus.runic_gods.vfx.EncounterVfx.send(level, player.getId(), event.sourceGodId().toString(),
                sourceGod == null ? "" : sourceGod.divineDomain(), event.type().name().toLowerCase(java.util.Locale.ROOT),
                event.severity().name(), event.type() == DivineEvent.EventType.DIVINE_MANIFESTATION
                        ? com.otectus.runic_gods.vfx.VfxEvent.MANIFEST : com.otectus.runic_gods.vfx.VfxEvent.RIVAL_PRESSURE,
                com.otectus.runic_gods.vfx.VfxShape.RING, player.position(), player.position(),
                .8 + event.severity().getIntensity(), 30, false);
    }
    private static void playOmenSound(ServerPlayer player, DivineEvent.EventSeverity severity) {
        float volume = 0.5f + (severity.getIntensity() * 0.5f);
        float pitch = 1.0f - (severity.getIntensity() * 0.3f);
        player.level().playSound(null, player.blockPosition(),
                SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, volume, pitch);
    }

    private static void playDramaticSound(ServerPlayer player) {
        player.level().playSound(null, player.blockPosition(),
                SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.5f, 1.5f);
    }

    /**
     * An event expired: its own leases come off every affected player who is
     * online. Anything else they carry stays.
     */
    public static void cleanup(MinecraftServer server, DivineEvent event) {
        activeEffects.remove(event.eventId());
        for (UUID playerId : event.affectedPlayers()) {
            boolean stillAffected = false;
            for (EventEffects remaining : activeEffects.values()) {
                if (remaining.event().affectedPlayers().contains(playerId)) {
                    stillAffected = true;
                    break;
                }
            }
            if (stillAffected) continue;
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player != null) {
                OwnedEffectLedger.releaseAll(player, OwnedEffectLedger.SOURCE_RIVALRY);
            }
        }
        RunicGodsMod.LOGGER.debug("Cleaned up divine event: {}", event.eventId());
    }

    /** Drops every rivalry lease a player holds, e.g. when the mode is switched away from LEGACY. */
    public static void cleanupForPlayer(ServerPlayer player) {
        OwnedEffectLedger.releaseAll(player, OwnedEffectLedger.SOURCE_RIVALRY);
    }

    public static void clearAll() {
        activeEffects.clear();
    }

    public static int getActiveEffectsCount() {
        return activeEffects.size();
    }
}
