package com.otectus.runic_gods.client.hud;

import com.mojang.blaze3d.vertex.PoseStack;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.client.ClientGodDataCache;
import com.otectus.runic_gods.client.ClientStatus;
import com.otectus.runic_gods.config.HudAnchor;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.DisplaySnapshot;
import com.otectus.runic_gods.data.GodRenderData;
import com.otectus.runic_gods.status.HudState;
import com.otectus.runic_gods.util.DomainColors;
import com.otectus.runic_gods.util.TextPalette;
import com.otectus.runic_gods.worship.FaithClock;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The divine panel: patron and tier with a favor bar, prayer readiness, the
 * curse timer, the trial phase, and scars with atonement progress. Small,
 * anchored to a corner of the player's choosing, scalable, and every element
 * can be switched off on its own. It reads only what the server synchronized
 * to this player.
 *
 * The panel never leaves the screen: long lines wrap, the anchor offsets are
 * clamped to the viewport, and a panel too tall for the screen at its
 * configured scale is drawn smaller. Its backing is opaque enough (see
 * {@link TextPalette}) that every line stays readable over snow or a cave.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, value = Dist.CLIENT)
public final class DivineHudOverlay {

    private static final int BAR_WIDTH = 80;
    private static final int PAD = 3;
    /** The widest a line runs before it wraps, in unscaled GUI pixels. */
    private static final int MAX_TEXT_WIDTH = 220;

    /** One drawn line; {@code barAfter} marks the favor bar's place under the patron line. */
    private record Row(FormattedCharSequence text, int color, boolean barAfter) {
    }

    /** The favor bar under the patron line: how full, in the patron's domain colour. */
    private record Bar(float fill, int color) {
    }

    /** A laid-out panel: its rows, its bar, the scale it is drawn at and where. */
    private record Layout(List<Row> rows, @Nullable Bar bar, float scale, HudLayout.Box box, int barWidth) {
    }

    /**
     * Everything the panel's text and placement depend on. The timers it shows change at most once a
     * second, so the layout is rebuilt when a quarter second has passed or anything else here changed -
     * not on every frame.
     */
    private record Key(@Nullable String god, int favorBits, int state, int tier, HudState hud, long quarterSecond,
                       long revision, boolean renderData, long config, int guiWidth, int guiHeight, String language) {
    }

    /** Measurement seam for the visual acceptance harness: false lays the panel out on every frame. */
    public static boolean cacheLayout = true;
    @Nullable
    private static Key cachedKey;
    @Nullable
    private static Layout cachedLayout;

    private DivineHudOverlay() {
    }

    @SubscribeEvent
    public static void onRender(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay() != VanillaGuiOverlay.HOTBAR.type()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !RunicGodsConfig.CLIENT.enableHud.get()) return;
        if (com.otectus.runic_gods.client.screen.PresentationSettingsScreen.isPreviewing()) {
            preview(event.getGuiGraphics(), mc.font);
            return;
        }
        PlayerDivinityData data = mc.player.getCapability(PlayerDivinityCapability.DIVINITY).orElse(null);
        if (data == null) return;

