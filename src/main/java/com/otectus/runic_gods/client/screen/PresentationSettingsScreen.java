package com.otectus.runic_gods.client.screen;

import com.mojang.serialization.Codec;
import com.otectus.runic_gods.config.ConfigBatch;
import com.otectus.runic_gods.config.RunicGodsConfig;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntFunction;

/**
 * Runic Gods' presentation settings, in-game: the HUD, the codex and the
 * effects, each a page of ordinary vanilla option widgets (so Tab, the arrow
 * keys and the narrator work as they do in Minecraft's own options), each with
 * a description. "Preview placement" hides the list and shows the real divine
 * panel, prayer bar and monument hint where the current settings put them.
 * "Reset page" restores the declared defaults of the page shown.
 *
 * Only this player's client configuration is edited; every change is saved
 * at once. Server and pack-wide settings are not shown and never changed.
 */
@OnlyIn(Dist.CLIENT)
public class PresentationSettingsScreen extends Screen {

    private enum Page { HUD, CODEX, EFFECTS }

    private static boolean previewing;

    @Nullable
    private final Screen parent;
    private Page page = Page.HUD;
    private OptionRowList list;
    /** The config values on the page shown, for the reset. */
    private final List<ModConfigSpec.ConfigValue<?>> shown = new ArrayList<>();

    public PresentationSettingsScreen(@Nullable Screen parent) {
        super(Component.translatable("runic_gods.settings.title"));
        this.parent = parent;
    }

    /** Whether the placement preview is up; the real HUD overlays draw their previews then. */
    public static boolean isPreviewing() {
        return previewing;
    }

    @Override
    protected void init() {
        if (previewing) {
            addRenderableWidget(Button.builder(Component.translatable("runic_gods.settings.preview.done"), b -> {
                previewing = false;
                rebuildWidgets();
            }).bounds(this.width / 2 - 75, this.height / 2 - 10, 150, 20).build());
            return;
        }
        int tabWidth = Math.min(100, (this.width - 40) / 3);
        int tabsLeft = this.width / 2 - (3 * tabWidth + 8) / 2;
        for (Page each : Page.values()) {
            Component label = Component.translatable("runic_gods.settings.page." + each.name().toLowerCase(Locale.ROOT));
            Button tab = addRenderableWidget(Button.builder(each == page
                            ? Component.translatable("runic_gods.settings.page.selected", label) : label, b -> {
                        page = each;
                        rebuildWidgets();
                    })
                    .bounds(tabsLeft + each.ordinal() * (tabWidth + 4), 24, tabWidth, 20).build());
            tab.setTooltip(Tooltip.create(Component.translatable("runic_gods.settings.page.tooltip", label)));
        }
        list = new OptionRowList(this.minecraft, this.width, Math.max(40, this.height - 82), 50, 25);
        shown.clear();
        switch (page) {
            case HUD -> hudPage();
            case CODEX -> codexPage();
            case EFFECTS -> effectsPage();
        }
        addWidget(list);
        int bottom = this.height - 26;
        int width = Math.min(150, (this.width - 24) / 3);
        int left = this.width / 2 - (3 * width + 8) / 2;
        addRenderableWidget(Button.builder(Component.translatable("runic_gods.settings.preview"), b -> {
                    previewing = true;
                    rebuildWidgets();
                }).bounds(left, bottom, width, 20)
                .tooltip(Tooltip.create(Component.translatable("runic_gods.settings.preview.tooltip"))).build());
        addRenderableWidget(Button.builder(Component.translatable("runic_gods.settings.reset"), b -> resetPage())
                .bounds(left + width + 4, bottom, width, 20)
                .tooltip(Tooltip.create(Component.translatable("runic_gods.settings.reset.tooltip"))).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(left + 2 * (width + 4), bottom, width, 20).build());
    }

