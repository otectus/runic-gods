package com.otectus.runic_gods.client.screen;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.network.StatusRequestPacket;
import com.otectus.runic_gods.status.StatusSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The divine status: the summary first, then one tab per subject. Everything
 * shown is a line the server composed; the screen only lays it out. Tabs and
 * buttons are ordinary widgets, so Tab/Shift-Tab and Enter work and the
 * narrator reads them; Page Up/Down and the arrow keys scroll, the number keys
 * 1-8 jump to a tab, and the scrollbar can be dragged.
 *
 * The status text itself is a focusable reading pane: with it focused, Up and
 * Down step through whole lines (Page Up/Down, Home and End jump), the line
 * being read is marked, and the narrator reads the tab, the position and the
 * full line. Nothing is read on its own between key presses, so timers in the
 * text are never repeated; a refresh the player asked for is announced once.
 */
@OnlyIn(Dist.CLIENT)
public class DivineStatusScreen extends Screen {

    private static final int PANEL_WIDTH = 340;
    private static final int TAB_HEIGHT = 18;
    private static final int LINE_HEIGHT = 11;
    private static final int SCROLLBAR = 4;

    /** The Codex entry that explains each tab, opened by the Codex button. */
    private static final ResourceLocation[] GUIDES = {
            entry("interface"), entry("how_blessings_work"), entry("prayer"), entry("objectives"),
            entry("performing_rituals"), entry("curse_and_scars"), entry("the_fight"), entry("rivals")};

    private StatusSnapshot snapshot;
    private StatusSnapshot.Tab tab = StatusSnapshot.Tab.SUMMARY;
    private final List<TabButton> tabButtons = new ArrayList<>();
    /** Wrapped rows, and for each logical line the index of its first row. */
    private List<FormattedCharSequence> wrapped = List.of();
    private List<Integer> lineStarts = List.of();
    private ReadingPane pane;
    private Button guide;
    private int scroll;
    /** The logical line the reading pane is on. */
    private int cursor;
    private int left;
    private int top;
    private int panel;
    private int bodyTop;
    private int bodyHeight;
    private boolean draggingScrollbar;
    private boolean refreshRequested;

    public DivineStatusScreen(StatusSnapshot snapshot) {
        super(Component.translatable("runic_gods.status.screen.title"));
        this.snapshot = snapshot;
    }

