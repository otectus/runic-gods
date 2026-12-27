package com.otectus.runic_gods.omen;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.CapabilityHandler;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.network.DivineVfxPacket;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.util.RunicIds;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/**
 * Schedules gentle, atmospheric Divine Omens and World Manifestations with
 * strict cooldowns, Peaceful safety, and zero unsolicited mob spawning.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class OmenEventManager {

    private OmenEventManager() {
    }

    public static boolean enabled() {
        try {
            return RunicGodsConfig.SERVER.omensEnabled.get();
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static long minPersonalIntervalTicks() {
        try {
            return RunicGodsConfig.SERVER.omenMinIntervalMinutes.get() * 1200L;
        } catch (RuntimeException e) {
            return 30_000L;
        }
    }

    private static long minWorldIntervalTicks() {
        try {
            return RunicGodsConfig.SERVER.worldOmenMinIntervalMinutes.get() * 1200L;
        } catch (RuntimeException e) {
            return 72_000L;
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !enabled()) return;
        MinecraftServer server = event.getServer();
        long now = server.overworld().getGameTime();
        if (now == 0L || now % 1200L != 0L) return; // Check at most once per minute

        // Clear expired world omen cleanly
        GodWorldState world = GodWorldState.get(server);
        if (world.worldOmen().activeOmenId() != null && !world.worldOmen().hasActive(now)) {
            world.worldOmen().clearActive();
            world.setDirty();
        }

        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) return;

        for (ServerPlayer player : players) {
            if (!player.isAlive() || player.isSpectator()) continue;
            PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
            if (data == null) continue;
            if (data.getOmens().activeOmenId() != null && !data.getOmens().hasActiveOmen(now)) {
                data.getOmens().clearActive();
                CapabilityHandler.syncToClient(player);
            }
            if (data.getOmens().hasActiveOmen(now)) continue;
            if (now - data.getOmens().lastOmenTick() < minPersonalIntervalTicks()) continue;

            // Gentle ~12% roll each eligible minute -> average every ~30-35 minutes of active play
            if (player.getRandom().nextFloat() > 0.12f) continue;

            OmenDefinition pick = pickEligible(player, data, now);
            if (pick != null) {
                trigger(player, pick, false);
            }
        }
    }

    private static OmenDefinition pickEligible(ServerPlayer player, PlayerDivinityData data, long now) {
        boolean peaceful = player.level().getDifficulty() == Difficulty.PEACEFUL;
        boolean hasAffliction = data.hasLatentCurse() || data.getScarData().getActiveScarCount() > 0;
        List<OmenDefinition> pool = new ArrayList<>();
        for (OmenDefinition def : RunicGodsDataManager.getOmens().values()) {
            if (peaceful && !def.peacefulSafe()) continue;
            if (data.getOmens().isOnCooldown(def.id().toString(), now)) continue;
            if (def.category() == OmenDefinition.Category.ATONEMENT_CALL) {
                if (hasAffliction) pool.add(def);
                continue;
            }
            if (!data.isBound() || data.getBlessingState() != BlessingState.ACTIVE) continue;
            if (data.getCurrentTier().getLevel() < def.minTier()) continue;
            if (def.godId() != null && !def.godId().toString().equals(data.getChosenGodId())) continue;
            if (def.scope() == OmenDefinition.Scope.WORLD && player.getServer() != null) {
                GodWorldState world = GodWorldState.get(player.getServer());
                if (world.worldOmen().hasActive(now)
                        || now - world.worldOmen().lastWorldOmenTick() < minWorldIntervalTicks()) {
                    continue;
                }
            }
            pool.add(def);
        }
        if (pool.isEmpty()) return null;
        return pool.get(player.getRandom().nextInt(pool.size()));
    }

    /** Triggers an omen for {@code player} (and nearby/all players when scope is WORLD). */
    public static boolean trigger(ServerPlayer player, OmenDefinition def, boolean force) {
        if (player.getServer() == null) return false;
        long now = player.getServer().overworld().getGameTime();
        if (!force && player.level().getDifficulty() == Difficulty.PEACEFUL && !def.peacefulSafe()) {
            return false;
        }
        String godId = def.godId() != null ? def.godId().toString()
                : PlayerDivinityCapability.get(player).map(PlayerDivinityData::getChosenGodId).orElse("");
        GodDefinition godDef = RunicIds.tryResolve(godId, RunicGodsMod.MODID)
                .map(id -> RunicGodsDataManager.getGods().get(id)).orElse(null);
        String domain = godDef != null ? godDef.divineDomain() : "creation";

        if (def.scope() == OmenDefinition.Scope.WORLD) {
            GodWorldState world = GodWorldState.get(player.getServer());
            world.worldOmen().start(def.id().toString(), godId,
                    player.level().dimension().location().toString(), player.blockPosition(), now, def.durationTicks());
            world.setDirty();
            for (ServerPlayer online : player.getServer().getPlayerList().getPlayers()) {
                applyToPlayer(online, def, godId, domain, now);
            }
        } else {
            applyToPlayer(player, def, godId, domain, now);
        }
        MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.DivineOmenEvent(
                player, def.id().toString(), godId, def.category().key()));
        return true;
    }

    private static void applyToPlayer(ServerPlayer target, OmenDefinition def, String godId, String domain, long now) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(target);
        data.getOmens().activate(def.id().toString(), godId, now, def.durationTicks(), def.cooldownTicks());

        if (def.effectId() != null) {
            MobEffect effect = ForgeRegistries.MOB_EFFECTS.getValue(def.effectId());
            if (effect != null) {
                target.addEffect(new MobEffectInstance(effect, def.durationTicks(), def.effectAmplifier(), true, false));
            }
        }
        if (def.favorBonus() > 0f && data.isBound() && (godId.isEmpty() || godId.equals(data.getChosenGodId()))) {
            WorshipService.submit(WorshipRequest.devotion(target, def.favorBonus()));
        }
        CapabilityHandler.syncToClient(target);

        ModNetwork.sendToPlayer(target, new DivineVfxPacket(
                DivineVfxPacket.VfxType.OFFERING_ACCEPTED,
                target.getX(), target.getY() + 1.0, target.getZ(), domain, 40));
        target.serverLevel().playSound(null, target.blockPosition(),
                SoundEvents.BELL_RESONATE, SoundSource.AMBIENT, 0.55f, 1.15f);
        target.sendSystemMessage(Component.translatable("runic_gods.omen.header",
                Component.translatable(def.titleKey())).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        target.sendSystemMessage(Component.translatable(def.messageKey())
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }
}
