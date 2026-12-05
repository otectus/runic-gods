package com.otectus.runic_gods.arena;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.BossSpawnAnimationHandler;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.content.MonumentBlock;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.item.ChallengeTokenItem;
import com.otectus.runic_gods.monument.MonumentGestures;
import com.otectus.runic_gods.monument.PendingConfirmation;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.RewardDelivery;
import com.otectus.runic_gods.worldstate.RewardLedger;
import com.otectus.runic_gods.worldstate.TowerAssignment;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.common.MinecraftForge;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Challenge Rite: a god's avatar called with only the required mods.
 *
 * A worshipper of Devout standing or better sneak-uses their monument with that
 * god's challenge token (crafted from vanilla materials and the god's locator).
 * The first use checks the arena in front of the monument - a 17x17 floor with
 * six blocks of air, loaded, inside the world border, not protected against the
 * player, not crowded by another arena - and previews it; failing floor blocks
 * are highlighted in red. A repeat commits: the spot is reserved, the avatar
 * spawns, and only once it has joined the world is the token consumed. If the
 * arena is lost without a victory (the avatar departs after everyone leaves, is
 * removed, or vanishes) the token is returned as a claim.
 */
public final class ChallengeRite {

    /** Half the arena's side: a 17x17 floor. */
    public static final int RADIUS = 8;
    /** Clear air the avatar needs above its spawn point. */
    public static final int HEADROOM = 6;
    /** The central clearance: cells this close to the spawn point need the full headroom. */
    public static final int CENTER_RADIUS = 3;
    /** Clear air every other floor cell needs. */
    public static final int OUTER_HEADROOM = 3;
    /** How long the site's outline stays in the world after a check. */
    public static final int MARKER_TICKS = 300;
    /** Failing cells named by coordinates in the chat, per kind. */
    private static final int LISTED_CELLS = 8;
    /** How far in front of the monument the arena is centred. */
    public static final int SPAWN_DISTANCE = 10;
    /** No other arena may be centred this close. */
    public static final int CLEARANCE = 48;

