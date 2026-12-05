package com.otectus.runic_gods.client.codex;

import com.otectus.runic_gods.client.ClientStatus;
import com.otectus.runic_gods.codex.CodexLine;
import com.otectus.runic_gods.codex.CodexService;
import com.otectus.runic_gods.data.DisplaySnapshot;
import com.otectus.runic_gods.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * The server-written codex pages this client has been sent, kept for the data
 * generation and server session they were written for. A page that is missing
 * or out of date is asked for again, never more than once every
 * {@link #RETRY_MS}, while the codex still wants it; the world's rules, which a
 * configuration change can alter without a reload, are refreshed after
 * {@link #WORLD_TTL_MS}.
 */
@OnlyIn(Dist.CLIENT)
public final class ClientCodex {

    public static final long RETRY_MS = 750L;
    public static final long WORLD_TTL_MS = 30_000L;
    private static final int MAX_CACHED = 64;

    private record Page(@Nullable UUID session, long revision, long receivedMs, List<CodexLine> lines) {
    }

    private static final Map<String, Page> PAGES = new HashMap<>();
    private static final Map<String, Long> ASKED = new HashMap<>();
    private static int changes;

    private ClientCodex() {
    }

    /**
     * The page for {@code subject}: the current one if it is here, an older one
     * from this session while a fresh one is on its way, or null when there is
     * nothing yet. Asks the server whenever the page is not current.
     */
    @Nullable
    public static List<CodexLine> get(String subject) {
        Page page = PAGES.get(subject);
        long now = System.currentTimeMillis();
        UUID session = ClientStatus.session();
        boolean sameSession = page != null && Objects.equals(page.session(), session);
        boolean current = sameSession && page.revision() == DisplaySnapshot.client().revision()
                && (!CodexService.WORLD.equals(subject) || now - page.receivedMs() < WORLD_TTL_MS);
        if (!current) {
            ask(subject, now);
        }
        return sameSession ? page.lines() : null;
    }

    /**
     * The pages already here for this session, by subject, without asking the
     * server for anything: what the codex search can read without a request flood.
     */
    public static Map<String, List<CodexLine>> cached() {
        UUID session = ClientStatus.session();
        Map<String, List<CodexLine>> out = new java.util.TreeMap<>();
        PAGES.forEach((subject, page) -> {
            if (Objects.equals(page.session(), session)) out.put(subject, page.lines());
        });
        return out;
    }

    private static void ask(String subject, long now) {
        Long asked = ASKED.get(subject);
        if (asked != null && now - asked < RETRY_MS) {
            return;
        }
        if (Minecraft.getInstance().getConnection() == null) {
            return;
        }
        ASKED.put(subject, now);
        ModNetwork.requestCodexPage(subject);
    }

    public static void accept(UUID session, long revision, String subject, List<CodexLine> lines) {
        if (PAGES.size() >= MAX_CACHED && !PAGES.containsKey(subject)) {
            PAGES.clear();
        }
        PAGES.put(subject, new Page(session, revision, System.currentTimeMillis(), List.copyOf(lines)));
        ASKED.remove(subject);
        changes++;
    }

    /** Bumped whenever a page arrives or the cache is dropped, so an open codex knows to lay itself out again. */
    public static int changes() {
        return changes;
    }

    public static void reset() {
        PAGES.clear();
        ASKED.clear();
        changes++;
    }
}
