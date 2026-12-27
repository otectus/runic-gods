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

import java.util.UUID;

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
                new GameProfile(UUID.randomUUID(), "gametest"),
                net.minecraft.server.level.ClientInformation.createDefault()) {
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
                new Connection(PacketFlow.SERVERBOUND), player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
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
}