    private static ResourceLocation entry(String path) {
        return ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, path);
    }

    /** A newer snapshot of the same session replaces the view in place. */
    public void refresh(StatusSnapshot newer) {
        this.snapshot = newer;
        rewrap();
        if (refreshRequested) {
            refreshRequested = false;
            // Said once, for the refresh the player asked for; the changed line follows if it is being read.
            Minecraft.getInstance().getNarrator().sayNow(Component.translatable("runic_gods.status.narrate.refreshed"));
            triggerImmediateNarration(true);
        }
    }

    @Override
    protected void init() {
        panel = Math.min(PANEL_WIDTH, this.width - 20);
        left = (this.width - panel) / 2;
        top = 24;
        tabButtons.clear();
        StatusSnapshot.Tab[] tabs = StatusSnapshot.Tab.values();
        int perRow = 4;
        int buttonWidth = (panel - (perRow - 1) * 2) / perRow;
        for (int i = 0; i < tabs.length; i++) {
            StatusSnapshot.Tab each = tabs[i];
            int x = left + (i % perRow) * (buttonWidth + 2);
            int y = top + (i / perRow) * (TAB_HEIGHT + 2);
            tabButtons.add(addRenderableWidget(new TabButton(x, y, buttonWidth, each)));
        }
        bodyTop = top + 2 * (TAB_HEIGHT + 2) + 6;
        bodyHeight = Math.max(LINE_HEIGHT * 4, this.height - bodyTop - 46);
        pane = addRenderableWidget(new ReadingPane());
        int buttonGap = 4;
        int bottomWidth = Math.min(80, (panel - 3 * buttonGap) / 4);
        int step = (panel - bottomWidth) / 3;
        addRenderableWidget(Button.builder(Component.translatable("runic_gods.status.screen.refresh"), b -> {
                    refreshRequested = true;
                    ModNetwork.sendToServer(new StatusRequestPacket(false));
                })
                .bounds(left, this.height - 26, bottomWidth, 20).build());
        guide = addRenderableWidget(Button.builder(Component.translatable("runic_gods.status.screen.guide"),
                        b -> DivineCodexScreen.openEntry(GUIDES[tab.ordinal()]))
                .bounds(left + step, this.height - 26, bottomWidth, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("runic_gods.status.screen.settings"),
                        b -> this.minecraft.setScreen(new PresentationSettingsScreen(this)))
                .bounds(left + 2 * step, this.height - 26, bottomWidth, 20)
                .tooltip(Tooltip.create(Component.translatable("runic_gods.status.screen.settings.tooltip"))).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(left + panel - bottomWidth, this.height - 26, bottomWidth, 20).build());
        rewrap();
        updateGuideTooltip();
    }

    private void select(StatusSnapshot.Tab next) {
        tab = next;
        scroll = 0;
        cursor = 0;
        rewrap();
        updateGuideTooltip();
    }

    private void updateGuideTooltip() {
        if (guide != null) {
            guide.setTooltip(Tooltip.create(Component.translatable("runic_gods.status.screen.guide.tooltip",
                    Component.translatable("runic_gods.codex.entry." + GUIDES[tab.ordinal()].getPath()))));
        }
    }

    private void rewrap() {
        List<FormattedCharSequence> rows = new ArrayList<>();
        List<Integer> starts = new ArrayList<>();
        for (Component line : snapshot.lines(tab)) {
            starts.add(rows.size());
            List<FormattedCharSequence> parts = this.font.split(line, panel - 12);
            rows.addAll(parts.isEmpty() ? List.of(FormattedCharSequence.EMPTY) : parts);
        }
        wrapped = rows;
        lineStarts = starts;
        cursor = Mth.clamp(cursor, 0, Math.max(0, starts.size() - 1));
        scroll = Mth.clamp(scroll, 0, maxScroll());
    }

    private int visibleRows() {
        return Math.max(1, bodyHeight / LINE_HEIGHT);
    }

    private int maxScroll() {
        return Math.max(0, wrapped.size() - visibleRows());
    }

    private int lineCount() {
        return lineStarts.size();
    }

    private int rowsOf(int line) {
        int end = line + 1 < lineStarts.size() ? lineStarts.get(line + 1) : wrapped.size();
        return end - lineStarts.get(line);
    }

    /** Moves the reading cursor and scrolls just far enough to show the whole line. */
    private void moveCursor(int line) {
        if (lineCount() == 0) return;
        cursor = Mth.clamp(line, 0, lineCount() - 1);
        int first = lineStarts.get(cursor);
        int last = first + rowsOf(cursor) - 1;
        if (first < scroll) scroll = first;
        if (last >= scroll + visibleRows()) scroll = last - visibleRows() + 1;
        scroll = Mth.clamp(scroll, 0, maxScroll());
    }

    private int scrollbarX() {
        return left + panel + 1;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 8, 0xFFD700);
        graphics.fill(left - 4, bodyTop - 4, left + panel + 4 + SCROLLBAR, bodyTop + bodyHeight + 4, 0xC0101018);
        graphics.renderOutline(left - 4, bodyTop - 4, panel + 8 + SCROLLBAR, bodyHeight + 8,
                pane.isFocused() ? 0xFFE8C860 : 0xFF6B5A2D);
        int visible = visibleRows();
        if (pane.isFocused() && lineCount() > 0) {
            // The line being read: a light band and a gold mark at its left edge.
            int first = lineStarts.get(cursor) - scroll;
            int last = first + rowsOf(cursor);
            int from = Mth.clamp(first, 0, visible);
            int to = Mth.clamp(last, 0, visible);
            if (to > from) {
                graphics.fill(left - 2, bodyTop + from * LINE_HEIGHT - 1, left + panel, bodyTop + to * LINE_HEIGHT - 1, 0x30FFFFFF);
                graphics.fill(left - 3, bodyTop + from * LINE_HEIGHT - 1, left - 1, bodyTop + to * LINE_HEIGHT - 1, 0xFFE8C860);
            }
        }
        for (int i = 0; i < visible && scroll + i < wrapped.size(); i++) {
            graphics.drawString(this.font, wrapped.get(scroll + i), left + 2, bodyTop + i * LINE_HEIGHT, 0xFFFFFF, false);
        }
        if (maxScroll() > 0) {
            int barHeight = Math.max(8, bodyHeight * visible / Math.max(1, wrapped.size()));
            int barTop = bodyTop + (bodyHeight - barHeight) * scroll / Math.max(1, maxScroll());
            graphics.fill(scrollbarX(), bodyTop, scrollbarX() + SCROLLBAR, bodyTop + bodyHeight, 0x60000000);
            graphics.fill(scrollbarX(), barTop, scrollbarX() + SCROLLBAR, barTop + barHeight,
                    draggingScrollbar ? 0xFFE8C860 : 0xFFB09040);
        }
        graphics.drawCenteredString(this.font, Component.translatable("runic_gods.status.screen.keys"),
                this.width / 2, bodyTop + bodyHeight + 7, 0xA0A0A0);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Mth.clamp(scroll - (int) Math.signum(scrollY) * 3, 0, maxScroll());
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && maxScroll() > 0 && mouseX >= scrollbarX() - 1
                && mouseX < scrollbarX() + SCROLLBAR + 1 && mouseY >= bodyTop && mouseY < bodyTop + bodyHeight) {
            draggingScrollbar = true;
            dragScrollbar(mouseY);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingScrollbar) {
            dragScrollbar(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /** The same mapping the bar is drawn with, so dragging, the wheel and the keys agree. */
    private void dragScrollbar(double mouseY) {
        int barHeight = Math.max(8, bodyHeight * visibleRows() / Math.max(1, wrapped.size()));
        double travel = Math.max(1, bodyHeight - barHeight);
        scroll = Mth.clamp((int) Math.round((mouseY - bodyTop - barHeight / 2.0) / travel * maxScroll()), 0, maxScroll());
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (pane != null && pane.isFocused() && pane.keyPressed(key, scanCode, modifiers)) {
            return true;
        }
        int page = Math.max(1, visibleRows() - 1);
        switch (key) {
            case GLFW.GLFW_KEY_DOWN -> scroll = Mth.clamp(scroll + 1, 0, maxScroll());
            case GLFW.GLFW_KEY_UP -> scroll = Mth.clamp(scroll - 1, 0, maxScroll());
            case GLFW.GLFW_KEY_PAGE_DOWN -> scroll = Mth.clamp(scroll + page, 0, maxScroll());
            case GLFW.GLFW_KEY_PAGE_UP -> scroll = Mth.clamp(scroll - page, 0, maxScroll());
            case GLFW.GLFW_KEY_HOME -> scroll = 0;
            case GLFW.GLFW_KEY_END -> scroll = maxScroll();
            default -> {
                if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_8) {
                    select(StatusSnapshot.Tab.values()[key - GLFW.GLFW_KEY_1]);
                    if (pane == null || !pane.isFocused()) {
                        // Focus follows the tab chosen by number, so the narrator names it.
                        setFocused(tabButtons.get(tab.ordinal()));
                    }
                    return true;
                }
                return super.keyPressed(key, scanCode, modifiers);
            }
        }
        return true;
    }

    @Override
    protected void updateNarratedWidget(NarrationElementOutput output) {
        super.updateNarratedWidget(output);
        // How to reach the text, without reading it: the pane reads one line at a time.
        output.add(NarratedElementType.HINT, Component.translatable("runic_gods.status.narrate.screen",
                Component.translatable("runic_gods.status.tab." + tab.key()), lineCount()));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Test seam: what the reading pane would narrate now. */
    public Component readingLineForTests() {
        return pane.line();
    }

    /** One tab: an ordinary button that stays focusable when selected and is marked, and narrated, as selected. */
    private final class TabButton extends Button {
        private final StatusSnapshot.Tab target;

        TabButton(int x, int y, int width, StatusSnapshot.Tab target) {
            super(x, y, width, TAB_HEIGHT, Component.translatable("runic_gods.status.tab." + target.key()),
                    b -> select(target), DEFAULT_NARRATION);
            this.target = target;
            setTooltip(Tooltip.create(getMessage()));
        }

        boolean selected() {
            return target == tab;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.renderWidget(graphics, mouseX, mouseY, partialTick);
            if (selected()) {
                // A bright frame and underline: distinct from focus and from a disabled button, without hue.
                graphics.renderOutline(getX() - 1, getY() - 1, getWidth() + 2, getHeight() + 2, 0xFFFFE070);
                graphics.fill(getX() + 3, getY() + getHeight() - 3, getX() + getWidth() - 3, getY() + getHeight() - 1,
                        0xFFFFE070);
            }
        }

        @Override
        public void updateWidgetNarration(NarrationElementOutput output) {
            output.add(NarratedElementType.TITLE, Component.translatable(selected()
                            ? "runic_gods.status.narrate.tab.selected" : "runic_gods.status.narrate.tab",
                    getMessage(), target.ordinal() + 1, StatusSnapshot.Tab.values().length));
            if (isFocused()) {
                output.add(NarratedElementType.USAGE, Component.translatable("runic_gods.status.narrate.tab.usage"));
            }
        }
    }

    /** The status text as one focusable widget that reads a line at a time. */
    private final class ReadingPane extends AbstractWidget {

        ReadingPane() {
            super(left - 4, bodyTop - 4, panel + 8, bodyHeight + 8, Component.translatable("runic_gods.status.narrate.pane"));
        }

        Component line() {
            Component tabName = Component.translatable("runic_gods.status.tab." + tab.key());
            List<Component> lines = snapshot.lines(tab);
            if (lines.isEmpty()) {
                return Component.translatable("runic_gods.status.narrate.empty", tabName);
            }
            return Component.translatable("runic_gods.status.narrate.line", tabName, cursor + 1, lines.size(),
                    lines.get(Mth.clamp(cursor, 0, lines.size() - 1)));
        }

        @Override
        public boolean keyPressed(int key, int scanCode, int modifiers) {
            int page = Math.max(1, visibleRows() - 1);
            switch (key) {
                case GLFW.GLFW_KEY_DOWN -> moveCursor(cursor + 1);
                case GLFW.GLFW_KEY_UP -> moveCursor(cursor - 1);
                case GLFW.GLFW_KEY_PAGE_DOWN -> moveCursor(lineAtRow(lineStarts.isEmpty() ? 0 : lineStarts.get(cursor) + page));
                case GLFW.GLFW_KEY_PAGE_UP -> moveCursor(lineAtRow(lineStarts.isEmpty() ? 0 : lineStarts.get(cursor) - page));
                case GLFW.GLFW_KEY_HOME -> moveCursor(0);
                case GLFW.GLFW_KEY_END -> moveCursor(lineCount() - 1);
                default -> {
                    return false;
                }
            }
            return true;
        }

        /** The logical line holding wrapped row {@code row}. */
        private int lineAtRow(int row) {
            int found = 0;
            for (int i = 0; i < lineStarts.size(); i++) {
                if (lineStarts.get(i) <= row) found = i;
            }
            return found;
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            int row = scroll + (int) ((mouseY - bodyTop) / LINE_HEIGHT);
            if (row >= 0 && row < wrapped.size()) {
                moveCursor(lineAtRow(row));
            }
        }

        @Override
        public void playDownSound(net.minecraft.client.sounds.SoundManager sounds) {
            // Choosing a line to read is not a button press.
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            // Drawn by the screen, which owns the panel, the rows and the scrollbar.
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            output.add(NarratedElementType.TITLE, line());
            if (isFocused()) {
                output.add(NarratedElementType.USAGE, Component.translatable("runic_gods.status.narrate.usage"));
            }
        }
    }
}
