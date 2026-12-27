package com.otectus.runic_gods.rivalry;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.config.RivalryMode;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.util.RunicIds;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.TowerAssignment;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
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
 * The pantheon's rivalries as optional world texture.
 *
 * {@link RivalryMode#CONTESTS} (what AUTO means) is entirely voluntary and
 * event-driven: a worshipper may call a rival god's avatar to contest their
 * own altar through the Challenge Rite, and the faithful of rival gods who
 * pray together reconcile. Both earn favor and regional standing; nothing is
 * scheduled, nobody is debuffed, and a player who ignores rivalry pays
 * nothing. OFF runs nothing at all. LEGACY keeps the 0.2 follower-count
 * scheduler for packs that want harsher pressure (see {@link EventScheduler}).
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class RivalryService {

    /** A reconciliation needs the second prayer within this many ticks of the first. */
    public static final long RECONCILE_WINDOW_TICKS = 600L;

    private record Prayer(String godId, String dimension, BlockPos pos, long tick) {
    }

    private static final Map<UUID, Prayer> RECENT_PRAYERS = new ConcurrentHashMap<>();

    private RivalryService() {
    }

    // --- Mode ------------------------------------------------------------------------------

    public static RivalryMode mode() {
        RivalryMode configured;
        try {
            configured = RunicGodsConfig.SERVER.rivalryMode.get();
        } catch (RuntimeException e) {
            configured = RivalryMode.AUTO;
        }
        return configured == RivalryMode.AUTO ? RivalryMode.CONTESTS : configured;
    }

    public static boolean contests() {
        return mode() == RivalryMode.CONTESTS;
    }

    /** Whether the 0.2 scheduler runs: LEGACY mode, with its own master switch still on. */
    public static boolean legacy() {
        if (mode() != RivalryMode.LEGACY) {
            return false;
        }
        try {
            return RunicGodsConfig.COMMON.rivalPressureEnabled.get();
        } catch (RuntimeException e) {
            return false;
        }
    }

    // --- The rival graph ---------------------------------------------------------------------

    /** The gods {@code god} names as rivals, by weight: 1 for the primary rival, 0.5 for the secondary. */
    public static Map<String, Double> namedRivals(GodDefinition god) {
        Map<String, Double> rivals = new LinkedHashMap<>();
        add(rivals, god, god.rivals().primary(), 1.0);
        add(rivals, god, god.rivals().secondary(), 0.5);
        return rivals;
    }

    private static void add(Map<String, Double> rivals, GodDefinition god, String raw, double weight) {
        if (raw == null || raw.isBlank()) return;
        RunicIds.tryResolve(raw, god.id().getNamespace()).ifPresent(id -> rivals.merge(id.toString(), weight, Math::max));
    }

    /**
     * Whether either god names the other as a rival. Read from the display
     * snapshot, so a client (which has no server registries) answers the
     * same as the server.
     */
    public static boolean areRivals(@Nullable String a, @Nullable String b) {
        ResourceLocation first = a == null ? null : RunicIds.tryResolve(a, RunicGodsMod.MODID).orElse(null);
        ResourceLocation second = b == null ? null : RunicIds.tryResolve(b, RunicGodsMod.MODID).orElse(null);
        if (first == null || second == null || first.equals(second)) {
            return false;
        }
        com.otectus.runic_gods.data.DisplaySnapshot display = com.otectus.runic_gods.data.DisplaySnapshot.current();
        return names(display.god(first), second) || names(display.god(second), first);
    }

    private static boolean names(@Nullable com.otectus.runic_gods.data.DisplaySnapshot.GodDisplay god, ResourceLocation other) {
        if (god == null) {
            return false;
        }
        for (String raw : List.of(god.primaryRival(), god.secondaryRival())) {
            if (raw != null && !raw.isBlank()
                    && other.equals(RunicIds.tryResolve(raw, god.id().getNamespace()).orElse(null))) {
                return true;
            }
        }
        return false;
    }

    /** Every god that names {@code god}, or that {@code god} names, as a rival. */
    public static List<GodDefinition> rivalsOf(GodDefinition god) {
        List<GodDefinition> out = new ArrayList<>();
        for (GodDefinition other : RunicGodsDataManager.getGods().values()) {
            if (!other.id().equals(god.id()) && areRivals(god.id().toString(), other.id().toString())) {
                out.add(other);
            }
        }
        return out;
    }

    @Nullable
    private static GodDefinition resolve(@Nullable String id) {
        if (id == null) return null;
        return RunicIds.tryResolve(id, RunicGodsMod.MODID).map(key -> RunicGodsDataManager.getGods().get(key)).orElse(null);
    }

    /** How hard {@code god}'s rivals press on it where {@code pos} is: 0 to 1, from explicit acts only. */
    public static double pressureOn(MinecraftServer server, GodDefinition god, String dimension, BlockPos pos) {
        Map<String, Double> rivals = new LinkedHashMap<>();
        for (GodDefinition rival : rivalsOf(god)) {
            rivals.put(rival.id().toString(), namedRivals(god).getOrDefault(rival.id().toString(), 0.5));
        }
        return GodWorldState.get(server).rivalry().pressure(RivalryLedger.region(dimension, pos), rivals,
                server.overworld().getGameTime());
    }

    // --- Contests ----------------------------------------------------------------------------

    /** Whether {@code player} may call {@code avatarGod}'s avatar to contest their altar to {@code altarGod}. */
    public static boolean mayContest(String altarGod, @Nullable String avatarGod) {
        return contests() && areRivals(altarGod, avatarGod);
    }

    /**
     * An avatar fell. Every victor whose god is that avatar's rival earns
     * standing where it fell; the summoner of a contest rite also earns their
     * patron's favor for the token they staked.
     */
    public static void onAvatarDefeated(MinecraftServer server, @Nullable TowerAssignment arena, List<UUID> victors,
                                        ResourceLocation avatarGod) {
        if (!contests() || arena == null) {
            return;
        }
        GodWorldState state = GodWorldState.get(server);
        long now = server.overworld().getGameTime();
        String region = RivalryLedger.region(arena.dimension(), arena.center());
        for (UUID id : victors) {
            ServerPlayer victor = onlinePlayer(server, id);
            if (victor == null) continue;
            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(victor);
            String patron = data.getChosenGodId();
            if (!areRivals(patron, avatarGod.toString())) continue;
            boolean counted = state.rivalry().record(region, canonical(patron), id, RivalryLedger.Act.RIVAL_VICTORY, now);
            boolean contestant = arena.source() == TowerAssignment.Source.RITE && id.equals(arena.summoner());
            float favor = contestant && counted ? contestFavor() : 0f;
            if (favor > 0f) {
                WorshipService.submit(WorshipRequest.rivalry(victor, favor));
            }
            GodDefinition rival = resolve(avatarGod.toString());
            GodDefinition own = resolve(patron);
            victor.sendSystemMessage(Component.translatable(!counted ? "runic_gods.rivalry.victory.capped"
                            : favor > 0f ? "runic_gods.rivalry.victory.contest" : "runic_gods.rivalry.victory",
                    own == null ? patron : own.displayName(), rival == null ? avatarGod.toString() : rival.displayName(),
                    Math.round(favor)).withStyle(ChatFormatting.GOLD));
            NeoForge.EVENT_BUS.post(new RunicGodsEvents.RivalContestEvent(victor, canonical(patron),
                    avatarGod.toString(), contestant, counted));
        }
        state.setDirty();
    }

    // --- Reconciliation ----------------------------------------------------------------------

    /**
     * The faithful of rival gods who complete prayers side by side reconcile:
     * both gain a little favor and their gods a little standing, once per pair
     * per in-game day.
     */
    @SubscribeEvent
    public static void onPrayer(RunicGodsEvents.PrayerCompleteEvent event) {
        ServerPlayer player = event.getPlayer();
        if (!contests() || event.getGod() == null || player.getServer() == null) {
            return;
        }
        long now = player.getServer().overworld().getGameTime();
        String dimension = player.level().dimension().location().toString();
        String godId = event.getGod().id().toString();
        RECENT_PRAYERS.values().removeIf(prayer -> now - prayer.tick() > RECONCILE_WINDOW_TICKS || prayer.tick() > now);
        int radius = reconciliationRadius();
        for (Map.Entry<UUID, Prayer> entry : RECENT_PRAYERS.entrySet()) {
            Prayer other = entry.getValue();
            if (entry.getKey().equals(player.getUUID()) || !other.dimension().equals(dimension)
                    || other.pos().distSqr(player.blockPosition()) > (double) radius * radius
                    || !areRivals(godId, other.godId())) {
                continue;
            }
            ServerPlayer partner = onlinePlayer(player.getServer(), entry.getKey());
            if (partner == null) continue;
            reconcile(player, partner, godId, other.godId(), now);
            RECENT_PRAYERS.remove(entry.getKey());
            return;
        }
        RECENT_PRAYERS.put(player.getUUID(), new Prayer(godId, dimension, player.blockPosition(), now));
    }

    /** Two rival worshippers reconcile. @return whether it counted (not within the pair's cooldown) */
    public static boolean reconcile(ServerPlayer a, ServerPlayer b, String godA, String godB, long now) {
        GodWorldState state = GodWorldState.get(a.getServer());
        if (!state.rivalry().reconcile(a.getUUID(), b.getUUID(), now)) {
            a.displayClientMessage(Component.translatable("runic_gods.rivalry.reconcile.recent").withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        String region = RivalryLedger.region(a.level().dimension().location().toString(), a.blockPosition());
        state.rivalry().record(region, godA, a.getUUID(), RivalryLedger.Act.RECONCILIATION, now);
        state.rivalry().record(region, godB, b.getUUID(), RivalryLedger.Act.RECONCILIATION, now);
        state.setDirty();
        float favor = reconciliationFavor();
        GodDefinition first = resolve(godA);
        GodDefinition second = resolve(godB);
        for (ServerPlayer player : List.of(a, b)) {
            if (favor > 0f) {
                WorshipService.submit(WorshipRequest.rivalry(player, favor));
            }
            player.sendSystemMessage(Component.translatable("runic_gods.rivalry.reconciled",
                    first == null ? godA : first.displayName(), second == null ? godB : second.displayName(),
                    Math.round(favor)).withStyle(ChatFormatting.AQUA));
        }
        NeoForge.EVENT_BUS.post(new RunicGodsEvents.ReconciliationEvent(a, b, godA, godB));
        RunicGodsMod.LOGGER.info("{} ({}) and {} ({}) reconciled", a.getName().getString(), godA,
                b.getName().getString(), godB);
        return true;
    }

    /** Test seam: the prayer half of a reconciliation, without a prayer session. */
    public static void notePrayer(ServerPlayer player, String godId, long tick) {
        RECENT_PRAYERS.put(player.getUUID(), new Prayer(godId, player.level().dimension().location().toString(),
                player.blockPosition(), tick));
    }

    private static final Map<UUID, ServerPlayer> TEST_PLAYERS = new ConcurrentHashMap<>();

    /** Test seam: lets a fixture player that is not on the player list be found as a prayer partner. */
    public static void registerForTest(ServerPlayer player) {
        TEST_PLAYERS.put(player.getUUID(), player);
    }

    @Nullable
    private static ServerPlayer onlinePlayer(MinecraftServer server, UUID id) {
        ServerPlayer online = server.getPlayerList().getPlayer(id);
        return online != null ? online : TEST_PLAYERS.get(id);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        RECENT_PRAYERS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        RECENT_PRAYERS.clear();
        TEST_PLAYERS.clear();
    }

    private static String canonical(String godId) {
        return RunicIds.tryResolve(godId, RunicGodsMod.MODID).map(Object::toString).orElse(godId);
    }

    public static float contestFavor() {
        try {
            return RunicGodsConfig.SERVER.rivalContestFavor.get().floatValue();
        } catch (RuntimeException e) {
            return 5f;
        }
    }

    public static float reconciliationFavor() {
        try {
            return RunicGodsConfig.SERVER.rivalReconciliationFavor.get().floatValue();
        } catch (RuntimeException e) {
            return 2f;
        }
    }

    private static int reconciliationRadius() {
        try {
            return RunicGodsConfig.SERVER.rivalReconciliationRadius.get();
        } catch (RuntimeException e) {
            return 8;
        }
    }
}