    private static final Set<String> RESERVED = ConcurrentHashMap.newKeySet();
    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(0.9f, 0.1f, 0.1f), 1.2f);
    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1.0f, 0.8f, 0.2f), 1.0f);

    private ChallengeRite() {
    }

    /**
     * What the site in front of a monument offers, and what is wrong with it: every
     * floor cell that is not solid, and every cell without the air above it the
     * avatar needs ({@link #HEADROOM} within {@link #CENTER_RADIUS} of the spawn
     * point, {@link #OUTER_HEADROOM} elsewhere).
     */
    public record Site(BlockPos spawn, BoundingBox bounds, List<Component> problems, List<BlockPos> badFloor,
                       List<BlockPos> blocked, List<ServerPlayer> participants) {
        public boolean ok() {
            return problems.isEmpty();
        }
    }

    public static void gesture(ServerPlayer player, MonumentBlockEntity monument,
                               PendingConfirmation.MonumentToken token, ItemStack held) {
        ServerLevel level = player.serverLevel();
        Component refusal = preconditions(player, level);
        GodDefinition altar = MonumentGestures.resolveGod(monument.getGodId());
        // The token names the avatar: the altar's own god, or - in a rival contest - one of its rivals.
        ResourceLocation tokenGod = ChallengeTokenItem.getGodId(held);
        GodDefinition god = tokenGod == null ? altar : MonumentGestures.resolveGod(tokenGod.toString());
        boolean contest = altar != null && god != null && !altar.id().equals(god.id());
        if (refusal == null && (god == null || altar == null)) {
            refusal = Component.translatable("runic_gods.offering.unknown_god");
        }
        if (refusal == null && contest
                && !com.otectus.runic_gods.rivalry.RivalryService.mayContest(altar.id().toString(), god.id().toString())) {
            refusal = Component.translatable("runic_gods.monument.wrong_token", god.displayName(), altar.displayName());
        }
        if (refusal != null) {
            PendingConfirmation.cancel(player, token, PendingConfirmation.Action.CHALLENGE);
            player.sendSystemMessage(refusal.copy().withStyle(ChatFormatting.RED));
            return;
        }
        Site site = evaluate(level, monument, player);
        if (!site.ok()) {
            PendingConfirmation.cancel(player, token, PendingConfirmation.Action.CHALLENGE);
            player.sendSystemMessage(Component.translatable("runic_gods.challenge.site_unfit")
                    .withStyle(ChatFormatting.RED));
            site.problems().forEach(problem -> player.sendSystemMessage(Component.literal(" - ").append(problem)
                    .withStyle(ChatFormatting.RED)));
            cellList(player, "runic_gods.challenge.cells.floor", site.badFloor());
            cellList(player, "runic_gods.challenge.cells.air", site.blocked());
            highlight(level, site, true);
            mark(player, site);
            return;
        }
        String detail = site.spawn().asLong() + "|" + ChallengeTokenItem.getGodId(held);
        if (!PendingConfirmation.confirm(player, token, PendingConfirmation.Action.CHALLENGE, detail)) {
            preview(player, god, site);
            if (contest) {
                player.sendSystemMessage(Component.translatable("runic_gods.challenge.preview.contest", god.displayName(),
                        altar.displayName(), Math.round(com.otectus.runic_gods.rivalry.RivalryService.contestFavor()))
                        .withStyle(ChatFormatting.GOLD));
            } else {
                rivalsLine(player, god);
            }
            highlight(level, site, false);
            mark(player, site);
            return;
        }
        begin(player, monument, god, held);
    }

    /** Names the avatar's rivals, so a challenge also explains where it stands in the pantheon. */
    private static void rivalsLine(ServerPlayer player, GodDefinition god) {
        List<GodDefinition> rivals = com.otectus.runic_gods.rivalry.RivalryService.rivalsOf(god);
        if (rivals.isEmpty()) {
            return;
        }
        String names = String.join(", ", rivals.stream().map(GodDefinition::displayName).toList());
        player.sendSystemMessage(Component.translatable(com.otectus.runic_gods.rivalry.RivalryService.contests()
                        ? "runic_gods.challenge.preview.rivals.contest" : "runic_gods.challenge.preview.rivals",
                god.displayName(), names).withStyle(ChatFormatting.GRAY));
    }

    /** Everything that does not depend on the site: switches, difficulty, standing, one rite at a time. */
    public static Component preconditions(ServerPlayer player, ServerLevel level) {
        if (!RunicGodsConfig.COMMON.bossesEnabled.get() || !challengeEnabled()) {
            return Component.translatable("runic_gods.challenge.disabled");
        }
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return Component.translatable("runic_gods.challenge.peaceful");
        }
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        DivineTier required = DivineTier.fromLevel(minimumTier());
        if (data == null || data.getCurrentTier().getLevel() < required.getLevel()) {
            return Component.translatable("runic_gods.challenge.tier",
                    Component.translatable("runic_gods.tier." + required.getTierKey()));
        }
        GodWorldState state = GodWorldState.get(level.getServer());
        for (TowerAssignment arena : state.getAllArenas()) {
            if (arena.source() == TowerAssignment.Source.RITE && player.getUUID().equals(arena.summoner())) {
                return Component.translatable("runic_gods.challenge.already");
            }
        }
        if (state.riteArenaCount() >= maxConcurrent()) {
            return Component.translatable("runic_gods.challenge.cap", maxConcurrent());
        }
        return null;
    }

    /** Checks the arena in front of the monument without touching anything. */
    public static Site evaluate(ServerLevel level, MonumentBlockEntity monument, ServerPlayer player) {
        BlockState state = level.getBlockState(monument.getBlockPos());
        Direction facing = state.hasProperty(MonumentBlock.FACING) ? state.getValue(MonumentBlock.FACING) : Direction.NORTH;
        BlockPos spawn = monument.getBlockPos().relative(facing, SPAWN_DISTANCE);
        BoundingBox bounds = new BoundingBox(spawn.getX() - RADIUS, spawn.getY() - 2, spawn.getZ() - RADIUS,
                spawn.getX() + RADIUS, spawn.getY() + HEADROOM + 4, spawn.getZ() + RADIUS);
        List<Component> problems = new ArrayList<>();
        List<BlockPos> badFloor = new ArrayList<>();
        BlockPos min = new BlockPos(bounds.minX(), bounds.minY(), bounds.minZ());
        BlockPos max = new BlockPos(bounds.maxX(), bounds.maxY(), bounds.maxZ());

        if (!level.hasChunksAt(min, max)) {
            problems.add(Component.translatable("runic_gods.challenge.problem.unloaded"));
            return new Site(spawn, bounds, problems, badFloor, List.of(), List.of());
        }
        if (!level.getWorldBorder().isWithinBounds(min) || !level.getWorldBorder().isWithinBounds(max)) {
            problems.add(Component.translatable("runic_gods.challenge.problem.border"));
        }
        for (BlockPos corner : List.of(spawn, min.atY(spawn.getY()), max.atY(spawn.getY()),
                new BlockPos(min.getX(), spawn.getY(), max.getZ()), new BlockPos(max.getX(), spawn.getY(), min.getZ()))) {
            if (!level.mayInteract(player, corner)) {
                problems.add(Component.translatable("runic_gods.challenge.problem.protected"));
                break;
            }
        }
        String dimension = level.dimension().location().toString();
        for (TowerAssignment arena : GodWorldState.get(level.getServer()).getAllArenas()) {
            if (arena.dimension().equals(dimension) && arena.center().distSqr(spawn) < (double) CLEARANCE * CLEARANCE) {
                problems.add(Component.translatable("runic_gods.challenge.problem.crowded", CLEARANCE));
                break;
            }
        }
        if (RESERVED.contains(dimension + "|" + spawn.asLong())) {
            problems.add(Component.translatable("runic_gods.challenge.problem.reserved"));
        }

        // Every cell is checked, so the outline the player sees marks every failing cell, not the first.
        int cells = 0;
        int cluttered = 0;
        boolean centreBlocked = false;
        List<BlockPos> blocked = new ArrayList<>();
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                if (dx * dx + dz * dz > RADIUS * RADIUS) continue;
                cells++;
                BlockPos floor = spawn.offset(dx, -1, dz);
                if (!level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)) {
                    badFloor.add(floor);
                }
                boolean centre = dx * dx + dz * dz <= CENTER_RADIUS * CENTER_RADIUS;
                int height = centre ? HEADROOM : OUTER_HEADROOM;
                for (int dy = 0; dy < height; dy++) {
                    BlockPos air = spawn.offset(dx, dy, dz);
                    if (!level.getBlockState(air).getCollisionShape(level, air).isEmpty()
                            || !level.getFluidState(air).isEmpty()) {
                        blocked.add(spawn.offset(dx, 0, dz));
                        cluttered++;
                        centreBlocked |= centre;
                        break;
                    }
                }
            }
        }
        if (centreBlocked) {
            problems.add(Component.translatable("runic_gods.challenge.problem.headroom", HEADROOM, CENTER_RADIUS));
        }
        if (badFloor.size() > cells * 0.15) {
            problems.add(Component.translatable("runic_gods.challenge.problem.floor", badFloor.size()));
        }
        if (cluttered > cells * 0.15) {
            problems.add(Component.translatable("runic_gods.challenge.problem.cluttered"));
        }
        List<ServerPlayer> participants = level.getEntitiesOfClass(ServerPlayer.class,
                new net.minecraft.world.phys.AABB(spawn).inflate(32), p -> p.isAlive() && !p.isSpectator());
        return new Site(spawn, bounds, problems, badFloor, blocked, participants);
    }

    private static void preview(ServerPlayer player, GodDefinition god, Site site) {
        player.sendSystemMessage(Component.translatable("runic_gods.challenge.preview.header", god.displayName())
                .withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.translatable("runic_gods.challenge.preview.arena", RADIUS * 2 + 1,
                HEADROOM, SPAWN_DISTANCE, site.spawn().getX(), site.spawn().getY(), site.spawn().getZ())
                .withStyle(ChatFormatting.YELLOW));
        List<String> names = site.participants().stream().map(p -> p.getName().getString()).toList();
        player.sendSystemMessage(Component.translatable("runic_gods.challenge.preview.participants",
                names.size(), String.join(", ", names)).withStyle(ChatFormatting.YELLOW));
        player.sendSystemMessage(Component.translatable("runic_gods.challenge.preview.token").withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(Component.translatable("runic_gods.challenge.confirm_hint").withStyle(ChatFormatting.GRAY));
    }

    /**
     * The site's outline for the player who checked it: the floor's edge, the central
     * clearance and every failing cell, drawn as lines that need neither particles nor
     * colour to read, for {@link #MARKER_TICKS}.
     */
    private static void mark(ServerPlayer player, Site site) {
        com.otectus.runic_gods.network.ModNetwork.sendToPlayer(player, new com.otectus.runic_gods.network.SiteMarkersPacket(
                site.spawn(), RADIUS, CENTER_RADIUS, HEADROOM, OUTER_HEADROOM, site.ok(), MARKER_TICKS,
                site.badFloor(), site.blocked()));
    }

    /** The failing cells by coordinates, so a player can find them without the outline or its colours. */
    private static void cellList(ServerPlayer player, String key, List<BlockPos> cells) {
        if (cells.isEmpty()) return;
        List<String> named = new ArrayList<>();
        for (BlockPos cell : cells.subList(0, Math.min(LISTED_CELLS, cells.size()))) {
            named.add(cell.getX() + " " + cell.getY() + " " + cell.getZ());
        }
        Component more = cells.size() > LISTED_CELLS
                ? Component.translatable("runic_gods.challenge.cells.more", cells.size() - LISTED_CELLS) : Component.empty();
        player.sendSystemMessage(Component.translatable(key, cells.size(), String.join("; ", named), more)
                .withStyle(ChatFormatting.GRAY));
    }

    /** The arena's edge in gold; on a refusal, every floor gap in red. Supplements the outline where particles show. */
    private static void highlight(ServerLevel level, Site site, boolean problems) {
        int points = 48;
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0 * i / points;
            level.sendParticles(GOLD, site.spawn().getX() + 0.5 + Math.cos(angle) * RADIUS, site.spawn().getY() + 0.2,
                    site.spawn().getZ() + 0.5 + Math.sin(angle) * RADIUS, 1, 0, 0, 0, 0);
        }
        if (problems) {
            for (BlockPos floor : site.badFloor().subList(0, Math.min(64, site.badFloor().size()))) {
                level.sendParticles(RED, floor.getX() + 0.5, floor.getY() + 1.1, floor.getZ() + 0.5, 2, 0.2, 0, 0.2, 0);
            }
        }
    }

    private static void begin(ServerPlayer player, MonumentBlockEntity monument, GodDefinition god, ItemStack held) {
        ServerLevel level = player.serverLevel();
        // Commit re-validates: the preview reserved nothing.
        Component refusal = preconditions(player, level);
        Site site = evaluate(level, monument, player);
        if (refusal != null || !site.ok()) {
            player.sendSystemMessage((refusal != null ? refusal : Component.translatable("runic_gods.challenge.site_unfit"))
                    .copy().withStyle(ChatFormatting.RED));
            return;
        }
        String dimension = level.dimension().location().toString();
        String spot = dimension + "|" + site.spawn().asLong();
        if (!RESERVED.add(spot)) {
            player.sendSystemMessage(Component.translatable("runic_gods.challenge.problem.reserved").withStyle(ChatFormatting.RED));
            return;
        }
        try {
            TowerAssignment record = TowerAssignment.rite(UUID.randomUUID(), god.id().toString(), site.spawn(),
                    site.bounds(), dimension, player.getUUID());
            Optional<UUID> boss = BossSpawnAnimationHandler.beginSpawnSequence(level, record);
            if (boss.isEmpty()) {
                // Nothing joined the world: the token stays in hand for another try.
                player.sendSystemMessage(Component.translatable("runic_gods.challenge.failed").withStyle(ChatFormatting.RED));
                return;
            }
            GodWorldState.get(level.getServer()).putArena(record.markAlive(boss.get()));
            if (!player.getAbilities().instabuild) {
                held.shrink(1);
            }
            MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.BossSpawnedEvent(god.id().toString(), site.spawn()));
            for (ServerPlayer participant : site.participants()) {
                participant.sendSystemMessage(Component.translatable("runic_gods.challenge.begun", god.displayName(),
                        player.getName()).withStyle(ChatFormatting.GOLD));
            }
            RunicGodsMod.LOGGER.info("Challenge Rite: {} called {}'s avatar at {} in {} (arena {})",
                    player.getName().getString(), god.id(), site.spawn(), dimension, record.arenaId());
        } finally {
            RESERVED.remove(spot);
        }
    }

    // --- Lifecycle --------------------------------------------------------------------

    /** A rite arena's avatar is gone without a victory: its token goes back to the summoner. */
    public static void onAvatarLost(GodBossEntity boss, TowerAssignment arena) {
        if (boss.getServer() != null) {
            onArenaLost(boss.getServer(), arena);
        }
    }

    public static void onArenaLost(MinecraftServer server, TowerAssignment arena) {
        if (arena.source() != TowerAssignment.Source.RITE || arena.summoner() == null) {
            return;
        }
        ResourceLocation godId = ResourceLocation.tryParse(arena.godId());
        if (godId == null) {
            return;
        }
        String id = arena.arenaId() + "/refund";
        GodWorldState state = GodWorldState.get(server);
        state.rewards().grant(id, arena.summoner(), arena.godId(), RewardLedger.Kind.TOKEN_REFUND,
                ChallengeTokenItem.createForGod(godId), server.overworld().getGameTime());
        state.setDirty();
        ServerPlayer summoner = server.getPlayerList().getPlayer(arena.summoner());
        if (summoner != null) {
            summoner.sendSystemMessage(Component.translatable("runic_gods.challenge.refunded")
                    .withStyle(ChatFormatting.GRAY));
            RewardDelivery.deliver(summoner);
        }
    }

    // --- Config -----------------------------------------------------------------------

    static boolean challengeEnabled() {
        try {
            return RunicGodsConfig.SERVER.challengeEnabled.get();
        } catch (RuntimeException e) {
            return true;
        }
    }

    static int minimumTier() {
        try {
            return RunicGodsConfig.SERVER.challengeMinimumTier.get();
        } catch (RuntimeException e) {
            return 2;
        }
    }

    static int maxConcurrent() {
        try {
            return RunicGodsConfig.SERVER.challengeMaxConcurrent.get();
        } catch (RuntimeException e) {
            return 4;
        }
    }

    /** Test seam. */
    public static void clearReservations() {
        RESERVED.clear();
    }
}
