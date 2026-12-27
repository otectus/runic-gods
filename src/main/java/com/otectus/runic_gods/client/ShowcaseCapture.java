package com.otectus.runic_gods.client;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.encounter.ActionRunner;
import com.otectus.runic_gods.client.screen.DivineCodexScreen;
import com.otectus.runic_gods.client.screen.PresentationSettingsScreen;
import com.otectus.runic_gods.client.vfx.DivineVfxEngine;
import com.otectus.runic_gods.config.*;
import com.otectus.runic_gods.content.MonumentBlock;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.prayer.PrayerManager;
import com.otectus.runic_gods.registry.ModEntities;
import com.otectus.runic_gods.worship.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.*;
import java.util.function.Consumer;

/** Opt-in scenes for the existing VisualAcceptance scheduler; never used in ordinary play. */
final class ShowcaseCapture {
    record Scene(String label, Consumer<Minecraft> action, int ticks) {}
    private record Theme(String god, String weapon, Block floor, Block trim, Block accent, int time) {}
    private static final Theme[] THEMES = {
            new Theme("aurex", "worldshaper_hammer", Blocks.POLISHED_DEEPSLATE, Blocks.STONE_BRICKS, Blocks.GOLD_BLOCK, 1000),
            new Theme("chronyx", "chrono_rapier", Blocks.SMOOTH_STONE, Blocks.QUARTZ_BRICKS, Blocks.LIGHT_BLUE_TERRACOTTA, 11000),
            new Theme("khelr", "warblade_of_khelr", Blocks.DEEPSLATE_TILES, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.RED_TERRACOTTA, 10000),
            new Theme("meridian", "gavel_of_order", Blocks.SMOOTH_QUARTZ, Blocks.STONE_BRICKS, Blocks.BLUE_TERRACOTTA, 6000),
            new Theme("mortyss", "soul_scythe", Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.DEEPSLATE_BRICKS, Blocks.CYAN_TERRACOTTA, 12500),
            new Theme("nyxara", "staff_of_the_veil", Blocks.DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE, Blocks.AMETHYST_BLOCK, 13000),
            new Theme("umbriel", "entropy_blade", Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRYING_OBSIDIAN, 12500),
            new Theme("viren", "lifewood_bow", Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.MOSS_BLOCK, 9000)
    };
    private static final Set<Integer> BUILT = new HashSet<>();
    private static GodBossEntity boss;
    private static ActionRunner runner;
    private static volatile int cameraId = -1;

    private ShowcaseCapture() {}

    private static boolean selected(String section) {
        return Arrays.asList(System.getProperty("runic_gods.showcase.sections", "bosses,weapons,gui,heroes").split(",")).contains(section);
    }

