package com.otectus.runic_gods.client;

import com.otectus.runic_gods.animation.PlayerAnimationType;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.data.GodRenderData;
import com.otectus.runic_gods.network.BossVisualEffectPacket;
import com.otectus.runic_gods.network.ClientSessionResetPacket;
import com.otectus.runic_gods.network.DivineVfxPacket;
import com.otectus.runic_gods.network.PlayerAnimationPacket;
import com.otectus.runic_gods.network.PrayerEndPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.UUID;

/**
 * Single entry point for the client half of every packet handler. Packet classes
 * are loaded on both dists, so they reach this class only through
 * {@code DistExecutor.unsafeRunWhenOn(Dist.CLIENT, ...)} and never import it.
 */
public final class ClientPacketHooks {

    private ClientPacketHooks() {
    }

    public static void handleDivinity(String godId, float favor, BlessingState blessingState,
                                      DivineTier currentTier, long lastOfferingEpochMs,
                                      long lastPrayerEpochMs, int scarCount, float totalHealthReduction,
                                      com.otectus.runic_gods.status.HudState hud) {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        // The patron this connection last heard of, not the player entity's: a dimension change replaces the
        // entity with a fresh, unbound one before this resync arrives. (Never read it through LazyOptional.map,
        // which throws on an unbound player's null god and once aborted this whole handler.)
        String previousGod = ClientStatus.acceptGod(godId);
        // Only a binding seen happen this session teaches; the login sync of a bound player does not.
        boolean bound = ClientStatus.hasDivinity() && previousGod == null && godId != null;
        ClientStatus.acceptHud(hud);
        if (bound) {
            TutorialToasts.show(TutorialToasts.Tip.FIRST_BINDING);
        }
        player.getCapability(PlayerDivinityCapability.DIVINITY).ifPresent(data -> {
            data.setChosenGodId(godId);
            data.setFavor(favor);
            data.setBlessingState(blessingState);
            data.setCurrentTier(currentTier);
            data.setLastOfferingEpochMs(lastOfferingEpochMs);
            data.setLastPrayerEpochMs(lastPrayerEpochMs);
        });
        // Store scar info in persistent data for client-side rendering
        player.getPersistentData().putInt("runic_gods:scar_count", scarCount);
        player.getPersistentData().putFloat("runic_gods:scar_health_reduction", totalHealthReduction);
    }

    public static void handleBossVisualEffect(BossVisualEffectPacket.EffectType type,
                                              double x, double y, double z, String domain) {
        BossFightScreenEffects.handleEffect(type, x, y, z, domain);
    }

    public static void handleDivineVfx(DivineVfxPacket.VfxType type, double x, double y, double z,
                                       String domain, int intensity) {
        DivineVfxHandler.handleVfx(type, x, y, z, domain, intensity);
    }

    public static void handlePlayerAnimation(UUID targetPlayerId, PlayerAnimationType animationType,
                                             PlayerAnimationPacket.Action action) {
        PlayerAnimationHandler.handleAnimation(targetPlayerId, animationType, action);
    }

    public static void handleGodRenderData(Map<ResourceLocation, GodRenderData> data) {
        ClientGodDataCache.update(data);
        com.otectus.runic_gods.client.vfx.VfxProfiles.clearResolved();
    }

    public static void monumentAmbient(String god, net.minecraft.core.BlockPos pos) {
        if (!com.otectus.runic_gods.config.RunicGodsConfig.CLIENT.ambientEffectsEnabled.get() || !ParticleBudget.allowCosmetic()) return;
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        var id = ResourceLocation.tryParse(god);
        var data = id == null ? null : ClientGodDataCache.get(id);
        var origin = net.minecraft.world.phys.Vec3.atCenterOf(pos);
        int owner = -2 - (pos.hashCode() & 0x3fffffff);
        com.otectus.runic_gods.client.vfx.DivineVfxEngine.accept(new com.otectus.runic_gods.network.SemanticVfxPacket(
                owner, god, data == null ? "" : data.divineDomain(), "monument", "",
                com.otectus.runic_gods.vfx.VfxEvent.MONUMENT, com.otectus.runic_gods.vfx.VfxShape.POINT,
                origin, origin, .45f, 20, com.otectus.runic_gods.vfx.VfxBounds.seed(level.getGameTime(), owner, "monument"), false));
    }

