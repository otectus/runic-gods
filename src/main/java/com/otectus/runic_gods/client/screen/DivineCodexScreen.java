package com.otectus.runic_gods.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.client.TutorialToasts;
import com.otectus.runic_gods.client.codex.ClientCodex;
import com.otectus.runic_gods.client.codex.CodexLayout;
import com.otectus.runic_gods.client.codex.CodexLibrary;
import com.otectus.runic_gods.codex.CodexDefinition;
import com.otectus.runic_gods.codex.CodexLine;
import com.otectus.runic_gods.codex.CodexService;
import com.otectus.runic_gods.config.CodexLayoutMode;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.DisplaySnapshot;
import com.otectus.runic_gods.item.DeitySigilItem;
import com.otectus.runic_gods.item.GodLocatorItem;
import com.otectus.runic_gods.registry.ModItems;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.neoforged.neoforge.registries.DeferredItem;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The Divine Codex: a book of chapters and entries loaded from resource packs,
 * with the world's rules and every patron's reference written by the server.
 *
 * The book sizes itself to the screen - two pages side by side where they fit
 * (unless the reader chose one page), one page where they do not - and lays its
 * content out again on resize or when the reading options change, reopening at
 * the same content. The contents page carries a search box; links open
 * chapters, entries and patrons; Back retraces the way taken, to the spread it
 * was on. Arrow keys and Page Up/Down turn pages (or the mouse wheel), Home
 * returns to the contents, Backspace goes back, and every control and visible
 * page is narrated.
 *
 * Illustrations - featured items and crafting recipes - are focusable: with
 * one focused, Left and Right step through its items or recipes, Up and Down
 * through ingredient alternatives, Space pauses it, and the narrator reads the
 * whole recipe. Hovering, focusing or pausing one holds everything it shows.
 */