    static List<Scene> plan() {
        List<Scene> scenes = new ArrayList<>();
        scenes.add(new Scene("showcase: 1920x1080, clean presentation", mc -> {
            GLFW.glfwSetWindowTitle(mc.getWindow().getWindow(), "Runic Gods Showcase Capture");
            GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1920, 1080);
            mc.options.enableVsync().set(false);
            mc.options.fov().set(55); mc.options.fovEffectScale().set(0.0);
            mc.options.bobView().set(false); mc.options.gamma().set(.8);
            mc.options.guiScale().set(3); mc.resizeDisplay();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = true;
            mc.options.particles().set(ParticleStatus.ALL);
            mc.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            ConfigBatch.apply(RunicGodsConfig.CLIENT_SPEC, Map.of(
                    RunicGodsConfig.CLIENT.particleTier, ParticleTier.FULL,
                    RunicGodsConfig.CLIENT.trailsEnabled, true,
                    RunicGodsConfig.CLIENT.lodestoneParticlesEnabled, true,
                    RunicGodsConfig.CLIENT.screenShakeEnabled, false,
                    RunicGodsConfig.CLIENT.flashesEnabled, false,
                    RunicGodsConfig.CLIENT.codexLayout, CodexLayoutMode.SPREAD,
                    RunicGodsConfig.CLIENT.codexAutoCycle, false));
            server(mc, player -> {
                ServerLevel level = player.serverLevel();
                level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, player.getServer());
                level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, player.getServer());
                level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, player.getServer());
                level.getGameRules().getRule(GameRules.RULE_SENDCOMMANDFEEDBACK).set(false, player.getServer());
                level.setWeatherParameters(60000, 0, false, false);
                level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, player.getBoundingBox().inflate(128)).forEach(Entity::discard);
                player.getAbilities().flying = true; player.onUpdateAbilities();
                player.getInventory().clearContent();
            });
        }, 100));
        String filter = System.getProperty("runic_gods.showcase.gods", "all");
        for (int i = 0; i < THEMES.length; i++) {
            if (!filter.equals("all") && !Arrays.asList(filter.split(",")).contains(THEMES[i].god())) continue;
            if (selected("bosses")) bossScenes(scenes, i);
            if (selected("weapons")) weaponScenes(scenes, i);
        }
        if (selected("heroes")) groupPortrait(scenes);
        if (selected("living")) livingScenes(scenes);
        if (selected("video")) videoScenes(scenes);
        if (selected("gui")) gui(scenes);
        scenes.add(new Scene("showcase finished", mc -> {
            mc.setScreen(null); mc.setCameraEntity(mc.player); DivineVfxEngine.reset();
            log("complete");
        }, 5));
        return scenes;
    }

    private static void bossScenes(List<Scene> scenes, int i) {
        Theme theme = THEMES[i]; String id = theme.god(); double x = i * 64;
        scenes.add(new Scene("stage boss " + id, mc -> {
            resetView(mc);
            server(mc, p -> {
                stage(p, i); clearActors(p, x); p.removeAllEffects();
                boss = spawn(p.serverLevel(), id, new Vec3(x + .5, 64, .5), i % 2 == 0 ? -25 : 25);
                p.getAbilities().flying = false; p.onUpdateAbilities();
                p.teleportTo(x - (i == 5 ? 3 : 1), 64, 3.2); aim(p, boss.getEyePosition());
                p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.get(id(theme.weapon()))));
                camera(p.serverLevel(), new Vec3(x + (i % 2 == 0 ? 6.5 : -5.5), 69, 12), new Vec3(x, 65, 1));
            });
        }, 65));
        scenes.add(new Scene(id + " real action-runner warning", mc -> {
            useCamera(mc, new Vec3(x, 65, 1));
            server(mc, p -> {
            var actions = boss.getEncounterController().profile().actions();
            var action = actions.stream().filter(a -> a.id().getPath().matches(".*(shockwave|slow_zone|suppression_zone|wither_pulse|roots)$"))
                    .findFirst().orElse(actions.get(0));
            if (i == 5) {
                // Use Nyxara's real sequence opener, including its glyph announcement.
                boss.setTarget(p);
                var profile = boss.getEncounterController().profile();
                var context = boss.getEncounterController().context();
                profile.onEngage(context);
                action = Objects.requireNonNull(profile.selectAction(context));
            }
            runner = new ActionRunner(boss);
            runner.begin(action, p, action.telegraphTicks());
            log(id + " telegraph action=" + action.id() + " duration=" + action.telegraphTicks());
        }); }, 5));
        shot(scenes, "boss_" + id + "_telegraph", 2);
        scenes.add(new Scene(id + " transition", mc -> {
            mc.setCameraEntity(mc.player);
            server(mc, p -> {
            runner.cancel();
            view(p, new Vec3(x + (i % 2 == 0 ? 6.5 : -5.5), 69, 10.5), new Vec3(x + .5, 65, .5));
            boss.onFinalPhaseEntered(); boss.playAction("enrage_transition"); boss.playPhaseTransitionPresentation();
        }); }, 6));
        shot(scenes, "boss_" + id + "_enrage", 1);
        if (selected("heroes") && (i == 0 || i == 5 || i == 7)) {
            scenes.add(new Scene(id + " hero angle", mc -> server(mc, p ->
                    view(p, new Vec3(x - 4.5, 67.3, 8), new Vec3(x + .5, 65.3, .5))), 4));
            shot(scenes, "hero_" + id, 1);
        }
        scenes.add(new Scene(id + " defeat camera", mc -> server(mc, p ->
                view(p, new Vec3(x + 4.5, 68.6, 9), new Vec3(x + .5, 65, .5))), 35));
        scenes.add(new Scene(id + " actual defeat hook", mc -> server(mc, p -> {
            boss.setHealth(0); boss.die(p.damageSources().genericKill());
        }), 7));
        shot(scenes, "boss_" + id + "_defeat_early", 21);
        shot(scenes, "boss_" + id + "_defeat_rising", 25);
    }

    private static void weaponScenes(List<Scene> scenes, int i) {
        Theme theme = THEMES[i]; double x = i * 64;
        Vec3 focus = new Vec3(x + (i == 4 ? -3 : i == 1 ? 1.5 : 0), 65, 1);
        Vec3 eye = new Vec3(x + (i == 4 ? -.5 : i == 1 ? 2 : .5), i == 4 ? 67.2 : 68.5,
                i == 4 ? 6 : i == 1 ? 11.5 : 10);
        scenes.add(new Scene("stage weapon " + theme.god(), mc -> {
            resetView(mc); mc.player.getInventory().selected = 0;
            server(mc, p -> {
                stage(p, i); clearActors(p, x);
                p.getAbilities().flying = false; p.onUpdateAbilities();
                p.teleportTo(x - 3, 64, 1); aim(p, new Vec3(x + 2, 64 + p.getEyeHeight(), 1));
                p.setHealth(p.getMaxHealth()); p.removeAllEffects();
                p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
                p.getInventory().selected = 0;
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.get(id(theme.weapon()))));
                Husk victim = new Husk(EntityType.HUSK, p.serverLevel());
                victim.moveTo(x + 2, 64, 1, 90, 0); victim.setNoAi(true);
                victim.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                victim.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
                victim.setHealth(200);
                if (i != 4) p.serverLevel().addFreshEntity(victim); // Sanguine Pact is a self buff.
                // An ordinary pillar stops Rift Walk within the photographed courtyard.
                if (i == 1) {
                    fill(p.serverLevel(), (int) x + 6, 64, 1, (int) x + 6, 69, 1, Blocks.QUARTZ_PILLAR);
                    block(p.serverLevel(), (int) x + 6, 70, 1, Blocks.SEA_LANTERN);
                }
                camera(p.serverLevel(), eye, focus);
            });
        }, 45));
        scenes.add(new Scene("fixed spectator camera for " + theme.god(), mc -> {
            useCamera(mc, focus);
        }, 5));
        scenes.add(new Scene("use actual " + theme.weapon(), mc -> server(mc, p -> {
            p.setShiftKeyDown(i == 7);
            p.swing(InteractionHand.MAIN_HAND, true);
            var result = p.getMainHandItem().getItem().use(p.serverLevel(), p, InteractionHand.MAIN_HAND);
            p.setShiftKeyDown(false);
            log("weapon " + theme.weapon() + " result=" + result.getResult());
            if (!result.getResult().consumesAction()) throw new IllegalStateException("Showcase weapon did not execute");
        }), i == 7 ? 3 : 4));
        shot(scenes, "weapon_" + theme.god() + "_cast", 4);
        shot(scenes, "weapon_" + theme.god() + "_impact", 35);
        scenes.add(new Scene("restore player camera", ShowcaseCapture::resetView, 2));
    }

    private static void groupPortrait(List<Scene> scenes) {
        scenes.add(new Scene("eight avatars in the hall", mc -> {
            resetView(mc);
            server(mc, p -> {
                stage(p, 0); clearActors(p, 0);
                p.serverLevel().setDayTime(1000);
                for (int i = 0; i < THEMES.length; i++) spawn(p.serverLevel(), THEMES[i].god(), new Vec3(-10.5 + i * 3, 64, .5), 0);
                view(p, new Vec3(0, 68.5, 19), new Vec3(0, 65.2, 0));
            });
        }, 65));
        shot(scenes, "hero_pantheon", 5);
    }

    private static void gui(List<Scene> scenes) {
        scenes.add(new Scene("real patron HUD at the monument", mc -> {
            resetView(mc); mc.options.hideGui = false; mc.options.fov().set(65);
            mc.options.guiScale().set(3); mc.resizeDisplay(); mc.player.getInventory().selected = 8;
            server(mc, p -> {
                stage(p, 0); clearActors(p, 0); p.removeAllEffects();
                WorshipService.submit(WorshipRequest.bind(p, WorshipCause.ADMIN_COMMAND, id("aurex").toString()));
                WorshipService.submit(WorshipRequest.setFavor(p, WorshipCause.ADMIN_COMMAND, 42f));
                for (int i = 0; i < THEMES.length; i++) p.getInventory().setItem(i, new ItemStack(BuiltInRegistries.ITEM.get(id(THEMES[i].weapon()))));
                p.getInventory().setItem(8, new ItemStack(Items.GOLD_INGOT, 16)); p.getInventory().selected = 8;
                view(p, new Vec3(.5, 65.62, -4.7), new Vec3(1.7, 65.4, -7.5));
                p.getAbilities().flying = false; p.onUpdateAbilities();
            });
            mc.gui.getChat().clearMessages(false);
        }, 60));
        shot(scenes, "gui_patron_hud", 5);
        scenes.add(new Scene("prayer channel", mc -> server(mc, p -> {
            if (p.serverLevel().getBlockEntity(new BlockPos(0, 65, -8)) instanceof MonumentBlockEntity m)
                log("prayer=" + PrayerManager.startPrayer(p, m));
        }), 35));
        shot(scenes, "gui_prayer", 2);
        scenes.add(new Scene("status overview", mc -> {
            server(mc, PrayerManager::cancelPrayer);
            mc.player.connection.sendCommand("runic_gods status");
            mc.options.hideGui = true;
            mc.gui.getChat().clearMessages(false);
            mc.options.guiScale().set(3); mc.resizeDisplay();
        }, 20));
        shot(scenes, "gui_status", 4);
        scenes.add(new Scene("codex contents", mc -> {
            mc.options.guiScale().set(4); mc.resizeDisplay(); DivineCodexScreen.open();
            ((DivineCodexScreen) mc.screen).openForSnapshot("home", null, "");
        }, 20));
        shot(scenes, "gui_codex_contents", 4);
        scenes.add(new Scene("codex crafting", mc ->
                ((DivineCodexScreen) mc.screen).openForSnapshot("entry", id("locators"), ""), 10));
        shot(scenes, "gui_codex_crafting", 4);
        scenes.add(new Scene("codex patron reference", mc ->
                ((DivineCodexScreen) mc.screen).openForSnapshot("patron", id("aurex"), ""), 20));
        shot(scenes, "gui_codex_patron", 4);
        scenes.add(new Scene("presentation controls", mc -> {
            mc.options.guiScale().set(3); mc.resizeDisplay();
            mc.setScreen(new PresentationSettingsScreen(null));
            mc.screen.children().stream().filter(child -> child instanceof AbstractWidget w && w.getMessage().getString().equals("Effects"))
                    .findFirst().ifPresent(child -> {
                        AbstractWidget w = (AbstractWidget) child; mc.screen.mouseClicked(w.getX() + 4, w.getY() + 4, 0);
                    });
        }, 10));
        shot(scenes, "gui_display_settings", 4);
    }

    private static void livingScenes(List<Scene> scenes) {
        scenes.add(new Scene("living pantheon: Aurex Temple Sanctuary", mc -> {
            resetView(mc);
            server(mc, p -> {
                ServerLevel level = p.serverLevel();
                level.setDayTime(1500);
                BlockPos origin = new BlockPos(600, 61, 0);
                fill(level, 595, 60, -5, 624, 63, 26, Blocks.GRASS_BLOCK);
                fill(level, 595, 64, -5, 624, 80, 26, Blocks.AIR);
                level.getEntities(p, new AABB(590, 58, -10, 630, 84, 30), e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
                level.getStructureManager().get(id("temple_aurex")).ifPresent(t ->
                        t.placeInWorld(level, origin, origin,
                                new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(),
                                level.getRandom(), 2));
                var acolyte = ModEntities.DIVINE_ACOLYTE.get().create(level);
                if (acolyte != null) {
                    acolyte.configure("runic_gods:aurex", "runic_gods:order_aurex", null, null,
                            com.otectus.runic_gods.entity.DivineAcolyteEntity.Role.PRIEST);
                    acolyte.moveTo(607.5, 65.0, 9.5, -20.0f, 0.0f);
                    acolyte.setNoAi(true);
                    acolyte.setYBodyRot(-20.0f);
                    acolyte.setYHeadRot(-20.0f);
                    level.addFreshEntity(acolyte);
                }
                view(p, new Vec3(609.5, 69.8, 22.0), new Vec3(609.5, 65.5, 9.0));
            });
        }, 55));
        shot(scenes, "living_temple_aurex", 4);

        scenes.add(new Scene("living pantheon: Viren Roadside Shrine", mc -> {
            resetView(mc);
            server(mc, p -> {
                ServerLevel level = p.serverLevel();
                level.setDayTime(4500);
                BlockPos origin = new BlockPos(640, 63, 0);
                fill(level, 634, 62, -6, 654, 62, 16, Blocks.GRASS_BLOCK);
                fill(level, 634, 63, -6, 654, 76, 16, Blocks.AIR);
                level.getEntities(p, new AABB(632, 60, -8, 656, 78, 18), e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
                level.getStructureManager().get(id("shrine_viren")).ifPresent(t ->
                        t.placeInWorld(level, origin, origin,
                                new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(),
                                level.getRandom(), 2));
                var acolyte = ModEntities.DIVINE_ACOLYTE.get().create(level);
                if (acolyte != null) {
                    acolyte.configure("runic_gods:viren", "runic_gods:order_viren", null, null,
                            com.otectus.runic_gods.entity.DivineAcolyteEntity.Role.PRIEST);
                    acolyte.moveTo(641.8, 64.0, 4.4, -35.0f, 0.0f);
                    acolyte.setNoAi(true);
                    acolyte.setYBodyRot(-35.0f);
                    acolyte.setYHeadRot(-35.0f);
                    level.addFreshEntity(acolyte);
                }
                view(p, new Vec3(647.2, 66.2, 9.2), new Vec3(643.3, 64.8, 3.5));
            });
        }, 55));
        shot(scenes, "living_shrine_viren", 4);

        scenes.add(new Scene("living pantheon: Staged Ceremony and HUD", mc -> {
            resetView(mc);
            mc.options.hideGui = false;
            mc.options.fov().set(62);
            mc.options.guiScale().set(3);
            mc.resizeDisplay();
            server(mc, p -> {
                ServerLevel level = p.serverLevel();
                level.setDayTime(1500);
                BlockPos altarPos = new BlockPos(609, 65, 9);
                WorshipService.submit(WorshipRequest.bind(p, WorshipCause.ADMIN_COMMAND, "runic_gods:aurex"));
                WorshipService.submit(WorshipRequest.setFavor(p, WorshipCause.ADMIN_COMMAND, 45.0f));
                com.otectus.runic_gods.quest.DivineQuestManager.accept(p, id("pilgrimage_aurex"));
                var omen = com.otectus.runic_gods.data.RunicGodsDataManager.getOmens().get(id("omen_aurex"));
                if (omen != null) {
                    com.otectus.runic_gods.omen.OmenEventManager.trigger(p, omen, true);
                }
                p.getInventory().setItem(0, new ItemStack(com.otectus.runic_gods.registry.ModItems.WORLDSHAPER_HAMMER.get()));
                p.getInventory().setItem(1, new ItemStack(com.otectus.runic_gods.registry.ModItems.CEREMONIAL_INCENSE.get()));
                p.getInventory().setItem(2, new ItemStack(com.otectus.runic_gods.registry.ModItems.PILGRIM_LANTERN.get()));
                p.getInventory().setItem(3, new ItemStack(com.otectus.runic_gods.registry.ModItems.SANCTUARY_SCROLL.get()));
                p.getInventory().setItem(4, new ItemStack(com.otectus.runic_gods.registry.ModItems.ORDER_INSIGNIA.get()));
                p.getInventory().selected = 1;
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.teleportTo(609.5, 65.0, 12.2);
                aim(p, new Vec3(609.5, 65.8, 9.5));
                com.otectus.runic_gods.ceremony.CeremonyManager.begin(
                        p, altarPos, "runic_gods:aurex", new ItemStack(Items.GOLD_BLOCK), 120, null, null);
                com.otectus.runic_gods.capability.CapabilityHandler.syncToClient(p);
            });
            mc.gui.getChat().clearMessages(false);
        }, 40));
        shot(scenes, "living_ceremony_hud", 4);

        scenes.add(new Scene("living pantheon: Codex Sacred Sites", mc -> {
            mc.options.guiScale().set(4);
            mc.resizeDisplay();
            DivineCodexScreen.open();
            ((DivineCodexScreen) mc.screen).openForSnapshot("entry", id("sacred_sites"), "");
        }, 16));
        shot(scenes, "living_codex_sacred_sites", 4);
    }

    private static void videoScenes(List<Scene> scenes) {
        // Clip 1: Sacred Temple Sanctuary + Acolyte + Staged Ceremony with igniting braziers & HUD
        scenes.add(new Scene("video: sacred site ceremony setup", mc -> {
            resetView(mc);
            mc.options.hideGui = false;
            mc.options.fov().set(62);
            mc.options.guiScale().set(3);
            mc.resizeDisplay();
            server(mc, p -> {
                ServerLevel level = p.serverLevel();
                level.setDayTime(1500);
                BlockPos origin = new BlockPos(600, 61, 0);
                fill(level, 595, 60, -5, 624, 63, 26, Blocks.GRASS_BLOCK);
                fill(level, 595, 64, -5, 624, 80, 26, Blocks.AIR);
                level.getEntities(p, new AABB(590, 58, -10, 630, 84, 30), e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
                level.getStructureManager().get(id("temple_aurex")).ifPresent(t ->
                        t.placeInWorld(level, origin, origin,
                                new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(),
                                level.getRandom(), 2));
                var acolyte = ModEntities.DIVINE_ACOLYTE.get().create(level);
                if (acolyte != null) {
                    acolyte.configure("runic_gods:aurex", "runic_gods:order_aurex", null, null,
                            com.otectus.runic_gods.entity.DivineAcolyteEntity.Role.PRIEST);
                    acolyte.moveTo(607.5, 65.0, 9.5, -20.0f, 0.0f);
                    acolyte.setYBodyRot(-20.0f);
                    acolyte.setYHeadRot(-20.0f);
                    level.addFreshEntity(acolyte);
                }
                WorshipService.submit(WorshipRequest.bind(p, WorshipCause.ADMIN_COMMAND, "runic_gods:aurex"));
                WorshipService.submit(WorshipRequest.setFavor(p, WorshipCause.ADMIN_COMMAND, 320.0f));
                com.otectus.runic_gods.quest.DivineQuestManager.accept(p, id("pilgrimage_aurex"));
                var omen = com.otectus.runic_gods.data.RunicGodsDataManager.getOmens().get(id("omen_aurex"));
                if (omen != null) com.otectus.runic_gods.omen.OmenEventManager.trigger(p, omen, true);
                p.getInventory().setItem(0, new ItemStack(com.otectus.runic_gods.registry.ModItems.WORLDSHAPER_HAMMER.get()));
                p.getInventory().setItem(1, new ItemStack(com.otectus.runic_gods.registry.ModItems.CEREMONIAL_INCENSE.get()));
                p.getInventory().setItem(2, new ItemStack(com.otectus.runic_gods.registry.ModItems.PILGRIM_LANTERN.get()));
                p.getInventory().selected = 1;
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.teleportTo(609.5, 65.0, 12.6);
                aim(p, new Vec3(609.5, 65.9, 9.5));
                com.otectus.runic_gods.ceremony.CeremonyManager.begin(
                        p, new BlockPos(609, 65, 9), "runic_gods:aurex",
                        new ItemStack(Items.GOLD_BLOCK), 96, () -> {}, null);
                com.otectus.runic_gods.capability.CapabilityHandler.syncToClient(p);
            });
            mc.gui.getChat().clearMessages(false);
        }, 12));
        clipFrames(scenes, "ceremony", 46, 2);

        // Clip 2: Nyxara Avatar Encounter live telegraph, spell VFX, and phase transition
        scenes.add(new Scene("video: avatar encounter setup", mc -> {
            resetView(mc);
            server(mc, p -> {
                int i = 5;
                double x = i * 64;
                stage(p, i);
                clearActors(p, x);
                p.removeAllEffects();
                boss = spawn(p.serverLevel(), "nyxara", new Vec3(x + 0.5, 64, 0.5), 25);
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.teleportTo(x - 3, 64, 3.2);
                aim(p, boss.getEyePosition());
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(com.otectus.runic_gods.registry.ModItems.STAFF_OF_THE_VEIL.get()));
                camera(p.serverLevel(), new Vec3(x - 5.5, 69, 11.5), new Vec3(x, 65, 1));
            });
        }, 40));
        scenes.add(new Scene("video: avatar telegraph begin", mc -> {
            double x = 5 * 64;
            useCamera(mc, new Vec3(x, 65, 1));
            server(mc, p -> {
                boss.setTarget(p);
                var profile = boss.getEncounterController().profile();
                var ctx = boss.getEncounterController().context();
                profile.onEngage(ctx);
                var action = Objects.requireNonNull(profile.selectAction(ctx));
                runner = new ActionRunner(boss);
                runner.begin(action, p, action.telegraphTicks());
            });
        }, 2));
        clipFrames(scenes, "avatar", 22, 2);
        scenes.add(new Scene("video: avatar phase transition", mc -> server(mc, p -> {
            if (runner != null) runner.cancel();
            boss.onFinalPhaseEntered();
            boss.playAction("enrage_transition");
            boss.playPhaseTransitionPresentation();
        }), 2));
        clipFrames(scenes, "avatar_p2", 24, 2);

        // Clip 3: Attuned Divine Weapon (Worldshaper Hammer) right-click ability cast & impact
        scenes.add(new Scene("video: weapon setup", mc -> {
            resetView(mc);
            mc.options.hideGui = false;
            mc.options.guiScale().set(3);
            mc.resizeDisplay();
            server(mc, p -> {
                stage(p, 0);
                clearActors(p, 0);
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.teleportTo(-3, 64, 1);
                aim(p, new Vec3(2, 64 + p.getEyeHeight(), 1));
                ItemStack hammer = new ItemStack(com.otectus.runic_gods.registry.ModItems.WORLDSHAPER_HAMMER.get());
                p.getInventory().selected = 0;
                p.setItemInHand(InteractionHand.MAIN_HAND, hammer);
                com.otectus.runic_gods.item.DivineAttunement.tryAttune(p, hammer);
                Husk victim = new Husk(EntityType.HUSK, p.serverLevel());
                victim.moveTo(2, 64, 1, 90, 0);
                victim.setNoAi(true);
                victim.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
                victim.setHealth(200);
                p.serverLevel().addFreshEntity(victim);
                camera(p.serverLevel(), new Vec3(0.5, 68.5, 10.0), new Vec3(0.0, 65.0, 1.0));
            });
        }, 35));
        scenes.add(new Scene("video: weapon cast", mc -> {
            useCamera(mc, new Vec3(0.0, 65.0, 1.0));
            server(mc, p -> {
                p.swing(InteractionHand.MAIN_HAND, true);
                p.getMainHandItem().getItem().use(p.serverLevel(), p, InteractionHand.MAIN_HAND);
            });
        }, 2));
        clipFrames(scenes, "weapon", 36, 2);
        scenes.add(new Scene("video: restore camera", ShowcaseCapture::resetView, 2));
    }

    private static void clipFrames(List<Scene> scenes, String clipName, int frames, int stepTicks) {
        for (int f = 0; f < frames; f++) {
            shot(scenes, String.format("vid_%s_%03d", clipName, f), stepTicks);
        }
    }

    private static void stage(ServerPlayer p, int i) {
        Theme theme = THEMES[i]; int x = i * 64; ServerLevel level = p.serverLevel();
        p.teleportTo(x + .5, 68, 10); p.getAbilities().flying = true; p.onUpdateAbilities();
        level.setDayTime(theme.time());
        if (!BUILT.add(i)) return;
        fill(level, x - 16, 62, -15, x + 16, 62, 20, theme.trim());
        fill(level, x - 16, 63, -15, x + 16, 63, 20, theme.floor());
        fill(level, x - 15, 64, -14, x + 15, 71, -13, theme.trim());
        for (int side : new int[]{-1, 1}) {
            fill(level, x + side * 15, 64, -12, x + side * 15, 69, 12, theme.trim());
            for (int z = -10; z <= 10; z += 5) {
                fill(level, x + side * 14, 64, z, x + side * 14, 71, z, theme.trim());
                block(level, x + side * 14, 72, z, theme.accent());
            }
        }
        for (int column = -12; column <= 12; column += 6) {
            fill(level, x + column - 1, 64, -11, x + column + 1, 64, -10, theme.trim());
            fill(level, x + column, 65, -11, x + column, 71, -11, Blocks.CHISELED_STONE_BRICKS);
            fill(level, x + column - 1, 71, -11, x + column + 1, 71, -11, theme.accent());
            if (column < 12) {
                fill(level, x + column + 2, 65, -12, x + column + 4, 69, -12, theme.accent());
                fill(level, x + column + 1, 70, -11, x + column + 5, 70, -11, theme.trim());
            }
        }
        for (int dx = -12; dx <= 12; dx++) for (int z = -9; z <= 13; z++) {
            if (dx * dx + (z - 1) * (z - 1) > 100 && (dx + z) % 4 == 0) block(level, x + dx, 63, z, theme.trim());
            if (dx * dx + (z - 1) * (z - 1) <= 100)
                block(level, x + dx, 63, z, i == 3 ? Blocks.WHITE_CONCRETE : i == 1 ? Blocks.LIGHT_GRAY_CONCRETE
                        : i == 7 ? Blocks.GREEN_TERRACOTTA : Blocks.GRAY_CONCRETE);
        }
        for (int dx : new int[]{-9, 9}) for (int z : new int[]{-6, 7}) {
            fill(level, x + dx, 64, z, x + dx, 65, z, theme.trim());
            block(level, x + dx, 66, z, i == 4 ? Blocks.SOUL_LANTERN : Blocks.LANTERN);
        }
        for (int dx : new int[]{-8, 8}) for (int z : new int[]{-5, 7}) block(level, x + dx, 63, z, Blocks.SEA_LANTERN);
        fill(level, x - 1, 64, -9, x + 1, 64, -7, theme.trim());
        BlockPos monument = new BlockPos(x, 65, -8);
        level.setBlock(monument, MonumentBlock.stateFor(id(theme.god()), Direction.SOUTH), 3);
        if (level.getBlockEntity(monument) instanceof MonumentBlockEntity m) {
            m.initialize(p.getUUID(), p.getGameProfile().getName(), id(theme.god()).toString(), UUID.randomUUID(), UUID.randomUUID(), 1L);
        }
        if (i == 7) {
            for (int dx : new int[]{-11, 11}) for (int z : new int[]{-7, 3, 11}) {
                fill(level, x + dx, 64, z, x + dx, 68, z, Blocks.OAK_LOG);
                for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) for (int y = 68; y <= 70; y++)
                    if (a * a + b * b < 7) level.setBlock(new BlockPos(x + dx + a, y, z + b),
                            Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true), 3);
            }
            for (int a = -12; a <= 12; a++) for (int z = -9; z <= 12; z++) if (a * a + z * z > 64) {
                block(level, x + a, 63, z, Blocks.MOSS_BLOCK);
                if ((a * 7 + z * 3) % 11 == 0 && level.isEmptyBlock(new BlockPos(x + a, 64, z))) block(level, x + a, 64, z, Blocks.FERN);
            }
        }
    }

    private static GodBossEntity spawn(ServerLevel level, String god, Vec3 at, float yaw) {
        GodBossEntity entity = ModEntities.GOD_BOSS.get().create(level);
        if (entity == null) throw new IllegalStateException("No avatar entity");
        entity.moveTo(at.x, at.y, at.z, yaw, 0); entity.initializeForGod(id(god).toString()); entity.setNoAi(true);
        entity.setYBodyRot(yaw); entity.setYHeadRot(yaw); level.addFreshEntity(entity); return entity;
    }

    private static void clearActors(ServerPlayer p, double x) {
        p.serverLevel().getEntities(p, new AABB(x - 22, 62, -20, x + 22, 80, 23), e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
        boss = null; runner = null;
    }

    private static void camera(ServerLevel level, Vec3 eye, Vec3 focus) {
        ArmorStand camera = new ArmorStand(level, eye.x, eye.y, eye.z);
        camera.setInvisible(true); camera.setNoGravity(true);
        camera.setPos(eye.x, eye.y - camera.getEyeHeight(), eye.z); aim(camera, focus);
        level.addFreshEntity(camera); cameraId = camera.getId();
    }

    private static void useCamera(Minecraft mc, Vec3 focus) {
        Entity camera = mc.level.getEntity(cameraId);
        if (camera == null) throw new IllegalStateException("Showcase camera not tracked");
        aim(camera, focus); mc.setCameraEntity(camera);
    }

    private static void view(ServerPlayer p, Vec3 eye, Vec3 focus) {
        p.removeAllEffects();
        p.getAbilities().flying = true; p.onUpdateAbilities();
        p.teleportTo(eye.x, eye.y - p.getEyeHeight(), eye.z); aim(p, focus);
    }

    private static void aim(Entity entity, Vec3 focus) {
        Vec3 delta = focus.subtract(entity.getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, Math.sqrt(delta.x * delta.x + delta.z * delta.z)));
        entity.setYRot(yaw); entity.setXRot(pitch); entity.yRotO = yaw; entity.xRotO = pitch;
        if (entity instanceof LivingEntity living) {
            living.setYHeadRot(yaw); living.yHeadRotO = yaw; living.setYBodyRot(yaw); living.yBodyRotO = yaw;
        }
        if (entity instanceof ServerPlayer p) p.connection.teleport(p.getX(), p.getY(), p.getZ(), yaw, pitch);
    }

    private static void resetView(Minecraft mc) {
        mc.setScreen(null); mc.setCameraEntity(mc.player); mc.options.hideGui = true;
        mc.options.setCameraType(CameraType.FIRST_PERSON); mc.gui.getChat().clearMessages(false);
        DivineVfxEngine.reset(); BossFightScreenEffects.reset();
    }

    private static void fill(ServerLevel level, int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
        BlockState state = block.defaultBlockState();
        for (BlockPos p : BlockPos.betweenClosed(x1, y1, z1, x2, y2, z2)) level.setBlock(p, state, 3);
    }

    private static void block(ServerLevel level, int x, int y, int z, Block block) { level.setBlock(new BlockPos(x, y, z), block.defaultBlockState(), 3); }
    private static ResourceLocation id(String path) { return new ResourceLocation(RunicGodsMod.MODID, path); }
    private static void server(Minecraft mc, Consumer<ServerPlayer> action) {
        var server = mc.getSingleplayerServer(); UUID id = mc.player.getUUID();
        server.execute(() -> {
            try { action.accept(Objects.requireNonNull(server.getPlayerList().getPlayer(id))); }
            catch (RuntimeException error) { RunicGodsMod.LOGGER.error("SHOWCASE: server scene failed", error); }
        });
    }

    private static void shot(List<Scene> scenes, String name, int ticks) {
        scenes.add(new Scene("showcase screenshot " + name, mc -> {
            boolean allowAny = Boolean.getBoolean("rg.showcase.allow_any_size");
            if (!allowAny && (mc.getWindow().getWidth() != 1920 || mc.getWindow().getHeight() != 1080))
                throw new IllegalStateException("Showcase requires 1920x1080, got " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight());
            Screenshot.grab(mc.gameDirectory, "showcase_" + name + ".png", mc.getMainRenderTarget(), message -> log(name + ": " + message.getString()));
        }, ticks));
    }

    private static void log(String message) { RunicGodsMod.LOGGER.info("SHOWCASE: {}", message); }
}