    /**
     * A slow ring of light over an Ascendant's monument; cosmetic, so it respects every particle
     * switch and draws on the shared budget.
     */
    public static void monumentHalo(String god, net.minecraft.core.BlockPos pos, net.minecraft.util.RandomSource random) {
        if (!com.otectus.runic_gods.config.RunicGodsConfig.CLIENT.monumentHalo.get()
                || !com.otectus.runic_gods.config.RunicGodsConfig.CLIENT.ambientEffectsEnabled.get()
                || !ParticleBudget.allowCosmetic() || random.nextInt(3) != 0) return;
        var level = Minecraft.getInstance().level;
        if (level == null || !ParticleBudget.admit(level.getGameTime(), pos.hashCode())) return;
        double angle = (level.getGameTime() % 80) / 80.0 * Math.PI * 2 + random.nextDouble() * 0.4;
        level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD,
                pos.getX() + 0.5 + Math.cos(angle) * 0.6, pos.getY() + 2.35, pos.getZ() + 0.5 + Math.sin(angle) * 0.6,
                0.0, 0.0, 0.0);
    }

    /**
     * A ruined idol's smoke and occasional soul: monument ambience, so the common monument-ambience switch,
     * the client ambient switch, the particle tier and the shared budget all apply.
     */
    public static void idolAmbient(net.minecraft.core.BlockPos pos, net.minecraft.util.RandomSource random) {
        if (!com.otectus.runic_gods.config.RunicGodsConfig.COMMON.monumentAmbientParticles.get()
                || !com.otectus.runic_gods.config.RunicGodsConfig.CLIENT.ambientEffectsEnabled.get()
                || !ParticleBudget.allowCosmetic()) return;
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        if (random.nextInt(5) == 0 && ParticleBudget.admit(level.getGameTime(), pos.hashCode())) {
            level.addParticle(net.minecraft.core.particles.ParticleTypes.SMOKE,
                    pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.5, pos.getY() + 1.0 + random.nextDouble() * 0.3,
                    pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.5, 0, 0.02, 0);
        }
        // Occasional soul particles for a haunted effect
        if (random.nextInt(20) == 0 && ParticleBudget.admit(level.getGameTime(), pos.hashCode())) {
            level.addParticle(net.minecraft.core.particles.ParticleTypes.SOUL,
                    pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.8, pos.getY() + 0.5 + random.nextDouble() * 0.5,
                    pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.8, 0, 0.01, 0);
        }
    }

    public static void handlePrayerStart(long startServerTick, int durationTicks) {
        ClientPrayerHandler.handlePrayerStart(startServerTick, durationTicks);
    }

    public static void handlePrayerProgress(boolean isPraying, float progress, int remainingSeconds) {
        ClientPrayerHandler.handlePrayerProgress(isPraying, progress, remainingSeconds);
    }

    public static void handlePrayerEnd(PrayerEndPacket.Reason reason) {
        ClientPrayerHandler.handlePrayerEnd(reason);
    }

    public static void handleSessionReset(ClientSessionResetPacket.Scope scope) {
        ClientSessionState.reset(scope);
        if (scope == ClientSessionResetPacket.Scope.SESSION) {
            ClientCeremonyCache.clear();
        }
    }

    public static void handleDisplaySnapshot(java.util.UUID session, com.otectus.runic_gods.data.DisplaySnapshot snapshot) {
        ClientStatus.acceptDisplay(session, snapshot);
    }

    public static void handleStatus(com.otectus.runic_gods.status.StatusSnapshot snapshot, boolean open) {
        if (!ClientStatus.acceptStatus(snapshot)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof com.otectus.runic_gods.client.screen.DivineStatusScreen screen) {
            screen.refresh(snapshot);
        } else if (open && mc.player != null) {
            mc.setScreen(new com.otectus.runic_gods.client.screen.DivineStatusScreen(snapshot));
        }
    }

    /** A server-written codex page; an open codex picks it up on its next tick. */
    public static void handleCodexPage(java.util.UUID session, long revision, String subject,
                                       java.util.List<com.otectus.runic_gods.codex.CodexLine> lines) {
        com.otectus.runic_gods.client.codex.ClientCodex.accept(session, revision, subject, lines);
    }
}
