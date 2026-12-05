package com.otectus.runic_gods.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.network.BossVisualEffectPacket;
import com.otectus.runic_gods.util.DomainColors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Tick-timed, independent accessibility controls; draws once per HUD, never once per overlay. */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, value = Dist.CLIENT)
public final class BossFightScreenEffects {
    private static int shakeTicks, shakeDuration, vignetteTicks;
    private static float shakeIntensity, red, green, blue;
    private static long lastAccentTick = Long.MIN_VALUE;
    private BossFightScreenEffects() {}

    public static void reset() {
        shakeTicks = shakeDuration = vignetteTicks = 0;
        shakeIntensity = 0;
        lastAccentTick = Long.MIN_VALUE;
    }

    public static void handleEffect(BossVisualEffectPacket.EffectType type, double x, double y, double z) {
        handleEffect(type, x, y, z, "");
    }

    public static void handleEffect(BossVisualEffectPacket.EffectType type, double x, double y, double z, String domain) {
        if (!RunicGodsConfig.COMMON.bossScreenEffectsEnabled.get()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        double distance = mc.player.distanceToSqr(x, y, z);
        if (distance > 40 * 40) return;
        float attenuation = 1f - (float) Math.sqrt(distance) / 40f;
        boolean shake = type == BossVisualEffectPacket.EffectType.CAMERA_SHAKE_LIGHT
                || type == BossVisualEffectPacket.EffectType.CAMERA_SHAKE_HEAVY;
        if (shake) {
            if (!RunicGodsConfig.CLIENT.screenShakeEnabled.get() || shakeTicks > 0) return;
            shakeTicks = shakeDuration = 10;
            shakeIntensity = attenuation * (type == BossVisualEffectPacket.EffectType.CAMERA_SHAKE_HEAVY ? .6f : .25f);
        } else {
            if (!RunicGodsConfig.CLIENT.vignetteEnabled.get()) return;
            long now = mc.level.getGameTime();
            if (lastAccentTick != Long.MIN_VALUE && now - lastAccentTick < 40) return;
            lastAccentTick = now;
            vignetteTicks = 30;
            var color = DomainColors.getDomainColor(domain);
            red = color.x(); green = color.y(); blue = color.z();
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || Minecraft.getInstance().isPaused()) return;
        if (Minecraft.getInstance().level == null) { reset(); return; }
        if (shakeTicks > 0) shakeTicks--;
        if (vignetteTicks > 0) vignetteTicks--;
    }

    @SubscribeEvent
    public static void onCameraSetup(ViewportEvent.ComputeCameraAngles event) {
        if (shakeTicks == 0 || !RunicGodsConfig.COMMON.bossScreenEffectsEnabled.get()
                || !RunicGodsConfig.CLIENT.screenShakeEnabled.get()) return;
        float intensity = shakeIntensity * shakeTicks / Math.max(1, shakeDuration);
        event.setPitch(event.getPitch() + (float) Math.sin(shakeTicks * .5) * intensity);
        event.setYaw(event.getYaw() + (float) Math.cos(shakeTicks * .4) * intensity * .5f);
    }

    /** The edge tint is a HUD overlay: the master HUD switch and F1 hide it with the rest. */
    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        if (vignetteTicks == 0 || !RunicGodsConfig.COMMON.bossScreenEffectsEnabled.get()
                || !RunicGodsConfig.CLIENT.vignetteEnabled.get() || !RunicGodsConfig.CLIENT.hudBoss.get()
                || !RunicGodsConfig.CLIENT.enableHud.get()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        float w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        float inset = Math.min(w, h) * .08f;
        float fade = Math.min((30 - vignetteTicks) / 8f, vignetteTicks / 16f);
        float alpha = Math.max(0, Math.min(1, fade)) * (RunicGodsConfig.CLIENT.flashesEnabled.get() ? .15f : .08f);
        RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        edge(buffer, 0, 0, w, 0, w - inset, inset, inset, inset, alpha);
        edge(buffer, w, 0, w, h, w - inset, h - inset, w - inset, inset, alpha);
        edge(buffer, w, h, 0, h, inset, h - inset, w - inset, h - inset, alpha);
        edge(buffer, 0, h, 0, 0, inset, inset, inset, h - inset, alpha);
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.disableBlend();
    }

    private static void edge(BufferBuilder buffer, float ax, float ay, float bx, float by,
                             float cx, float cy, float dx, float dy, float alpha) {
        buffer.vertex(ax, ay, 0).color(red, green, blue, alpha).endVertex();
        buffer.vertex(bx, by, 0).color(red, green, blue, alpha).endVertex();
        buffer.vertex(cx, cy, 0).color(red, green, blue, 0).endVertex();
        buffer.vertex(dx, dy, 0).color(red, green, blue, 0).endVertex();
    }
}
