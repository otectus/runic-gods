package com.otectus.runic_gods.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.network.CeremonySyncPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client cache and floating orbiting item renderer for active in-world ceremonies.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, value = Dist.CLIENT)
public final class ClientCeremonyCache {

    private record Entry(BlockPos pos, String godId, ItemStack stack, long startedMs, int totalTicks) {
    }

    private static final Map<BlockPos, Entry> ACTIVE = new ConcurrentHashMap<>();

    private ClientCeremonyCache() {
    }

    public static void apply(CeremonySyncPacket packet) {
        if (!packet.active()) {
            ACTIVE.remove(packet.altarPos());
            return;
        }
        long now = System.currentTimeMillis();
        long started = now - packet.elapsedTicks() * 50L;
        ACTIVE.put(packet.altarPos().immutable(),
                new Entry(packet.altarPos().immutable(), packet.godId(), packet.displayStack(), started,
                        Math.max(1, packet.totalTicks())));
    }

    public static void clear() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = System.currentTimeMillis();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        var it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Entry entry = it.next().getValue();
            float elapsedSec = (now - entry.startedMs()) / 1000.0f;
            float totalSec = entry.totalTicks() / 20.0f;
            if (elapsedSec > totalSec + 1.5f) {
                it.remove();
                continue;
            }
            if (entry.stack().isEmpty()) continue;
            float progress = Math.min(1.0f, Math.max(0.0f, elapsedSec / Math.max(0.1f, totalSec)));
            double angle = elapsedSec * 3.8;
            double orbitRadius = 0.55 * (1.0 - progress * 0.65);
            double x = entry.pos().getX() + 0.5 + Math.cos(angle) * orbitRadius - cam.x;
            double y = entry.pos().getY() + 1.25 + progress * 0.55 + Math.sin(elapsedSec * 5.0) * 0.08 - cam.y;
            double z = entry.pos().getZ() + 0.5 + Math.sin(angle) * orbitRadius - cam.z;

            pose.pushPose();
            pose.translate(x, y, z);
            pose.mulPose(Axis.YP.rotation((float) (elapsedSec * 2.4)));
            float scale = 0.65f + progress * 0.15f;
            pose.scale(scale, scale, scale);
            mc.getItemRenderer().renderStatic(entry.stack(), ItemDisplayContext.GROUND,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buffers, mc.level, 0);
            pose.popPose();
        }
        buffers.endBatch();
    }
}
