package com.otectus.runic_gods.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.client.hud.DivineHudOverlay;
import com.otectus.runic_gods.client.hud.HudLayout;
import com.otectus.runic_gods.util.DomainColors;
import com.otectus.runic_gods.util.TextPalette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

/**
 * Renders a prayer progress bar on the HUD when the player is actively praying:
 * a bar with the remaining time above it, on the shared HUD backing. It sits a
 * configurable distance above the bottom edge (clear of the hotbar by
 * default), narrows on small screens and never leaves the viewport.
 */
@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = RunicGodsMod.MODID, value = Dist.CLIENT)
public class PrayerHudOverlay {

    private static final int BAR_WIDTH = 182;
    private static final int BAR_HEIGHT = 5;
    private static final int LABEL_GAP = 2;

    // Color constants (ARGB)
    private static final int BG_COLOR = 0xAA000000;
    private static final int BORDER_COLOR = 0xFF333333;
    // Default gold fallback
    private static final int DEFAULT_FILL_START = 0xFFCCA832;
    private static final int DEFAULT_FILL_END = 0xFFFFD700;
    private static final int DEFAULT_TEXT_COLOR = 0xFFF0D77A;

    @SubscribeEvent
    public static void onRenderGuiOverlay(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(VanillaGuiLayers.EXPERIENCE_BAR)) return;
        if (!RunicGodsConfig.CLIENT.enableHud.get() || !RunicGodsConfig.CLIENT.hudPrayer.get()) return;
        // The settings screen's placement preview shows the bar part-way through a prayer.
        boolean preview = com.otectus.runic_gods.client.screen.PresentationSettingsScreen.isPreviewing();
        if (!preview && !ClientPrayerHandler.isPraying()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;

        GuiGraphics gui = event.getGuiGraphics();
        int screenWidth = mc.getWindow().getGuiScaledWidth();
        int screenHeight = mc.getWindow().getGuiScaledHeight();

        float progress = preview ? 0.6f : ClientPrayerHandler.getProgress();
        int remainingSeconds = preview ? 12 : ClientPrayerHandler.getRemainingSeconds();

        // Text: remaining time
        net.minecraft.network.chat.Component timeText = remainingSeconds > 0
                ? net.minecraft.network.chat.Component.translatable("runic_gods.hud.praying",
                        String.format(java.util.Locale.ROOT, "%d:%02d", remainingSeconds / 60, remainingSeconds % 60))
                : net.minecraft.network.chat.Component.translatable("runic_gods.hud.prayer_complete");

        int barWidth = Math.min(BAR_WIDTH, screenWidth - 2 * HudLayout.EDGE - 2);
        int textWidth = mc.font.width(timeText);
        int blockWidth = Math.max(barWidth + 2, textWidth + 4);
        int blockHeight = mc.font.lineHeight + LABEL_GAP + BAR_HEIGHT + 2;
        int top = screenHeight - RunicGodsConfig.CLIENT.prayerOffsetY.get() - mc.font.lineHeight - LABEL_GAP - 1;
        HudLayout.Box block = HudLayout.centered(screenWidth, screenHeight, blockWidth, blockHeight,
                screenWidth / 2 + RunicGodsConfig.CLIENT.prayerOffsetX.get(), top);
        int barX = block.x() + (blockWidth - barWidth) / 2;
        int barY = block.bottom() - BAR_HEIGHT - 1;

        // The label's backing keeps the timer readable over bright terrain.
        gui.fill(block.x() + (blockWidth - textWidth) / 2 - 2, block.y() - 1,
                block.x() + (blockWidth + textWidth) / 2 + 2, block.y() + mc.font.lineHeight, DivineHudOverlay.backing());

        // Border
        gui.fill(barX - 1, barY - 1, barX + barWidth + 1, barY + BAR_HEIGHT + 1, BORDER_COLOR);

        // Background
        gui.fill(barX, barY, barX + barWidth, barY + BAR_HEIGHT, BG_COLOR);

        // Resolve domain color for the player's bound god
        int fillStart = DEFAULT_FILL_START;
        int fillEnd = DEFAULT_FILL_END;
        int textColor = DEFAULT_TEXT_COLOR;
        var schoolColor = getPlayerSchoolColor(mc);
        if (schoolColor != null) {
            int r = (int)(schoolColor.x() * 255);
            int g = (int)(schoolColor.y() * 255);
            int b = (int)(schoolColor.z() * 255);
            // Darker variant for start, brighter for end
            fillStart = 0xFF000000 | (Math.max(0, r - 40) << 16) | (Math.max(0, g - 40) << 8) | Math.max(0, b - 40);
            fillEnd = 0xFF000000 | (Math.min(255, r + 20) << 16) | (Math.min(255, g + 20) << 8) | Math.min(255, b + 20);
            // The label takes the patron's colour lifted halfway to white, so a dark domain stays legible.
            textColor = 0xFF000000 | TextPalette.composite(0xFFFFFF, fillEnd & 0xFFFFFF, 0.5);
        }

        // Fill bar with smooth interpolation
        float smoothProgress = Mth.clamp(progress, 0.0f, 1.0f);
        int fillWidth = (int) (barWidth * smoothProgress);
        final int finalFillStart = fillStart;
        final int finalFillEnd = fillEnd;
        if (fillWidth > 0) {
            // Lerp color based on progress
            int color = lerpColor(finalFillStart, finalFillEnd, smoothProgress);
            gui.fill(barX, barY, barX + fillWidth, barY + BAR_HEIGHT, color);

            // Shimmer effect on the leading edge
            if (fillWidth > 2 && fillWidth < barWidth) {
                long time = System.currentTimeMillis();
                float shimmer = (float) (Math.sin(time * 0.005) * 0.5 + 0.5);
                int shimmerAlpha = (int) (shimmer * 80);
                int shimmerColor = (shimmerAlpha << 24) | 0xFFFFFF;
                gui.fill(barX + fillWidth - 2, barY, barX + fillWidth, barY + BAR_HEIGHT, shimmerColor);
            }
        }

        gui.drawString(mc.font, timeText, block.x() + (blockWidth - textWidth) / 2, block.y(), textColor, true);
    }

    /**
     * The patron's domain color, from what the server synchronized; the server registries are not read
     * here. Null - the gold fallback - until the patron and its render data have arrived.
     */
    private static Vector3f getPlayerSchoolColor(Minecraft mc) {
        if (mc.player == null) return null;
        // LazyOptional.map refuses a null result, so the lookup is done outside it.
        var data = com.otectus.runic_gods.capability.PlayerDivinityCapability.get(mc.player).orElse(null);
        if (data == null || data.getChosenGodId() == null) return null;
        ResourceLocation godId = ResourceLocation.tryParse(data.getChosenGodId());
        var render = godId == null ? null : ClientGodDataCache.get(godId);
        return render == null ? null : DomainColors.getDomainColor(render.divineDomain());
    }

    private static int lerpColor(int from, int to, float t) {
        int fa = (from >> 24) & 0xFF;
        int fr = (from >> 16) & 0xFF;
        int fg = (from >> 8) & 0xFF;
        int fb = from & 0xFF;

        int ta = (to >> 24) & 0xFF;
        int tr = (to >> 16) & 0xFF;
        int tg = (to >> 8) & 0xFF;
        int tb = to & 0xFF;

        int a = (int) Mth.lerp(t, fa, ta);
        int r = (int) Mth.lerp(t, fr, tr);
        int g = (int) Mth.lerp(t, fg, tg);
        int b = (int) Mth.lerp(t, fb, tb);

        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
