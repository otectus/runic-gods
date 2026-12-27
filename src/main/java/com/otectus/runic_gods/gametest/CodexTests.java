package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.codex.CodexLine;
import com.otectus.runic_gods.codex.CodexService;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.worship.FaithPolicy;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * The pages only the server can write: the world's rules follow the running
 * profile, and every god's reference comes out whole - bounded, titled, with
 * all four tiers and their rituals - and names no translation key this game
 * does not have, so a player never reads a raw key in the codex.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class CodexTests {

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "codex_world")
    public static void theWorldRulesFollowTheRunningProfile(GameTestHelper helper) {
        try {
            FaithPolicy.pin(FaithPolicy.adventurer(1.0, true));
            List<CodexLine> adventurer = CodexService.compose(helper.getLevel().getServer(), CodexService.WORLD);
            FaithPolicy.pin(FaithPolicy.classic(1.0, 21L, 72L, true));
            List<CodexLine> classic = CodexService.compose(helper.getLevel().getServer(), CodexService.WORLD);

            helper.assertTrue(mentions(adventurer, "runic_gods.codex.gen.world.profile.adventurer")
                    && mentions(adventurer, "runic_gods.codex.gen.world.clock.online"),
                    "an Adventurer world's rules do not say so");
            helper.assertTrue(mentions(classic, "runic_gods.codex.gen.world.profile.classic")
                    && mentions(classic, "runic_gods.codex.gen.world.finale.legacy")
                    && mentions(classic, "runic_gods.codex.gen.world.clock.real_time"),
                    "a Classic world's rules do not say so");
            assertWhole(helper, adventurer, "world (adventurer)");
            assertWhole(helper, classic, "world (classic)");
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "codex_patrons")
    public static void everyPatronPageIsWholeAndTranslated(GameTestHelper helper) {
        try {
            FaithPolicy.pin(FaithPolicy.adventurer(1.0, true));
            int pages = 0;
            for (GodDefinition god : RunicGodsDataManager.getGods().values()) {
                List<CodexLine> lines = CodexService.compose(helper.getLevel().getServer(),
                        CodexService.PATRON_PREFIX + god.id());
                String where = "patron " + god.id();
                helper.assertTrue(!lines.isEmpty() && lines.get(0).kind() == CodexLine.Kind.TITLE,
                        where + " does not open with its title");
                helper.assertTrue(count(lines, "runic_gods.codex.gen.patron.ritual") == 4,
                        where + " does not list a ritual for each of the four tiers");
                helper.assertTrue(mentions(lines, "runic_gods.codex.gen.patron.binding"),
                        where + " does not name its binding recipe");
                helper.assertTrue(mentions(lines, "runic_gods.codex.gen.patron.finale"),
                        where + " does not name its trial finale");
                helper.assertTrue(mentions(lines, "runic_gods.codex.gen.patron.vow"),
                        where + " does not name its vow");
                assertWhole(helper, lines, where);
                pages++;
            }
            helper.assertTrue(pages >= 8, "only " + pages + " patron pages were written");
            List<CodexLine> unknown = CodexService.compose(helper.getLevel().getServer(),
                    CodexService.PATRON_PREFIX + ResourceLocation.fromNamespaceAndPath("runic_gods", "nobody"));
            helper.assertTrue(unknown.size() == 1 && mentions(unknown, "runic_gods.codex.gen.unknown_god"),
                    "an unknown god's page does not say so");
            helper.succeed();
        } finally {
            FaithPolicy.unpin();
        }
    }

    /** Bounded, and every translation key it names exists in this game's language. */
    private static void assertWhole(GameTestHelper helper, List<CodexLine> lines, String where) {
        helper.assertTrue(lines.size() <= CodexService.MAX_LINES, where + " is longer than a page may be");
        List<String> missing = new ArrayList<>();
        for (CodexLine line : lines) {
            collectMissing(line.text(), missing);
        }
        helper.assertTrue(missing.isEmpty(), where + " names untranslated keys: " + missing);
    }

    private static void collectMissing(Component component, List<String> missing) {
        if (component.getContents() instanceof TranslatableContents translatable) {
            // translatableWithFallback carries its own words when the key is absent.
            if (translatable.getFallback() == null && !Language.getInstance().has(translatable.getKey())) {
                missing.add(translatable.getKey());
            }
            for (Object arg : translatable.getArgs()) {
                if (arg instanceof Component nested) collectMissing(nested, missing);
            }
        }
        for (Component sibling : component.getSiblings()) {
            collectMissing(sibling, missing);
        }
    }

    private static boolean mentions(List<CodexLine> lines, String key) {
        return count(lines, key) > 0;
    }

    private static int count(List<CodexLine> lines, String key) {
        int found = 0;
        for (CodexLine line : lines) {
            if (line.text().getContents() instanceof TranslatableContents translatable && translatable.getKey().equals(key)) {
                found++;
            }
        }
        return found;
    }
}