    private void hudPage() {
        var c = RunicGodsConfig.CLIENT;
        list.addSmall(new OptionInstance<?>[]{
                bool("enableHud", c.enableHud), bool("hudFavor", c.hudFavor),
                bool("hudPrayer", c.hudPrayer), bool("hudCurse", c.hudCurse),
                bool("hudTrial", c.hudTrial), bool("hudBoss", c.hudBoss),
                choice("hudAnchor", c.hudAnchor, com.otectus.runic_gods.config.HudAnchor.values()),
                scaled("hudScale", c.hudScale, 10, 40, 0.05, value -> Component.literal(String.format(Locale.ROOT, "%.2fx", value * 0.05))),
                range("hudOffsetX", c.hudOffsetX, 0, 2000), range("hudOffsetY", c.hudOffsetY, 0, 2000),
                scaled("hudBackgroundOpacity", c.hudBackgroundOpacity, 0, 100, 0.01, percent()),
                bool("monumentHints", c.monumentHints),
                range("prayerOffsetX", c.prayerOffsetX, -2000, 2000), range("prayerOffsetY", c.prayerOffsetY, 0, 2000),
                range("hintOffsetX", c.hintOffsetX, -2000, 2000), range("hintOffsetY", c.hintOffsetY, -2000, 2000),
                bool("tutorialToasts", c.tutorialToasts), bool("monumentHalo", c.monumentHalo)});
    }

    private void codexPage() {
        var c = RunicGodsConfig.CLIENT;
        list.addSmall(new OptionInstance<?>[]{
                choice("codexLayout", c.codexLayout, com.otectus.runic_gods.config.CodexLayoutMode.values()),
                bool("codexLargeText", c.codexLargeText),
                range("codexLineSpacing", c.codexLineSpacing, 0, 4), bool("codexAutoCycle", c.codexAutoCycle)});
    }

    private void effectsPage() {
        var c = RunicGodsConfig.CLIENT;
        list.addSmall(new OptionInstance<?>[]{
                choice("particleTier", c.particleTier, com.otectus.runic_gods.config.ParticleTier.values()),
                scaled("emissiveIntensity", c.emissiveIntensity, 0, 100, 0.01, percent()),
                bool("trailsEnabled", c.trailsEnabled), bool("distortionEnabled", c.distortionEnabled),
                bool("flashesEnabled", c.flashesEnabled), bool("screenShakeEnabled", c.screenShakeEnabled),
                bool("vignetteEnabled", c.vignetteEnabled), bool("ambientEffectsEnabled", c.ambientEffectsEnabled),
                bool("persistentArenaEffectsEnabled", c.persistentArenaEffectsEnabled),
                bool("lodestoneParticlesEnabled", c.lodestoneParticlesEnabled),
                bool("playerAnimations", c.playerAnimations),
                range("vfxDistance", c.vfxDistance, 16, 96),
                range("maxParticlesPerTick", c.maxParticlesPerTick, 16, 512),
                range("maxEncounterParticlesPerTick", c.maxEncounterParticlesPerTick, 4, 128)});
    }

    private void resetPage() {
        // One write for the whole page: setting each value in turn lets Forge's file reload undo some of them.
        Map<ModConfigSpec.ConfigValue<?>, Object> defaults = new LinkedHashMap<>();
        for (ModConfigSpec.ConfigValue<?> value : shown) {
            defaults.put(value, value.getDefault());
        }
        ConfigBatch.apply(RunicGodsConfig.CLIENT_SPEC, defaults);
        rebuildWidgets();
    }

    private static <T> void store(ModConfigSpec.ConfigValue<T> value, T next) {
        ConfigBatch.set(RunicGodsConfig.CLIENT_SPEC, value, next);
    }

    /** The translation key for a config key: {@code hudBackgroundOpacity} is {@code runic_gods.settings.hud_background_opacity}. */
    static String langKey(String key) {
        return "runic_gods.settings." + key.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }

    private static <T> OptionInstance.TooltipSupplier<T> description(String key) {
        return OptionInstance.cachedConstantTooltip(Component.translatable(langKey(key) + ".desc"));
    }

    private OptionInstance<Boolean> bool(String key, ModConfigSpec.BooleanValue value) {
        shown.add(value);
        return OptionInstance.createBoolean(langKey(key), description(key), value.get(),
                next -> store(value, next));
    }

