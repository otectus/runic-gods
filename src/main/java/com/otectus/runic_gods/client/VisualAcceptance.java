package com.otectus.runic_gods.client;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.vfx.VfxEvent;
import com.otectus.runic_gods.vfx.VfxShape;
import com.otectus.runic_gods.vfx.EncounterVfx;
import com.otectus.runic_gods.client.vfx.DivineVfxEngine;
import com.otectus.runic_gods.arena.ChallengeRite;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.client.screen.DivineCodexScreen;
import com.otectus.runic_gods.client.screen.DivineStatusScreen;
import com.otectus.runic_gods.client.screen.PresentationSettingsScreen;
import com.otectus.runic_gods.config.CodexLayoutMode;
import com.otectus.runic_gods.config.HudAnchor;
import com.otectus.runic_gods.config.ParticleTier;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.content.MonumentBlock;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.item.ChallengeTokenItem;
import com.otectus.runic_gods.monument.PendingConfirmation;
import com.otectus.runic_gods.monument.ritual.RitualAuras;
import com.otectus.runic_gods.network.BossVisualEffectPacket;
import com.otectus.runic_gods.particle.DivineGlyphOptions;
import com.otectus.runic_gods.particle.DivineGlyphs;
import com.otectus.runic_gods.prayer.PrayerManager;
import com.otectus.runic_gods.status.HudState;
import com.otectus.runic_gods.util.DomainColors;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.narration.ScreenNarrationCollector;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * A maintainer's tool for the visual acceptance pass, off unless the JVM is
 * started with {@code -Drunic_gods.visual_acceptance=<parts>} (comma-separated:
 * {@code hud,status,codex,items,world,effects,combat,perf}, or {@code all};
 * {@code showcase} is a separate staged gallery). It creates
 * a fresh creative flat world ({@code runic_gods.visual_acceptance.world},
 * default {@code rg_visual}), sets up real server state through the integrated
 * server, and walks the scenes the visual review asked to see: it saves
 * {@code screenshots/va_*.png}, logs what the narrator would read, records
 * frame times and, for the perf part, a flight recording per scene under
 * {@code visual_acceptance/}. It quits when done. Nothing here runs in normal
 * play.
 */
@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = RunicGodsMod.MODID, value = Dist.CLIENT)
public final class VisualAcceptance {

