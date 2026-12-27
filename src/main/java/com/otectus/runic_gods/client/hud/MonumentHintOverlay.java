package com.otectus.runic_gods.client.hud;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.client.ClientPrayerHandler;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.monument.MonumentActionResolver;
import com.otectus.runic_gods.monument.MonumentGestures;
import com.otectus.runic_gods.util.TextPalette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What using a monument will do, shown under the crosshair while looking at
 * one: the plain use and the sneaking use for the item in hand, each labelled
 * with the keys the player actually bound. It runs the same resolver the
 * server runs, on what the server synchronized, so the hint and the result
 * agree. The hint has the HUD's backing, wraps on narrow screens, and its
 * offset from the crosshair is configurable and kept on screen.
 */
@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = RunicGodsMod.MODID, value = Dist.CLIENT)
public final class MonumentHintOverlay {

    private static final int PAD = 2;
    private static final int MAX_TEXT_WIDTH = 260;

    private MonumentHintOverlay() {
    }

    @SubscribeEvent
    public static void onRender(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(VanillaGuiLayers.CROSSHAIR)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui
                || !RunicGodsConfig.CLIENT.enableHud.get() || !RunicGodsConfig.CLIENT.monumentHints.get()) return;
        Component use;
        Component sneak;
        if (com.otectus.runic_gods.client.screen.PresentationSettingsScreen.isPreviewing()) {
            // The settings screen's placement preview: what looking at a monument with an empty hand says.
            use = hint(MonumentActionResolver.Action.PRAY);
            sneak = hint(MonumentActionResolver.Action.STATUS);
        } else {
            if (mc.screen != null) return;
            HitResult hit = mc.hitResult;
            if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) return;
            if (!(mc.level.getBlockEntity(blockHit.getBlockPos()) instanceof MonumentBlockEntity monument)) return;
            String god = monument.getGodId();
            var main = MonumentGestures.kindOf(mc.player, mc.player.getMainHandItem(), god);
            var off = MonumentGestures.kindOf(mc.player, mc.player.getOffhandItem(), god);
            var standing = MonumentGestures.standing(mc.player, monument);
            boolean praying = ClientPrayerHandler.isPraying();
            use = hint(resolve(main, off, false, praying, standing));
            sneak = hint(resolve(main, off, true, praying, standing));
        }
        if (use == null && sneak == null) return;

        Font font = mc.font;
        int screenWidth = mc.getWindow().getGuiScaledWidth();
        int screenHeight = mc.getWindow().getGuiScaledHeight();
        int wrap = HudLayout.textWidth(screenWidth, PAD, MAX_TEXT_WIDTH);
        List<FormattedCharSequence> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        Component useKey = mc.options.keyUse.getTranslatedKeyMessage();
        if (use != null) {
            for (FormattedCharSequence line : font.split(Component.translatable("runic_gods.hint.use", useKey, use), wrap)) {
                lines.add(line);
                colors.add(0xFFFFFF);
            }
        }
        if (sneak != null) {
            for (FormattedCharSequence line : font.split(Component.translatable("runic_gods.hint.sneak",
                    mc.options.keyShift.getTranslatedKeyMessage(), useKey, sneak), wrap)) {
                lines.add(line);
                colors.add(TextPalette.SOFT);
            }
        }
        int width = 0;
        for (FormattedCharSequence line : lines) {
            width = Math.max(width, font.width(line));
        }
        int height = lines.size() * (font.lineHeight + 1) - 1;
        HudLayout.Box box = HudLayout.centered(screenWidth, screenHeight, width + 2 * PAD, height + 2 * PAD,
                screenWidth / 2 + RunicGodsConfig.CLIENT.hintOffsetX.get(),
                screenHeight / 2 + RunicGodsConfig.CLIENT.hintOffsetY.get());

        GuiGraphics graphics = event.getGuiGraphics();
        graphics.fill(box.x(), box.y(), box.right(), box.bottom(), DivineHudOverlay.backing());
        int y = box.y() + PAD;
        for (int i = 0; i < lines.size(); i++) {
            FormattedCharSequence line = lines.get(i);
            graphics.drawString(font, line, box.x() + (box.width() - font.width(line)) / 2, y, colors.get(i), true);
            y += font.lineHeight + 1;
        }
    }

    /** The action as vanilla would deliver it: the main hand first, the offhand on a deferral. */
    private static MonumentActionResolver.Action resolve(MonumentActionResolver.ItemKind main,
                                                         MonumentActionResolver.ItemKind off, boolean sneaking,
                                                         boolean praying, MonumentActionResolver.Standing standing) {
        var action = MonumentActionResolver.resolve(InteractionHand.MAIN_HAND, main, off, sneaking, praying, standing);
        if (action == MonumentActionResolver.Action.DEFER) {
            action = MonumentActionResolver.resolve(InteractionHand.OFF_HAND, main, off, sneaking, praying, standing);
        }
        return action;
    }

    private static Component hint(MonumentActionResolver.Action action) {
        return switch (action) {
            case PASS, DEFER -> null;
            default -> Component.translatable("runic_gods.hint.action." + action.name().toLowerCase(Locale.ROOT));
        };
    }
}