        HudState hud = ClientStatus.hud();
        long age = ClientStatus.hudAgeMs();
        Key key = key(mc, data, hud, age);
        if (!cacheLayout || !key.equals(cachedKey)) {
            List<Component> lines = new ArrayList<>();
            Bar bar = lines(data, hud, age, lines);
            cachedLayout = lines.isEmpty() ? null : layout(mc.font, lines, bar);
            cachedKey = key;
        }
        if (cachedLayout != null) draw(event.getGuiGraphics(), mc.font, cachedLayout);
    }

    private static Key key(Minecraft mc, PlayerDivinityData data, HudState hud, long age) {
        var c = RunicGodsConfig.CLIENT;
        long config = (c.hudFavor.get() ? 1L : 0L) | (c.hudPrayer.get() ? 2L : 0L) | (c.hudCurse.get() ? 4L : 0L)
                | (c.hudTrial.get() ? 8L : 0L) | ((long) c.hudAnchor.get().ordinal() << 4)
                | ((long) (c.hudScale.get() * 100) << 8) | ((long) c.hudOffsetX.get() << 20) | ((long) c.hudOffsetY.get() << 36);
        ResourceLocation godId = data.getChosenGodId() == null ? null : ResourceLocation.tryParse(data.getChosenGodId());
        return new Key(data.getChosenGodId(), Float.floatToIntBits(data.getFavor()), data.getBlessingState().ordinal(),
                data.getCurrentTier().ordinal(), hud, age / 250L, DisplaySnapshot.client().revision(),
                godId != null && ClientGodDataCache.get(godId) != null, config, mc.getWindow().getGuiScaledWidth(),
                mc.getWindow().getGuiScaledHeight(), mc.options.languageCode);
    }

    /**
     * The placement preview: every element the panel can show, through the same drawing and
     * placement as the live panel, so it sits exactly where the current settings put it.
     */
    private static void preview(GuiGraphics graphics, Font font) {
        List<Component> lines = new ArrayList<>();
        var c = RunicGodsConfig.CLIENT;
        Bar bar = null;
        if (c.hudFavor.get()) {
            lines.add(Component.translatable("runic_gods.hud.patron", Component.translatable("runic_gods.settings.preview.patron"),
                    Component.translatable("runic_gods.tier.devout"), "42").withStyle(ChatFormatting.WHITE));
            bar = new Bar(0.42f, DomainColors.getDomainColorARGB("creation"));
        }
        if (c.hudPrayer.get()) {
            lines.add(TextPalette.color(Component.translatable("runic_gods.hud.prayer_wait", "3m"), TextPalette.DETAIL));
        }
        if (c.hudCurse.get()) {
            lines.add(TextPalette.color(Component.translatable("runic_gods.hud.curse", "12m"), TextPalette.CURSE));
        }
        if (c.hudTrial.get()) {
            lines.add(TextPalette.color(Component.translatable("runic_gods.hud.trial", 2, "4m 10s"), TextPalette.WARNING));
        }
        if (c.hudCurse.get()) {
            lines.add(TextPalette.color(Component.translatable("runic_gods.hud.scars_atonement", 2, 1, 3), TextPalette.SCAR));
        }
        if (!lines.isEmpty()) draw(graphics, font, layout(font, lines, bar));
    }

    /**
     * Fills in the panel's lines, in order, and returns the favor bar, or null without one.
     * Prayer readiness has its own switch: hiding the favor line keeps it.
     */
    @Nullable
    private static Bar lines(PlayerDivinityData data, HudState hud, long age, List<Component> lines) {
        Bar bar = null;
        boolean bound = data.getChosenGodId() != null;
        if (RunicGodsConfig.CLIENT.hudFavor.get() && bound) {
            ResourceLocation godId = ResourceLocation.tryParse(data.getChosenGodId());
            DisplaySnapshot.GodDisplay god = godId == null ? null : DisplaySnapshot.client().god(godId);
            GodRenderData render = godId == null ? null : ClientGodDataCache.get(godId);
            String name = god != null ? god.displayName() : render != null ? render.displayName() : data.getChosenGodId();
            MutableComponent patron = Component.translatable("runic_gods.hud.patron", name,
                    Component.translatable("runic_gods.tier." + data.getCurrentTier().getTierKey()),
                    String.format(java.util.Locale.ROOT, "%.0f", data.getFavor()));
            lines.add(data.getBlessingState() == BlessingState.ACTIVE ? patron.withStyle(ChatFormatting.WHITE)
                    : TextPalette.color(patron, TextPalette.DETAIL));
            float cap = god != null && god.favorCap() > 0 ? god.favorCap() : 100f;
            bar = new Bar(Math.max(0f, Math.min(1f, data.getFavor() / cap)), DomainColors.getDomainColorARGB(
                    god != null ? god.divineDomain() : render != null ? render.divineDomain() : ""));
        }
        if (bound && (RunicGodsConfig.CLIENT.hudFavor.get() || RunicGodsConfig.CLIENT.hudPrayer.get())
                && data.getBlessingState() == BlessingState.HALTED) {
            lines.add(TextPalette.color(Component.translatable("runic_gods.hud.halted"), TextPalette.WARNING));
        } else if (bound && RunicGodsConfig.CLIENT.hudPrayer.get()) {
            long prayer = hud.prayerWaitSeconds() * 1000L - age;
            lines.add(prayer <= 0 ? Component.translatable("runic_gods.hud.prayer_ready").withStyle(ChatFormatting.GREEN)
                    : TextPalette.color(Component.translatable("runic_gods.hud.prayer_wait", FaithClock.describe(prayer)),
                    TextPalette.DETAIL));
        }
        if (RunicGodsConfig.CLIENT.hudCurse.get() && hud.curseRemainingMs() > 0) {
            lines.add(TextPalette.color(Component.translatable("runic_gods.hud.curse",
                    FaithClock.describe(Math.max(0L, hud.curseRemainingMs() - age))), TextPalette.CURSE));
        }
        if (RunicGodsConfig.CLIENT.hudTrial.get() && hud.trialStatus() > 0) {
            lines.add(trialLine(hud, age));
        }
        if (RunicGodsConfig.CLIENT.hudCurse.get() && hud.activeScars() > 0) {
            lines.add(TextPalette.color(hud.atonementNeeded() > 0
                    ? Component.translatable("runic_gods.hud.scars_atonement", hud.activeScars(), hud.atonement(),
                    hud.atonementNeeded())
                    : Component.translatable("runic_gods.hud.scars", hud.activeScars()), TextPalette.SCAR));
        }
        if (hud.sanguinePactTicks() > 0) {
            long remMs = Math.max(0L, hud.sanguinePactTicks() * 50L - age);
            if (remMs > 0L) {
                lines.add(Component.translatable("runic_gods.hud.sanguine_pact",
                        String.format(java.util.Locale.ROOT, "%.1fs", remMs / 1000.0)).withStyle(ChatFormatting.RED));
            }
        }
        if (hud.questSummary() != null && !hud.questSummary().isEmpty()) {
            String[] parts = hud.questSummary().split("\\|");
            if (parts.length == 3) {
                lines.add(Component.translatable("runic_gods.hud.quest",
                        Component.translatableWithFallback("runic_gods.quest." + parts[0] + ".title", parts[0]),
                        parts[1], parts[2]).withStyle(ChatFormatting.AQUA));
            }
        }
        if (hud.activeOmen() != null && !hud.activeOmen().isEmpty()) {
            String path = hud.activeOmen().contains(":")
                    ? hud.activeOmen().substring(hud.activeOmen().indexOf(':') + 1) : hud.activeOmen();
            lines.add(Component.translatable("runic_gods.hud.omen",
                    Component.translatableWithFallback("runic_gods.omen." + path + ".title", path))
                    .withStyle(ChatFormatting.GOLD));
        }
        return bar;
    }

    private static Component trialLine(HudState hud, long age) {
        return switch (hud.trialStatus()) {
            case 2 -> Component.translatable("runic_gods.hud.trial.paused", hud.trialPhase()).withStyle(ChatFormatting.GOLD);
            case 3 -> TextPalette.color(Component.translatable("runic_gods.hud.trial.recovery"), TextPalette.WARNING);
            default -> {
                long warmupMs = hud.trialWarmupTicks() * 50L - age;
                if (warmupMs > 0) {
                    yield Component.translatable("runic_gods.hud.trial.telegraph", hud.trialPhase(),
                            FaithClock.describe(warmupMs)).withStyle(ChatFormatting.YELLOW);
                }
                long left = hud.trialRemainingTicks() * 50L - Math.max(0L, age - hud.trialWarmupTicks() * 50L);
                yield TextPalette.color(Component.translatable("runic_gods.hud.trial", hud.trialPhase(),
                        FaithClock.describe(Math.max(0L, left))), TextPalette.WARNING);
            }
        };
    }

    /** Wraps, sizes and places the panel: the part worth keeping between frames. */
    private static Layout layout(Font font, List<Component> lines, @Nullable Bar bar) {
        boolean withBar = bar != null;
        Minecraft mc = Minecraft.getInstance();
        float scale = RunicGodsConfig.CLIENT.hudScale.get().floatValue();
        HudAnchor anchor = RunicGodsConfig.CLIENT.hudAnchor.get();
        int guiWidth = mc.getWindow().getGuiScaledWidth();
        int guiHeight = mc.getWindow().getGuiScaledHeight();

        List<Row> rows = rows(font, lines, withBar, (int) (guiWidth / scale));
        float fitted = HudLayout.fitScale(scale, guiHeight, height(font, rows, withBar));
        if (fitted != scale) {
            // A panel too tall to fit is drawn smaller rather than losing its last lines off screen.
            scale = fitted;
            rows = rows(font, lines, withBar, (int) (guiWidth / scale));
        }
        int width = withBar ? BAR_WIDTH : 0;
        for (Row row : rows) {
            width = Math.max(width, font.width(row.text()));
        }
        int screenWidth = (int) (guiWidth / scale);
        int screenHeight = (int) (guiHeight / scale);
        HudLayout.Box box = HudLayout.anchored(screenWidth, screenHeight, width + 2 * PAD,
                height(font, rows, withBar) + 2 * PAD, anchor,
                RunicGodsConfig.CLIENT.hudOffsetX.get(), RunicGodsConfig.CLIENT.hudOffsetY.get());
        return new Layout(rows, bar, scale, box, Math.min(BAR_WIDTH, width));
    }

    private static void draw(GuiGraphics graphics, Font font, Layout layout) {
        HudLayout.Box box = layout.box();
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.scale(layout.scale(), layout.scale(), 1f);
        graphics.fill(box.x(), box.y(), box.right(), box.bottom(), backing());
        int lineY = box.y() + PAD;
        for (Row row : layout.rows()) {
            graphics.drawString(font, row.text(), box.x() + PAD, lineY, row.color(), true);
            lineY += font.lineHeight + 1;
            if (row.barAfter() && layout.bar() != null) {
                int left = box.x() + PAD;
                graphics.fill(left, lineY, left + layout.barWidth(), lineY + 2, 0xFF4A4A4A);
                graphics.fill(left, lineY, left + (int) (layout.barWidth() * layout.bar().fill()), lineY + 2,
                        0xFF000000 | layout.bar().color());
                lineY += 4;
            }
        }
        pose.popPose();
    }

    /** Wraps each line to what fits beside the padding; the bar follows the first line's last row. */
    private static List<Row> rows(Font font, List<Component> lines, boolean withBar, int screenWidth) {
        int wrap = HudLayout.textWidth(screenWidth, PAD, MAX_TEXT_WIDTH);
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            Component line = lines.get(i);
            int color = line.getStyle().getColor() != null ? line.getStyle().getColor().getValue() : 0xFFFFFF;
            List<FormattedCharSequence> parts = font.split(line, wrap);
            if (parts.isEmpty()) parts = List.of(FormattedCharSequence.EMPTY);
            for (int j = 0; j < parts.size(); j++) {
                rows.add(new Row(parts.get(j), color, withBar && i == 0 && j == parts.size() - 1));
            }
        }
        return rows;
    }

    private static int height(Font font, List<Row> rows, boolean withBar) {
        return rows.size() * (font.lineHeight + 1) + (withBar ? 4 : 0);
    }

    /** The configured backing behind the HUD's text, shared by the panel, the monument hint and the prayer label. */
    public static int backing() {
        return TextPalette.backing(RunicGodsConfig.CLIENT.hudBackgroundOpacity.get());
    }
}