@OnlyIn(Dist.CLIENT)
public class DivineCodexScreen extends Screen {

    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "textures/gui/codex.png");

    // Atlas regions in textures/gui/codex.png (256 x 256).
    private static final int COVER_U = 0;
    private static final int PAGE_U = 32;
    private static final int SKIN = 32;
    private static final int COVER_SLICE = 8;
    private static final int PAGE_SLICE = 6;
    private static final int ICON_V = 32;
    private static final int ICON = 16;
    private static final int SLOT_V = 64;
    private static final int SLOT = 18;
    private static final int RESULT_U = 18;
    private static final int RESULT = 26;
    private static final int ARROW_U = 44;
    private static final int ARROW_W = 22;
    private static final int ARROW_H = 15;
    /** The illustration controls - previous, next, pause, play - 8 x 8 each, lit a row below. */
    private static final int CONTROL_U = 96;
    private static final int CONTROL_V = 32;
    private static final int CONTROL = 8;

    // Book geometry, in GUI pixels.
    private static final int COVER = 7;
    private static final int GUTTER = 8;
    private static final int PAD = 10;
    private static final int PAD_TOP = 10;
    private static final int FOOTER = 18;
    private static final int MIN_PAGE = 132;
    private static final int MAX_PAGE = 200;
    private static final int MAX_SINGLE = 220;
    private static final int MIN_HEIGHT = 160;
    private static final int MAX_HEIGHT = 256;
    /** The search well's height, and where its text starts after the magnifier. */
    private static final int SEARCH_WELL = 17;
    private static final int SEARCH_INSET = 18;

    /** How long each of several recipes or items stays up, and each ingredient alternative. */
    private static final long CYCLE_MS = 2000L;
    private static final long ALTERNATIVE_MS = 1000L;
    private static final int MAX_ART_STATES = 64;
    private static final int MAX_NARRATED_ALTERNATIVES = 12;

    /** Where the reader is. */
    private enum Kind { HOME, CHAPTER, ENTRY, PATRON, SEARCH }

    private record Place(Kind kind, @Nullable ResourceLocation id, String query) {
        static final Place HOME = new Place(Kind.HOME, null, "");
    }

    /** A place in the history, with the content unit its spread opened on. */
    private record Visit(Place place, int unit) {
    }

    /** The place last read in this session, reopened with the book at the same content. */
    private static Place remembered = Place.HOME;
    private static int rememberedUnit;

    private final Deque<Visit> history = new ArrayDeque<>();
    private Place place;
    private int spread;
    /** The content unit to reopen at after the next layout, or -1 to keep the spread. */
    private int pendingUnit;
    private List<CodexLayout.Page> pages = List.of();
    private final List<AbstractWidget> pageWidgets = new ArrayList<>();
    private final List<ArtWidget> artWidgets = new ArrayList<>();
    /** What each illustration shows, by its key; survives new layouts and server page arrivals. */
    private final Map<String, ArtState> artStates = new HashMap<>();
    private final Map<String, ItemStack> patronIcons = new HashMap<>();

    private boolean twoPages;
    private CodexLayout.Metrics metrics = CodexLayout.Metrics.NORMAL;
    private int bookLeft;
    private int bookTop;
    private int bookWidth;
    private int bookHeight;
    private int pageWidth;
    private int pageHeight;
    private int libraryGeneration = -1;
    private int codexChanges = -1;
    private long displayRevision = -1;
    private String optionsKey = "";

    private IconButton previous;
    private IconButton next;
    private IconButton back;
    private IconButton home;
    private SearchField search;

    @Nullable
    private ItemStack hoveredStack;

    public DivineCodexScreen() {
        this(null);
    }

    private DivineCodexScreen(@Nullable Place start) {
        super(Component.translatable("item.runic_gods.divine_codex"));
        this.place = start == null ? remembered : start;
        this.pendingUnit = start == null ? rememberedUnit : -1;
    }

    public static void open() {
        TutorialToasts.show(TutorialToasts.Tip.FIRST_CODEX);
        Minecraft.getInstance().setScreen(new DivineCodexScreen());
    }

    /** Opens the book at one entry, as other screens and hints may. */
    public static void openEntry(ResourceLocation entry) {
        Minecraft.getInstance().setScreen(new DivineCodexScreen(new Place(Kind.ENTRY, entry, "")));
    }

    // --- Geometry and widgets ------------------------------------------------------------------

    @Override
    protected void init() {
        // A resize lays the book out again; reopen it at the content the reader was on.
        if (!pages.isEmpty()) pendingUnit = currentUnit();
        metrics = readingMetrics();
        optionsKey = optionsKey();
        int availableWidth = this.width - 16;
        int availableHeight = this.height - 12;
        twoPages = RunicGodsConfig.CLIENT.codexLayout.get() != CodexLayoutMode.SINGLE
                && availableWidth >= 2 * MIN_PAGE + GUTTER + 2 * COVER;
        if (twoPages) {
            pageWidth = Mth.clamp((availableWidth - GUTTER - 2 * COVER) / 2, MIN_PAGE, MAX_PAGE);
            bookWidth = 2 * pageWidth + GUTTER + 2 * COVER;
        } else {
            pageWidth = Mth.clamp(availableWidth - 2 * COVER, 96, MAX_SINGLE);
            bookWidth = pageWidth + 2 * COVER;
        }
        // Never taller than the screen, even where a mod forces a GUI scale below 320 x 240.
        bookHeight = Math.min(availableHeight, Mth.clamp(availableHeight, MIN_HEIGHT, MAX_HEIGHT));
        pageHeight = bookHeight - 2 * COVER;
        bookLeft = (this.width - bookWidth) / 2;
        bookTop = Math.max(2, (this.height - bookHeight) / 2);

        int footerY = bookTop + COVER + pageHeight - FOOTER + 1;
        int leftX = pageX(0);
        previous = addRenderableWidget(new IconButton(leftX + 4, footerY, 0, Component.translatable("runic_gods.codex.ui.previous"),
                () -> turn(-1)));
        home = addRenderableWidget(new IconButton(leftX + 22, footerY, 3, Component.translatable("runic_gods.codex.ui.home"),
                () -> go(Place.HOME)));
        back = addRenderableWidget(new IconButton(leftX + 40, footerY, 2, Component.translatable("runic_gods.codex.ui.back"),
                this::goBack));
        int lastX = pageX(twoPages ? 1 : 0);
        next = addRenderableWidget(new IconButton(lastX + pageWidth - 4 - ICON, footerY, 1,
                Component.translatable("runic_gods.codex.ui.next"), () -> turn(1)));

        String query = search == null ? place.query() : search.getValue();
        search = new SearchField();
        search.setValue(query);
        search.setResponder(this::onSearch);
        search.visible = false;
        addRenderableWidget(search);
        rebuild();
    }

    /** The reading options: larger text is one more screen pixel per font pixel, crisp at any GUI scale. */
    private CodexLayout.Metrics readingMetrics() {
        float scale = 1f;
        if (RunicGodsConfig.CLIENT.codexLargeText.get()) {
            double gui = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
            scale = (float) ((gui + 1) / gui);
        }
        int line = (int) Math.ceil(CodexLayout.LINE * scale) + RunicGodsConfig.CLIENT.codexLineSpacing.get();
        return new CodexLayout.Metrics(scale, line);
    }

    private String optionsKey() {
        return RunicGodsConfig.CLIENT.codexLayout.get() + "|" + RunicGodsConfig.CLIENT.codexLargeText.get()
                + "|" + RunicGodsConfig.CLIENT.codexLineSpacing.get();
    }

    private int pageX(int index) {
        return bookLeft + COVER + index * (pageWidth + GUTTER);
    }

    private int contentWidth() {
        return pageWidth - 2 * PAD;
    }

    private int contentHeight() {
        return pageHeight - PAD_TOP - FOOTER;
    }

    private int pagesPerSpread() {
        return twoPages ? 2 : 1;
    }

    private int spreadCount() {
        return Math.max(1, (pages.size() + pagesPerSpread() - 1) / pagesPerSpread());
    }

    /** The content unit the current spread opens with. */
    private int currentUnit() {
        int index = spread * pagesPerSpread();
        return index < pages.size() ? Math.max(0, pages.get(index).firstUnit()) : 0;
    }

    private int spreadOf(int unit) {
        return CodexLayout.pageOf(pages, unit) / pagesPerSpread();
    }

    // --- Navigation ----------------------------------------------------------------------------

    private void go(Place target) {
        if (target.equals(place)) {
            spread = 0;
            pendingUnit = -1;
        } else {
            history.push(new Visit(place, currentUnit()));
            if (history.size() > 64) history.removeLast();
            place = target;
            spread = 0;
            pendingUnit = -1;
        }
        if (target.kind() != Kind.SEARCH && search != null) {
            search.setValue("");
        }
        rebuild();
    }

    private void goBack() {
        if (history.isEmpty()) {
            if (place.kind() != Kind.HOME) {
                place = Place.HOME;
                spread = 0;
                pendingUnit = -1;
                rebuild();
            }
            return;
        }
        Visit visit = history.pop();
        place = visit.place();
        // Back returns to the spread the link was followed from, not to the place's first page.
        pendingUnit = visit.unit();
        if (search != null) search.setValue(place.kind() == Kind.SEARCH ? place.query() : "");
        rebuild();
    }

    private void turn(int delta) {
        int target = Mth.clamp(spread + delta, 0, spreadCount() - 1);
        if (target != spread) {
            spread = target;
            refreshWidgets();
            remember();
        }
    }

    private void onSearch(String text) {
        String query = text.trim();
        if (query.isEmpty()) {
            if (place.kind() == Kind.SEARCH) {
                place = Place.HOME;
                spread = 0;
                pendingUnit = -1;
                rebuild();
            }
            return;
        }
        if (place.kind() == Kind.SEARCH) {
            if (query.equals(place.query())) return;
            place = new Place(Kind.SEARCH, null, query);
        } else {
            history.push(new Visit(place, currentUnit()));
            place = new Place(Kind.SEARCH, null, query);
        }
        spread = 0;
        pendingUnit = -1;
        rebuild();
        search.setFocused(true);
        setFocused(search);
    }

    private void open(Object target) {
        if (target instanceof Place next) {
            go(next);
        }
    }

    private void remember() {
        remembered = place.kind() == Kind.SEARCH ? Place.HOME : place;
        rememberedUnit = place.kind() == Kind.SEARCH ? 0 : currentUnit();
    }

    // --- Layout --------------------------------------------------------------------------------

    private void rebuild() {
        libraryGeneration = CodexLibrary.generation();
        codexChanges = ClientCodex.changes();
        displayRevision = DisplaySnapshot.client().revision();
        CodexDefinition.Book book = CodexLibrary.book();
        if ((place.kind() == Kind.CHAPTER && (place.id() == null || book.chapter(place.id()) == null))
                || (place.kind() == Kind.ENTRY && (place.id() == null || book.entry(place.id()) == null))) {
            place = Place.HOME;
            pendingUnit = -1;
        }
        CodexLayout.Builder builder = new CodexLayout.Builder(this.font, contentWidth(), contentHeight(), metrics);
        switch (place.kind()) {
            case HOME -> layoutHome(builder, book);
            case CHAPTER -> layoutChapter(builder, book, book.chapter(place.id()));
            case ENTRY -> layoutEntry(builder, book, book.entry(place.id()));
            case PATRON -> layoutPatron(builder, place.id());
            case SEARCH -> layoutSearch(builder, book, place.query());
        }
        pages = builder.build();
        if (pendingUnit >= 0) {
            spread = spreadOf(pendingUnit);
            pendingUnit = -1;
        }
        spread = Mth.clamp(spread, 0, spreadCount() - 1);
        remember();
        refreshWidgets();
    }

    private String artKey(String suffix) {
        return place.kind() + "|" + place.id() + "|" + suffix;
    }

    private void layoutHome(CodexLayout.Builder out, CodexDefinition.Book book) {
        out.title(Component.translatable("runic_gods.codex.ui.title"));
        out.paragraph(Component.translatable("runic_gods.codex.ui.intro"), CodexLayout.INK);
        out.gap(4);
        out.search();
        out.heading(Component.translatable("runic_gods.codex.ui.chapters"));
        if (book.chapters().isEmpty()) {
            out.paragraph(Component.translatable("runic_gods.codex.ui.empty"), CodexLayout.NOTE);
        }
        for (CodexDefinition.Chapter chapter : book.chapters()) {
            out.link(Component.translatable(chapter.titleKey()), icon(chapter.icon()),
                    new Place(Kind.CHAPTER, chapter.id(), ""));
        }
    }

    private void layoutChapter(CodexLayout.Builder out, CodexDefinition.Book book, CodexDefinition.Chapter chapter) {
        out.title(Component.translatable(chapter.titleKey()));
        out.paragraph(Component.translatable(chapter.descriptionKey()), CodexLayout.INK);
        out.gap(6);
        for (CodexDefinition.Entry entry : book.entriesOf(chapter.id())) {
            out.link(Component.translatable(entry.titleKey()), icon(entry.icon()), new Place(Kind.ENTRY, entry.id(), ""));
        }
        if ("patrons".equals(chapter.generated())) {
            List<DisplaySnapshot.GodDisplay> gods = gods();
            if (gods.isEmpty()) {
                out.gap(4);
                out.paragraph(Component.translatable("runic_gods.codex.ui.patrons_loading"), CodexLayout.NOTE);
            } else {
                out.heading(Component.translatable("runic_gods.codex.ui.patrons"));
            }
            for (DisplaySnapshot.GodDisplay god : gods) {
                out.link(Component.literal(god.displayName()), patronIcon(god.id()),
                        new Place(Kind.PATRON, god.id(), ""));
            }
        }
    }

    private void layoutEntry(CodexLayout.Builder out, CodexDefinition.Book book, CodexDefinition.Entry entry) {
        out.title(Component.translatable(entry.titleKey()));
        boolean first = true;
        int art = 0;
        for (CodexDefinition.Page page : entry.pages()) {
            if (!first) out.gap(6);
            first = false;
            if (page instanceof CodexDefinition.Text text) {
                if (text.title() != null) out.heading(Component.translatable(text.title()));
                out.paragraph(Component.translatable(text.text()), CodexLayout.INK);
            } else if (page instanceof CodexDefinition.Spotlight spotlight) {
                List<ItemStack> stacks = new ArrayList<>();
                for (ResourceLocation id : spotlight.items()) stacks.add(icon(id));
                out.art(new CodexLayout.Spotlight(artKey("art" + art++), stacks), CodexLayout.SPOTLIGHT);
                if (spotlight.title() != null) out.heading(Component.translatable(spotlight.title()));
                if (spotlight.text() != null) out.paragraph(Component.translatable(spotlight.text()), CodexLayout.INK);
            } else if (page instanceof CodexDefinition.Crafting crafting) {
                out.art(new CodexLayout.Crafting(artKey("art" + art++), crafting.recipes()), CodexLayout.CRAFTING);
                if (crafting.title() != null) out.heading(Component.translatable(crafting.title()));
                if (crafting.text() != null) out.paragraph(Component.translatable(crafting.text()), CodexLayout.INK);
            } else if (page instanceof CodexDefinition.Generated generated) {
                if (generated.title() != null) out.heading(Component.translatable(generated.title()));
                layoutServerPage(out, generated.source(), false);
            }
        }
        if (!entry.seeAlso().isEmpty()) {
            out.heading(Component.translatable("runic_gods.codex.ui.see_also"));
            for (ResourceLocation target : entry.seeAlso()) {
                CodexDefinition.Entry other = book.entry(target);
                if (other != null) {
                    out.link(Component.translatable(other.titleKey()), icon(other.icon()), new Place(Kind.ENTRY, other.id(), ""));
                }
            }
        }
    }

    private void layoutPatron(CodexLayout.Builder out, @Nullable ResourceLocation godId) {
        if (godId == null) return;
        String subject = CodexService.PATRON_PREFIX + godId;
        List<CodexLine> lines = ClientCodex.get(subject);
        if (lines == null) {
            String name = DisplaySnapshot.client().displayName(godId);
            out.title(Component.literal(name == null ? godId.toString() : name));
            out.paragraph(Component.translatable("runic_gods.codex.ui.loading"), CodexLayout.NOTE);
            return;
        }
        layoutLines(out, lines, true);
    }

    /** A page the server writes: the world's rules, inline in an entry. */
    private void layoutServerPage(CodexLayout.Builder out, String subject, boolean withTitle) {
        List<CodexLine> lines = ClientCodex.get(subject);
        if (lines == null) {
            out.paragraph(Component.translatable("runic_gods.codex.ui.loading"), CodexLayout.NOTE);
            return;
        }
        layoutLines(out, lines, withTitle);
    }

    private void layoutLines(CodexLayout.Builder out, List<CodexLine> lines, boolean withTitle) {
        for (CodexLine line : lines) {
            switch (line.kind()) {
                case TITLE -> {
                    if (withTitle) out.title(line.text());
                }
                case HEADER -> out.heading(line.text());
                case TEXT -> {
                    out.paragraph(line.text(), CodexLayout.INK);
                    out.gap(3);
                }
                case NOTE -> {
                    out.paragraph(line.text(), CodexLayout.NOTE);
                    out.gap(3);
                }
                case GAP -> out.gap(5);
            }
        }
    }

    private void layoutSearch(CodexLayout.Builder out, CodexDefinition.Book book, String query) {
        out.title(Component.translatable("runic_gods.codex.ui.results", query));
        out.search();
        List<Hit> hits = search(book, query);
        if (hits.isEmpty()) {
            out.paragraph(Component.translatable(query.trim().length() < 2 ? "runic_gods.codex.ui.search_short"
                    : "runic_gods.codex.ui.no_results"), CodexLayout.NOTE);
        } else {
            // Every result is listed, across as many pages as it takes; the count says how many to expect.
            out.paragraph(Component.translatable(hits.size() == 1 ? "runic_gods.codex.ui.result_count.one"
                    : "runic_gods.codex.ui.result_count", hits.size()), CodexLayout.NOTE);
            out.gap(3);
        }
        for (Hit hit : hits) {
            out.link(hit.label(), hit.icon(), hit.place());
        }
        out.gap(4);
        // The search reads what is in the book and what the server already sent; say so.
        out.paragraph(Component.translatable("runic_gods.codex.ui.search_scope"), CodexLayout.NOTE);
    }

    private record Hit(Component label, ItemStack icon, Place place, int score, String sortKey) {
    }

    /**
     * Titles first, then entries whose text mentions the query, then patrons, then
     * the server pages already received this session. Nothing is requested to search.
     */
    private List<Hit> search(CodexDefinition.Book book, String raw) {
        String query = raw.trim().toLowerCase(Locale.ROOT);
        List<Hit> hits = new ArrayList<>();
        if (query.length() < 2) return hits;
        Set<Place> found = new LinkedHashSet<>();
        for (CodexDefinition.Chapter chapter : book.chapters()) {
            Component chapterTitle = Component.translatable(chapter.titleKey());
            String title = chapterTitle.getString();
            if (title.toLowerCase(Locale.ROOT).contains(query)) {
                Place target = new Place(Kind.CHAPTER, chapter.id(), "");
                found.add(target);
                hits.add(new Hit(Component.translatable("runic_gods.codex.ui.result_chapter", chapterTitle),
                        icon(chapter.icon()), target, 3, title));
            }
            for (CodexDefinition.Entry entry : book.entriesOf(chapter.id())) {
                String entryTitle = Component.translatable(entry.titleKey()).getString();
                int score = entryTitle.toLowerCase(Locale.ROOT).contains(query) ? 2 : mentions(entry, query) ? 1 : 0;
                if (score > 0) {
                    Place target = new Place(Kind.ENTRY, entry.id(), "");
                    found.add(target);
                    hits.add(new Hit(Component.translatable("runic_gods.codex.ui.result_in",
                            Component.translatable(entry.titleKey()), chapterTitle), icon(entry.icon()), target, score,
                            entryTitle));
                }
            }
        }
        for (DisplaySnapshot.GodDisplay god : gods()) {
            if (god.displayName().toLowerCase(Locale.ROOT).contains(query)
                    || god.divineDomain().toLowerCase(Locale.ROOT).contains(query)) {
                Place target = new Place(Kind.PATRON, god.id(), "");
                found.add(target);
                hits.add(new Hit(Component.translatable("runic_gods.codex.ui.result_patron", god.displayName()),
                        patronIcon(god.id()), target, 2, god.displayName()));
            }
        }
        for (Map.Entry<String, List<CodexLine>> page : ClientCodex.cached().entrySet()) {
            if (!mentions(page.getValue(), query)) continue;
            Hit hit = serverPageHit(book, page.getKey());
            if (hit != null && found.add(hit.place())) hits.add(hit);
        }
        hits.sort(Comparator.comparingInt(Hit::score).reversed().thenComparing(Hit::sortKey));
        return hits;
    }

    /** Where a received server page lives in the book: a patron's reference, or the entry that shows it. */
    @Nullable
    private Hit serverPageHit(CodexDefinition.Book book, String subject) {
        if (subject.startsWith(CodexService.PATRON_PREFIX)) {
            ResourceLocation godId = ResourceLocation.tryParse(subject.substring(CodexService.PATRON_PREFIX.length()));
            if (godId == null) return null;
            String name = DisplaySnapshot.client().displayName(godId);
            String shown = name == null ? godId.toString() : name;
            return new Hit(Component.translatable("runic_gods.codex.ui.result_patron", shown), patronIcon(godId),
                    new Place(Kind.PATRON, godId, ""), 1, shown);
        }
        for (CodexDefinition.Chapter chapter : book.chapters()) {
            for (CodexDefinition.Entry entry : book.entriesOf(chapter.id())) {
                for (CodexDefinition.Page page : entry.pages()) {
                    if (page instanceof CodexDefinition.Generated generated && generated.source().equals(subject)) {
                        return new Hit(Component.translatable("runic_gods.codex.ui.result_in",
                                Component.translatable(entry.titleKey()), Component.translatable(chapter.titleKey())),
                                icon(entry.icon()), new Place(Kind.ENTRY, entry.id(), ""), 1,
                                Component.translatable(entry.titleKey()).getString());
                    }
                }
            }
        }
        return null;
    }

    private static boolean mentions(List<CodexLine> lines, String query) {
        for (CodexLine line : lines) {
            if (line.text().getString().toLowerCase(Locale.ROOT).contains(query)) return true;
        }
        return false;
    }

    private static boolean mentions(CodexDefinition.Entry entry, String query) {
        for (CodexDefinition.Page page : entry.pages()) {
            String key = page instanceof CodexDefinition.Text t ? t.text()
                    : page instanceof CodexDefinition.Spotlight sp ? sp.text()
                    : page instanceof CodexDefinition.Crafting c ? c.text() : null;
            String text = key == null ? "" : Component.translatable(key).getString();
            String title = page.title() == null ? "" : Component.translatable(page.title()).getString();
            if (text.toLowerCase(Locale.ROOT).contains(query) || title.toLowerCase(Locale.ROOT).contains(query)) {
                return true;
            }
        }
        return false;
    }

    private static List<DisplaySnapshot.GodDisplay> gods() {
        List<DisplaySnapshot.GodDisplay> gods = new ArrayList<>(DisplaySnapshot.client().gods().values());
        if (gods.isEmpty()) gods = new ArrayList<>(DisplaySnapshot.current().gods().values());
        gods.sort(Comparator.comparing(DisplaySnapshot.GodDisplay::displayName));
        return gods;
    }

    // --- Icons ---------------------------------------------------------------------------------

    private static ItemStack icon(ResourceLocation id) {
        Item item = BuiltInRegistries.ITEM.get(id);
        return new ItemStack(item == Items.AIR ? Items.BOOK : item);
    }

    /** A god's locator where it has one; otherwise a sigil bound to it. */
    private ItemStack patronIcon(ResourceLocation godId) {
        if (patronIcons.isEmpty()) {
            for (DeferredItem<Item> locator : ModItems.getAllLocators()) {
                if (locator.get() instanceof GodLocatorItem item) {
                    patronIcons.put(item.getGodId(), new ItemStack(item));
                }
            }
        }
        ItemStack known = patronIcons.get(godId.toString());
        return known != null ? known : DeitySigilItem.createForGod(godId);
    }

    // --- Widgets -------------------------------------------------------------------------------

    private void refreshWidgets() {
        GuiEventListener focused = getFocused();
        String focusedArt = focused instanceof ArtWidget art ? art.art.key() : null;
        pageWidgets.forEach(this::removeWidget);
        pageWidgets.clear();
        artWidgets.clear();
        boolean searchShown = false;
        for (int slot = 0; slot < pagesPerSpread(); slot++) {
            int index = spread * pagesPerSpread() + slot;
            if (index >= pages.size()) break;
            int x = pageX(slot) + PAD;
            int y = bookTop + COVER + PAD_TOP;
            for (CodexLayout.Row row : pages.get(index).rows()) {
                if (row instanceof CodexLayout.LinkRow link) {
                    LinkButton button = new LinkButton(x, y, contentWidth(), link);
                    pageWidgets.add(button);
                    addRenderableWidget(button);
                } else if (row instanceof CodexLayout.ArtRow artRow) {
                    ArtWidget widget = new ArtWidget(x, y, contentWidth(), artRow);
                    pageWidgets.add(widget);
                    artWidgets.add(widget);
                    addRenderableWidget(widget);
                    if (artRow.art().key().equals(focusedArt)) setFocused(widget);
                } else if (row instanceof CodexLayout.SearchRow && search != null) {
                    search.setX(x + 2);
                    search.setY(y + 2);
                    search.setWidth(contentWidth() - 4);
                    searchShown = true;
                }
                y += row.height();
            }
        }
        if (search != null) {
            search.visible = searchShown;
            if (!searchShown && getFocused() == search) {
                setFocused(null);
            }
        }
        if (previous != null) {
            previous.active = spread > 0;
            next.active = spread < spreadCount() - 1;
            back.active = !history.isEmpty() || place.kind() != Kind.HOME;
            home.active = place.kind() != Kind.HOME;
        }
        if (artStates.size() > MAX_ART_STATES) {
            Set<String> keep = new java.util.HashSet<>();
            artWidgets.forEach(widget -> keep.add(widget.art.key()));
            artStates.keySet().retainAll(keep);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (search != null) search.tick();
        if (!optionsKey.equals(optionsKey())) {
            // The reading options changed (from the settings screen): set the book again.
            rebuildWidgets();
            return;
        }
        if (libraryGeneration != CodexLibrary.generation() || codexChanges != ClientCodex.changes()
                || displayRevision != DisplaySnapshot.client().revision()) {
            pendingUnit = currentUnit();
            rebuild();
            return;
        }
        long now = Util.getMillis();
        for (ArtWidget art : artWidgets) {
            art.tick(now);
        }
        // A server page still on its way is asked for again while it is open.
        if (place.kind() == Kind.PATRON && place.id() != null) {
            ClientCodex.get(CodexService.PATRON_PREFIX + place.id());
        } else if (place.kind() == Kind.ENTRY && place.id() != null) {
            CodexDefinition.Entry entry = CodexLibrary.book().entry(place.id());
            if (entry != null) {
                for (CodexDefinition.Page page : entry.pages()) {
                    if (page instanceof CodexDefinition.Generated generated) ClientCodex.get(generated.source());
                }
            }
        }
    }

    // --- Rendering -----------------------------------------------------------------------------

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        drawBook(graphics);
        for (int slot = 0; slot < pagesPerSpread(); slot++) {
            int index = spread * pagesPerSpread() + slot;
            if (index < pages.size()) {
                drawPage(graphics, pages.get(index), pageX(slot) + PAD, bookTop + COVER + PAD_TOP);
            }
            drawFooter(graphics, slot, index);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        hoveredStack = null;
        super.render(graphics, mouseX, mouseY, partialTick);
        if (hoveredStack != null && !hoveredStack.isEmpty()) {
            graphics.renderTooltip(this.font, hoveredStack, mouseX, mouseY);
        } else if (getFocused() instanceof ArtWidget art && art.isFocused()) {
            // A keyboard reader gets the same tooltip a pointer would, beside the illustration.
            ItemStack shown = art.featured();
            if (!shown.isEmpty()) {
                graphics.renderTooltip(this.font, shown, art.getX() + art.getWidth() / 2, art.getY() + 12);
            }
        }
    }

    private void drawBook(GuiGraphics graphics) {
        RenderSystem.enableBlend();
        // The same tiles vanilla's blitNineSliced lays out, in one draw rather than one per tile.
        BatchedBlit book = BatchedBlit.begin(graphics, TEXTURE);
        book.nineSliced(bookLeft, bookTop, bookWidth, bookHeight, COVER_SLICE, SKIN, SKIN, COVER_U, 0);
        for (int slot = 0; slot < pagesPerSpread(); slot++) {
            book.nineSliced(pageX(slot), bookTop + COVER, pageWidth, pageHeight, PAGE_SLICE, SKIN, SKIN, PAGE_U, 0);
        }
        book.end();
        if (twoPages) {
            // The fold: darkest at the spine, fading into both pages.
            int spine = pageX(0) + pageWidth;
            int y0 = bookTop + COVER;
            int y1 = y0 + pageHeight;
            for (int i = 0; i < GUTTER; i++) {
                float t = Math.abs(i - (GUTTER - 1) / 2f) / (GUTTER / 2f);
                int alpha = (int) (200 - 120 * t);
                graphics.fill(spine + i, y0, spine + i + 1, y1, (alpha << 24) | 0x3A2412);
            }
            for (int i = 0; i < 6; i++) {
                int alpha = 60 - i * 10;
                graphics.fill(spine - 1 - i, y0 + 2, spine - i, y1 - 2, (alpha << 24) | 0x5A4026);
                graphics.fill(spine + GUTTER + i, y0 + 2, spine + GUTTER + i + 1, y1 - 2, (alpha << 24) | 0x5A4026);
            }
        }
        RenderSystem.disableBlend();
    }

    private void drawPage(GuiGraphics graphics, CodexLayout.Page page, int x, int y) {
        int width = contentWidth();
        for (CodexLayout.Row row : page.rows()) {
            if (row instanceof CodexLayout.TextRow text) {
                int textWidth = Math.round(this.font.width(text.text()) * metrics.textScale());
                int drawX = text.centered() ? x + (width - textWidth) / 2 : x;
                drawText(graphics, text.text(), drawX, y, text.color());
            } else if (row instanceof CodexLayout.RuleRow) {
                graphics.fill(x + width / 6, y + 2, x + width - width / 6, y + 3, 0x805A1010);
            }
            y += row.height();
        }
    }

    /** Text at the reading scale: one more screen pixel per font pixel when large text is on. */
    private void drawText(GuiGraphics graphics, FormattedCharSequence text, int x, int y, int color) {
        float scale = metrics.textScale();
        if (scale == 1f) {
            graphics.drawString(this.font, text, x, y, color, false);
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1f);
        graphics.drawString(this.font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    private void drawFooter(GuiGraphics graphics, int slot, int index) {
        if (index >= pages.size()) return;
        Component number = Component.literal((index + 1) + " / " + pages.size());
        int x = pageX(slot) + (pageWidth - this.font.width(number)) / 2;
        int y = bookTop + COVER + pageHeight - FOOTER + 5;
        graphics.drawString(this.font, number, x, y, CodexLayout.NOTE, false);
    }

    /** Which recipes an illustration names that this world has. */
    private static List<Recipe<?>> resolve(CodexLayout.Crafting art) {
        var level = Minecraft.getInstance().level;
        List<Recipe<?>> recipes = new ArrayList<>();
        if (level != null) {
            for (ResourceLocation id : art.recipes()) {
                level.getRecipeManager().byKey(id).ifPresent(holder -> recipes.add(holder.value()));
            }
        }
        return recipes;
    }

    // --- Input ---------------------------------------------------------------------------------

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (getFocused() instanceof ArtWidget art && art.isFocused() && art.keyPressed(key, scanCode, modifiers)) {
            return true;
        }
        boolean typing = search != null && search.visible && search.isFocused();
        if (!typing) {
            switch (key) {
                case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_PAGE_DOWN -> {
                    turn(1);
                    return true;
                }
                case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_PAGE_UP -> {
                    turn(-1);
                    return true;
                }
                case GLFW.GLFW_KEY_HOME -> {
                    go(Place.HOME);
                    return true;
                }
                case GLFW.GLFW_KEY_BACKSPACE -> {
                    goBack();
                    return true;
                }
                default -> {
                }
            }
        } else if (key == GLFW.GLFW_KEY_PAGE_DOWN || key == GLFW.GLFW_KEY_PAGE_UP) {
            turn(key == GLFW.GLFW_KEY_PAGE_DOWN ? 1 : -1);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        turn(scrollY < 0 ? 1 : -1);
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_4) {
            goBack();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void updateNarratedWidget(NarrationElementOutput output) {
        super.updateNarratedWidget(output);
        StringBuilder text = new StringBuilder();
        for (int slot = 0; slot < pagesPerSpread(); slot++) {
            int index = spread * pagesPerSpread() + slot;
            if (index >= pages.size()) break;
            for (CodexLayout.Row row : pages.get(index).rows()) {
                if (row instanceof CodexLayout.TextRow line) {
                    line.text().accept((position, style, codePoint) -> {
                        text.appendCodePoint(codePoint);
                        return true;
                    });
                    text.append(' ');
                }
            }
        }
        if (!text.isEmpty()) {
            output.add(NarratedElementType.HINT, Component.literal(text.toString()));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // --- Controls ------------------------------------------------------------------------------

    /** A small page-turning control drawn from the codex atlas; narrated by its name. */
    private final class IconButton extends AbstractButton {
        private final int icon;
        private final Runnable action;

        IconButton(int x, int y, int icon, Component name, Runnable action) {
            super(x, y, ICON, ICON, name);
            this.icon = icon;
            this.action = action;
            setTooltip(net.minecraft.client.gui.components.Tooltip.create(name));
        }

        @Override
        public void onPress() {
            action.run();
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (!this.active) {
                RenderSystem.setShaderColor(1f, 1f, 1f, 0.35f);
            }
            RenderSystem.enableBlend();
            boolean lit = this.active && (isHoveredOrFocused());
            graphics.blit(TEXTURE, getX(), getY(), icon * ICON, ICON_V + (lit ? ICON : 0), ICON, ICON);
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }

        @Override
        protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /** One line of the contents, a chapter or the results: an icon and a name that opens its page. */
    private final class LinkButton extends AbstractButton {
        private final CodexLayout.LinkRow link;

        LinkButton(int x, int y, int width, CodexLayout.LinkRow link) {
            super(x, y, width, link.height(), link.label());
            this.link = link;
        }

        @Override
        public void onPress() {
            open(link.target());
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            boolean lit = isHoveredOrFocused();
            if (lit) {
                graphics.fill(getX() - 2, getY(), getX() + getWidth() + 2, getY() + getHeight(), 0x22603A1A);
            }
            // Full size, so no pixel of the icon is lost at GUI scale 1.
            graphics.renderItem(link.icon(), getX(), getY() + 1);
            int textX = getX() + CodexLayout.LINK_INDENT;
            int lineY = getY() + 4;
            int underline = Math.round(9 * metrics.textScale());
            for (FormattedCharSequence line : link.lines()) {
                drawText(graphics, line, textX, lineY, lit ? CodexLayout.LINK_HOVER : CodexLayout.LINK_INK);
                if (lit) {
                    int lineWidth = Math.round(font.width(line) * metrics.textScale());
                    graphics.fill(textX, lineY + underline, textX + Math.min(getWidth() - CodexLayout.LINK_INDENT, lineWidth),
                            lineY + underline + 1, 0x808A1A1A);
                }
                lineY += link.lineHeight();
            }
        }

        @Override
        protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /** What one illustration is showing. */
    private static final class ArtState {
        int index;
        int alternative;
        boolean paused;
        long nextIndexMs;
        long nextAlternativeMs;
    }

    /**
     * An illustration on the page: a featured item or a crafting recipe, with its
     * name in full and, when it has more than one thing to show, its controls.
     * It is focusable, steps by keyboard or by its controls, holds still while
     * hovered, focused or paused, and narrates exactly what it draws.
     */
    private final class ArtWidget extends AbstractWidget {
        private final CodexLayout.Art art;
        private List<Recipe<?>> recipes = List.of();
        private List<FormattedCharSequence> caption = List.of();
        private String captionFor = "";
        private int controlsY;
        private int controlsX;

        ArtWidget(int x, int y, int width, CodexLayout.ArtRow row) {
            super(x, y, width, row.height(), Component.translatable("runic_gods.codex.art.name"));
            this.art = row.art();
            if (art instanceof CodexLayout.Crafting crafting) recipes = resolve(crafting);
            controlsY = y + row.height() - CONTROL - 2;
            state();
        }

        ArtState state() {
            return artStates.computeIfAbsent(art.key(), key -> {
                ArtState state = new ArtState();
                long now = Util.getMillis();
                // Illustrations keep the shared cadence they have always had until someone takes hold of one.
                state.index = (int) (now / CYCLE_MS);
                state.alternative = (int) (now / ALTERNATIVE_MS);
                state.nextIndexMs = (now / CYCLE_MS + 1) * CYCLE_MS;
                state.nextAlternativeMs = (now / ALTERNATIVE_MS + 1) * ALTERNATIVE_MS;
                return state;
            });
        }

        int count() {
            return art instanceof CodexLayout.Spotlight spotlight ? spotlight.items().size() : recipes.size();
        }

        int index() {
            int count = count();
            return count <= 1 ? 0 : Math.floorMod(state().index, count);
        }

        @Nullable
        Recipe<?> recipe() {
            return recipes.isEmpty() ? null : recipes.get(index());
        }

        /** The most ingredient alternatives any slot of the shown recipe has. */
        int alternatives() {
            Recipe<?> recipe = recipe();
            int most = 1;
            if (recipe != null) {
                for (Ingredient ingredient : recipe.getIngredients()) most = Math.max(most, ingredient.getItems().length);
            }
            return most;
        }

        boolean steppable() {
            return count() > 1 || alternatives() > 1;
        }

        boolean frozen() {
            return state().paused || !RunicGodsConfig.CLIENT.codexAutoCycle.get() || isHovered() || isFocused();
        }

        void tick(long now) {
            if (art instanceof CodexLayout.Crafting crafting) {
                // Resolved at tick rate, not per frame; a recipe reload shows within a tick.
                recipes = resolve(crafting);
            }
            ArtState state = state();
            if (frozen()) {
                state.nextIndexMs = now + CYCLE_MS;
                state.nextAlternativeMs = now + ALTERNATIVE_MS;
                return;
            }
            if (now >= state.nextIndexMs) {
                state.index++;
                state.nextIndexMs = now + CYCLE_MS;
            }
            if (now >= state.nextAlternativeMs) {
                state.alternative++;
                state.nextAlternativeMs = now + ALTERNATIVE_MS;
            }
        }

        void step(int delta) {
            state().index += delta;
            state().alternative = 0;
        }

        void stepAlternative(int delta) {
            state().alternative += delta;
        }

        void togglePause() {
            state().paused = !state().paused;
        }

        /** The item a tooltip should name: the featured item, or the recipe's result. */
        ItemStack featured() {
            if (art instanceof CodexLayout.Spotlight spotlight) {
                return spotlight.items().isEmpty() ? ItemStack.EMPTY : spotlight.items().get(index());
            }
            Recipe<?> recipe = recipe();
            var level = Minecraft.getInstance().level;
            return recipe == null || level == null ? ItemStack.EMPTY : recipe.getResultItem(level.registryAccess());
        }

        /** What the slot at {@code slot} shows now, or EMPTY. */
        ItemStack ingredientAt(Recipe<?> recipe, int slot) {
            List<Ingredient> ingredients = recipe.getIngredients();
            if (slot < 0 || slot >= ingredients.size()) return ItemStack.EMPTY;
            ItemStack[] options = ingredients.get(slot).getItems();
            return options.length == 0 ? ItemStack.EMPTY : options[Math.floorMod(state().alternative, options.length)];
        }

        /** The recipe slot drawn at grid cell (row, column), or -1. */
        int slotAt(Recipe<?> recipe, int row, int column) {
            if (recipe instanceof ShapedRecipe shaped) {
                int columns = Math.max(1, shaped.getWidth());
                int rows = Math.max(1, shaped.getHeight());
                return row < rows && column < columns ? row * columns + column : -1;
            }
            return row * 3 + column;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            int width = getWidth();
            if (isFocused()) {
                graphics.renderOutline(x - 3, y, width + 6, getHeight(), 0x808A1A1A);
            }
            if (art instanceof CodexLayout.Spotlight spotlight) {
                if (spotlight.items().isEmpty()) return;
                ItemStack stack = spotlight.items().get(index());
                int size = 32;
                int left = x + (width - size) / 2;
                graphics.fill(left - 4, y + 2, left + size + 4, y + size + 10, 0x18000000);
                graphics.pose().pushPose();
                graphics.pose().translate(left, y + 6, 0);
                graphics.pose().scale(2f, 2f, 1f);
                graphics.renderItem(stack, 0, 0);
                graphics.pose().popPose();
                drawCaption(graphics, stack.getHoverName(), x, y + size + 13, width);
                if (mouseX >= left && mouseX < left + size && mouseY >= y + 6 && mouseY < y + 6 + size) {
                    hoveredStack = stack;
                }
            } else {
                drawCrafting(graphics, x, y, width, mouseX, mouseY);
            }
            if (steppable()) drawControls(graphics, mouseX, mouseY);
        }

        private void drawCrafting(GuiGraphics graphics, int x, int y, int width, int mouseX, int mouseY) {
            int gridWidth = 3 * SLOT + 6 + ARROW_W + 6 + RESULT;
            int left = x + Math.max(0, (width - gridWidth) / 2);
            int top = y + 3;
            Recipe<?> recipe = recipe();
            if (recipe == null) {
                List<FormattedCharSequence> lines = font.split(Component.translatable("runic_gods.codex.ui.no_recipe"), width);
                int lineY = y + 20;
                for (FormattedCharSequence line : lines) {
                    graphics.drawString(font, line, x + (width - font.width(line)) / 2, lineY, CodexLayout.NOTE, false);
                    lineY += CodexLayout.LINE;
                }
                return;
            }
            for (int row = 0; row < 3; row++) {
                for (int column = 0; column < 3; column++) {
                    int slotX = left + column * SLOT;
                    int slotY = top + row * SLOT;
                    graphics.blit(TEXTURE, slotX, slotY, 0, SLOT_V, SLOT, SLOT);
                    ItemStack stack = ingredientAt(recipe, slotAt(recipe, row, column));
                    if (stack.isEmpty()) continue;
                    graphics.renderItem(stack, slotX + 1, slotY + 1);
                    if (mouseX >= slotX && mouseX < slotX + SLOT && mouseY >= slotY && mouseY < slotY + SLOT) {
                        hoveredStack = stack;
                    }
                }
            }
            int arrowX = left + 3 * SLOT + 6;
            graphics.blit(TEXTURE, arrowX, top + SLOT - 7 + 2, ARROW_U, SLOT_V, ARROW_W, ARROW_H);
            int resultX = arrowX + ARROW_W + 6;
            int resultY = top + SLOT - 4;
            graphics.blit(TEXTURE, resultX, resultY, RESULT_U, SLOT_V, RESULT, RESULT);
            ItemStack result = featured();
            graphics.renderItem(result, resultX + 5, resultY + 5);
            graphics.renderItemDecorations(font, result, resultX + 5, resultY + 5);
            if (mouseX >= resultX && mouseX < resultX + RESULT && mouseY >= resultY && mouseY < resultY + RESULT) {
                hoveredStack = result;
            }
            drawCaption(graphics, result.getHoverName(), x, top + 3 * SLOT + 4, width);
        }

        /**
         * The item's whole name on up to two lines. A longer one ends in an ellipsis on
         * the second line, and its tooltip and narration carry it in full.
         */
        private void drawCaption(GuiGraphics graphics, Component name, int x, int y, int width) {
            String key = name.getString() + "|" + width;
            if (!key.equals(captionFor)) {
                captionFor = key;
                List<FormattedCharSequence> lines = font.split(name, width);
                if (lines.size() > 2) {
                    String rest = name.getString();
                    String first = font.plainSubstrByWidth(rest, width);
                    String second = rest.substring(Math.min(rest.length(), first.length())).trim();
                    String ellipsis = "…";
                    second = font.plainSubstrByWidth(second, width - font.width(ellipsis)) + ellipsis;
                    lines = List.of(lines.get(0), Component.literal(second).withStyle(name.getStyle()).getVisualOrderText());
                }
                caption = lines;
            }
            int lineY = y;
            for (FormattedCharSequence line : caption) {
                graphics.drawString(font, line, x + (width - font.width(line)) / 2, lineY, CodexLayout.HEADER, false);
                lineY += CodexLayout.LINE;
            }
        }

        /** Previous, the position, pause or play, and next; centred under the caption. */
        private void drawControls(GuiGraphics graphics, int mouseX, int mouseY) {
            String position = count() > 1 ? (index() + 1) + " / " + count() : "";
            int positionWidth = position.isEmpty() ? 0 : font.width(position) + 6;
            int total = 3 * CONTROL + 6 + positionWidth;
            controlsX = getX() + (getWidth() - total) / 2;
            RenderSystem.enableBlend();
            int x = controlsX;
            control(graphics, x, 0, mouseX, mouseY);
            x += CONTROL + 3;
            if (!position.isEmpty()) {
                graphics.drawString(font, position, x + 3, controlsY, CodexLayout.NOTE, false);
                x += positionWidth;
            }
            control(graphics, x, state().paused || !RunicGodsConfig.CLIENT.codexAutoCycle.get() ? 3 : 2, mouseX, mouseY);
            x += CONTROL + 3;
            control(graphics, x, 1, mouseX, mouseY);
            RenderSystem.disableBlend();
        }

        private void control(GuiGraphics graphics, int x, int icon, int mouseX, int mouseY) {
            boolean lit = mouseX >= x && mouseX < x + CONTROL && mouseY >= controlsY && mouseY < controlsY + CONTROL;
            graphics.blit(TEXTURE, x, controlsY, CONTROL_U + icon * CONTROL, CONTROL_V + (lit ? CONTROL : 0), CONTROL, CONTROL);
        }

        /** Which control is under the pointer: 0 previous, 1 next, 2 pause or play; -1 none. */
        private int controlAt(double mouseX, double mouseY) {
            if (!steppable() || mouseY < controlsY || mouseY >= controlsY + CONTROL) return -1;
            String position = count() > 1 ? (index() + 1) + " / " + count() : "";
            int positionWidth = position.isEmpty() ? 0 : font.width(position) + 6;
            int previousX = controlsX;
            int pauseX = controlsX + CONTROL + 3 + positionWidth;
            int nextX = pauseX + CONTROL + 3;
            if (mouseX >= previousX && mouseX < previousX + CONTROL) return 0;
            if (mouseX >= nextX && mouseX < nextX + CONTROL) return 1;
            if (mouseX >= pauseX && mouseX < pauseX + CONTROL) return 2;
            return -1;
        }

        /** A click on a control acts on it (and clicks); anywhere else it only takes focus, silently. */
        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (!this.active || !this.visible || !isValidClickButton(button) || !clicked(mouseX, mouseY)) return false;
            int control = controlAt(mouseX, mouseY);
            if (control >= 0) {
                playDownSound(Minecraft.getInstance().getSoundManager());
                if (control == 2) togglePause(); else stepEither(control == 0 ? -1 : 1);
            }
            return true;
        }

        /** Left and right step through recipes or items, or through alternatives when there is only one. */
        private void stepEither(int delta) {
            if (count() > 1) step(delta); else stepAlternative(delta);
        }

        @Override
        public boolean keyPressed(int key, int scanCode, int modifiers) {
            switch (key) {
                case GLFW.GLFW_KEY_LEFT -> stepEither(-1);
                case GLFW.GLFW_KEY_RIGHT -> stepEither(1);
                case GLFW.GLFW_KEY_UP -> stepAlternative(-1);
                case GLFW.GLFW_KEY_DOWN -> stepAlternative(1);
                case GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> togglePause();
                default -> {
                    return false;
                }
            }
            return true;
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            output.add(NarratedElementType.TITLE, describe());
            if (isFocused()) {
                output.add(NarratedElementType.USAGE, Component.translatable(art instanceof CodexLayout.Crafting
                        ? "runic_gods.codex.art.usage.recipe" : "runic_gods.codex.art.usage.item"));
            }
        }

        /** What the illustration shows right now, in words: the same item, recipe and alternatives drawn. */
        Component describe() {
            MutableComponent out = Component.empty();
            if (art instanceof CodexLayout.Spotlight spotlight) {
                if (spotlight.items().isEmpty()) return out;
                out.append(Component.translatable("runic_gods.codex.art.item", index() + 1, count(),
                        spotlight.items().get(index()).getHoverName()));
            } else {
                Recipe<?> recipe = recipe();
                if (recipe == null) return Component.translatable("runic_gods.codex.ui.no_recipe");
                ItemStack result = featured();
                out.append(Component.translatable("runic_gods.codex.art.recipe", index() + 1, count(), result.getCount(),
                        result.getHoverName()));
                describeGrid(out, recipe);
            }
            if (steppable()) {
                out.append(" ").append(Component.translatable(state().paused || !RunicGodsConfig.CLIENT.codexAutoCycle.get()
                        ? "runic_gods.codex.art.held" : "runic_gods.codex.art.turning"));
            }
            return out;
        }

        private void describeGrid(MutableComponent out, Recipe<?> recipe) {
            boolean shaped = recipe instanceof ShapedRecipe;
            int rows = shaped ? Math.max(1, ((ShapedRecipe) recipe).getHeight()) : 3;
            int columns = shaped ? Math.max(1, ((ShapedRecipe) recipe).getWidth()) : 3;
            out.append(" ").append(shaped ? Component.translatable("runic_gods.codex.art.shaped", columns, rows)
                    : Component.translatable("runic_gods.codex.art.shapeless"));
            List<ItemStack> leftovers = new ArrayList<>();
            if (shaped) {
                for (int row = 0; row < rows; row++) {
                    List<Component> names = new ArrayList<>();
                    for (int column = 0; column < columns; column++) {
                        ItemStack stack = ingredientAt(recipe, slotAt(recipe, row, column));
                        names.add(stack.isEmpty() ? Component.translatable("runic_gods.codex.art.empty") : stack.getHoverName());
                        if (stack.hasCraftingRemainingItem()) leftovers.add(stack.getCraftingRemainingItem());
                    }
                    out.append(" ").append(Component.translatable("runic_gods.codex.art.row", row + 1, join(names)));
                }
            } else {
                List<Component> names = new ArrayList<>();
                for (int slot = 0; slot < recipe.getIngredients().size(); slot++) {
                    ItemStack stack = ingredientAt(recipe, slot);
                    if (stack.isEmpty()) continue;
                    names.add(stack.getHoverName());
                    if (stack.hasCraftingRemainingItem()) leftovers.add(stack.getCraftingRemainingItem());
                }
                out.append(" ").append(Component.translatable("runic_gods.codex.art.ingredients", join(names)));
            }
            List<Ingredient> ingredients = recipe.getIngredients();
            Set<String> described = new java.util.HashSet<>();
            for (int slot = 0; slot < ingredients.size(); slot++) {
                ItemStack[] options = ingredients.get(slot).getItems();
                if (options.length <= 1) continue;
                List<Component> names = new ArrayList<>();
                for (int i = 0; i < Math.min(options.length, MAX_NARRATED_ALTERNATIVES); i++) names.add(options[i].getHoverName());
                String signature = names.toString();
                if (!described.add(signature)) continue;
                MutableComponent list = join(names);
                if (options.length > MAX_NARRATED_ALTERNATIVES) {
                    list.append(" ").append(Component.translatable("runic_gods.codex.art.more",
                            options.length - MAX_NARRATED_ALTERNATIVES));
                }
                out.append(" ").append(Component.translatable("runic_gods.codex.art.alternatives",
                        ingredientAt(recipe, slot).getHoverName(), list));
            }
            if (!leftovers.isEmpty()) {
                List<Component> names = new ArrayList<>();
                leftovers.forEach(stack -> names.add(stack.getHoverName()));
                out.append(" ").append(Component.translatable("runic_gods.codex.art.leaves", join(names)));
            }
        }

        private MutableComponent join(List<Component> names) {
            MutableComponent out = Component.empty();
            for (int i = 0; i < names.size(); i++) {
                if (i > 0) out.append(", ");
                out.append(names.get(i));
            }
            return out;
        }
    }

    /**
     * The search box, inked onto the page. Vanilla's box draws its text with a
     * shadow meant for its black field, which smears on parchment; this one
     * keeps vanilla's editing and draws its own well, text, cursor and selection.
     */
    private final class SearchField extends EditBox {
        private final Component hint = Component.translatable("runic_gods.codex.ui.search_hint");
        /** The first character shown when the query is wider than the box. */
        private int scroll;
        private int blink;

        SearchField() {
            super(DivineCodexScreen.this.font, 0, 0, 100, SEARCH_WELL, Component.translatable("runic_gods.codex.ui.search"));
            setMaxLength(48);
            setBordered(false);
        }

        private int textX() {
            return getX() + SEARCH_INSET;
        }

        /** What fits of the query, scrolled only as far as keeps the cursor in view. */
        private String shown() {
            Font font = DivineCodexScreen.this.font;
            String value = getValue();
            int cursor = getCursorPosition();
            int room = Math.max(8, getWidth() - SEARCH_INSET - 2);
            scroll = Mth.clamp(scroll, 0, value.length());
            if (cursor < scroll) scroll = cursor;
            while (scroll < cursor && font.width(value.substring(scroll, cursor)) > room) scroll++;
            while (scroll > 0 && font.width(value.substring(scroll - 1)) <= room) scroll--;
            return font.plainSubstrByWidth(value.substring(scroll), room);
        }

        public void tick() {
            blink++;
        }

        @Override
        public void setFocused(boolean focused) {
            super.setFocused(focused);
            if (focused) blink = 0;
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (!isVisible()) return;
            Font font = DivineCodexScreen.this.font;
            int right = getX() + getWidth();
            int bottom = getY() + getHeight();
            // A shallow well in the page, inked when the box has focus.
            graphics.fill(getX(), getY(), right, bottom, 0x24603A1A);
            graphics.fill(getX(), bottom - 1, right, bottom, isFocused() ? 0xC08A1A1A : 0x80603A1A);
            RenderSystem.enableBlend();
            graphics.blit(TEXTURE, getX() + 1, getY() + 1, 64, ICON_V, ICON, ICON);
            RenderSystem.disableBlend();
            int x = textX();
            int y = getY() + (getHeight() - 8) / 2;
            String value = getValue();
            if (value.isEmpty() && !isFocused()) {
                graphics.drawString(font, hint, x, y, CodexLayout.NOTE, false);
                return;
            }
            String shown = shown();
            String selected = getHighlighted();
            if (!selected.isEmpty()) {
                // The cursor is one end of the selection; the other end is on whichever side holds the selected text.
                int cursor = getCursorPosition();
                int other = cursor >= selected.length() && value.startsWith(selected, cursor - selected.length())
                        ? cursor - selected.length() : cursor + selected.length();
                int from = Mth.clamp(Math.min(cursor, other) - scroll, 0, shown.length());
                int to = Mth.clamp(Math.max(cursor, other) - scroll, 0, shown.length());
                if (to > from) {
                    graphics.fill(x + font.width(shown.substring(0, from)), y - 1, x + font.width(shown.substring(0, to)),
                            y + 9, 0x50223F66);
                }
            }
            graphics.drawString(font, shown, x, y, CodexLayout.INK, false);
            if (isFocused() && blink / 6 % 2 == 0) {
                int caret = x + font.width(shown.substring(0, Mth.clamp(getCursorPosition() - scroll, 0, shown.length())));
                graphics.fill(caret, y - 1, caret + 1, y + 9, CodexLayout.INK);
            }
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            String shown = shown();
            int offset = Math.max(0, Mth.floor(mouseX) - textX());
            moveCursorTo(scroll + DivineCodexScreen.this.font.plainSubstrByWidth(shown, offset).length(), false);
        }
    }

    /** Test seam: what the open book would show, as plain text per page. */
    public List<String> pageTextForTests() {
        List<String> out = new ArrayList<>();
        for (CodexLayout.Page page : pages) {
            StringBuilder text = new StringBuilder();
            for (CodexLayout.Row row : page.rows()) {
                if (row instanceof CodexLayout.TextRow line) {
                    line.text().accept((position, style, codePoint) -> {
                        text.appendCodePoint(codePoint);
                        return true;
                    });
                    text.append('\n');
                } else if (row instanceof CodexLayout.LinkRow link) {
                    text.append("> ").append(link.label().getString()).append('\n');
                }
            }
            out.add(text.toString());
        }
        return out;
    }

    /** Test seam for the snapshot harness: open a place by kind name. */
    public void openForSnapshot(String kind, @Nullable ResourceLocation id, String query) {
        Kind k = Kind.valueOf(kind.toUpperCase(Locale.ROOT));
        if (k == Kind.SEARCH) {
            search.setValue(query);
        } else {
            go(new Place(k, id, ""));
        }
    }

    public void turnForSnapshot(int delta) {
        turn(delta);
    }

    /** The content unit the current spread opens with, for the acceptance harness. */
    public int unitForSnapshot() {
        return currentUnit();
    }

    /** Whether the current spread shows the given content unit, for the acceptance harness. */
    public boolean showsUnitForSnapshot(int unit) {
        return spreadOf(unit) == spread;
    }

    public int spreadsForSnapshot() {
        return spreadCount();
    }

    /** Test seam: the spread now shown, and how many pages a spread holds. */
    public int spreadForSnapshot() {
        return spread;
    }

    public boolean twoPagesForSnapshot() {
        return twoPages;
    }

    /** Test seam: what each illustration on the open spread narrates now. */
    public List<String> illustrationNarrationForTests() {
        List<String> out = new ArrayList<>();
        artWidgets.forEach(art -> out.add(art.describe().getString()));
        return out;
    }

    /** Test seam: follow the first link on the open spread whose label contains {@code text}. */
    public boolean followLinkForSnapshot(String text) {
        for (AbstractWidget widget : pageWidgets) {
            if (widget instanceof LinkButton link && link.getMessage().getString().contains(text)) {
                link.onPress();
                return true;
            }
        }
        return false;
    }

    /** Test seam: follow the first link on the open spread; false when it has none. */
    public boolean followFirstLinkForSnapshot() {
        for (AbstractWidget widget : pageWidgets) {
            if (widget instanceof LinkButton link) {
                link.onPress();
                return true;
            }
        }
        return false;
    }

    public void backForSnapshot() {
        goBack();
    }

    static Optional<ResourceLocation> idOf(@Nullable String raw) {
        return raw == null ? Optional.empty() : Optional.ofNullable(ResourceLocation.tryParse(raw));
    }
}