    private <E extends Enum<E>> OptionInstance<E> choice(String key, ModConfigSpec.EnumValue<E> value, E[] values) {
        shown.add(value);
        // The value only: a cycle button puts its caption in front itself.
        return new OptionInstance<>(langKey(key), description(key),
                (caption, current) -> Component.translatable(langKey(key) + "." + current.name().toLowerCase(Locale.ROOT)),
                new OptionInstance.Enum<>(Arrays.asList(values), Codec.INT.xmap(i -> values[i], Enum::ordinal)),
                value.get(), next -> store(value, next));
    }

    private OptionInstance<Integer> range(String key, ModConfigSpec.IntValue value, int min, int max) {
        shown.add(value);
        return new OptionInstance<>(langKey(key), description(key),
                (caption, current) -> Options.genericValueLabel(caption, Component.literal(String.valueOf(current))),
                new OptionInstance.IntRange(min, max), Math.max(min, Math.min(max, value.get())),
                next -> store(value, next));
    }

    /** A decimal setting on an integer slider: the stored value is {@code step} times the slider's. */
    private OptionInstance<Integer> scaled(String key, ModConfigSpec.DoubleValue value, int min, int max, double step,
                                           IntFunction<Component> label) {
        shown.add(value);
        int initial = (int) Math.round(value.get() / step);
        return new OptionInstance<>(langKey(key), description(key),
                (caption, current) -> Options.genericValueLabel(caption, label.apply(current)),
                new OptionInstance.IntRange(min, max), Math.max(min, Math.min(max, initial)),
                next -> store(value, Math.round(next * step * 1000) / 1000.0));
    }

    private static IntFunction<Component> percent() {
        return value -> Component.literal(value + "%");
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (previewing) {
            return;
        }
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (previewing) {
            // The world and the real overlays show through; the overlays draw their previews themselves.
            graphics.drawCenteredString(this.font, Component.translatable("runic_gods.settings.preview.caption"),
                    this.width / 2, this.height / 2 - 26, 0xFFFFFF);
            return;
        }
        list.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 8, 0xFFFFFF);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (previewing && key == GLFW.GLFW_KEY_ESCAPE) {
            previewing = false;
            rebuildWidgets();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void removed() {
        previewing = false;
        super.removed();
    }

    @Override
    public void onClose() {
        previewing = false;
        this.minecraft.setScreen(parent);
    }

    private static final class OptionRowList extends ContainerObjectSelectionList<OptionRowList.Row> {
        OptionRowList(net.minecraft.client.Minecraft mc, int width, int height, int y, int itemHeight) {
            super(mc, width, height, y, itemHeight);
            this.centerListVertically = false;
        }

        void addSmall(OptionInstance<?>... options) {
            for (int i = 0; i < options.length; i += 2) {
                AbstractWidget left = options[i].createButton(this.minecraft.options, 0, 0, 150);
                AbstractWidget right = (i + 1 < options.length)
                        ? options[i + 1].createButton(this.minecraft.options, 0, 0, 150) : null;
                this.addEntry(new Row(left, right));
            }
        }

        @Override
        public int getRowWidth() {
            return 310;
        }

        private static final class Row extends ContainerObjectSelectionList.Entry<Row> {
            private final List<AbstractWidget> widgets;

            Row(AbstractWidget left, @Nullable AbstractWidget right) {
                this.widgets = right == null ? List.of(left) : List.of(left, right);
            }

            @Override
            public void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                               int mouseX, int mouseY, boolean hovered, float partialTick) {
                int x = left;
                for (AbstractWidget w : widgets) {
                    w.setPosition(x, top);
                    w.render(graphics, mouseX, mouseY, partialTick);
                    x += 160;
                }
            }

            @Override
            public List<? extends GuiEventListener> children() {
                return widgets;
            }

            @Override
            public List<? extends NarratableEntry> narratables() {
                return widgets;
            }
        }
    }
}
