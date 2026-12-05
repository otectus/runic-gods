package com.otectus.runic_gods.client.codex;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.client.screen.DivineCodexScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * A maintainer's tool, off unless the JVM is started with
 * {@code -Drunic_gods.codex_snapshots=true}: it opens a saved world (named by
 * {@code runic_gods.codex_snapshots.world}, default {@code codex_snapshot}),
 * walks the Divine Codex through its views at several window sizes and GUI
 * scales, saves a screenshot of each to {@code screenshots/codex_*.png} and
 * quits. It reads nothing from players and changes nothing in the world.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, value = Dist.CLIENT)
public final class CodexSnapshots {

    private static final boolean ENABLED = Boolean.getBoolean("runic_gods.codex_snapshots");
    private static final String WORLD = System.getProperty("runic_gods.codex_snapshots.world", "codex_snapshot");

    private record Step(Consumer<Minecraft> action, int settleTicks) {
    }

    private static List<Step> steps;
    private static int index = -1;
    private static int wait;
    private static int inWorld;
    private static boolean worldRequested;

    private CodexSnapshots() {
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (!ENABLED || event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            if (!worldRequested && mc.screen instanceof TitleScreen) {
                worldRequested = true;
                mc.createWorldOpenFlows().loadLevel(mc.screen, WORLD);
            }
            return;
        }
        if (++inWorld < 120) {
            return;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        if (steps == null) {
            steps = plan();
        }
        index++;
        if (index >= steps.size()) {
            RunicGodsMod.LOGGER.info("Codex snapshots: done");
            mc.stop();
            return;
        }
        Step step = steps.get(index);
        step.action().accept(mc);
        wait = step.settleTicks();
    }

    private static List<Step> plan() {
        List<Step> plan = new ArrayList<>();
        plan.add(new Step(mc -> window(mc, 1280, 720, 3), 10));
        open(plan, "home", null, "");
        shoot(plan, "01_home_s3");
        turn(plan, 1);
        shoot(plan, "02_home_s3_next");
        open(plan, "chapter", "runic_gods:start", "");
        shoot(plan, "03_chapter_start");
        open(plan, "entry", "runic_gods:welcome", "");
        shoot(plan, "04_welcome");
        turn(plan, 1);
        shoot(plan, "05_welcome_next");
        open(plan, "entry", "runic_gods:locators", "");
        shoot(plan, "06_locators_crafting");
        open(plan, "entry", "runic_gods:divine_weapons", "");
        shoot(plan, "07_weapons_spotlight");
        open(plan, "chapter", "runic_gods:pantheon", "");
        shoot(plan, "08_pantheon");
        open(plan, "patron", "runic_gods:aurex", "");
        plan.add(new Step(mc -> { }, 60));
        shoot(plan, "09_patron_aurex");
        turn(plan, 1);
        shoot(plan, "10_patron_aurex_2");
        turn(plan, 1);
        shoot(plan, "11_patron_aurex_3");
        turn(plan, 1);
        shoot(plan, "12_patron_aurex_4");
        open(plan, "entry", "runic_gods:world_rules", "");
        plan.add(new Step(mc -> { }, 60));
        shoot(plan, "13_world_rules");
        turn(plan, 1);
        shoot(plan, "14_world_rules_2");
        open(plan, "search", null, "curse");
        shoot(plan, "15_search_curse");
        open(plan, "chapter", "runic_gods:troubleshooting", "");
        shoot(plan, "16_troubleshooting");
        open(plan, "entry", "runic_gods:finales", "");
        shoot(plan, "17_finales");
        plan.add(new Step(mc -> window(mc, 1280, 720, 2), 10));
        open(plan, "entry", "runic_gods:offerings", "");
        shoot(plan, "18_offerings_s2");
        plan.add(new Step(mc -> window(mc, 1280, 720, 4), 10));
        open(plan, "home", null, "");
        shoot(plan, "19_home_s4");
        open(plan, "entry", "runic_gods:prayer", "");
        shoot(plan, "20_prayer_s4");
        plan.add(new Step(mc -> window(mc, 800, 600, 3), 10));
        open(plan, "entry", "runic_gods:challenge_rite", "");
        shoot(plan, "21_single_page");
        return plan;
    }

    private static void open(List<Step> plan, String kind, String id, String query) {
        plan.add(new Step(mc -> {
            if (!(mc.screen instanceof DivineCodexScreen)) {
                DivineCodexScreen.open();
            }
            if (mc.screen instanceof DivineCodexScreen codex) {
                codex.openForSnapshot(kind, id == null ? null : new ResourceLocation(id), query);
            }
        }, 20));
    }

    private static void turn(List<Step> plan, int delta) {
        plan.add(new Step(mc -> {
            if (mc.screen instanceof DivineCodexScreen codex) {
                codex.turnForSnapshot(delta);
            }
        }, 10));
    }

    private static void shoot(List<Step> plan, String name) {
        plan.add(new Step(mc -> Screenshot.grab(mc.gameDirectory, "codex_" + name + ".png", mc.getMainRenderTarget(),
                message -> RunicGodsMod.LOGGER.info("Codex snapshot {}: {}", name, message.getString())), 4));
    }

    private static void window(Minecraft mc, int width, int height, int scale) {
        GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), width, height);
        mc.options.guiScale().set(scale);
        mc.resizeDisplay();
    }
}
