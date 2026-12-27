package com.otectus.runic_gods.gametest;

import com.mojang.authlib.GameProfile;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.phys.Vec3;

import net.minecraft.world.level.ChunkPos;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Shared helpers for the mod's GameTests. Server-side only - nothing in here
 * may touch client classes.
 */
public class GameTestSupport {

    /**
     * A server player that never touches its network connection.
     *
     * {@code makeMockServerPlayerInLevel()} logs its player in, and the harness
     * connection has no netty channel, so the login dies before any mod code
     * runs. This one is constructed directly. Its listener discards outbound
     * packets without opening a channel, preserving normal server effect and
     * advancement logic while allowing tests to exercise real blessed items.
     */
    public static ServerPlayer mockServerPlayer(GameTestHelper helper, BlockPos relPos) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = new ServerPlayer(level.getServer(), level,
                new GameProfile(UUID.randomUUID(), "gametest")) {
            @Override
            protected ItemCooldowns createItemCooldowns() {
                return new ItemCooldowns();
            }

            @Override
            public void sendSystemMessage(Component message) {
            }

            @Override
            public void sendSystemMessage(Component message, boolean actionBar) {
            }
        };
        player.connection = new ServerGamePacketListenerImpl(level.getServer(),
                new Connection(PacketFlow.SERVERBOUND), player) {
            @Override
            public void send(Packet<?> packet, PacketSendListener listener) {
                // Headless fixture: no outbound transport, but server callbacks remain intact.
            }
        };
        Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(relPos));
        player.moveTo(pos.x, pos.y, pos.z, 0.0f, 0.0f);
        return player;
    }

    /** Spawns a boss at a structure-relative position and binds it to a god. */
    public static GodBossEntity spawnBoss(GameTestHelper helper, String godId, BlockPos relPos) {
        GodBossEntity boss = helper.spawn(ModEntities.GOD_BOSS.get(), relPos);
        boss.initializeForGod(godId);
        return boss;
    }

    /** Saves a boss to NBT, discards it, and reloads a fresh copy into the level. */
    public static GodBossEntity nbtRoundTrip(GameTestHelper helper, GodBossEntity boss) {
        CompoundTag tag = new CompoundTag();
        boss.saveWithoutId(tag);
        boss.discard();
        GodBossEntity copy = ModEntities.GOD_BOSS.get().create(helper.getLevel());
        copy.load(tag);
        helper.getLevel().addFreshEntity(copy);
        return copy;
    }

    /** Sets the boss to the given fraction of its max health. */
    public static void damageToPercent(GodBossEntity boss, float pct) {
        boss.setHealth(boss.getMaxHealth() * pct);
    }

    /**
     * In Minecraft 1.20.1 GameTestServer, freshly force-loaded arena chunks can start
     * executing tick-0 test code before PersistentEntitySectionManager promotes their
     * entity sections from HIDDEN to TICKING -- causing addFreshEntity to return true
     * while immediate getEntity(UUID) / getEntitiesOfClass lookups return null/empty.
     * Wait until every chunk covering the 24x24 arena has entity-ticking sections loaded.
     */
    public static void whenArenaEntitiesReady(GameTestHelper helper, Runnable action) {
        ServerLevel level = helper.getLevel();
        BlockPos a = helper.absolutePos(new BlockPos(0, 2, 0));
        BlockPos b = helper.absolutePos(new BlockPos(23, 2, 23));
        int minCx = Math.min(a.getX(), b.getX()) >> 4;
        int maxCx = Math.max(a.getX(), b.getX()) >> 4;
        int minCz = Math.min(a.getZ(), b.getZ()) >> 4;
        int maxCz = Math.max(a.getZ(), b.getZ()) >> 4;
        if (arenaChunksEntityReady(level, minCx, maxCx, minCz, maxCz)) {
            action.run();
            return;
        }
        AtomicBoolean ran = new AtomicBoolean(false);
        helper.onEachTick(() -> {
            if (!ran.get() && arenaChunksEntityReady(level, minCx, maxCx, minCz, maxCz)) {
                ran.set(true);
                action.run();
            }
        });
    }

    private static boolean arenaChunksEntityReady(ServerLevel level, int minCx, int maxCx, int minCz, int maxCz) {
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                if (!level.hasChunk(cx, cz)) {
                    return false;
                }
            }
        }
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                ChunkPos cp = new ChunkPos(cx, cz);
                if (!level.isNaturalSpawningAllowed(cp) || !level.areEntitiesLoaded(cp.toLong())) {
                    return false;
                }
            }
        }
        return true;
    }
}
