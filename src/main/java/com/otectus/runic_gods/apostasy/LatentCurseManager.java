package com.otectus.runic_gods.apostasy;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.ApostasyDefinition;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.effect.OwnedEffectLedger;
import com.otectus.runic_gods.network.DivineVfxPacket;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.worship.FaithPolicy;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages the latent curse applied after apostasy.
 *
 * The curse a player suffers is {@link #effectiveCurse}: the god's authored
 * curse under Classic, a softened copy under Adventurer that cannot kill - no
 * Wither, Poison or Harm, no Nausea, Hunger at its lowest, nothing above level
 * II, at most 15% extra damage taken. A respawn opens a short grace in either
 * profile, so a curse can never take the same life twice in a row. Only
 * effects the curse itself applied (its {@link OwnedEffectLedger} leases) are
 * ever removed.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public class LatentCurseManager {

    static final float ADVENTURER_DAMAGE_CAP = 1.15f;
    static final float ADVENTURER_HUNGER_CAP = 1.2f;
    private static final int LEASE_TICKS = 800;

    /** Players in their respawn grace, by the overworld game time it ends. */
    private static final Map<UUID, Long> GRACE = new ConcurrentHashMap<>();

    /**
     * Apply a latent curse to a player based on their abandoned god.
     */
    public static void applyCurse(ServerPlayer player, GodDefinition abandonedGod) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

        ApostasyDefinition apostasy = abandonedGod != null ?
                abandonedGod.apostasy() : ApostasyDefinition.defaultDefinition();

        ApostasyDefinition.CurseDefinition curse = apostasy.latentCurse();

        // The curse runs on the profile's clock: a short stretch of play under
        // Adventurer, the god's own hours of real time under Classic.
        com.otectus.runic_gods.worship.FaithClock.startCurse(data, FaithPolicy.current(),
                curse.getDurationMs(), System.currentTimeMillis());
        data.setLastAbandonedGodId(abandonedGod != null ? abandonedGod.id().toString() : null);

        // Apply initial curse effects
        applyEffects(player, effectiveCurse(curse, FaithPolicy.current().classicDepartures()));

        player.sendSystemMessage(Component.translatable(curse.curseMessageKey()));

        RunicGodsMod.LOGGER.info("Applied latent curse to player {} from god {}, duration {} hours",
                player.getName().getString(),
                abandonedGod != null ? abandonedGod.id() : "unknown",
                curse.durationHours());
    }

    /**
     * The curse as it applies under the running profile. Classic is the god's
     * authored curse; Adventurer keeps its character and drops what could kill
     * or sicken: Wither becomes Weakness, Poison becomes Slowness, Harm and
     * Nausea go, Hunger stays at level I and nothing exceeds level II.
     */
    public static ApostasyDefinition.CurseDefinition effectiveCurse(ApostasyDefinition.CurseDefinition curse,
                                                                     boolean classic) {
        if (classic) {
            return curse;
        }
        Map<String, Integer> softened = new LinkedHashMap<>();
        for (ApostasyDefinition.CurseEffect effect : curse.effects()) {
            ResourceLocation id = ResourceLocation.tryParse(effect.effectId());
            if (id == null) {
                continue;
            }
            String key = id.toString();
            int amplifier = Math.max(0, effect.amplifier());
            switch (key) {
                case "minecraft:wither" -> { key = "minecraft:weakness"; amplifier = 0; }
                case "minecraft:poison" -> { key = "minecraft:slowness"; amplifier = 0; }
                case "minecraft:instant_damage", "minecraft:nausea" -> key = null;
                case "minecraft:bad_omen" -> { key = "minecraft:unluck"; amplifier = 0; }
                case "minecraft:hunger" -> amplifier = 0;
                default -> amplifier = Math.min(amplifier, 1);
            }
            if (key != null) {
                softened.merge(key, amplifier, Math::max);
            }
        }
        List<ApostasyDefinition.CurseEffect> effects = new ArrayList<>();
        softened.forEach((id, amplifier) -> effects.add(new ApostasyDefinition.CurseEffect(id, amplifier)));
        return new ApostasyDefinition.CurseDefinition(effects,
                Math.min(curse.damageMultiplier(), ADVENTURER_DAMAGE_CAP),
                Math.min(curse.hungerDrain(), ADVENTURER_HUNGER_CAP),
                curse.durationHours(), curse.curseMessageKey());
    }

    /** The effective curse a player carries now: the abandoned god's, softened as the profile asks. */
    public static ApostasyDefinition.CurseDefinition curseOf(PlayerDivinityData data) {
        GodDefinition god = ApostasyTrialManager.resolve(data.getLastAbandonedGodId());
        ApostasyDefinition apostasy = god != null ? god.apostasy() : ApostasyDefinition.defaultDefinition();
        return effectiveCurse(apostasy.latentCurse(), FaithPolicy.current().classicDepartures());
    }

    /**
     * Check if a player has an active latent curse.
     */
    public static boolean hasCurse(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        return data.hasLatentCurse();
    }

    /**
     * Whether the curse metadata is still on the player. This is deliberately
     * not {@code hasLatentCurse()}: the deadline passing flips that to false,
     * and the expiry work has to run after that, not before.
     */
    public static boolean hasCurseMetadata(PlayerDivinityData data) {
        return data.hasCurseRecord();
    }

    /** Metadata present and the deadline behind us - the expiry transition is due. */
    public static boolean isCurseExpired(PlayerDivinityData data, long nowMs) {
        return hasCurseMetadata(data) && data.curseRemainingMs(nowMs) <= 0L;
    }

    /**
     * Get remaining curse duration in milliseconds.
     */
    public static long getRemainingCurseMs(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        return data.hasCurseRecord() ? data.curseRemainingMs(System.currentTimeMillis()) : 0L;
    }

    /**
     * Get remaining curse duration in hours.
     */
    public static int getRemainingCurseHours(ServerPlayer player) {
        return (int) (getRemainingCurseMs(player) / 3600_000L);
    }

    /** Whether the player is inside their post-respawn grace. */
    public static boolean inGrace(ServerPlayer player) {
        Long until = GRACE.get(player.getUUID());
        if (until == null) {
            return false;
        }
        if (player.getServer() == null || player.getServer().overworld().getGameTime() >= until) {
            GRACE.remove(player.getUUID());
            return false;
        }
        return true;
    }

    /**
     * Tick curse effects for a player. Called once a second while the curse
     * record is live and unexpired.
     */
    public static void tickCurseEffects(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

        if (!hasCurseMetadata(data) || isCurseExpired(data, System.currentTimeMillis())) {
            return;
        }
        if (inGrace(player)) {
            return;
        }

        String abandonedGodId = data.getLastAbandonedGodId();
        GodDefinition god = ApostasyTrialManager.resolve(abandonedGodId);
        ApostasyDefinition.CurseDefinition curse = curseOf(data);

        // Leases run 40 seconds and are renewed every 30, so they overlap.
        if (player.tickCount % 600 == 0 || data.getOwnedEffectKeys().stream()
                .noneMatch(key -> key.startsWith(OwnedEffectLedger.SOURCE_CURSE + "|"))) {
            applyEffects(player, curse);
        }

        // Apply hunger drain
        if (curse.hungerDrain() > 1.0f && player.tickCount % 100 == 0) {
            float extraDrain = (curse.hungerDrain() - 1.0f) * 0.5f;
            player.causeFoodExhaustion(extraDrain);
        }

        // Curse visual feedback - dark wisps around player
        if (player.tickCount % 60 == 0 && player.level() instanceof ServerLevel serverLevel) {
            com.otectus.runic_gods.vfx.EncounterVfx.send(serverLevel, player.getId(), abandonedGodId,
                    god == null ? "death" : god.divineDomain(), "latent_curse", "",
                    com.otectus.runic_gods.vfx.VfxEvent.APOSTASY, com.otectus.runic_gods.vfx.VfxShape.POINT,
                    player.position(), player.position(), .4, 24, false);
        }

        // Subtle ambient curse sound every ~10 seconds
        if (player.tickCount % 200 == 0) {
            player.level().playSound(null, player.blockPosition(),
                    SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 0.3F, 0.6F);
        }
    }

    /**
     * Apply curse potion effects.
     */
    private static void applyEffects(ServerPlayer player, ApostasyDefinition.CurseDefinition curse) {
        if (inGrace(player)) {
            return;
        }
        for (ApostasyDefinition.CurseEffect effect : curse.effects()) {
            ResourceLocation effectId = ResourceLocation.tryParse(effect.effectId());
            if (effectId == null) {
                continue;
            }

            var holderOpt = BuiltInRegistries.MOB_EFFECT.getHolder(effectId);
            if (holderOpt.isEmpty()) {
                RunicGodsMod.LOGGER.warn("Unknown curse effect: {}", effect.effectId());
                continue;
            }
            if (holderOpt.get().is(net.minecraft.world.effect.MobEffects.BAD_OMEN) && !allowRaidOmen()) {
                continue;
            }

            OwnedEffectLedger.apply(player, OwnedEffectLedger.SOURCE_CURSE, new MobEffectInstance(
                    holderOpt.get(), LEASE_TICKS, effect.amplifier(), true, true, true));
        }
    }

    /**
     * Clear the latent curse from a player (operator command).
     */
    public static void clearCurse(ServerPlayer player) {
        endCurse(player, WorshipCause.ADMIN_COMMAND);
        player.sendSystemMessage(Component.translatable("runic_gods.curse.cleared"));
        RunicGodsMod.LOGGER.info("Cleared latent curse from player {}", player.getName().getString());
    }

    /** Ends the curse now: its own effects go, its record is cleared through the transaction. */
    public static void endCurse(ServerPlayer player, WorshipCause cause) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        removeCurseEffects(player, data);
        WorshipService.submit(WorshipRequest.clearCurse(player, cause));
    }

    /**
     * Handle curse expiration. Runs once: the transaction clears the metadata
     * the caller tested for, and the cleared metadata is what persists, so a
     * restart cannot replay the expiry.
     */
    public static void onCurseExpired(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        if (!hasCurseMetadata(data)) {
            return;
        }

        removeCurseEffects(player, data);

        // The transaction clears the metadata and posts CurseExpiredEvent, which
        // needs the abandoned god id it is about to drop.
        WorshipService.submit(WorshipRequest.clearCurse(player, WorshipCause.CURSE_EXPIRY));

        player.sendSystemMessage(Component.translatable("runic_gods.curse.expired"));

        // Curse lifted celebration VFX
        ModNetwork.sendToPlayer(player, new DivineVfxPacket(
                DivineVfxPacket.VfxType.CURSE_LIFTED,
                player.getX(), player.getY(), player.getZ(),
                "", 0));

        RunicGodsMod.LOGGER.info("Latent curse expired for player {}", player.getName().getString());
    }

    /** Drops the curse's own potion effects, and nothing else the player carries. */
    private static void removeCurseEffects(ServerPlayer player, PlayerDivinityData data) {
        GodDefinition god = ApostasyTrialManager.resolve(data.getLastAbandonedGodId());
        ApostasyDefinition apostasy = god != null ? god.apostasy() : ApostasyDefinition.defaultDefinition();

        for (ApostasyDefinition.CurseEffect effect : apostasy.latentCurse().effects()) {
            ResourceLocation effectId = ResourceLocation.tryParse(effect.effectId());
            if (effectId != null) {
                MobEffect mobEffect = BuiltInRegistries.MOB_EFFECT.get(effectId);
                if (mobEffect != null) {
                    OwnedEffectLedger.release(player, OwnedEffectLedger.SOURCE_CURSE, mobEffect);
                }
            }
        }
        // Anything the curse applied under an older definition, or softened, is ours too.
        OwnedEffectLedger.releaseAll(player, OwnedEffectLedger.SOURCE_CURSE);
    }

    /**
     * The extra damage a cursed player takes: the effective curse's multiplier,
     * and none while in the respawn grace.
     */
    public static float getDamageMultiplier(ServerPlayer player) {
        if (!hasCurse(player) || inGrace(player)) {
            return 1.0f;
        }
        float multiplier = curseOf(PlayerDivinityCapability.getOrCreate(player)).damageMultiplier();
        return Float.isFinite(multiplier) ? Math.max(1.0f, Math.min(multiplier, 3.0f)) : 1.0f;
    }

    /** The multiplier was authored for every god in 0.2 and read by nothing; it applies here. */
    @SubscribeEvent
    public static void onHurt(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            float multiplier = getDamageMultiplier(player);
            if (multiplier > 1.0f) {
                event.setNewDamage(event.getNewDamage() * multiplier);
            }
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.isEndConquered() || player.getServer() == null) {
            return;
        }
        int seconds = graceSeconds();
        if (seconds > 0 && hasCurse(player)) {
            GRACE.put(player.getUUID(), player.getServer().overworld().getGameTime() + seconds * 20L);
            OwnedEffectLedger.releaseAll(player, OwnedEffectLedger.SOURCE_CURSE);
            player.sendSystemMessage(Component.translatable("runic_gods.curse.grace", seconds));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        GRACE.remove(event.getEntity().getUUID());
    }

    /** Test seam: opens or closes a grace directly. */
    public static void setGrace(ServerPlayer player, @Nullable Long untilGameTime) {
        if (untilGameTime == null) {
            GRACE.remove(player.getUUID());
        } else {
            GRACE.put(player.getUUID(), untilGameTime);
        }
    }

    public static void clearAll() {
        GRACE.clear();
    }

    private static boolean allowRaidOmen() {
        try {
            return RunicGodsConfig.SERVER.legacyRaidOmen.get();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static int graceSeconds() {
        try {
            return RunicGodsConfig.SERVER.curseRespawnGraceSeconds.get();
        } catch (RuntimeException e) {
            return 60;
        }
    }
}
