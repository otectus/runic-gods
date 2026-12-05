package com.otectus.runic_gods.client.codex;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;

/**
 * Sets codex content onto pages of a fixed size. Content is a stream of rows -
 * lines of text, gaps, rules, illustrations and links - and a page ends where
 * the next row would not fit. A heading is never stranded at the foot of a
 * page, an illustration is never split, and a page never starts with a gap.
 * The layout depends on the screen size and the reading options (text size
 * and line spacing), so the screen rebuilds it when either changes.
 *
 * Every row records the content unit it came from - one title, heading,
 * paragraph, illustration or link - so a reading position survives a new
 * layout: the screen reopens the page that holds the same unit.
 */
@OnlyIn(Dist.CLIENT)
public final class CodexLayout {

    public static final int LINE = 9;
    public static final int LINK = 16;
    /** Where a link's name starts, after its full-size icon. */
    public static final int LINK_INDENT = 19;
    public static final int RULE = 6;
    public static final int SEARCH = 22;
    /** An item drawn large, its name on up to two lines, and the stepping controls. */
    public static final int SPOTLIGHT = 74;
    /** A crafting grid, its result's name on up to two lines, and the stepping controls. */
    public static final int CRAFTING = 92;

    /** Ink on parchment, chosen for contrast; colors inside a component still win. */
    public static final int INK = 0xFF2E2014;
    public static final int TITLE = 0xFF5A1010;
    public static final int HEADER = 0xFF6B2A12;
    public static final int NOTE = 0xFF5C4E3E;
    public static final int LINK_INK = 0xFF223F66;
    public static final int LINK_HOVER = 0xFF8A1A1A;

    private CodexLayout() {
    }

    /**
     * How text is set: its scale (1 for the book's normal size) and the height of
     * one line in GUI pixels, spacing included.
     */
    public record Metrics(float textScale, int lineHeight) {
        public static final Metrics NORMAL = new Metrics(1f, LINE);

        public Metrics {
            textScale = Math.max(1f, textScale);
            lineHeight = Math.max((int) Math.ceil(LINE * textScale), lineHeight);
        }

        /** The width text may take, in font units, inside {@code pixels} of page. */
        public int wrapWidth(int pixels) {
            return Math.max(24, (int) Math.floor(pixels / textScale));
        }
    }

    /** One horizontal band of a page. */
    public sealed interface Row permits TextRow, GapRow, RuleRow, LinkRow, ArtRow, SearchRow {
        int height();

        /** The content unit this row came from. */
        int unit();
    }

    public record TextRow(FormattedCharSequence text, int color, boolean centered, int height, int unit) implements Row {
    }

    public record GapRow(int height, int unit) implements Row {
    }

    /** The thin rule under a page title. */
    public record RuleRow(int unit) implements Row {
        @Override
        public int height() {
            return RULE;
        }
    }

    /** An entry that opens another part of the book; a long name wraps onto further lines. */
    public record LinkRow(Component label, List<FormattedCharSequence> lines, ItemStack icon, Object target,
                          int lineHeight, int unit) implements Row {
        public LinkRow {
            lines = List.copyOf(lines);
        }

        @Override
        public int height() {
            return Math.max(LINK + 2, lines.size() * lineHeight + 7);
        }
    }

    public record ArtRow(Art art, int height, int unit) implements Row {
    }

    /** Where the search box sits on the contents page. */
    public record SearchRow(int unit) implements Row {
        @Override
        public int height() {
            return SEARCH;
        }
    }

    /**
     * A picture on a page. {@code key} names it within its place in the book, so
     * what it is showing - and whether it is paused - survives a new layout.
     */
    public sealed interface Art permits Spotlight, Crafting {
        String key();
    }

    /** One item, or several in turn, drawn large. */
    public record Spotlight(String key, List<ItemStack> items) implements Art {
    }

    /** A crafting recipe, or several in turn, drawn as a grid. */
    public record Crafting(String key, List<ResourceLocation> recipes) implements Art {
    }

    public record Page(List<Row> rows) {
        public Page {
            rows = List.copyOf(rows);
        }

        /** The first content unit on this page, or -1 for an empty page. */
        public int firstUnit() {
            return rows.isEmpty() ? -1 : rows.get(0).unit();
        }
    }