    private static final String PARTS = System.getProperty("runic_gods.visual_acceptance", "");
    private static final boolean ENABLED = !PARTS.isEmpty();
    private static final String WORLD = System.getProperty("runic_gods.visual_acceptance.world", "rg_visual");
    private static final ResourceLocation AUREX = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "aurex");

    private record Step(String label, Consumer<Minecraft> action, int settleTicks) {
    }

    private static List<Step> steps;
    private static int index = -1;
    private static int wait;
    /** Frames rendered since the last step ran: ticks can run in a burst after a slow frame, so waits count both. */
    private static int framesSinceStep;
    private static final int MIN_FRAMES = 3;
    private static int inWorld;
    private static boolean worldRequested;
    /** Frame-time sampling for the scene being measured. */
    private static String timing;
    private static final long[] FRAMES = new long[40_000];
    /** Per frame: the render thread's time from the start to the end of the frame's work (before the buffer swap), and what it allocated. */
    private static final long[] WORK = new long[40_000];
    private static final long[] ALLOCATED = new long[40_000];
    private static int frameCount, workCount;
    private static long lastFrame, frameStart, frameStartBytes;
    private static final com.sun.management.ThreadMXBean THREADS =
            (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
    private static jdk.jfr.Recording recording;
    /** While set, the synthetic HUD state is re-applied every tick, so a real sync cannot replace it mid-capture. */
    private static boolean keepHudLines;
    /** E09: the event whose aftermath is being watched, and the client ticks since it. */
    private static String watchLabel;
    private static int watchTicks;
    /** P10: client ticks sampled of the kneel so far, or -1 when not sampling; one row of limb angles per tick. */
    private static int sampleTicks = -1;
    private static int sampleLimit;
    private static String sampleLabel = "";
    /** O02: the content unit on screen before a resize. */
    private static int readingUnit;
    /** P04: the hand whose resolved model is followed each tick, and the transitions seen so far. */
    private static InteractionHand heldHand;
    private static String heldLast;
    private static final StringBuilder HELD_TRANSITIONS = new StringBuilder();
    private static int deadTicks;
    private static final List<float[]> SAMPLES = new ArrayList<>();
    private static final String[] SAMPLED_PARTS = {"body", "rightLeg", "leftLeg", "rightArm", "leftArm", "head"};


    private VisualAcceptance() {
    }

    private static boolean part(String name) {
        return PARTS.equals("all") || Arrays.asList(PARTS.split(",")).contains(name);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (!ENABLED) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            if (!worldRequested && mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) {
                mc.options.onboardAccessibility = false;
                mc.options.save();
                mc.setScreen(new TitleScreen());
                return;
            }
            if (!worldRequested && mc.screen instanceof TitleScreen) {
                worldRequested = true;
                log("creating world " + WORLD);
                mc.createWorldOpenFlows().createFreshLevel(WORLD,
                        new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.NORMAL, true, new GameRules(),
                                WorldDataConfiguration.DEFAULT),
                        new WorldOptions(20261024L, false, false),
                        registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                                .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                        mc.screen);
            }
            return;
        }
        // The window may lose focus (it is moved off the active workspace): never let the game pause.
        mc.options.pauseOnLostFocus = false;
        if (mc.screen instanceof net.minecraft.client.gui.screens.PauseScreen) mc.setScreen(null);
        if (keepHudLines) showAllHudLines();
        if (watchLabel != null) watchPose(mc);
        if (sampleTicks >= 0) samplePose(mc);
        if (heldHand != null) {
            String sprite = heldSprite(mc, heldHand);
            if (!sprite.equals(heldLast)) {
                HELD_TRANSITIONS.append(mc.player.isUsingItem() ? mc.player.getTicksUsingItem() + "t" : "idle")
                        .append(' ').append(sprite.replace("item/", "")).append("; ");
                heldLast = sprite;
            }
        }
        // Only the E09 death case dies on purpose, and it respawns within 40 ticks: anything longer is a fault
        // that would leave every later capture behind a death screen.
        if (mc.player.isDeadOrDying()) {
            if (++deadTicks == 80) {
                RunicGodsMod.LOGGER.error("VA: the player died unexpectedly; respawning so later captures stay valid");
                mc.player.respawn();
                mc.setScreen(null);
                protect(mc);
            }
        } else {
            deadTicks = 0;
        }
        if (++inWorld < 100) return;
        if (wait > 0) {
            wait--;
            return;
        }
        if (framesSinceStep < MIN_FRAMES) return;
        if (steps == null) steps = plan();
        index++;
        if (index >= steps.size()) {
            log("done");
            mc.stop();
            return;
        }
        Step step = steps.get(index);
        log("step " + (index + 1) + "/" + steps.size() + ": " + step.label());
        try {
            step.action().accept(mc);
        } catch (RuntimeException e) {
            RunicGodsMod.LOGGER.error("VA: step '{}' failed", step.label(), e);
        }
        wait = step.settleTicks();
        framesSinceStep = 0;
    }

    @SubscribeEvent
    public static void onRenderPre(RenderFrameEvent.Pre event) {
        if (!ENABLED) return;
        if (PARTS.equals("showcase")) {
            Minecraft.getInstance().getToasts().clear();
            Minecraft.getInstance().gui.getChat().clearMessages(false);
            Minecraft.getInstance().gui.setOverlayMessage(net.minecraft.network.chat.Component.empty(), false);
        }
        if (timing != null) {
            frameStartBytes = THREADS.getThreadAllocatedBytes(Thread.currentThread().getId());
            frameStart = System.nanoTime();
        }
    }

    @SubscribeEvent
    public static void onRenderPost(RenderFrameEvent.Post event) {
        if (!ENABLED) return;
        framesSinceStep++;
        if (timing == null) return;
        long now = System.nanoTime();
        // The window sits on a workspace no monitor shows, so the compositor paces its buffer swaps: the
        // interval between frames measures that pacing, while the frame's own work (start to end of the
        // render tick, before the swap) and its allocation measure the game.
        if (frameStart != 0 && workCount < WORK.length) {
            ALLOCATED[workCount] = THREADS.getThreadAllocatedBytes(Thread.currentThread().getId()) - frameStartBytes;
            WORK[workCount++] = now - frameStart;
        }
        if (lastFrame != 0 && frameCount < FRAMES.length) FRAMES[frameCount++] = now - lastFrame;
        lastFrame = now;
    }

    // --- The plan ---------------------------------------------------------------------------------

    private static List<Step> plan() {
        List<Step> plan = new ArrayList<>();
        if (PARTS.equals("showcase")) {
            ShowcaseCapture.plan().forEach(scene -> plan.add(new Step(scene.label(), scene.action(), scene.ticks())));
            return plan;
        }
        setup(plan);
        if (part("hud")) hud(plan);
        if (part("status")) status(plan);
        if (part("codex")) codex(plan);
        if (part("items")) items(plan);
        if (part("world")) world(plan);
        if (part("effects")) effects(plan);
        if (part("combat")) combat(plan);
        if (part("budget")) budget(plan);
        if (part("avatars")) avatars(plan);
        if (part("perf")) perf(plan);
        if (part("motion")) motion(plan);
        return plan;
    }

    private static void setup(List<Step> plan) {
        plan.add(new Step("window 1280x720 at GUI 2, Fancy, clear day; vsync off", mc -> {
            window(mc, 1280, 720, 2);
            // On a workspace no monitor shows, a vsynced swap waits on the compositor's 1 Hz fallback.
            mc.options.enableVsync().set(false);
            log("GL: " + com.mojang.blaze3d.platform.GlUtil.getVendor() + " / " + com.mojang.blaze3d.platform.GlUtil.getRenderer()
                    + " / " + com.mojang.blaze3d.platform.GlUtil.getOpenGLVersion() + "; framebuffer "
                    + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight() + "; max fps " + mc.options.framerateLimit().get());
            mc.options.particles().set(ParticleStatus.ALL);
            cmd(mc, "gamerule doDaylightCycle false");
            cmd(mc, "gamerule doWeatherCycle false");
            cmd(mc, "gamerule doMobSpawning false");
            cmd(mc, "gamerule sendCommandFeedback false");
            cmd(mc, "kill @e[type=!player]");
            protect(mc);
            mc.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            mc.player.getInventory().selected = 8;
            mc.gui.getChat().clearMessages(false);
            cmd(mc, "time set 6000");
            cmd(mc, "weather clear");
            cmd(mc, "tp @s 0.5 -60 0.5 180 0");
        }, 40));
        plan.add(new Step("bind to Aurex at Devout", mc -> server(mc, (server, player) -> {
            log("bind: " + WorshipService.submit(WorshipRequest.bind(player, WorshipCause.ADMIN_COMMAND, AUREX.toString())));
            log("favor: " + WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, 42f)));
        }), 40));
        plan.add(new Step("check the patron on both sides", mc -> {
            server(mc, (server, player) -> log("server patron: " + com.otectus.runic_gods.capability.PlayerDivinityCapability
                    .get(player).map(d -> d.getChosenGodId() + " favor " + d.getFavor()).orElse("no capability")));
            log("client patron: " + com.otectus.runic_gods.capability.PlayerDivinityCapability.get(mc.player)
                    .map(d -> d.getChosenGodId() + " favor " + d.getFavor()).orElse("no capability"));
        }, 5));
        plan.add(new Step("long-named datapack god (128 characters)", mc -> server(mc, (server, player) -> {
            try {
                // The documented example datapack, whole, with Halvane renamed to 128 characters.
                Path pack = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.DATAPACK_DIR).resolve("rg_long");
                Path example = Path.of(System.getProperty("user.dir")).getParent().resolve("docs/examples/halvane-datapack");
                try (var files = Files.walk(example)) {
                    for (Path file : files.filter(Files::isRegularFile).toList()) {
                        Path target = pack.resolve(example.relativize(file).toString());
                        Files.createDirectories(target.getParent());
                        Files.copy(file, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                }
                Path god = pack.resolve("data/runic_example/runic_gods/gods/halvane.json");
                String name = "Halvane, Keeper of the Long Hearth, Warden of Every Lantern Left Burning in the Windows of the Snowbound North";
                name = (name + " and Beyond the Sea").substring(0, 128);
                Files.writeString(god, Files.readString(god).replace("\"Halvane\"", "\"" + name + "\""));
            } catch (Exception e) {
                RunicGodsMod.LOGGER.error("VA: could not write the long-name datapack", e);
            }
        }), 10));
        plan.add(new Step("reload with the long-name pack", mc -> cmd(mc, "reload"), 80));
        plan.add(new Step("enable the long-name pack", mc -> cmd(mc, "datapack enable \"file/rg_long\""), 100));
    }

    /** E01, E04, E05: the divine panel, its backing, its bounds and its switches; P08 key labels. */
    private static void hud(List<Step> plan) {
        plan.add(new Step("HUD: every panel line (synthetic HUD state, held)", mc -> keepHudLines = true, 10));
        for (String[] backdrop : new String[][]{{"snow", "snow_block", "6000"}, {"dark", "deepslate_tiles", "6000"},
                {"foliage", "oak_leaves", "6000"}, {"night", "stone", "18000"}}) {
            plan.add(new Step("HUD backdrop " + backdrop[0], mc -> {
                wall(mc, backdrop[1]);
                cmd(mc, "time set " + backdrop[2]);
            }, 30));
            shoot(plan, "hud_" + backdrop[0] + "_s2");
        }
        plan.add(new Step("HUD on snow", mc -> {
            wall(mc, "snow_block");
            cmd(mc, "time set 6000");
        }, 30));
        for (int scale : new int[]{1, 3, 4}) {
            plan.add(new Step("GUI scale " + scale, mc -> window(mc, 1280, 720, scale), 15));
            shoot(plan, "hud_snow_s" + scale);
        }
        plan.add(new Step("smallest normal GUI: 640x480 window at scale 2 (320x240)", mc -> window(mc, 640, 480, 2), 15));
        for (HudAnchor anchor : HudAnchor.values()) {
            plan.add(new Step("anchor " + anchor, mc -> set(RunicGodsConfig.CLIENT.hudAnchor, anchor), 5));
            shoot(plan, "hud_320x240_" + anchor.name().toLowerCase(Locale.ROOT));
        }
        plan.add(new Step("extreme offsets and scale 2", mc -> {
            set(RunicGodsConfig.CLIENT.hudOffsetX, 2000);
            set(RunicGodsConfig.CLIENT.hudOffsetY, 2000);
            set(RunicGodsConfig.CLIENT.hudScale, 2.0);
        }, 5));
        shoot(plan, "hud_320x240_offsets2000_scale2");
        plan.add(new Step("scale 0.5", mc -> set(RunicGodsConfig.CLIENT.hudScale, 0.5), 5));
        shoot(plan, "hud_320x240_offsets2000_scale05");
        plan.add(new Step("defaults again; bind to the 128-character god", mc -> {
            reset(RunicGodsConfig.CLIENT.hudAnchor);
            reset(RunicGodsConfig.CLIENT.hudOffsetX);
            reset(RunicGodsConfig.CLIENT.hudOffsetY);
            reset(RunicGodsConfig.CLIENT.hudScale);
            server(mc, (server, player) -> {
                WorshipService.submit(WorshipRequest.unbind(player, WorshipCause.ADMIN_COMMAND));
                WorshipService.submit(WorshipRequest.bind(player, WorshipCause.ADMIN_COMMAND, "runic_example:halvane"));
                WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, 42f));
            });
        }, 40));
        plan.add(new Step("panel lines again", mc -> showAllHudLines(), 5));
        shoot(plan, "hud_320x240_longname");
        plan.add(new Step("long name at 1280x720 scale 4", mc -> window(mc, 1280, 720, 4), 15));
        shoot(plan, "hud_longname_s4");
        plan.add(new Step("back to Aurex, scale 2", mc -> {
            window(mc, 1280, 720, 2);
            server(mc, (server, player) -> {
                WorshipService.submit(WorshipRequest.unbind(player, WorshipCause.ADMIN_COMMAND));
                WorshipService.submit(WorshipRequest.bind(player, WorshipCause.ADMIN_COMMAND, AUREX.toString()));
                WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, 42f));
            });
        }, 40));
        plan.add(new Step("E05: favor off, prayer on", mc -> {
            showAllHudLines();
            set(RunicGodsConfig.CLIENT.hudFavor, false);
        }, 5));
        shoot(plan, "hud_favor_off_prayer_on");
        plan.add(new Step("E05: master HUD off", mc -> {
            reset(RunicGodsConfig.CLIENT.hudFavor);
            set(RunicGodsConfig.CLIENT.enableHud, false);
            BossFightScreenEffects.handleEffect(BossVisualEffectPacket.EffectType.ENRAGE_FLASH,
                    mc.player.getX(), mc.player.getY(), mc.player.getZ(), "creation");
        }, 6));
        shoot(plan, "hud_master_off_with_tint");
        plan.add(new Step("E05: HUD on, edge tint showing", mc -> {
            reset(RunicGodsConfig.CLIENT.enableHud);
            BossFightScreenEffects.reset();
            BossFightScreenEffects.handleEffect(BossVisualEffectPacket.EffectType.ENRAGE_FLASH,
                    mc.player.getX(), mc.player.getY(), mc.player.getZ(), "creation");
        }, 8));
        shoot(plan, "hud_tint_on");
        plan.add(new Step("E05: F1 hides HUD and tint", mc -> {
            BossFightScreenEffects.reset();
            BossFightScreenEffects.handleEffect(BossVisualEffectPacket.EffectType.ENRAGE_FLASH,
                    mc.player.getX(), mc.player.getY(), mc.player.getZ(), "creation");
            mc.options.hideGui = true;
        }, 8));
        shoot(plan, "hud_f1_hidden");
        plan.add(new Step("F1 off; monument ahead for hints and prayer", mc -> {
            mc.options.hideGui = false;
            BossFightScreenEffects.reset();
            server(mc, (server, player) -> monument(player, new BlockPos(0, -60, -3), Direction.SOUTH));
            cmd(mc, "tp @s 0.5 -60 0.5 180 25");
            mc.player.getInventory().selected = 8;
        }, 30));
        shoot(plan, "hint_empty_hand");
        plan.add(new Step("P08: sneak rebound to Left Alt", mc -> {
            mc.options.keyShift.setKey(com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard.left.alt"));
            net.minecraft.client.KeyMapping.resetMapping();
        }, 5));
        shoot(plan, "hint_rebound_sneak");
        plan.add(new Step("hint offset up 40, backing 0.5", mc -> {
            mc.options.keyShift.setKey(mc.options.keyShift.getDefaultKey());
            net.minecraft.client.KeyMapping.resetMapping();
            set(RunicGodsConfig.CLIENT.hintOffsetY, -40);
            set(RunicGodsConfig.CLIENT.hudBackgroundOpacity, 0.5);
        }, 5));
        shoot(plan, "hint_offset_backing05");
        plan.add(new Step("pray at the monument (real prayer)", mc -> {
            reset(RunicGodsConfig.CLIENT.hintOffsetY);
            reset(RunicGodsConfig.CLIENT.hudBackgroundOpacity);
            pray(mc);
        }, 60));
        shoot(plan, "prayer_bar_s2");
        plan.add(new Step("prayer bar at 320x240", mc -> window(mc, 640, 480, 2), 15));
        shoot(plan, "prayer_bar_320x240");
        // E09 and P10: every case starts a fresh prayer (its cooldown cleared), so a kneel is really
        // playing, and the layer itself is read each client tick - not inferred from a screenshot.
        plan.add(new Step("E09: third person, standing", mc -> {
            window(mc, 1280, 720, 2);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            cmd(mc, "runic_gods prayer cancel");
        }, 20));
        plan.add(new Step("E09: kneel; P10: sample the pose every tick across two loop wraps", mc -> {
            pray(mc);
            startSampling("prayer_kneel in a real prayer", 72);
        }, 14));
        shoot(plan, "prayer_pose_third_person");
        plan.add(new Step("P10: across the first loop wrap", mc -> { }, 16));
        shoot(plan, "prayer_pose_third_person_t1");
        plan.add(new Step("P10: across the second", mc -> { }, 16));
        shoot(plan, "prayer_pose_third_person_t2");
        plan.add(new Step("P10: let the sampler finish", mc -> { }, 30));
        plan.add(new Step("E09: switch body animations off mid-prayer", mc -> {
            logPosed("before disable");
            set(RunicGodsConfig.CLIENT.playerAnimations, false);
            watch("disable mid-prayer");
        }, 12));
        shoot(plan, "prayer_pose_after_disable");
        plan.add(new Step("HUD: stop holding the synthetic state; animations on; end that prayer", mc -> {
            keepHudLines = false;
            reset(RunicGodsConfig.CLIENT.playerAnimations);
            cmd(mc, "runic_gods prayer cancel");
        }, 20));
        lifecycle(plan, "cancel", mc -> cmd(mc, "runic_gods prayer cancel"), 12);
        plan.add(new Step("E09: kneel, then a resource reload", mc -> pray(mc), 20));
        plan.add(new Step("reload resources mid-prayer", mc -> {
            logPosed("before reload");
            mc.reloadResourcePacks();
        }, 100));
        plan.add(new Step("after the reload", mc -> logPosed("after reload (the prayer still runs)"), 2));
        shoot(plan, "prayer_pose_after_reload");
        plan.add(new Step("E09: cancel after the reload", mc -> {
            cmd(mc, "runic_gods prayer cancel");
            watch("cancel after reload");
        }, 12));
        shoot(plan, "prayer_pose_after_reload_cancel");
        lifecycle(plan, "death", mc -> {
            cmd(mc, "gamemode survival");
            cmd(mc, "kill @s");
        }, 20);
        plan.add(new Step("respawn", mc -> {
            if (mc.player != null && !mc.player.isAlive()) mc.player.respawn();
            mc.setScreen(null);
        }, 40));
        plan.add(new Step("creative, at the monument again", mc -> {
            cmd(mc, "gamemode creative");
            protect(mc);
            cmd(mc, "tp @s 0.5 -60 0.5 180 25");
        }, 20));
        lifecycle(plan, "dimension change", mc -> cmd(mc, "execute in minecraft:the_nether run tp @s 0.5 120 0.5"), 80);
        plan.add(new Step("back to the overworld; first person", mc -> {
            cmd(mc, "execute in minecraft:overworld run tp @s 0.5 -60 0.5 180 25");
            cmd(mc, "runic_gods prayer cancel");
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }, 60));
        plan.add(new Step("after two dimension changes: the patron's display data", mc -> {
            ResourceLocation god = AUREX;
            log("after dimension changes: display name "
                    + (com.otectus.runic_gods.data.DisplaySnapshot.client().god(god) == null ? "MISSING"
                    : com.otectus.runic_gods.data.DisplaySnapshot.client().god(god).displayName())
                    + ", render data " + (ClientGodDataCache.get(god) == null ? "MISSING" : "present"));
        }, 2));
        shoot(plan, "hud_after_dimension_change");
    }

    /** E02, P08: the status screen's reading pane, selected tab, scrollbar and narration. */
    private static void status(List<Step> plan) {
        plan.add(new Step("open the status screen", mc -> cmd(mc, "runic_gods status"), 30));
        shoot(plan, "status_summary_s2");
        plan.add(new Step("Tab through to the reading pane", mc -> {
            for (int i = 0; i < 9; i++) key(mc, GLFW.GLFW_KEY_TAB);
            narrate(mc, "status after 9 tabs");
        }, 5));
        plan.add(new Step("read three lines down", mc -> {
            for (int i = 0; i < 3; i++) {
                key(mc, GLFW.GLFW_KEY_DOWN);
                narrate(mc, "status line " + (i + 2));
            }
        }, 5));
        shoot(plan, "status_reading_pane");
        plan.add(new Step("number key 4: Devotion", mc -> {
            key(mc, GLFW.GLFW_KEY_4);
            narrate(mc, "status after key 4");
        }, 5));
        shoot(plan, "status_devotion");
        plan.add(new Step("End, then narrate", mc -> {
            key(mc, GLFW.GLFW_KEY_END);
            narrate(mc, "status at end");
        }, 5));
        shoot(plan, "status_devotion_end");
        plan.add(new Step("Shift-Tab out of the pane to the tab row", mc -> {
            keyMod(mc, GLFW.GLFW_KEY_TAB, GLFW.GLFW_MOD_SHIFT);
            narrate(mc, "status after shift-tab");
        }, 5));
        plan.add(new Step("status at 320x240", mc -> window(mc, 640, 480, 2), 15));
        shoot(plan, "status_320x240");
        plan.add(new Step("status at scale 4", mc -> window(mc, 1280, 720, 4), 15));
        shoot(plan, "status_s4");
        plan.add(new Step("open the display settings from the status screen", mc -> {
            window(mc, 1280, 720, 2);
            mc.setScreen(new PresentationSettingsScreen(mc.screen));
        }, 10));
        shoot(plan, "settings_hud_page");
        plan.add(new Step("settings narration after Tab", mc -> {
            for (int i = 0; i < 4; i++) key(mc, GLFW.GLFW_KEY_TAB);
            narrate(mc, "settings after 4 tabs");
        }, 5));
        plan.add(new Step("O01: toggle 'Show HUD' through the screen", mc -> {
            clickButton(mc, "Show HUD");
            log("O01 enableHud after click=" + RunicGodsConfig.CLIENT.enableHud.get() + " file says: " + clientFileLine("enableHud"));
        }, 5));
        plan.add(new Step("O01: reset the page", mc -> {
            clickButton(mc, "Reset page");
            log("O01 enableHud after reset=" + RunicGodsConfig.CLIENT.enableHud.get() + " file says: " + clientFileLine("enableHud"));
        }, 5));
        plan.add(new Step("settings: preview placement", mc -> {
            showAllHudLines();
            if (mc.screen instanceof PresentationSettingsScreen) {
                mc.setScreen(new PresentationSettingsScreen(null));
            }
        }, 5));
        plan.add(new Step("press preview", mc -> clickButton(mc, "Preview placement"), 10));
        shoot(plan, "settings_preview");
        plan.add(new Step("back; effects page", mc -> {
            key(mc, GLFW.GLFW_KEY_ESCAPE);
            clickButton(mc, "Effects");
        }, 10));
        shoot(plan, "settings_effects_page");
        plan.add(new Step("close settings", mc -> mc.setScreen(null), 10));
    }

    /** E03, P06, P07, O02: the codex's illustrations, captions, history, search and reading layouts. */
    private static void codex(List<Step> plan) {
        plan.add(new Step("codex: locators (recipes)", mc -> {
            DivineCodexScreen.open();
            codex(mc).openForSnapshot("entry", ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "locators"), "");
        }, 20));
        shoot(plan, "codex_locators_s2");
        plan.add(new Step("Tab to the illustration and read it", mc -> {
            for (int i = 0; i < 5 && !(mc.screen.getFocused() instanceof net.minecraft.client.gui.components.AbstractWidget w
                    && w.getMessage().getString().equals("Illustration")); i++) {
                key(mc, GLFW.GLFW_KEY_TAB);
            }
            narrate(mc, "codex illustration focused");
            log("illustrations: " + codex(mc).illustrationNarrationForTests());
        }, 5));
        plan.add(new Step("Right: next recipe; Down: next alternative", mc -> {
            key(mc, GLFW.GLFW_KEY_RIGHT);
            key(mc, GLFW.GLFW_KEY_DOWN);
            log("after right+down: " + codex(mc).illustrationNarrationForTests());
        }, 5));
        shoot(plan, "codex_locators_focused");
        plan.add(new Step("hold focus for 35 seconds", mc -> log("before hold: " + codex(mc).illustrationNarrationForTests()), 700));
        plan.add(new Step("after 35 seconds", mc -> log("after hold: " + codex(mc).illustrationNarrationForTests()), 5));
        shoot(plan, "codex_locators_after_hold");
        plan.add(new Step("codex: divine weapons (spotlight)", mc ->
                codex(mc).openForSnapshot("entry", ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "divine_weapons"), ""), 20));
        shoot(plan, "codex_weapons_spotlight");
        plan.add(new Step("codex: challenge rite (8 token recipes)", mc ->
                codex(mc).openForSnapshot("entry", ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "challenge_rite"), ""), 20));
        shoot(plan, "codex_challenge_rite");
        plan.add(new Step("P07: GUI 4; an entry's last spread", mc -> {
            window(mc, 1280, 720, 4);
            DivineCodexScreen codex = codex(mc);
            codex.openForSnapshot("entry", ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "challenge_rite"), "");
            codex.turnForSnapshot(20);
        }, 20));
        shoot(plan, "codex_last_spread_before_link");
        plan.add(new Step("P07: follow a See-also link, then Back", mc -> {
            DivineCodexScreen codex = codex(mc);
            int before = codex.spreadForSnapshot();
            boolean followed = codex.followFirstLinkForSnapshot();
            String opened = firstLine(codex);
            codex.backForSnapshot();
            log("P07 back: spread before=" + before + " of " + codex.spreadsForSnapshot() + "; followed=" + followed
                    + " to '" + opened + "'; after Back spread=" + codex.spreadForSnapshot());
        }, 20));
        shoot(plan, "codex_back_spread");
        plan.add(new Step("P07: open the world rules (caches a server page)", mc -> window(mc, 1280, 720, 2), 10));
        plan.add(new Step("P07: world rules entry", mc ->
                codex(mc).openForSnapshot("entry", ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "world_rules"), ""), 60));
        plan.add(new Step("P07: search 'curse'", mc -> codex(mc).openForSnapshot("search", null, "curse"), 20));
        shoot(plan, "codex_search_curse");
        plan.add(new Step("P07: search a server-page-only word", mc -> codex(mc).openForSnapshot("search", null, "settlement"), 20));
        shoot(plan, "codex_search_server_page");
        plan.add(new Step("P06: home at scale 1", mc -> {
            window(mc, 1280, 720, 1);
            codex(mc).openForSnapshot("home", null, "");
        }, 20));
        shoot(plan, "codex_home_s1");
        plan.add(new Step("O02: one page, large text, spacing 2 at scale 2", mc -> {
            window(mc, 1280, 720, 2);
            set(RunicGodsConfig.CLIENT.codexLayout, CodexLayoutMode.SINGLE);
            set(RunicGodsConfig.CLIENT.codexLargeText, true);
            set(RunicGodsConfig.CLIENT.codexLineSpacing, 2);
        }, 20));
        plan.add(new Step("O02: welcome entry", mc ->
                codex(mc).openForSnapshot("entry", ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "welcome"), ""), 20));
        shoot(plan, "codex_single_large_welcome");
        plan.add(new Step("O02: locators in one page", mc ->
                codex(mc).openForSnapshot("entry", ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "locators"), ""), 20));
        shoot(plan, "codex_single_large_locators");
        plan.add(new Step("O02: turn to page 3, then resize", mc -> {
            DivineCodexScreen codex = codex(mc);
            codex.openForSnapshot("entry", ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "welcome"), "");
            codex.turnForSnapshot(2);
            readingUnit = codex.unitForSnapshot();
            log("O02 before resize: spread=" + codex.spreadForSnapshot() + " of " + codex.spreadsForSnapshot()
                    + " unit=" + readingUnit + " text=" + firstLine(codex));
            window(mc, 1920, 1080, 3);
        }, 20));
        plan.add(new Step("O02: after resize", mc -> {
            DivineCodexScreen codex = codex(mc);
            log("O02 after resize: spread=" + codex.spreadForSnapshot() + " of " + codex.spreadsForSnapshot()
                    + " unit=" + codex.unitForSnapshot() + " shows the unit read before=" + codex.showsUnitForSnapshot(readingUnit)
                    + " text=" + firstLine(codex));
        }, 5));
        shoot(plan, "codex_single_large_resized_s3");
        plan.add(new Step("O02: spread, normal text, scale 3", mc -> {
            reset(RunicGodsConfig.CLIENT.codexLayout);
            reset(RunicGodsConfig.CLIENT.codexLargeText);
            reset(RunicGodsConfig.CLIENT.codexLineSpacing);
        }, 20));
        shoot(plan, "codex_spread_s3_after_reset");
        plan.add(new Step("close the codex", mc -> {
            mc.setScreen(null);
            window(mc, 1280, 720, 2);
        }, 10));
    }

    /** P01-P04: bound marks, the finished icons, the Death Mark, the weapons and Lifewood use states. */
    private static void items(List<Step> plan) {
        plan.add(new Step("survival, fill the inventory", mc -> {
            cmd(mc, "gamemode survival");
            protect(mc);
            cmd(mc, "clear");
            server(mc, (server, player) -> {
                var inventory = player.getInventory();
                String[] gods = {"aurex", "chronyx", "khelr", "meridian", "mortyss", "nyxara", "umbriel", "viren"};
                int slot = 9;
                for (String god : gods) {
                    inventory.setItem(slot++, com.otectus.runic_gods.content.RuneItem.createForGod(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, god)));
                }
                inventory.setItem(slot++, com.otectus.runic_gods.content.RuneItem.createForGod(ResourceLocation.fromNamespaceAndPath("runic_example", "halvane")));
                for (String god : gods) {
                    inventory.setItem(slot++, com.otectus.runic_gods.item.DeitySigilItem.createForGod(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, god)));
                }
                inventory.setItem(slot++, com.otectus.runic_gods.item.DeitySigilItem.createForGod(ResourceLocation.fromNamespaceAndPath("runic_example", "halvane")));
                for (String god : gods) {
                    inventory.setItem(slot++, ChallengeTokenItem.createForGod(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, god)));
                }
                inventory.setItem(slot, ChallengeTokenItem.createForGod(ResourceLocation.fromNamespaceAndPath("runic_example", "halvane")));
                int hot = 0;
                for (var item : List.of(com.otectus.runic_gods.registry.ModItems.RUNE, com.otectus.runic_gods.registry.ModItems.DEITY_SIGIL,
                        com.otectus.runic_gods.registry.ModItems.CHALLENGE_TOKEN)) {
                    inventory.setItem(hot++, new net.minecraft.world.item.ItemStack(item.get()));
                }
                for (var locator : com.otectus.runic_gods.registry.ModItems.getAllLocators()) {
                    if (hot < 9) inventory.setItem(hot++, new net.minecraft.world.item.ItemStack(locator.get()));
                }
                player.addEffect(new MobEffectInstance(com.otectus.runic_gods.registry.ModEffects.DEATH_MARK, 2400, 2));
                player.addEffect(new MobEffectInstance(MobEffects.WITHER, 2400, 0));
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 2400, 0));
            });
        }, 30));
        plan.add(new Step("open the inventory", mc -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)), 10));
        for (int scale : new int[]{1, 2, 3, 4}) {
            plan.add(new Step("inventory at GUI " + scale, mc -> window(mc, 1280, 720, scale), 15));
            shoot(plan, "inventory_marks_s" + scale);
        }
        plan.add(new Step("close; Death Mark on the HUD; weapons in the hotbar", mc -> {
            mc.setScreen(null);
            window(mc, 1280, 720, 3);
            server(mc, (server, player) -> {
                var inventory = player.getInventory();
                int slot = 0;
                for (var item : List.of(com.otectus.runic_gods.registry.ModItems.WORLDSHAPER_HAMMER, com.otectus.runic_gods.registry.ModItems.CHRONO_RAPIER,
                        com.otectus.runic_gods.registry.ModItems.WARBLADE_OF_KHELR, com.otectus.runic_gods.registry.ModItems.GAVEL_OF_ORDER,
                        com.otectus.runic_gods.registry.ModItems.SOUL_SCYTHE, com.otectus.runic_gods.registry.ModItems.STAFF_OF_THE_VEIL,
                        com.otectus.runic_gods.registry.ModItems.ENTROPY_BLADE, com.otectus.runic_gods.registry.ModItems.LIFEWOOD_BOW,
                        com.otectus.runic_gods.registry.ModItems.LIFEWOOD_CROSSBOW)) {
                    inventory.setItem(slot++, new net.minecraft.world.item.ItemStack(item.get()));
                }
                inventory.setItem(35, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW, 64));
            });
            wall(mc, "deepslate_tiles");
        }, 30));
        shoot(plan, "hotbar_weapons_dark_s3");
        plan.add(new Step("weapons over snow", mc -> wall(mc, "snow_block"), 20));
        shoot(plan, "hotbar_weapons_snow_s3");
        // P04: every capture is paired with the model the game resolved for each hand at that moment, so the
        // order of the states does not rest on telling 16-pixel icons apart. Facing away from the monument,
        // so a right click draws the bow instead of offering it.
        plan.add(new Step("P04: face the open field; the bow at rest", mc -> {
            cmd(mc, "tp @s 0.5 -60 0.5 0 10");
            mc.player.getInventory().selected = 7;
        }, 10));
        held(plan, "bow at rest");
        plan.add(new Step("P04: draw the Lifewood bow", mc -> {
            followHeld(mc, InteractionHand.MAIN_HAND);
            mc.options.keyUse.setDown(true);
        }, 3));
        held(plan, "bow drawn 3 ticks");
        shoot(plan, "bow_pull0_first_person");
        plan.add(new Step("bow at 10 ticks", mc -> { }, 6));
        held(plan, "bow drawn 10 ticks");
        shoot(plan, "bow_pull1_first_person");
        plan.add(new Step("bow at 14 ticks", mc -> { }, 5));
        held(plan, "bow drawn 15 ticks");
        shoot(plan, "bow_full_first_person");
        plan.add(new Step("bow third person, still drawn", mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT), 5));
        held(plan, "bow drawn, third person");
        shoot(plan, "bow_full_third_person");
        plan.add(new Step("release", mc -> {
            mc.options.keyUse.setDown(false);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }, 10));
        held(plan, "bow after release");
        plan.add(new Step("P04: the bow's transitions", mc -> reportHeld("bow, main hand, drawn and released"), 0));
        shoot(plan, "bow_rest_after_release");
        plan.add(new Step("P04: draw, then cancel by changing slot", mc -> mc.options.keyUse.setDown(true), 12));
        held(plan, "bow drawn 12 ticks before the cancel");
        plan.add(new Step("cancel: another slot, then back", mc -> {
            mc.options.keyUse.setDown(false);
            mc.player.getInventory().selected = 6;
        }, 4));
        plan.add(new Step("back to the bow", mc -> mc.player.getInventory().selected = 7, 4));
        held(plan, "bow after a cancelled draw");
        plan.add(new Step("P04: the bow in the off hand, main hand empty", mc -> server(mc, (server, player) -> {
            player.setItemInHand(InteractionHand.OFF_HAND, player.getInventory().getItem(7).copy());
            player.getInventory().setItem(0, net.minecraft.world.item.ItemStack.EMPTY);
            player.getInventory().setItem(35, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW, 64));
        }), 5));
        plan.add(new Step("select the empty slot; draw with the off hand", mc -> {
            mc.player.getInventory().selected = 0;
            followHeld(mc, InteractionHand.OFF_HAND);
            mc.options.keyUse.setDown(true);
        }, 15));
        held(plan, "off-hand bow drawn 15 ticks");
        shoot(plan, "bow_offhand_full_first_person");
        plan.add(new Step("off-hand bow, third person", mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT), 4));
        shoot(plan, "bow_offhand_full_third_person");
        plan.add(new Step("release the off-hand bow", mc -> {
            mc.options.keyUse.setDown(false);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }, 6));
        plan.add(new Step("P04: the off-hand bow's transitions", mc -> reportHeld("bow, off hand, drawn and released"), 0));
        plan.add(new Step("put the off-hand bow away", mc -> server(mc, (server, player) ->
                player.setItemInHand(InteractionHand.OFF_HAND, net.minecraft.world.item.ItemStack.EMPTY)), 6));
        held(plan, "off-hand bow released and put away");
        plan.add(new Step("P04: the Lifewood crossbow, unloaded", mc -> mc.player.getInventory().selected = 8, 5));
        held(plan, "crossbow unloaded");
        plan.add(new Step("P04: charge the Lifewood crossbow", mc -> {
            followHeld(mc, InteractionHand.MAIN_HAND);
            mc.options.keyUse.setDown(true);
        }, 5));
        held(plan, "crossbow charging 5 ticks");
        shoot(plan, "crossbow_charge_a");
        plan.add(new Step("crossbow charge b", mc -> { }, 8));
        held(plan, "crossbow charging 14 ticks");
        shoot(plan, "crossbow_charge_b");
        plan.add(new Step("crossbow charge c", mc -> { }, 10));
        held(plan, "crossbow charging 25 ticks");
        shoot(plan, "crossbow_charge_c");
        plan.add(new Step("crossbow loaded", mc -> mc.options.keyUse.setDown(false), 10));
        held(plan, "crossbow loaded with an arrow");
        plan.add(new Step("P04: the crossbow's transitions", mc -> reportHeld("crossbow, charged with an arrow"), 0));
        shoot(plan, "crossbow_loaded");
        plan.add(new Step("fire; load a firework instead", mc -> {
            mc.options.keyUse.setDown(true);
            server(mc, (server, player) -> {
                player.getInventory().setItem(35, net.minecraft.world.item.ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.OFF_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FIREWORK_ROCKET, 4));
            });
        }, 3));
        plan.add(new Step("release the shot", mc -> mc.options.keyUse.setDown(false), 5));
        held(plan, "crossbow after the shot");
        plan.add(new Step("charge with the firework", mc -> {
            followHeld(mc, InteractionHand.MAIN_HAND);
            mc.options.keyUse.setDown(true);
        }, 30));
        plan.add(new Step("firework loaded", mc -> mc.options.keyUse.setDown(false), 10));
        held(plan, "crossbow loaded with a firework");
        plan.add(new Step("P04: the firework charge's transitions", mc -> reportHeld("crossbow, charged with a firework"), 0));
        shoot(plan, "crossbow_firework_loaded");
        plan.add(new Step("firework loaded, third person", mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT), 5));
        shoot(plan, "crossbow_firework_third_person");
        plan.add(new Step("creative again, first person, scale 2", mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            cmd(mc, "gamemode creative");
            cmd(mc, "effect clear @s");
            protect(mc);
            cmd(mc, "tp @s 0.5 -60 0.5 180 25");
            window(mc, 1280, 720, 2);
        }, 10));
    }

    /** P05, O03: monument fronts, the ruined idol, the cutout plants, mipmaps and the classic-density pack. */
    private static void world(List<Step> plan) {
        plan.add(new Step("a row of monuments, an idol and plants", mc -> {
            cmd(mc, "fill -12 -61 -12 12 -55 -2 air");
            cmd(mc, "fill -12 -61 -12 12 -61 -2 grass_block");
            server(mc, (server, player) -> {
                ServerLevel level = player.serverLevel();
                String[] deities = {"none", "aurex", "chronyx", "khelr", "meridian", "mortyss", "nyxara", "umbriel", "viren", "other"};
                for (int i = 0; i < deities.length; i++) {
                    BlockPos at = new BlockPos(-9 + 2 * i, -60, -6);
                    ResourceLocation god = deities[i].equals("none") ? null : deities[i].equals("other")
                            ? ResourceLocation.fromNamespaceAndPath("runic_example", "halvane") : ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, deities[i]);
                    level.setBlock(at, MonumentBlock.stateFor(god, Direction.SOUTH), 3);
                }
                level.setBlock(new BlockPos(-3, -60, -9), com.otectus.runic_gods.registry.ModBlocks.RUINED_IDOL.get().defaultBlockState(), 3);
                level.setBlock(new BlockPos(-1, -60, -9), com.otectus.runic_gods.registry.ModBlocks.SOUL_CANDLE.get().defaultBlockState(), 3);
                level.setBlock(new BlockPos(1, -60, -9), com.otectus.runic_gods.registry.ModBlocks.LIFEWOOD_ROOTS.get().defaultBlockState(), 3);
                level.setBlock(new BlockPos(3, -60, -9), com.otectus.runic_gods.registry.ModBlocks.HEALING_BLOOM.get().defaultBlockState(), 3);
                level.setBlock(new BlockPos(5, -60, -9), com.otectus.runic_gods.registry.ModBlocks.CONSTRUCT_ANCHOR.get().defaultBlockState(), 3);
            });
            cmd(mc, "tp @s 0.5 -60 -2 180 10");
        }, 40));
        shoot(plan, "world_monuments_4_blocks_day");
        plan.add(new Step("8 blocks back", mc -> cmd(mc, "tp @s 0.5 -60 2 180 8"), 20));
        shoot(plan, "world_monuments_8_blocks_day");
        plan.add(new Step("night", mc -> cmd(mc, "time set 18000"), 20));
        shoot(plan, "world_monuments_8_blocks_night");
        plan.add(new Step("day, particles minimal, idol and plants close", mc -> {
            cmd(mc, "time set 6000");
            mc.options.particles().set(ParticleStatus.MINIMAL);
            cmd(mc, "tp @s 1.5 -60 -6 180 25");
        }, 20));
        shoot(plan, "world_idol_plants_close");
        plan.add(new Step("mipmaps 0", mc -> {
            mc.options.mipmapLevels().set(0);
            mc.updateMaxMipLevel(0);
            mc.delayTextureReload();
        }, 200));
        plan.add(new Step("plants from 12 blocks, mipmaps 0", mc -> cmd(mc, "tp @s 1.5 -60 3 180 5"), 20));
        shoot(plan, "world_plants_far_mip0");
        plan.add(new Step("mipmaps 4", mc -> {
            mc.options.mipmapLevels().set(4);
            mc.updateMaxMipLevel(4);
            mc.delayTextureReload();
        }, 200));
        shoot(plan, "world_plants_far_mip4");
        plan.add(new Step("O03: enable the classic-density pack", mc -> {
            mc.getResourcePackRepository().reload();
            List<String> selected = new ArrayList<>(mc.getResourcePackRepository().getSelectedIds());
            if (!selected.contains("runic_gods:classic_density")) selected.add("runic_gods:classic_density");
            mc.getResourcePackRepository().setSelected(selected);
            mc.options.updateResourcePacks(mc.getResourcePackRepository());
            log("packs: " + mc.getResourcePackRepository().getSelectedIds());
        }, 300));
        plan.add(new Step("classic: 4 blocks, day", mc -> {
            mc.options.particles().set(ParticleStatus.ALL);
            cmd(mc, "tp @s 0.5 -60 -2 180 10");
        }, 20));
        shoot(plan, "classic_monuments_4_blocks_day");
        plan.add(new Step("classic: 8 blocks", mc -> cmd(mc, "tp @s 0.5 -60 2 180 8"), 20));
        shoot(plan, "classic_monuments_8_blocks_day");
        plan.add(new Step("classic: idol and plants close", mc -> cmd(mc, "tp @s 1.5 -60 -6 180 25"), 20));
        shoot(plan, "classic_idol_plants_close");
        plan.add(new Step("O03: disable the classic pack", mc -> {
            List<String> selected = new ArrayList<>(mc.getResourcePackRepository().getSelectedIds());
            selected.remove("runic_gods:classic_density");
            mc.getResourcePackRepository().setSelected(selected);
            mc.options.updateResourcePacks(mc.getResourcePackRepository());
        }, 300));
        shoot(plan, "world_after_classic_disabled");
    }

    /** E06-E08, P09, P11: the Challenge Rite outline, aura fallback, glyph tells, cloud motes, glow and ward. */
    private static void effects(List<Step> plan) {
        plan.add(new Step("arena site with gaps and a pillar; particles minimal everywhere", mc -> {
            cmd(mc, "tp @s 0.5 -60 30.5 180 30");
            cmd(mc, "fill -12 -61 8 12 -55 28 air");
            cmd(mc, "fill -12 -62 8 12 -62 28 stone");
            cmd(mc, "fill -12 -61 8 12 -61 28 stone");
            cmd(mc, "fill 2 -61 14 3 -61 15 air");
            cmd(mc, "fill -5 -61 20 -5 -61 22 air");
            cmd(mc, "fill 0 -60 17 0 -57 17 oak_log");
            set(RunicGodsConfig.CLIENT.particleTier, ParticleTier.MINIMAL);
            mc.options.particles().set(ParticleStatus.MINIMAL);
            server(mc, (server, player) -> {
                MonumentBlockEntity monument = monument(player, new BlockPos(0, -60, 27), Direction.NORTH);
                WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, 60f));
                player.setItemInHand(InteractionHand.MAIN_HAND, ChallengeTokenItem.createForGod(AUREX));
                ChallengeRite.clearReservations();
                ChallengeRite.gesture(player, monument, PendingConfirmation.MonumentToken.of(player.serverLevel(), monument),
                        player.getMainHandItem());
            });
        }, 40));
        shoot(plan, "rite_outline_minimal");
        plan.add(new Step("from above: hovering over the site's centre, looking straight down", mc -> {
            server(mc, (server, player) -> {
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
            });
            cmd(mc, "tp @s 0.5 -36 17.5 180 90");
        }, 20));
        shoot(plan, "rite_outline_minimal_above");
        plan.add(new Step("particles all, mod full (supplementary dust)", mc -> {
            reset(RunicGodsConfig.CLIENT.particleTier);
            mc.options.particles().set(ParticleStatus.ALL);
            server(mc, (server, player) -> {
                if (player.level().getBlockEntity(new BlockPos(0, -60, 27)) instanceof MonumentBlockEntity monument) {
                    ChallengeRite.clearReservations();
                    ChallengeRite.gesture(player, monument, PendingConfirmation.MonumentToken.of(player.serverLevel(), monument),
                            player.getMainHandItem());
                }
            });
        }, 10));
        shoot(plan, "rite_outline_full_above");
        plan.add(new Step("fill the gaps and remove the pillar: a valid site", mc -> {
            cmd(mc, "fill -12 -61 8 12 -61 26 stone");
            cmd(mc, "fill 0 -60 17 0 -57 17 air");
            server(mc, (server, player) -> {
                if (player.level().getBlockEntity(new BlockPos(0, -60, 27)) instanceof MonumentBlockEntity monument) {
                    ChallengeRite.clearReservations();
                    PendingConfirmation.cancel(player, PendingConfirmation.MonumentToken.of(player.serverLevel(), monument),
                            PendingConfirmation.Action.CHALLENGE);
                    ChallengeRite.gesture(player, monument, PendingConfirmation.MonumentToken.of(player.serverLevel(), monument),
                            player.getMainHandItem());
                }
            });
        }, 15));
        shoot(plan, "rite_outline_valid_above");
        plan.add(new Step("ritual aura, particles full", mc -> {
            // Back from the aura's edge, so the whole ring - or its dashed stand-in - is in view.
            cmd(mc, "tp @s 0.5 -57 49.5 180 22");
            server(mc, (server, player) -> RitualAuras.add(new RitualAuras.Aura(player.getUUID(), "anoint_workshop",
                    player.level().dimension(), new Vec3(0.5, -59.5, 34.5), 6, player.level().getGameTime() + 2400,
                    List.of(), RitualAuras.Rule.NONE, null, net.minecraft.core.particles.ParticleTypes.END_ROD)));
        }, 45));
        shoot(plan, "aura_ring_full");
        plan.add(new Step("ritual aura, mod minimal (dashed fallback)", mc -> set(RunicGodsConfig.CLIENT.particleTier, ParticleTier.MINIMAL), 45));
        shoot(plan, "aura_ring_minimal_dashed");
        plan.add(new Step("glyph tells on snow at mod minimal", mc -> {
            wallAt(mc, "snow_block", 0, 46);
            server(mc, (server, player) -> {
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            });
            // Facing south: the glyph row (z 44.5) stands before the wall (z 46).
            cmd(mc, "tp @s 0.5 -60 40.5 0 0");
            glyphRow(mc, new Vec3(0.5, -58.5, 44.5));
        }, 6));
        shoot(plan, "glyphs_snow_minimal");
        plan.add(new Step("glyph tells on deepslate", mc -> {
            wallAt(mc, "deepslate_tiles", 0, 46);
            glyphRow(mc, new Vec3(0.5, -58.5, 44.5));
        }, 6));
        shoot(plan, "glyphs_dark_minimal");
        plan.add(new Step("cloud motes (Khelr, Mortyss) at full", mc -> {
            reset(RunicGodsConfig.CLIENT.particleTier);
            wallAt(mc, "stone", 0, 46);
            cmd(mc, "summon area_effect_cloud -1.5 -60 44 {Radius:2f,Duration:400,Particle:\"runic_gods:domain_mote "
                    + DomainColors.getVfxShadeRGB("war") + "\"}");
            cmd(mc, "summon area_effect_cloud 2.5 -60 44 {Radius:2f,Duration:400,Particle:\"runic_gods:domain_mote "
                    + DomainColors.getVfxShadeRGB("death") + "\"}");
        }, 30));
        shoot(plan, "cloud_motes_full");
        plan.add(new Step("an avatar at night, glow 100%", mc -> {
            cmd(mc, "kill @e[type=area_effect_cloud]");
            cmd(mc, "time set 18000");
            cmd(mc, "tp @s 0.5 -60 60.5 180 0");
            cmd(mc, "fill -4 -61 52 4 -55 58 air");
            server(mc, (server, player) -> spawnAvatar(player, "nyxara", new Vec3(0.5, -60, 55.5)));
        }, 80));
        shoot(plan, "avatar_glow_100");
        plan.add(new Step("glow 50%", mc -> set(RunicGodsConfig.CLIENT.emissiveIntensity, 0.5), 5));
        shoot(plan, "avatar_glow_50");
        plan.add(new Step("glow 0%", mc -> set(RunicGodsConfig.CLIENT.emissiveIntensity, 0.0), 5));
        shoot(plan, "avatar_glow_0");
        plan.add(new Step("shielding avatar, day, glow default", mc -> {
            reset(RunicGodsConfig.CLIENT.emissiveIntensity);
            cmd(mc, "time set 6000");
            server(mc, (server, player) -> avatars(player).forEach(boss -> boss.setShielding(true)));
        }, 20));
        shoot(plan, "avatar_shield_ward_day");
        plan.add(new Step("shield ward over snow", mc -> wallAt(mc, "snow_block", 0, 52), 20));
        shoot(plan, "avatar_shield_ward_snow");
        plan.add(new Step("shield at minimal (pose only)", mc -> set(RunicGodsConfig.CLIENT.particleTier, ParticleTier.MINIMAL), 10));
        shoot(plan, "avatar_shield_minimal_pose");
        plan.add(new Step("shield at night", mc -> {
            reset(RunicGodsConfig.CLIENT.particleTier);
            cmd(mc, "time set 18000");
            wallAt(mc, "deepslate_tiles", 0, 52);
        }, 20));
        shoot(plan, "avatar_shield_ward_night");
        plan.add(new Step("remove the avatar; day", mc -> {
            server(mc, (server, player) -> avatars(player).forEach(net.minecraft.world.entity.Entity::discard));
            cmd(mc, "time set 6000");
        }, 20));
    }

    /** E06: a busy decorative scene - clouds, auras, idols, haloed monuments - counted at each tier. */
    private static void budget(List<Step> plan) {
        plan.add(new Step("budget scene: 6 clouds, 3 auras, 4 idols, 3 haloed monuments", mc -> {
            cmd(mc, "tp @s 0.5 -60 80.5 180 20");
            cmd(mc, "fill -16 -61 64 16 -52 78 air");
            cmd(mc, "fill -16 -61 64 16 -61 78 grass_block");
            for (int i = 0; i < 6; i++) {
                cmd(mc, "summon area_effect_cloud " + (-10 + 4 * i) + " -60 70 {Radius:4f,Duration:3000,Particle:\"runic_gods:domain_mote "
                        + DomainColors.getVfxShadeRGB(i % 2 == 0 ? "war" : "death") + "\"}");
            }
            server(mc, (server, player) -> {
                ServerLevel level = player.serverLevel();
                for (int i = 0; i < 3; i++) {
                    RitualAuras.add(new RitualAuras.Aura(new UUID(7, i), "anoint_workshop", level.dimension(),
                            new Vec3(-6 + 6 * i, -59.5, 66), 8 + 4 * i, level.getGameTime() + 6000, List.of(),
                            RitualAuras.Rule.NONE, null, net.minecraft.core.particles.ParticleTypes.END_ROD));
                }
                for (int i = 0; i < 4; i++) {
                    level.setBlock(new BlockPos(-6 + 4 * i, -60, 75), com.otectus.runic_gods.registry.ModBlocks.RUINED_IDOL.get().defaultBlockState(), 3);
                }
                for (int i = 0; i < 3; i++) {
                    monument(player, new BlockPos(-4 + 4 * i, -60, 73), Direction.SOUTH).setHalo(true);
                }
            });
            reset(RunicGodsConfig.CLIENT.particleTier);
            mc.options.particles().set(ParticleStatus.ALL);
        }, 60));
        for (ParticleTier tier : new ParticleTier[]{ParticleTier.FULL, ParticleTier.REDUCED, ParticleTier.MINIMAL}) {
            plan.add(new Step("budget at " + tier + ": count 200 ticks", mc -> {
                set(RunicGodsConfig.CLIENT.particleTier, tier);
                ParticleBudget.resetCounters();
                com.otectus.runic_gods.client.vfx.CosmeticParticleHandler.resetCounters();
                frameCount = 0;
                lastFrame = 0;
                timing = "budget_" + tier;
            }, 200));
            plan.add(new Step("budget at " + tier + ": frame times", mc -> logFrames("budget_" + tier.name().toLowerCase(Locale.ROOT)), 1));
            plan.add(new Step("budget at " + tier + ": report", mc -> {
                long[] sprites = ParticleBudget.counters();
                long[] bursts = com.otectus.runic_gods.client.vfx.CosmeticParticleHandler.counters();
                log(String.format(Locale.ROOT, "budget %s over 200 ticks: sprites admitted=%d refused=%d busiest tick=%d; "
                                + "bursts received=%d asked=%d made=%d dashed markers=%d; live particles=%s; markers now=%d",
                        tier, sprites[0], sprites[1], sprites[2], bursts[0], bursts[1], bursts[2], bursts[3],
                        mc.particleEngine.countParticles(), com.otectus.runic_gods.client.vfx.GroundMarkers.zoneCount()));
            }, 2));
            shoot(plan, "budget_scene_" + tier.name().toLowerCase(Locale.ROOT));
        }
        plan.add(new Step("budget: clean up", mc -> {
            reset(RunicGodsConfig.CLIENT.particleTier);
            cmd(mc, "kill @e[type=area_effect_cloud]");
        }, 10));
    }

    /** P10: every built-in avatar at rest, front and side, then mid-way through its signature action. */
    private static void avatars(List<Step> plan) {
        String[] gods = {"aurex", "chronyx", "khelr", "meridian", "mortyss", "nyxara", "umbriel", "viren"};
        String[] actions = {"aurex_raise_construct", "chronyx_echo_cast", "khelr_finisher", "meridian_decree",
                "mortyss_mark_cast", "nyxara_glyph_orb", "umbriel_sequence_reveal", "viren_plant_bloom"};
        plan.add(new Step("a row of avatars (no AI)", mc -> {
            cmd(mc, "time set 6000");
            cmd(mc, "fill -14 -61 92 14 -50 104 air");
            cmd(mc, "fill -14 -61 92 14 -61 104 grass_block");
            server(mc, (server, player) -> {
                for (int i = 0; i < gods.length; i++) spawnAvatar(player, gods[i], new Vec3(-10.5 + 3 * i, -60, 96.5));
            });
            cmd(mc, "tp @s 0.5 -59 108.5 180 5");
        }, 80));
        shoot(plan, "avatars_front");
        plan.add(new Step("side view", mc -> cmd(mc, "tp @s 14.5 -59 96.5 90 5"), 20));
        shoot(plan, "avatars_side");
        plan.add(new Step("back view", mc -> cmd(mc, "tp @s 0.5 -59 86.5 0 5"), 20));
        shoot(plan, "avatars_back");
        for (int i = 0; i < gods.length; i++) {
            final int god = i;
            plan.add(new Step("close on " + gods[god], mc -> cmd(mc, "tp @s " + (-10 + 3 * god) + " -59 101.5 180 5"), 20));
            shoot(plan, "avatar_" + gods[god] + "_rest");
            plan.add(new Step(gods[god] + ": " + actions[god], mc -> server(mc, (server, player) -> {
                for (GodBossEntity boss : avatars(player)) {
                    if (boss.getGodId().endsWith(gods[god])) boss.playAction(actions[god]);
                }
            }), 8));
            shoot(plan, "avatar_" + gods[god] + "_action_early");
            plan.add(new Step(gods[god] + ": later in the action", mc -> { }, 10));
            shoot(plan, "avatar_" + gods[god] + "_action_late");
        }
        plan.add(new Step("remove the avatars", mc -> server(mc, (server, player) -> avatars(player).forEach(net.minecraft.world.entity.Entity::discard)), 20));
    }

    /** Combat presentation fixtures: real semantic packets, phase/death hooks and weapon execution.
     * These controlled captures do not certify a natural survival encounter or multiplayer timing. */
    private static void combat(List<Step> plan) {
        String[] gods = {"aurex", "chronyx", "khelr", "meridian", "mortyss", "nyxara", "umbriel", "viren"};
        String[] weapons = {"worldshaper_hammer", "chrono_rapier", "warblade_of_khelr", "gavel_of_order",
                "soul_scythe", "staff_of_the_veil", "entropy_blade", "lifewood_bow"};
        plan.add(new Step("combat stage: flat stone, daylight, full effects", mc -> {
            cmd(mc, "fill -15 -61 8 15 -61 36 stone");
            cmd(mc, "tp @s 0.5 -45 32.5 180 60");
            mc.options.hideGui = true;
            mc.options.particles().set(ParticleStatus.ALL);
            com.otectus.runic_gods.config.ConfigBatch.apply(RunicGodsConfig.CLIENT_SPEC, java.util.Map.of(
                    RunicGodsConfig.CLIENT.particleTier, ParticleTier.FULL,
                    RunicGodsConfig.CLIENT.trailsEnabled, true,
                    RunicGodsConfig.CLIENT.lodestoneParticlesEnabled, true));
            server(mc, (server, player) -> { player.getAbilities().flying = true; player.onUpdateAbilities(); });
        }, 20));
        for (VfxEvent event : new VfxEvent[]{VfxEvent.TELEGRAPH, VfxEvent.WEAPON, VfxEvent.IMPACT,
                VfxEvent.PHASE, VfxEvent.ENRAGE, VfxEvent.DEFEAT}) {
            plan.add(new Step("eight domain signatures: " + event, mc -> {
                DivineVfxEngine.reset();
                server(mc, (server, player) -> {
                    for (int i = 0; i < gods.length; i++) {
                        Vec3 at = new Vec3(-7.5 + (i % 4) * 5, -60, 16 + (i / 4) * 7);
                        var god = com.otectus.runic_gods.data.RunicGodsDataManager.getGods()
                                .get(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, gods[i]));
                        EncounterVfx.send(player.serverLevel(), -100 - i, "runic_gods:" + gods[i], god.divineDomain(),
                                event == VfxEvent.WEAPON ? "weapon/" + weapons[i] : "acceptance", "ACTIVE", event, VfxShape.RING, at, at, 2,
                                event == VfxEvent.WEAPON ? 20 : 50, false);
                    }
                });
            }, 4));
            shoot(plan, "combat_" + event.name().toLowerCase(Locale.ROOT) + "_early");
            plan.add(new Step("assert vanilla accents for " + event, mc -> {
                long count = DivineVfxEngine.vanillaCounters()[0];
                log("combat vanilla " + event + " emitted=" + count);
                if (count <= 0) throw new IllegalStateException("Missing vanilla accents for " + event);
            }, 0));
            if (com.otectus.runic_gods.vfx.VfxChoreography.staged(event)) {
                plan.add(new Step("later transition beat", mc -> {}, 10));
                shoot(plan, "combat_" + event.name().toLowerCase(Locale.ROOT) + "_late");
            }
        }
        for (String floor : new String[]{"snow_block", "black_concrete"}) {
            plan.add(new Step("minimal danger on " + floor, mc -> {
                DivineVfxEngine.reset();
                cmd(mc, "fill -15 -61 8 15 -61 36 " + floor);
                set(RunicGodsConfig.CLIENT.particleTier, ParticleTier.MINIMAL);
                mc.options.particles().set(ParticleStatus.MINIMAL);
                server(mc, (server, player) -> {
                    Vec3 at = new Vec3(-5, -60, 20), to = new Vec3(5, -60, 20);
                    EncounterVfx.send(player.serverLevel(), -501, "runic_gods:meridian", "order", "test", "TELEGRAPH",
                            VfxEvent.TELEGRAPH, VfxShape.RING, at, at, 3, 100, true);
                    EncounterVfx.send(player.serverLevel(), -502, "runic_gods:mortyss", "death", "test", "ACTIVE",
                            VfxEvent.HAZARD, VfxShape.RING, to, to, 3, 100, false);
                });
            }, 12));
            shoot(plan, "combat_minimal_" + floor);
            plan.add(new Step("interrupt while all cosmetics are disabled", mc -> server(mc, (server, player) -> {
                Vec3 at = new Vec3(-5, -60, 20);
                EncounterVfx.send(player.serverLevel(), -501, "runic_gods:meridian", "order", "test", "RECOVERY",
                        VfxEvent.INTERRUPT, VfxShape.POINT, at, at, 0, 8, true);
            }), 3));
            plan.add(new Step("assert interrupted tell removed, live hazard retained", mc -> {
                long tells = DivineVfxEngine.activeCount(VfxEvent.TELEGRAPH), hazards = DivineVfxEngine.activeCount(VfxEvent.HAZARD);
                log("combat minimal interrupt: tells=" + tells + " hazards=" + hazards);
                if (tells != 0 || hazards != 1) throw new IllegalStateException("Incorrect minimal tell lifecycle");
                if (DivineVfxEngine.vanillaCounters()[0] != 0) throw new IllegalStateException("Minimal emitted vanilla accents");
            }, 0));
            shoot(plan, "combat_minimal_interrupted_" + floor);
        }
        combatAccentSettings(plan);
        plan.add(new Step("actual avatar hooks on stone", mc -> {
            DivineVfxEngine.reset();
            set(RunicGodsConfig.CLIENT.particleTier, ParticleTier.FULL);
            mc.options.particles().set(ParticleStatus.ALL);
            cmd(mc, "fill -15 -61 8 15 -61 36 stone");
            cmd(mc, "tp @s 0.5 -54 29.5 180 35");
            server(mc, (server, player) -> {
                spawnAvatar(player, "mortyss", new Vec3(-4, -60, 20));
                spawnAvatar(player, "chronyx", new Vec3(4, -60, 20));
            });
        }, 80));
        plan.add(new Step("actual phase transition hooks", mc -> server(mc, (server, player) ->
                avatars(player).forEach(GodBossEntity::playPhaseTransitionPresentation)), 6));
        shoot(plan, "combat_actual_avatar_phase");
        plan.add(new Step("actual avatar death hooks", mc -> server(mc, (server, player) -> {
            for (GodBossEntity boss : avatars(player)) { boss.setHealth(0); boss.die(player.damageSources().genericKill()); }
        }), 8));
        shoot(plan, "combat_actual_avatar_defeat_early");
        plan.add(new Step("defeat coda after entity removal", mc -> {}, 14));
        plan.add(new Step("assert death codas survived entity removal", mc -> {
            long codas = DivineVfxEngine.activeCount(VfxEvent.DEFEAT);
            log("combat codas after entity removal=" + codas);
            if (codas != 2) throw new IllegalStateException("Death coda was cut off by entity cleanup");
        }, 0));
        shoot(plan, "combat_actual_avatar_defeat_late");
        plan.add(new Step("wait past the bounded death coda", mc -> {}, 40));
        plan.add(new Step("assert death codas expired", mc -> {
            long codas = DivineVfxEngine.activeCount(VfxEvent.DEFEAT);
            log("combat codas after expiry=" + codas);
            if (codas != 0) throw new IllegalStateException("Death coda outlived its descriptor");
            if (DivineVfxEngine.vanillaCounters()[1] != 0) throw new IllegalStateException("Vanilla accents outlived the death coda");
        }, 0));
        // Exercise the same ability implementations normal item use selects. Keep the observer in place.
        for (int i = 0; i < 7; i++) {
            final int weapon = i;
            plan.add(new Step("execute " + weapons[i], mc -> {
                DivineVfxEngine.reset();
                cmd(mc, "tp @s 0.5 -54 29.5 180 35");
                server(mc, (server, player) -> {
                    player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                            player.getBoundingBox().inflate(40)).forEach(net.minecraft.world.entity.Entity::discard);
                    var mob = new net.minecraft.world.entity.monster.Husk(net.minecraft.world.entity.EntityType.HUSK, player.serverLevel());
                    mob.moveTo(0, -60, 20, 0, 0); mob.setNoAi(true);
                    mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
                    mob.setHealth(200); player.serverLevel().addFreshEntity(mob);
                    Vec3 old = player.position(); float yaw = player.getYRot(), pitch = player.getXRot();
                    player.setPos(0, -60, 24); player.setYRot(180); player.setXRot(0); player.setHealth(player.getMaxHealth());
                    var definition = com.otectus.runic_gods.item.ability.DefaultWeaponAbilities.get(gods[weapon]);
                    var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, weapons[weapon]));
                    boolean result = com.otectus.runic_gods.item.ability.DivineAbilityRegistry.get(definition.type())
                            .execute(player.serverLevel(), player, new net.minecraft.world.item.ItemStack(item), definition.parameters());
                    log("combat ability " + weapons[weapon] + " accepted=" + result);
                    player.teleportTo(old.x, old.y, old.z); player.setYRot(yaw); player.setXRot(pitch);
                });
            }, 3));
            shoot(plan, "combat_ability_" + weapons[i]);
            plan.add(new Step("ability recovery", mc -> {}, 50));
        }
        plan.add(new Step("combat cleanup", mc -> {
            DivineVfxEngine.reset(); mc.options.hideGui = false;
            cmd(mc, "kill @e[type=!player]");
            log("combat final counters " + Arrays.toString(DivineVfxEngine.counters()));
        }, 5));
    }

    private static void combatAccentSettings(List<Step> plan) {
        int globalCap = RunicGodsConfig.CLIENT.maxParticlesPerTick.get();
        int ownerCap = RunicGodsConfig.CLIENT.maxEncounterParticlesPerTick.get();
        for (String mode : new String[]{"full", "reduced", "trails_off", "mod_minimal", "vanilla_minimal", "lodestone_off", "caps"}) {
            plan.add(new Step("vanilla accent setting " + mode, mc -> {
                DivineVfxEngine.reset();
                cmd(mc, "fill -15 -61 8 15 -61 36 stone");
                cmd(mc, "tp @s 0.5 -56 27.5 180 25");
                mc.options.particles().set(mode.equals("vanilla_minimal") ? ParticleStatus.MINIMAL : ParticleStatus.ALL);
                com.otectus.runic_gods.config.ConfigBatch.apply(RunicGodsConfig.CLIENT_SPEC, java.util.Map.of(
                        RunicGodsConfig.CLIENT.particleTier, mode.equals("mod_minimal") ? ParticleTier.MINIMAL
                                : mode.equals("reduced") ? ParticleTier.REDUCED : ParticleTier.FULL,
                        RunicGodsConfig.CLIENT.trailsEnabled, !mode.equals("trails_off"),
                        RunicGodsConfig.CLIENT.lodestoneParticlesEnabled, !mode.equals("lodestone_off"),
                        RunicGodsConfig.CLIENT.maxParticlesPerTick, mode.equals("caps") ? 16 : globalCap,
                        RunicGodsConfig.CLIENT.maxEncounterParticlesPerTick, mode.equals("caps") ? 4 : ownerCap));
                server(mc, (server, player) -> {
                    Vec3 at = new Vec3(0, -60, 20);
                    for (int i = 0; i < (mode.equals("caps") ? 8 : 1); i++) {
                        EncounterVfx.send(player.serverLevel(), -801 - i, "runic_gods:aurex", "creation", "acceptance", "ACTIVE",
                                VfxEvent.PHASE, VfxShape.RING, at, at, 2, 40, false);
                    }
                });
            }, 3));
            plan.add(new Step("assert vanilla accent setting " + mode, mc -> {
                long[] counts = DivineVfxEngine.vanillaCounters();
                log("combat vanilla setting " + mode + " emitted=" + counts[0] + " alive=" + counts[1]);
                boolean expected = mode.equals("full") || mode.equals("reduced") || mode.equals("lodestone_off") || mode.equals("caps");
                if ((counts[0] > 0) != expected) throw new IllegalStateException("Incorrect accent gate: " + mode);
                if (mode.equals("caps")) {
                    long peak = ParticleBudget.counters()[2];
                    log("combat vanilla shared budget peak=" + peak + " total=" + DivineVfxEngine.counters()[2]);
                    if (peak > 16 || counts[0] > DivineVfxEngine.counters()[2])
                        throw new IllegalStateException("Vanilla accents exceeded the shared budget");
                }
            }, 0));
            shoot(plan, "combat_vanilla_" + mode);
            if (mode.equals("full")) {
                plan.add(new Step("disable accents while they are alive", mc -> set(RunicGodsConfig.CLIENT.trailsEnabled, false), 2));
                plan.add(new Step("assert disabling trails purged vanilla accents", mc -> {
                    long alive = DivineVfxEngine.vanillaCounters()[1];
                    log("combat vanilla toggle cleanup alive=" + alive);
                    if (alive != 0) throw new IllegalStateException("Disabled vanilla accents lingered");
                }, 0));
            }
        }
        plan.add(new Step("restore full combat presentation", mc -> {
            DivineVfxEngine.reset();
            mc.options.particles().set(ParticleStatus.ALL);
            com.otectus.runic_gods.config.ConfigBatch.apply(RunicGodsConfig.CLIENT_SPEC, java.util.Map.of(
                    RunicGodsConfig.CLIENT.particleTier, ParticleTier.FULL,
                    RunicGodsConfig.CLIENT.trailsEnabled, true,
                    RunicGodsConfig.CLIENT.lodestoneParticlesEnabled, true,
                    RunicGodsConfig.CLIENT.maxParticlesPerTick, globalCap,
                    RunicGodsConfig.CLIENT.maxEncounterParticlesPerTick, ownerCap));
        }, 2));
    }

    /** P11, P12, V5: frame times and flight recordings for the scenes the review flagged. */
    private static void perf(List<Step> plan) {
        plan.add(new Step("perf: settle at 1280x720 GUI 2, facing a plain wall", mc -> {
            window(mc, 1280, 720, 2);
            cmd(mc, "tp @s 0.5 -60 0.5 180 0");
            wall(mc, "stone");
            cmd(mc, "time set 6000");
            mc.setScreen(null);
        }, 100));
        measure(plan, "baseline");
        plan.add(new Step("perf: divine panel with every line, laid out every frame", mc -> {
            keepHudLines = true;
            com.otectus.runic_gods.client.hud.DivineHudOverlay.cacheLayout = false;
        }, 20));
        measure(plan, "hud_panel_uncached");
        plan.add(new Step("perf: the same panel with its layout cached", mc ->
                com.otectus.runic_gods.client.hud.DivineHudOverlay.cacheLayout = true, 20));
        measure(plan, "hud_panel_cached");
        plan.add(new Step("perf: release the panel", mc -> keepHudLines = false, 2));
        plan.add(new Step("perf: codex recipe page open", mc -> {
            DivineCodexScreen.open();
            codex(mc).openForSnapshot("entry", ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "challenge_rite"), "");
        }, 40));
        measure(plan, "codex_recipes");
        plan.add(new Step("perf: in-process cost of the panel's layout and of a codex picture", mc -> {
            benchmarkHud(mc);
            benchmarkCodex(mc);
        }, 5));
        plan.add(new Step("perf: a shielding avatar in view", mc -> {
            mc.setScreen(null);
            server(mc, (server, player) -> {
                spawnAvatar(player, "aurex", new Vec3(0.5, -60, -2.5));
                avatars(player).forEach(boss -> boss.setShielding(true));
            });
        }, 120));
        shoot(plan, "perf_avatar_shield_ward");
        measure(plan, "avatar_shield_ward");
        plan.add(new Step("perf: done", mc -> server(mc, (server, player) -> avatars(player).forEach(net.minecraft.world.entity.Entity::discard)), 20));
    }

    // --- Helpers ----------------------------------------------------------------------------------

    private static void measure(List<Step> plan, String scene) {
        plan.add(new Step("measure " + scene + " (600 frames' worth of 30 s)", mc -> {
            frameCount = 0;
            workCount = 0;
            lastFrame = 0;
            frameStart = 0;
            timing = scene;
            try {
                recording = new jdk.jfr.Recording(jdk.jfr.Configuration.getConfiguration("profile"));
                recording.setName("va_" + scene);
                recording.start();
            } catch (Exception e) {
                RunicGodsMod.LOGGER.error("VA: could not start a flight recording", e);
            }
        }, 600));
        plan.add(new Step("finish " + scene, mc -> {
            timing = null;
            try {
                if (recording != null) {
                    recording.stop();
                    Path out = mc.gameDirectory.toPath().resolve("visual_acceptance");
                    Files.createDirectories(out);
                    recording.dump(out.resolve("va_" + scene + ".jfr"));
                    recording.close();
                    recording = null;
                }
            } catch (Exception e) {
                RunicGodsMod.LOGGER.error("VA: could not save the flight recording", e);
            }
            logFrames(scene);
        }, 5));
    }

    private static void logFrames(String scene) {
        timing = null;
        long[] work = Arrays.copyOf(WORK, workCount);
        long[] allocated = Arrays.copyOf(ALLOCATED, workCount);
        long[] interval = Arrays.copyOf(FRAMES, frameCount);
        log(String.format(Locale.ROOT, "frame work %s: frames=%d mean=%.3fms p95=%.3fms p99=%.3fms; allocated per frame mean=%.1fKB p95=%.1fKB",
                scene, work.length, mean(work) / 1e6, percentile(work, 0.95) / 1e6, percentile(work, 0.99) / 1e6,
                mean(allocated) / 1024.0, percentile(allocated, 0.95) / 1024.0));
        log(String.format(Locale.ROOT, "frame interval %s (compositor-paced): frames=%d mean=%.3fms p95=%.3fms",
                scene, interval.length, mean(interval) / 1e6, percentile(interval, 0.95) / 1e6));
    }

    private static double mean(long[] values) {
        return Arrays.stream(values).average().orElse(0);
    }

    private static double percentile(long[] values, double share) {
        if (values.length == 0) return 0;
        long[] sorted = values.clone();
        Arrays.sort(sorted);
        return sorted[(int) Math.min(sorted.length - 1, Math.floor(sorted.length * share))];
    }

    /** The client config file's line for {@code key}, to show a change was saved. */
    private static String clientFileLine(String key) {
        try {
            Path file = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("runic_gods/runic_gods-client.toml");
            return Files.readAllLines(file).stream().map(String::trim).filter(line -> line.startsWith(key + " ")).findFirst().orElse("?");
        } catch (Exception e) {
            return "unreadable: " + e;
        }
    }

    /** CPU and allocation per call of the panel's text and layout work, cached against rebuilt each frame. */
    private static void benchmarkHud(Minecraft mc) {
        try {
            var data = com.otectus.runic_gods.capability.PlayerDivinityCapability.get(mc.player).orElse(null);
            Class<?> overlay = com.otectus.runic_gods.client.hud.DivineHudOverlay.class;
            Method lines = null, layout = null, key = null;
            for (Method m : overlay.getDeclaredMethods()) {
                if (m.getName().equals("lines")) lines = m;
                if (m.getName().equals("layout")) layout = m;
                if (m.getName().equals("key")) key = m;
            }
            lines.setAccessible(true);
            layout.setAccessible(true);
            key.setAccessible(true);
            HudState hud = ClientStatus.hud();
            Method fLines = lines, fLayout = layout, fKey = key;
            Runnable rebuilt = () -> {
                try {
                    fKey.invoke(null, mc, data, hud, 1000L);
                    List<net.minecraft.network.chat.Component> out = new ArrayList<>();
                    Object bar = fLines.invoke(null, data, hud, 1000L, out);
                    fLayout.invoke(null, mc.font, out, bar);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            };
            Runnable cached = () -> {
                try {
                    fKey.invoke(null, mc, data, hud, 1000L);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            };
            bench("hud panel rebuilt every frame (key + lines + layout)", rebuilt);
            bench("hud panel cached frame (key only)", cached);
        } catch (RuntimeException e) {
            log("hud benchmark failed: " + e);
        }
    }

    /** A codex recipe picture: resolving its recipes and wrapping its caption, per call. */
    private static void benchmarkCodex(Minecraft mc) {
        try {
            var art = new com.otectus.runic_gods.client.codex.CodexLayout.Crafting("bench", List.of(
                    ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "challenge_token_aurex"), ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "challenge_token_viren")));
            Method resolve = DivineCodexScreen.class.getDeclaredMethod("resolve", com.otectus.runic_gods.client.codex.CodexLayout.Crafting.class);
            resolve.setAccessible(true);
            var name = new net.minecraft.world.item.ItemStack(com.otectus.runic_gods.registry.ModItems.CHALLENGE_TOKEN.get()).getHoverName();
            bench("codex recipe resolution", () -> {
                try {
                    resolve.invoke(null, art);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            });
            bench("codex caption wrap", () -> mc.font.split(name, 160));
        } catch (ReflectiveOperationException | RuntimeException e) {
            log("codex benchmark failed: " + e);
        }
    }

    private static void bench(String label, Runnable work) {
        var threads = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long thread = Thread.currentThread().getId();
        for (int i = 0; i < 20_000; i++) work.run();
        int runs = 100_000;
        long bytes = threads.getThreadAllocatedBytes(thread);
        long start = System.nanoTime();
        for (int i = 0; i < runs; i++) work.run();
        long nanos = System.nanoTime() - start;
        bytes = threads.getThreadAllocatedBytes(thread) - bytes;
        log(String.format(Locale.ROOT, "bench %s: %.2f us and %d bytes per call over %d calls", label,
                nanos / 1000.0 / runs, bytes / runs, runs));
    }

    /** A synthetic HUD state with every element, for layout and contrast captures. */
    private static void showAllHudLines() {
        ClientStatus.acceptHud(new HudState(12 * 60_000L, 1, 2, 5000L, 0, "duel", 2, 1, 3, 3_600_000L, 180L));
    }

    private static void glyphRow(Minecraft mc, Vec3 center) {
        server(mc, (server, player) -> {
            for (int i = 0; i < DivineGlyphOptions.GLYPH_ORDER.size(); i++) {
                String god = DivineGlyphOptions.GLYPH_ORDER.get(i);
                DivineGlyphs.spawn(player.serverLevel(), center.add((i - 3.5) * 0.9, 0, 0),
                        DivineGlyphOptions.forGod(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, god)), 1, 0.0);
            }
        });
    }

    private static void spawnAvatar(ServerPlayer player, String god, Vec3 at) {
        GodBossEntity boss = com.otectus.runic_gods.registry.ModEntities.GOD_BOSS.get().create(player.serverLevel());
        if (boss == null) return;
        boss.moveTo(at.x, at.y, at.z, 0, 0);
        boss.initializeForGod(RunicGodsMod.MODID + ":" + god);
        boss.setNoAi(true);
        player.serverLevel().addFreshEntity(boss);
    }

    private static List<GodBossEntity> avatars(ServerPlayer player) {
        return player.serverLevel().getEntitiesOfClass(GodBossEntity.class, player.getBoundingBox().inflate(64));
    }

    private static MonumentBlockEntity monument(ServerPlayer owner, BlockPos at, Direction facing) {
        ServerLevel level = owner.serverLevel();
        level.setBlock(at, MonumentBlock.stateFor(AUREX, facing), 3);
        MonumentBlockEntity monument = (MonumentBlockEntity) level.getBlockEntity(at);
        monument.initialize(owner.getUUID(), owner.getGameProfile().getName(), AUREX.toString(), UUID.randomUUID(),
                UUID.randomUUID(), 1L);
        return monument;
    }

    /** A wall of {@code block} four blocks ahead (north) of the start point, eight wide and seven high. */
    private static void wall(Minecraft mc, String block) {
        wallAt(mc, block, 0, -4);
    }

    private static void wallAt(Minecraft mc, String block, int x, int z) {
        cmd(mc, "fill " + (x - 8) + " -61 " + z + " " + (x + 8) + " -52 " + z + " minecraft:" + block);
    }

    /** E09: a fresh kneel, then {@code event}; the watch logs how many ticks the pose takes to clear. */
    private static void lifecycle(List<Step> plan, String name, Consumer<Minecraft> event, int settle) {
        plan.add(new Step("E09: kneel before " + name, VisualAcceptance::pray, 24));
        plan.add(new Step("E09: " + name + " mid-prayer", mc -> {
            logPosed("before " + name);
            event.accept(mc);
            watch(name);
        }, settle));
        shoot(plan, "prayer_pose_after_" + name.replace(' ', '_'));
    }

    /** A real prayer at the monument, its cooldown cleared first so every case can kneel. */
    private static void pray(Minecraft mc) {
        server(mc, (server, player) -> {
            com.otectus.runic_gods.capability.PlayerDivinityCapability.get(player).ifPresent(data -> {
                try {
                    var field = com.otectus.runic_gods.capability.ClockState.class.getDeclaredField("lastPrayer");
                    field.setAccessible(true);
                    field.setLong(data.getClock(), -1L);
                } catch (ReflectiveOperationException e) {
                    log("could not clear the prayer cooldown: " + e);
                }
            });
            if (player.level().getBlockEntity(new BlockPos(0, -60, -3)) instanceof MonumentBlockEntity m) {
                log("startPrayer=" + PrayerManager.startPrayer(player, m));
            } else {
                log("startPrayer: no monument at 0 -60 -3");
            }
        });
    }

    private static void logPosed(String label) {
        log("E09 " + label + ": posed=" + PlayerAnimationHandler.posedForTests(Minecraft.getInstance().player.getUUID()));
    }

    private static void watch(String label) {
        watchLabel = label;
        watchTicks = 0;
    }

    private static void watchPose(Minecraft mc) {
        watchTicks++;
        if (!PlayerAnimationHandler.posedForTests(mc.player.getUUID())) {
            log("E09 " + watchLabel + ": the Runic Gods layer was clear " + watchTicks + " client ticks after the event");
            watchLabel = null;
        } else if (watchTicks >= 100) {
            log("E09 " + watchLabel + ": STILL POSED 100 client ticks after the event");
            watchLabel = null;
        }
    }

    private static void samplePose(Minecraft mc) {
        float[] row = new float[SAMPLED_PARTS.length * 3];
        boolean any = false;
        for (int i = 0; i < SAMPLED_PARTS.length; i++) {
            float[] rotation = PlayerAnimationHandler.rotationForTests(mc.player.getUUID(), SAMPLED_PARTS[i]);
            if (rotation != null) {
                any = true;
                System.arraycopy(rotation, 0, row, i * 3, 3);
            }
        }
        if (any) SAMPLES.add(row);
        if (++sampleTicks >= sampleLimit || (!any && sampleTicks > 5)) {
            sampleTicks = -1;
            reportSamples();
        }
    }

    private static void startSampling(String label, int ticks) {
        SAMPLES.clear();
        sampleLabel = label;
        sampleLimit = ticks;
        sampleTicks = 0;
    }

    /**
     * The largest change of any sampled limb angle between consecutive ticks, and how many changes were isolated
     * jumps - more than 3 degrees in one tick with the limbs still on the ticks either side, the mark of a
     * keyframe read as a step. The first sample is the pose on the clip's first tick, compared with standing.
     */
    private static void reportSamples() {
        StringBuilder steps = new StringBuilder();
        float[] changes = new float[SAMPLES.size()];
        float[] previous = new float[SAMPLED_PARTS.length * 3];
        for (int t = 0; t < SAMPLES.size(); t++) {
            float step = 0;
            for (int k = 0; k < previous.length; k++) {
                step = Math.max(step, Math.abs(SAMPLES.get(t)[k] - previous[k]));
            }
            previous = SAMPLES.get(t);
            changes[t] = step;
            steps.append(String.format(Locale.ROOT, "%.1f ", step));
        }
        float worst = 0;
        int jumps = 0;
        for (int t = 0; t < changes.length; t++) {
            worst = Math.max(worst, changes[t]);
            boolean stillBefore = t == 0 || changes[t - 1] < 0.5f;
            boolean stillAfter = t == changes.length - 1 || changes[t + 1] < 0.5f;
            if (changes[t] > 3f && stillBefore && stillAfter) jumps++;
        }
        log(String.format(Locale.ROOT, "P10 %s: %d ticks; largest change of any limb angle in one tick %.1f deg; isolated jumps %d",
                sampleLabel, SAMPLES.size(), worst, jumps));
        log("P10 " + sampleLabel + " per-tick change (deg): " + steps.toString().trim());
        SAMPLES.clear();
    }

    /** P10: every player clip, as shipped and in the array-keyframe form it had, sampled each tick on the local player. */
    private static void motion(List<Step> plan) {
        plan.add(new Step("motion: third person, standing, animations on", mc -> {
            cmd(mc, "runic_gods prayer cancel");
            reset(RunicGodsConfig.CLIENT.playerAnimations);
            cmd(mc, "tp @s 0.5 -60 0.5 180 25");
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }, 20));
        Minecraft client = Minecraft.getInstance();
        for (com.otectus.runic_gods.animation.PlayerAnimationType type : com.otectus.runic_gods.animation.PlayerAnimationType.values()) {
            int ticks = (type.isLooping() ? 10 + 2 * clipTicks(client, type) : clipTicks(client, type)) + 8;
            plan.add(new Step("P10 " + type.getAnimationId() + ": array keyframes and the old fade", mc -> {
                boolean played = PlayerAnimationHandler.playForTests(mc.player.getUUID(), steppedClip(mc, type),
                        type.isLooping() ? 10 : 5, false);
                if (!played) log("P10 " + type.getAnimationId() + ": the array form did not play");
                startSampling(type.getAnimationId() + " with array keyframes", ticks);
            }, ticks + 2));
            plan.add(new Step("stop", mc -> PlayerAnimationHandler.handleAnimation(mc.player.getUUID(), type,
                    com.otectus.runic_gods.network.PlayerAnimationPacket.Action.STOP), 12));
            plan.add(new Step("P10 " + type.getAnimationId() + ": as shipped", mc -> {
                PlayerAnimationHandler.handleAnimation(mc.player.getUUID(), type,
                        com.otectus.runic_gods.network.PlayerAnimationPacket.Action.PLAY);
                startSampling(type.getAnimationId() + " as shipped", ticks);
            }, type.isLooping() ? 20 : ticks + 2));
            if (type.isLooping()) {
                shoot(plan, "motion_" + type.getAnimationId() + "_entry");
                plan.add(new Step("rest of the loop", mc -> { }, ticks - 18));
            }
            plan.add(new Step("stop", mc -> PlayerAnimationHandler.handleAnimation(mc.player.getUUID(), type,
                    com.otectus.runic_gods.network.PlayerAnimationPacket.Action.STOP), 12));
        }
        plan.add(new Step("motion: first person", mc -> mc.options.setCameraType(CameraType.FIRST_PERSON), 5));
    }

    private static int clipTicks(Minecraft mc, com.otectus.runic_gods.animation.PlayerAnimationType type) {
        try (var reader = mc.getResourceManager().openAsReader(type.getResourceLocation())) {
            var clip = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("animations")
                    .entrySet().iterator().next().getValue().getAsJsonObject();
            return (int) Math.round(clip.get("animation_length").getAsDouble() * 20);
        } catch (Exception e) {
            log("could not read " + type.getResourceLocation() + ": " + e);
            return 40;
        }
    }

    /** The shipped clip with every keyframe back in plain array form, as the clips were written before this pass. */
    private static String steppedClip(Minecraft mc, com.otectus.runic_gods.animation.PlayerAnimationType type) {
        try (var reader = mc.getResourceManager().openAsReader(type.getResourceLocation())) {
            var root = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
            for (var clip : root.getAsJsonObject("animations").entrySet()) {
                var bones = clip.getValue().getAsJsonObject().getAsJsonObject("bones");
                if (bones == null) continue;
                for (var bone : bones.entrySet()) {
                    for (String kind : new String[]{"rotation", "position"}) {
                        var frames = bone.getValue().getAsJsonObject().getAsJsonObject(kind);
                        if (frames == null) continue;
                        for (var frame : frames.entrySet()) {
                            if (frame.getValue().isJsonObject() && frame.getValue().getAsJsonObject().has("vector")) {
                                frame.setValue(frame.getValue().getAsJsonObject().get("vector"));
                            }
                        }
                    }
                }
            }
            return root.toString();
        } catch (Exception e) {
            log("could not read " + type.getResourceLocation() + ": " + e);
            return "{}";
        }
    }

    private static void server(Minecraft mc, java.util.function.BiConsumer<MinecraftServer, ServerPlayer> action) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        UUID id = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) action.accept(server, player);
        });
    }

    /** P04: follows one hand's resolved model every tick from now. */
    private static void followHeld(Minecraft mc, InteractionHand hand) {
        heldHand = hand;
        heldLast = heldSprite(mc, hand);
        HELD_TRANSITIONS.setLength(0);
        HELD_TRANSITIONS.append("start ").append(heldLast.replace("item/", "")).append("; ");
    }

    /** P04: logs every model change the followed hand went through, with the use tick it happened on. */
    private static void reportHeld(String label) {
        log("P04 " + label + " transitions (use tick, model): " + HELD_TRANSITIONS.toString().trim());
        heldHand = null;
    }

    /** P04: the model the game resolves for each hand now - the state art actually drawn. */
    private static void held(List<Step> plan, String label) {
        plan.add(new Step("held: " + label, mc -> log("P04 " + label + ": main " + heldSprite(mc, InteractionHand.MAIN_HAND)
                + ", off " + heldSprite(mc, InteractionHand.OFF_HAND)
                + ", using " + (mc.player.isUsingItem() ? mc.player.getTicksUsingItem() + " ticks" : "nothing")), 0));
    }

    private static String heldSprite(Minecraft mc, InteractionHand hand) {
        var stack = mc.player.getItemInHand(hand);
        if (stack.isEmpty()) return "empty";
        var model = mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0);
        return model.getParticleIcon().contents().name().getPath();
    }

    /** No stray mob may end a run: hostile slimes from the flat world go, and survival steps cannot be hurt. */
    private static void protect(Minecraft mc) {
        cmd(mc, "kill @e[type=minecraft:slime]");
        cmd(mc, "effect give @s minecraft:resistance infinite 255 true");
        cmd(mc, "effect give @s minecraft:saturation infinite 255 true");
    }

    private static void cmd(Minecraft mc, String command) {
        if (mc.player != null) mc.player.connection.sendCommand(command);
    }

    /** Through {@link com.otectus.runic_gods.config.ConfigBatch}, so a step's several sets cannot be undone by Forge's file reload. */
    private static <T> void set(ModConfigSpec.ConfigValue<T> value, T next) {
        com.otectus.runic_gods.config.ConfigBatch.set(RunicGodsConfig.CLIENT_SPEC, value, next);
    }

    private static <T> void reset(ModConfigSpec.ConfigValue<T> value) {
        set(value, value.getDefault());
    }

    private static DivineCodexScreen codex(Minecraft mc) {
        if (!(mc.screen instanceof DivineCodexScreen)) DivineCodexScreen.open();
        return (DivineCodexScreen) mc.screen;
    }

    private static String firstLine(DivineCodexScreen codex) {
        List<String> pages = codex.pageTextForTests();
        int page = codex.spreadForSnapshot() * (codex.twoPagesForSnapshot() ? 2 : 1);
        if (page >= pages.size()) return "";
        String text = pages.get(page);
        return text.substring(0, Math.min(60, text.indexOf('\n') < 0 ? text.length() : text.indexOf('\n')));
    }

    private static String capitalizedLink(String pageText, String word) {
        for (String line : pageText.split("\\\\n|\n")) {
            if (line.startsWith("> ") && line.toLowerCase(Locale.ROOT).contains(word)) return line.substring(2);
        }
        return "\u0000";
    }

    private static void key(Minecraft mc, int key) {
        keyMod(mc, key, 0);
    }

    private static void keyMod(Minecraft mc, int key, int modifiers) {
        Screen screen = mc.screen;
        if (screen != null) screen.keyPressed(key, 0, modifiers);
    }

    private static void clickButton(Minecraft mc, String label) {
        if (mc.screen == null) return;
        if (!clickIn(mc.screen.children(), label)) log("no button '" + label + "'");
    }

    /** Searches nested containers too, so an option row's cycle button inside an options list is found. */
    private static boolean clickIn(List<? extends net.minecraft.client.gui.components.events.GuiEventListener> children, String label) {
        for (var child : children) {
            if (child instanceof net.minecraft.client.gui.components.AbstractButton button
                    && button.getMessage().getString().contains(label)) {
                button.onPress();
                return true;
            }
            if (child instanceof net.minecraft.client.gui.components.events.ContainerEventHandler container
                    && clickIn(container.children(), label)) {
                return true;
            }
        }
        return false;
    }

    /** What the narrator would read for the screen now, in full - logged, since this machine has no speech. */
    private static void narrate(Minecraft mc, String label) {
        Screen screen = mc.screen;
        if (screen == null) {
            log("narration " + label + ": no screen");
            return;
        }
        try {
            Method update = Screen.class.getDeclaredMethod("updateNarrationState", NarrationElementOutput.class);
            update.setAccessible(true);
            ScreenNarrationCollector collector = new ScreenNarrationCollector();
            collector.update(output -> {
                try {
                    update.invoke(screen, output);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            });
            log("narration " + label + ": " + collector.collectNarrationText(true));
        } catch (ReflectiveOperationException | RuntimeException e) {
            log("narration " + label + " unavailable: " + e);
        }
    }

    private static void shoot(List<Step> plan, String name) {
        plan.add(new Step("screenshot " + name, mc -> {
            var window = mc.getWindow();
            String size = window.getWidth() + "x" + window.getHeight() + " px, GUI " + window.getGuiScaledWidth() + "x"
                    + window.getGuiScaledHeight() + " at scale " + (int) window.getGuiScale();
            Screenshot.grab(mc.gameDirectory, "va_" + name + ".png", mc.getMainRenderTarget(),
                    message -> log("screenshot " + name + " (" + size + "): " + message.getString()));
        }, 4));
    }

    private static void window(Minecraft mc, int width, int height, int scale) {
        GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), width, height);
        mc.options.guiScale().set(scale);
        mc.resizeDisplay();
    }

    private static void log(String message) {
        RunicGodsMod.LOGGER.info("VA: {}", message);
    }
}
