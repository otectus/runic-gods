package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.ceremony.CeremonyManager;
import com.otectus.runic_gods.content.InscribedSteleBlock;
import com.otectus.runic_gods.content.InscribedSteleBlockEntity;
import com.otectus.runic_gods.content.MonumentDeity;
import com.otectus.runic_gods.content.SacredAltarBlock;
import com.otectus.runic_gods.content.SacredAltarBlockEntity;
import com.otectus.runic_gods.content.SacredBrazierBlock;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.entity.DivineAcolyteEntity;
import com.otectus.runic_gods.item.ChallengeTokenItem;
import com.otectus.runic_gods.item.DivineAttunement;
import com.otectus.runic_gods.omen.OmenDefinition;
import com.otectus.runic_gods.omen.OmenEventManager;
import com.otectus.runic_gods.order.OrderStandingState;
import com.otectus.runic_gods.quest.DivineQuestDefinition;
import com.otectus.runic_gods.quest.DivineQuestManager;
import com.otectus.runic_gods.registry.ModBlocks;
import com.otectus.runic_gods.registry.ModEntities;
import com.otectus.runic_gods.registry.ModItems;
import com.otectus.runic_gods.site.SacredSiteRegistry;
import com.otectus.runic_gods.site.SacredSiteService;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * In-engine GameTests for Runic Gods 0.4.0: The Living Pantheon.
 * Exercises Sacred Sites, pilgrimages (aligned & unaffiliated), staged ceremonies
 * with brazier ignition and cancellation, standalone Temple Avatar summoning,
 * multi-stage Divine Quests with idempotent rewards, Omens, Temple Acolytes,
 * Divine Weapon reworks, and Weapon Attunement.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class LivingPantheonTests {

    private static final BlockPos CENTER = new BlockPos(5, 2, 5);
    private static final BlockPos PLAYER_POS = new BlockPos(4, 2, 5);

    private static SacredAltarBlockEntity placeAltar(GameTestHelper helper, BlockPos relPos,
                                                     String godId, SacredSiteRegistry.SiteKind kind) {
        helper.setBlock(relPos, SacredAltarBlock.stateFor(godId, Direction.NORTH, true));
        BlockPos abs = helper.absolutePos(relPos);
        SacredAltarBlockEntity altar = (SacredAltarBlockEntity) helper.getLevel().getBlockEntity(abs);
        helper.assertTrue(altar != null, "SacredAltarBlockEntity failed to attach");
        altar.configure(godId, kind, "Test " + kind.key());
        return altar;
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 240, batch = "living_pantheon_sites")
    public static void unaffiliatedAndDevoutPilgrimagesWorkSafely(GameTestHelper helper) {
        SacredAltarBlockEntity altar = placeAltar(helper, CENTER, "runic_gods:aurex", SacredSiteRegistry.SiteKind.SHRINE);
        BlockPos altarAbs = helper.absolutePos(CENTER);

        // 1. Unaffiliated traveller receives peaceful visitor respite and stays UNBOUND
        ServerPlayer visitor = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        SacredSiteService.interactAltar(visitor, helper.getLevel(), altarAbs, altar, InteractionHand.MAIN_HAND);

        helper.runAfterDelay(70, () -> {
            PlayerDivinityData visitorData = PlayerDivinityCapability.getOrCreate(visitor);
            helper.assertTrue(visitorData.getBlessingState() == BlessingState.UNBOUND,
                    "pilgrimage forced binding on an unaffiliated traveller");
            helper.assertTrue(visitorData.getPilgrimages().discoveredCount() >= 1,
                    "unaffiliated visitor did not discover the shrine");
            helper.assertTrue(visitor.hasEffect(MobEffects.REGENERATION),
                    "unaffiliated visitor did not receive traveller respite");

            // 2. Aligned devotee gains favor, order standing, and pilgrimage credit
            ServerPlayer devotee = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
            WorshipService.submit(WorshipRequest.bind(devotee, WorshipCause.BINDING, "runic_gods:aurex"));
            float before = PlayerDivinityCapability.getOrCreate(devotee).getFavor();
            SacredSiteService.interactAltar(devotee, helper.getLevel(), altarAbs, altar, InteractionHand.MAIN_HAND);

            helper.runAfterDelay(70, () -> {
                PlayerDivinityData devData = PlayerDivinityCapability.getOrCreate(devotee);
                helper.assertTrue(devData.getFavor() > before, "devout pilgrimage did not award favor");
                helper.assertTrue(devData.getOrders().standing("runic_gods:order_aurex") > 0,
                        "devout pilgrimage did not award order standing");

                // Repeated click immediately hits cooldown without starting another ceremony
                float afterFirst = devData.getFavor();
                SacredSiteService.interactAltar(devotee, helper.getLevel(), altarAbs, altar, InteractionHand.MAIN_HAND);
                helper.assertFalse(CeremonyManager.isPlayerInCeremony(devotee.getUUID()),
                        "pilgrimage cooldown failed to block immediate repeat ceremony");
                helper.assertTrue(Math.abs(devData.getFavor() - afterFirst) < 0.001f,
                        "pilgrimage cooldown failed to prevent immediate duplicate favor");

                visitor.discard();
                devotee.discard();
                helper.succeed();
            });
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 120, batch = "living_pantheon_ceremony")
    public static void stagedCeremonyIgnitesBraziersLocksAltarAndCompletes(GameTestHelper helper) {
        placeAltar(helper, CENTER, "runic_gods:viren", SacredSiteRegistry.SiteKind.SHRINE);
        BlockPos brazierRel = CENTER.offset(2, 0, 0);
        helper.setBlock(brazierRel, ModBlocks.SACRED_BRAZIER.get().defaultBlockState()
                .setValue(SacredBrazierBlock.LIT, false)
                .setValue(SacredBrazierBlock.DEITY, MonumentDeity.VIREN));

        BlockPos altarAbs = helper.absolutePos(CENTER);
        BlockPos brazierAbs = helper.absolutePos(brazierRel);

        ServerPlayer p1 = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        ServerPlayer p2 = GameTestSupport.mockServerPlayer(helper, CENTER.offset(-1, 0, 0));

        AtomicBoolean completed = new AtomicBoolean(false);
        boolean started = CeremonyManager.begin(p1, altarAbs, "runic_gods:viren",
                new ItemStack(Items.GOLDEN_APPLE), 10, () -> completed.set(true), null);
        helper.assertTrue(started, "staged ceremony failed to start");
        helper.assertTrue(CeremonyManager.isBusy(helper.getLevel().dimension(), altarAbs),
                "altar was not locked during active ceremony");

        // Second player cannot start a concurrent ceremony on the same altar
        boolean rivalStart = CeremonyManager.begin(p2, altarAbs, "runic_gods:viren",
                new ItemStack(Items.APPLE), 10, () -> {}, null);
        helper.assertFalse(rivalStart, "concurrent ceremony bypassed multiplayer altar lock");

        helper.runAfterDelay(15, () -> {
            helper.assertTrue(completed.get(), "staged ceremony did not invoke completion callback");
            helper.assertTrue(helper.getLevel().getBlockState(brazierAbs).getValue(SacredBrazierBlock.LIT),
                    "nearby Sacred Brazier was not ignited by staged ceremony");
            helper.assertFalse(CeremonyManager.isBusy(helper.getLevel().dimension(), altarAbs),
                    "altar lock lingered after ceremony completed");
            p1.discard();
            p2.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 120, batch = "living_pantheon_ceremony_cancel")
    public static void stagedCeremonyCancelsCleanlyOnMovement(GameTestHelper helper) {
        placeAltar(helper, CENTER, "runic_gods:meridian", SacredSiteRegistry.SiteKind.SHRINE);
        BlockPos altarAbs = helper.absolutePos(CENTER);
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);

        AtomicBoolean completed = new AtomicBoolean(false);
        AtomicBoolean cancelled = new AtomicBoolean(false);
        CeremonyManager.begin(player, altarAbs, "runic_gods:meridian",
                new ItemStack(Items.GOLD_INGOT), 30, () -> completed.set(true), () -> cancelled.set(true));

        // Walk far away on tick 3
        helper.runAfterDelay(3, () -> {
            BlockPos farPos = altarAbs.offset(14, 0, 0);
            player.moveTo(farPos.getX() + 0.5, farPos.getY(), farPos.getZ() + 0.5);
        });
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(cancelled.get(), "moving away did not cancel the ceremony");
            helper.assertFalse(completed.get(), "cancelled ceremony must never run completion");
            helper.assertFalse(CeremonyManager.isBusy(helper.getLevel().dimension(), altarAbs),
                    "altar stayed locked after cancellation");
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 160, batch = "living_pantheon_temple_summon")
    public static void templeSanctuarySummonsAvatarWithoutBattletowers(GameTestHelper helper) {
        SacredAltarBlockEntity altar = placeAltar(helper, CENTER, "runic_gods:khelr", SacredSiteRegistry.SiteKind.TEMPLE);
        BlockPos altarAbs = helper.absolutePos(CENTER);
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.BINDING, "runic_gods:khelr"));

        ItemStack token = ChallengeTokenItem.createForGod(new ResourceLocation(RunicGodsMod.MODID, "khelr"));
        player.setItemInHand(InteractionHand.MAIN_HAND, token);
        player.setShiftKeyDown(true);

        // Interact with consecrated Temple Sanctuary altar -> begins ceremony that summons Khelr's Avatar
        SacredSiteService.interactAltar(player, helper.getLevel(), altarAbs, altar, InteractionHand.MAIN_HAND);

        // Wait for default ceremony ticks (60) + margin
        helper.runAfterDelay(75, () -> {
            List<GodBossEntity> bosses = helper.getLevel().getEntitiesOfClass(
                    GodBossEntity.class, new AABB(altarAbs).inflate(20.0),
                    b -> "runic_gods:khelr".equals(b.getGodId()));
            helper.assertTrue(bosses.size() == 1,
                    "expected 1 Temple Sanctuary Avatar of Khelr, found " + bosses.size());

            // Clean up boss and arena record so subsequent tests start clean
            for (GodBossEntity boss : bosses) {
                boss.discard();
            }
            GodWorldState world = GodWorldState.get(helper.getLevel().getServer());
            world.arenasFor("runic_gods:khelr").stream()
                    .filter(a -> a.center().closerThan(altarAbs, 24.0))
                    .toList()
                    .forEach(a -> world.removeArena(a.arenaId()));
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 120, batch = "living_pantheon_quests")
    public static void multiStageDivineQuestCompletesWithIdempotentRewardAndOmenWorks(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.BINDING, "runic_gods:nyxara"));

        ResourceLocation questId = new ResourceLocation(RunicGodsMod.MODID, "pilgrimage_nyxara");
        helper.assertTrue(RunicGodsDataManager.getQuests().containsKey(questId),
                "pilgrimage_nyxara quest not loaded from datapack");

        DivineQuestManager.accept(player, questId);
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        helper.assertTrue(questId.toString().equals(data.getQuests().activeQuestId()),
                "quest failed to activate");

        // Stage 1: VISIT_SITE, Stage 2: READ_STELE, Stage 3: OFFER
        DivineQuestManager.onProgress(player, DivineQuestDefinition.StageType.VISIT_SITE, "runic_gods:nyxara", 1);
        helper.assertTrue(data.getQuests().stageIndex() == 1, "stage 1 did not advance");

        // Exercise real InscribedSteleBlock reading for stage 2
        BlockPos steleRel = CENTER.offset(1, 0, 0);
        helper.setBlock(steleRel, ModBlocks.INSCRIBED_STELE.get().defaultBlockState()
                .setValue(InscribedSteleBlock.DEITY, MonumentDeity.NYXARA));
        BlockPos steleAbs = helper.absolutePos(steleRel);
        InscribedSteleBlockEntity steleBe = (InscribedSteleBlockEntity) helper.getLevel().getBlockEntity(steleAbs);
        if (steleBe != null) steleBe.configure("runic_gods:nyxara", "shrine");
        SacredSiteService.readStele(player, helper.getLevel(), steleAbs, helper.getLevel().getBlockState(steleAbs), steleBe);
        helper.assertTrue(data.getQuests().stageIndex() == 2, "reading inscribed stele did not advance stage 2");

        DivineQuestManager.onProgress(player, DivineQuestDefinition.StageType.PERFORM_RITUAL, "runic_gods:nyxara", 1);
        helper.assertFalse(data.getQuests().hasActiveQuest(), "quest did not finish after final stage");
        helper.assertTrue(data.getQuests().isCompleted(questId.toString()), "completed quest not recorded");
        helper.assertTrue(data.getOrders().standing("runic_gods:order_nyxara") > 0,
                "quest completion did not award Order standing");

        // Exercise Divine Omen trigger
        OmenDefinition omen = RunicGodsDataManager.getOmens().get(new ResourceLocation(RunicGodsMod.MODID, "omen_nyxara"));
        helper.assertTrue(omen != null, "omen_nyxara not loaded from datapack");
        OmenEventManager.trigger(player, omen, true);
        helper.assertTrue("runic_gods:omen_nyxara".equals(data.getOmens().activeOmenId()),
                "omen trigger did not record active omen");

        // Exercise DivineAcolyteEntity NBT persistence
        DivineAcolyteEntity acolyte = helper.spawn(ModEntities.DIVINE_ACOLYTE.get(), CENTER);
        acolyte.configure("runic_gods:nyxara", "runic_gods:order_nyxara", null, null, DivineAcolyteEntity.Role.PRIEST);
        CompoundTag saved = new CompoundTag();
        acolyte.saveWithoutId(saved);
        acolyte.discard();
        DivineAcolyteEntity restored = ModEntities.DIVINE_ACOLYTE.get().create(helper.getLevel());
        restored.load(saved);
        helper.assertTrue("runic_gods:nyxara".equals(restored.getGodId()), "acolyte godId did not persist");
        helper.assertTrue(restored.getRole() == DivineAcolyteEntity.Role.PRIEST, "acolyte role did not persist");
        restored.discard();

        player.discard();
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "living_pantheon_weapons")
    public static void weaponReworksAndAttunementApplyCleanly(GameTestHelper helper) {
        GameTestSupport.whenArenaEntitiesReady(helper, () -> runWeaponReworksAndAttunement(helper));
    }

    private static void runWeaponReworksAndAttunement(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.BINDING, "runic_gods:aurex"));
        WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, 250.0f)); // Devout+

        // 1. Weapon Attunement unlocks Tier 1 while aligned, pauses when switching god
        ItemStack hammer = new ItemStack(ModItems.WORLDSHAPER_HAMMER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, hammer);
        boolean attuned = DivineAttunement.tryAttune(player, hammer);
        helper.assertTrue(attuned, "Devout worshipper failed to unlock Tier 1 weapon attunement");
        helper.assertTrue(DivineAttunement.activeTier(player, "runic_gods:aurex") == 1,
                "active attunement tier should be 1 while aligned");

        // 2. Aurex Worldshaper Hammer: Masterwork Tempering deals extra damage vs Iron Golem
        IronGolem golem = helper.spawn(EntityType.IRON_GOLEM, CENTER);
        float beforeHp = golem.getHealth();
        golem.hurt(helper.getLevel().damageSources().playerAttack(player), 10.0f);
        float dealt = beforeHp - golem.getHealth();
        helper.assertTrue(dealt > 12.5f,
                "Worldshaper Hammer Masterwork Tempering + Attunement should amplify damage vs constructs (dealt " + dealt + ")");
        golem.discard();

        // 3. Chronyx Chrono Rapier: Temporal Stagger applies Slowness & Mining Fatigue on 3rd hit
        ItemStack rapier = new ItemStack(ModItems.CHRONO_RAPIER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, rapier);
        Zombie mob = helper.spawn(EntityType.ZOMBIE, CENTER);
        mob.setHealth(mob.getMaxHealth());
        for (int i = 0; i < 3; i++) {
            mob.invulnerableTime = 0;
            rapier.hurtEnemy(mob, player);
        }
        helper.assertTrue(mob.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
                "Chrono Rapier 3rd hit did not apply Temporal Stagger Slowness");
        helper.assertTrue(mob.hasEffect(MobEffects.DIG_SLOWDOWN),
                "Chrono Rapier 3rd hit did not apply Temporal Stagger Mining Fatigue");
        mob.discard();

        // 4. Viren Lifewood Crossbow: Verdant Mend cleanses & heals a tamed ally hit by ensnaring_bolt
        ItemStack crossbow = new ItemStack(ModItems.LIFEWOOD_CROSSBOW.get());
        CrossbowItem.setCharged(crossbow, true);
        player.setItemInHand(InteractionHand.MAIN_HAND, crossbow);
        player.setShiftKeyDown(true);
        crossbow.getItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        List<AbstractArrow> bolts = helper.getLevel().getEntitiesOfClass(
                AbstractArrow.class, new AABB(helper.absolutePos(PLAYER_POS)).inflate(12.0),
                a -> a.getTags().contains("ensnaring_bolt"));
        helper.assertTrue(bolts.size() == 1, "expected 1 ensnaring_bolt");

        Wolf ally = helper.spawn(EntityType.WOLF, CENTER);
        ally.tame(player);
        ally.setHealth(4.0f);
        ally.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.POISON, 200, 0));
        ally.hurt(helper.getLevel().damageSources().arrow(bolts.get(0), player), 3.0f);
        helper.assertTrue(ally.getHealth() > 4.0f, "Verdant Mend did not heal tamed ally");
        helper.assertFalse(ally.hasEffect(MobEffects.POISON), "Verdant Mend did not cleanse Poison from tamed ally");

        bolts.forEach(AbstractArrow::discard);
        ally.discard();
        player.discard();
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 160, batch = "living_pantheon_all_deities")
    public static void allEightDeitiesHaveSitesQuestsOrdersOmensAndStandaloneSummons(GameTestHelper helper) {
        String[] gods = {"aurex", "chronyx", "khelr", "meridian", "mortyss", "nyxara", "umbriel", "viren"};
        for (String bare : gods) {
            String godId = "runic_gods:" + bare;
            helper.assertTrue(SacredSiteService.findDefinition(godId, SacredSiteRegistry.SiteKind.SHRINE) != null,
                    "missing Shrine sacred site definition for " + godId);
            helper.assertTrue(SacredSiteService.findDefinition(godId, SacredSiteRegistry.SiteKind.TEMPLE) != null,
                    "missing Temple sacred site definition for " + godId);
            helper.assertTrue(RunicGodsDataManager.getQuests().containsKey(
                    new ResourceLocation(RunicGodsMod.MODID, "pilgrimage_" + bare)),
                    "missing pilgrimage quest for " + godId);
            helper.assertTrue(RunicGodsDataManager.getOrders().containsKey(
                    new ResourceLocation(RunicGodsMod.MODID, "order_" + bare)),
                    "missing religious order for " + godId);
            helper.assertTrue(RunicGodsDataManager.getOmens().containsKey(
                    new ResourceLocation(RunicGodsMod.MODID, "omen_" + bare)),
                    "missing divine omen for " + godId);
        }
        // Verify standalone Temple summoning spawns a real Avatar for a second deity (Nyxara) and respects cooldowns
        SacredAltarBlockEntity altar = placeAltar(helper, CENTER, "runic_gods:nyxara", SacredSiteRegistry.SiteKind.TEMPLE);
        BlockPos altarAbs = helper.absolutePos(CENTER);
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.BINDING, "runic_gods:nyxara"));
        ItemStack token = ChallengeTokenItem.createForGod(new ResourceLocation(RunicGodsMod.MODID, "nyxara"));
        player.setItemInHand(InteractionHand.MAIN_HAND, token);
        player.setShiftKeyDown(true);
        SacredSiteService.interactAltar(player, helper.getLevel(), altarAbs, altar, InteractionHand.MAIN_HAND);

        helper.runAfterDelay(75, () -> {
            List<GodBossEntity> bosses = helper.getLevel().getEntitiesOfClass(
                    GodBossEntity.class, new AABB(altarAbs).inflate(20.0),
                    b -> "runic_gods:nyxara".equals(b.getGodId()));
            helper.assertTrue(bosses.size() == 1, "expected 1 Temple Avatar of Nyxara, found " + bosses.size());
            bosses.forEach(GodBossEntity::discard);
            GodWorldState world = GodWorldState.get(helper.getLevel().getServer());
            world.arenasFor("runic_gods:nyxara").stream()
                    .filter(a -> a.center().closerThan(altarAbs, 24.0))
                    .toList()
                    .forEach(a -> world.removeArena(a.arenaId()));
            player.discard();
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 120, batch = "living_pantheon_attunement_tiers")
    public static void allThreeAttunementTiersAndDeitySwitchingPauseResume(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.BINDING, "runic_gods:aurex"));
        WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, 1000.0f));

        // Discover an Aurex site and unlock Ascendant feat so all 3 tiers can be earned sequentially
        SacredAltarBlockEntity altar = placeAltar(helper, CENTER, "runic_gods:aurex", SacredSiteRegistry.SiteKind.TEMPLE);
        SacredSiteRegistry.Record site = SacredSiteService.ensureRegistered(helper.getLevel(), helper.absolutePos(CENTER), altar);
        helper.assertTrue(site != null, "failed to register Aurex site");
        SacredSiteService.recordDiscovery(player, GodWorldState.get(helper.getLevel().getServer()), site);

        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        data.getDevotion().mastery("runic_gods:aurex").unlockFeat(System.currentTimeMillis(), false);
        WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, 1000.0f));

        ItemStack hammer = new ItemStack(ModItems.WORLDSHAPER_HAMMER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, hammer);
        helper.assertTrue(DivineAttunement.tryAttune(player, hammer) && DivineAttunement.activeTier(player, "runic_gods:aurex") == 1,
                "Tier 1 Devoted attunement failed");
        helper.assertTrue(DivineAttunement.tryAttune(player, hammer) && DivineAttunement.activeTier(player, "runic_gods:aurex") == 2,
                "Tier 2 Exalted attunement failed");
        helper.assertTrue(DivineAttunement.tryAttune(player, hammer) && DivineAttunement.activeTier(player, "runic_gods:aurex") == 3,
                "Tier 3 Ascendant attunement failed");
        helper.assertFalse(DivineAttunement.tryAttune(player, hammer), "Tier 4 attunement must not exist");
        helper.assertTrue(hammer.hasTag() && hammer.getTag().getInt(DivineAttunement.TAG_ATTUNED_TIER) == 3,
                "tooltip tag did not reflect Tier 3");

        // Switch patron to Viren -> attunement pauses cleanly & tooltip tag clears without losing persisted unlock
        WorshipService.submit(WorshipRequest.unbind(player, WorshipCause.ADMIN_COMMAND));
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.BINDING, "runic_gods:viren"));
        helper.assertTrue(DivineAttunement.activeTier(player, "runic_gods:aurex") == 0,
                "attunement did not pause when switching patron");
        DivineAttunement.syncStackDisplay(player, hammer);
        helper.assertTrue(!hammer.hasTag() || !hammer.getTag().contains(DivineAttunement.TAG_ATTUNED_TIER),
                "tooltip tag did not clear after switching patron");

        // Return to Aurex -> Tier 3 immediately resumes without re-attuning
        WorshipService.submit(WorshipRequest.unbind(player, WorshipCause.ADMIN_COMMAND));
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.BINDING, "runic_gods:aurex"));
        helper.assertTrue(DivineAttunement.activeTier(player, "runic_gods:aurex") == 3,
                "Tier 3 attunement did not resume upon returning to Aurex");
        DivineAttunement.syncStackDisplay(player, hammer);
        helper.assertTrue(hammer.hasTag() && hammer.getTag().getInt(DivineAttunement.TAG_ATTUNED_TIER) == 3,
                "tooltip tag did not restore upon returning to Aurex");

        // Verify combined cooldown multiplier floor (>= 0.50f) prevents spam
        com.otectus.runic_gods.item.DivineCooldowns.startAbility(player, hammer, 200);
        int rem = com.otectus.runic_gods.item.DivineCooldowns.remainingTicks(player, hammer, 200);
        helper.assertTrue(rem >= 100 && rem <= 155,
                "expected Ascendant attuned cooldown within [100,155] ticks, got " + rem);

        player.discard();
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 160, batch = "living_pantheon_edge_cases")
    public static void ceremonyBreakAndDropTokenExploitBlockedSafely(GameTestHelper helper) {
        // 1. Replacing altar with stone mid-ceremony cancels safely without firing completion
        placeAltar(helper, CENTER, "runic_gods:chronyx", SacredSiteRegistry.SiteKind.SHRINE);
        BlockPos altarAbs = helper.absolutePos(CENTER);
        ServerPlayer p1 = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        AtomicBoolean completed = new AtomicBoolean(false);
        AtomicBoolean cancelled = new AtomicBoolean(false);
        CeremonyManager.begin(p1, altarAbs, "runic_gods:chronyx",
                new ItemStack(Items.CLOCK), 20, () -> completed.set(true), () -> cancelled.set(true));

        helper.runAfterDelay(3, () -> helper.setBlock(CENTER, net.minecraft.world.level.block.Blocks.STONE));
        helper.runAfterDelay(8, () -> {
            helper.assertTrue(cancelled.get(), "replacing altar block mid-ceremony did not cancel ceremony");
            helper.assertFalse(completed.get(), "replaced altar must never fire completion");
            helper.assertFalse(CeremonyManager.isBusy(helper.getLevel().dimension(), altarAbs), "altar remained locked");

            // 2. Dropping Challenge Token mid-temple-summon ceremony aborts summon cleanly (zero free bosses!)
            SacredAltarBlockEntity temple = placeAltar(helper, CENTER, "runic_gods:umbriel", SacredSiteRegistry.SiteKind.TEMPLE);
            WorshipService.submit(WorshipRequest.bind(p1, WorshipCause.BINDING, "runic_gods:umbriel"));
            ItemStack token = ChallengeTokenItem.createForGod(new ResourceLocation(RunicGodsMod.MODID, "umbriel"));
            p1.setItemInHand(InteractionHand.MAIN_HAND, token);
            p1.setShiftKeyDown(true);
            SacredSiteService.interactAltar(p1, helper.getLevel(), altarAbs, temple, InteractionHand.MAIN_HAND);
            // Strip token mid-ceremony (simulating dropping/moving token to chest)
            p1.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

            helper.runAfterDelay(70, () -> {
                List<GodBossEntity> bosses = helper.getLevel().getEntitiesOfClass(
                        GodBossEntity.class, new AABB(altarAbs).inflate(20.0),
                        b -> "runic_gods:umbriel".equals(b.getGodId()));
                helper.assertTrue(bosses.isEmpty(),
                        "dropping Challenge Token mid-ceremony spawned a free boss!");
                p1.discard();
                helper.succeed();
            });
        });
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "living_pantheon_settlement_dedup")
    public static void settlementPatronageAndSiteRegistrationDeduplicateAndPersist(GameTestHelper helper) {
        // Place a village bell POI next to a Sacred Altar and register the same site 5 times
        BlockPos bellRel = CENTER.offset(3, 0, 0);
        helper.setBlock(bellRel, net.minecraft.world.level.block.Blocks.BELL);
        SacredAltarBlockEntity altar = placeAltar(helper, CENTER, "runic_gods:meridian", SacredSiteRegistry.SiteKind.SHRINE);
        BlockPos altarAbs = helper.absolutePos(CENTER);

        var beforeOpt = com.otectus.runic_gods.order.SettlementFaithService.findAt(helper.getLevel(), altarAbs);
        int shrinesBefore = beforeOpt.map(com.otectus.runic_gods.order.SettlementFaithRegistry.Entry::recognizedShrines).orElse(0);
        int devotionBefore = beforeOpt.map(com.otectus.runic_gods.order.SettlementFaithRegistry.Entry::devotionScore).orElse(0);

        SacredSiteRegistry.Record first = SacredSiteService.ensureRegistered(helper.getLevel(), altarAbs, altar);
        helper.assertTrue(first != null, "first site registration returned null");
        var afterFirstOpt = com.otectus.runic_gods.order.SettlementFaithService.findAt(helper.getLevel(), altarAbs);
        helper.assertTrue(afterFirstOpt.isPresent(), "settlement near village bell was not recognized");
        var afterFirst = afterFirstOpt.get();
        helper.assertTrue(afterFirst.recognizedShrines() == shrinesBefore + 1
                        && afterFirst.devotionScore() == devotionBefore + 10
                        && afterFirst.recognizedSiteIds().contains(first.siteId().toString()),
                "first registration did not record exactly +1 shrine / +10 devotion");

        for (int i = 0; i < 4; i++) {
            SacredSiteRegistry.Record repeat = SacredSiteService.ensureRegistered(helper.getLevel(), altarAbs, altar);
            helper.assertTrue(repeat != null && repeat.siteId().equals(first.siteId()),
                    "repeated site registration minted a duplicate siteId");
        }

        // Verify settlement registry entry counts this site exactly once and survives NBT round-trip
        var entry = com.otectus.runic_gods.order.SettlementFaithService.findAt(helper.getLevel(), altarAbs).orElseThrow();
        helper.assertTrue(entry.recognizedShrines() == afterFirst.recognizedShrines()
                        && entry.devotionScore() == afterFirst.devotionScore(),
                "repeated altar registration inflated settlement counts: shrines=" + entry.recognizedShrines()
                        + " devotion=" + entry.devotionScore());

        CompoundTag saved = entry.save();
        var reloaded = com.otectus.runic_gods.order.SettlementFaithRegistry.Entry.load(saved);
        helper.assertTrue(reloaded != null && reloaded.recognizedSiteIds().contains(first.siteId().toString()),
                "settlement recognizedSiteIds did not round-trip through NBT");
        helper.setBlock(bellRel, net.minecraft.world.level.block.Blocks.AIR);
        helper.succeed();
    }
}