    /** The page holding content unit {@code unit}, or the last page before it; 0 when there is none. */
    public static int pageOf(List<Page> pages, int unit) {
        int found = 0;
        for (int i = 0; i < pages.size(); i++) {
            int first = pages.get(i).firstUnit();
            if (first >= 0 && first <= unit) found = i;
        }
        return found;
    }

    /** Builds pages of {@code height} pixels, {@code width} pixels wide. */
    public static final class Builder {
        private final Font font;
        private final int width;
        private final int height;
        private final Metrics metrics;
        private final List<Page> pages = new ArrayList<>();
        private List<Row> current = new ArrayList<>();
        private int used;
        private int unit = -1;

        public Builder(Font font, int width, int height) {
            this(font, width, height, Metrics.NORMAL);
        }

        public Builder(Font font, int width, int height, Metrics metrics) {
            this.font = font;
            this.metrics = metrics;
            this.width = Math.max(40, width);
            this.height = Math.max(metrics.lineHeight() * 4, height);
        }

        public int width() {
            return width;
        }

        public Metrics metrics() {
            return metrics;
        }

        private int wrap() {
            return metrics.wrapWidth(width);
        }

        private int line() {
            return metrics.lineHeight();
        }

        /** The page title: centered, then a rule. Starts a page when little room is left. */
        public void title(Component text) {
            unit++;
            List<FormattedCharSequence> lines = font.split(text, wrap());
            ensure(lines.size() * line() + RULE + line() * 2);
            for (FormattedCharSequence line : lines) {
                add(new TextRow(line, TITLE, true, line(), unit));
            }
            add(new RuleRow(unit));
        }

        /** A heading, kept together with at least two lines of what follows. */
        public void heading(Component text) {
            unit++;
            List<FormattedCharSequence> lines = font.split(text, wrap());
            gap(4);
            ensure(lines.size() * line() + line() * 2);
            for (FormattedCharSequence line : lines) {
                add(new TextRow(line, HEADER, false, line(), unit));
            }
            add(new GapRow(2, unit));
        }

        public void paragraph(Component text, int color) {
            lines(text, color, false);
        }

        public void centered(Component text, int color) {
            lines(text, color, true);
        }

        /** A blank line between paragraphs is a gap, so a page never opens with one. */
        private void lines(Component text, int color, boolean centered) {
            unit++;
            for (FormattedCharSequence line : font.split(text, wrap())) {
                if (font.width(line) == 0) {
                    gap(line());
                } else {
                    add(new TextRow(line, color, centered, line(), unit));
                }
            }
        }

        /** Vertical space; dropped at the top of a page. */
        public void gap(int pixels) {
            if (!current.isEmpty()) {
                add(new GapRow(pixels, Math.max(0, unit)));
            }
        }

        public void art(Art art, int pixels) {
            unit++;
            ensure(pixels);
            add(new ArtRow(art, pixels, unit));
        }

        public void link(Component label, ItemStack icon, Object target) {
            unit++;
            List<FormattedCharSequence> lines = font.split(label, metrics.wrapWidth(width - LINK_INDENT));
            add(new LinkRow(label, lines.isEmpty() ? List.of(FormattedCharSequence.EMPTY) : lines, icon, target,
                    line(), unit));
        }

        public void search() {
            unit++;
            ensure(SEARCH);
            add(new SearchRow(unit));
        }

        public void pageBreak() {
            if (!current.isEmpty()) {
                flush();
            }
        }

        /** Starts a new page unless {@code pixels} still fit on this one. */
        public void ensure(int pixels) {
            if (!current.isEmpty() && used + pixels > height) {
                flush();
            }
        }

        private void add(Row row) {
            if (!current.isEmpty() && used + row.height() > height) {
                flush();
            }
            if (row instanceof GapRow && current.isEmpty()) {
                return;
            }
            current.add(row);
            used += row.height();
        }

        private void flush() {
            pages.add(new Page(current));
            current = new ArrayList<>();
            used = 0;
        }

        public List<Page> build() {
            if (!current.isEmpty() || pages.isEmpty()) {
                flush();
            }
            return List.copyOf(pages);
        }
    }
}
