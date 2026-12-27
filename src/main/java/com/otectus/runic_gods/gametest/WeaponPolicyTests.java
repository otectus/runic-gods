package com.otectus.runic_gods.gametest;

import com.google.gson.JsonParser;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.item.DivineCooldowns;
import com.otectus.runic_gods.item.ability.AbilitySupport;
import com.otectus.runic_gods.item.ability.impl.DashAbility;
import com.otectus.runic_gods.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * RG-15: the one targeting policy and the failure contract every weapon
 * ability shares, and the Lifewood and Soul Scythe corrections.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class WeaponPolicyTests {

    private static final BlockPos PLAYER_POS = new BlockPos(3, 2, 12);

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "weapon_policy_targets")
    public static void abilitiesSpareAlliesBystandersAndProps(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        Villager villager = helper.spawn(EntityType.VILLAGER, new BlockPos(5, 2, 12));
        ArmorStand stand = helper.spawn(EntityType.ARMOR_STAND, new BlockPos(6, 2, 12));
        IronGolem golem = helper.spawn(EntityType.IRON_GOLEM, new BlockPos(7, 2, 12));
        Wolf wolf = helper.spawn(EntityType.WOLF, new BlockPos(8, 2, 12));
        wolf.setTame(true, true);
        wolf.setOwnerUUID(UUID.randomUUID());
        Cow cow = helper.spawn(EntityType.COW, new BlockPos(9, 2, 12));
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(10, 2, 12));
        helper.assertFalse(AbilitySupport.canHit(player, villager), "an ability may strike a villager");
        helper.assertFalse(AbilitySupport.canHit(player, stand), "an ability may strike an armor stand");
        helper.assertFalse(AbilitySupport.canHit(player, golem), "an ability may strike an iron golem");
        helper.assertFalse(AbilitySupport.canHit(player, wolf), "an ability may strike someone else's pet");
        helper.assertFalse(AbilitySupport.canHit(player, cow), "an ability may strike a grazing cow");
        helper.assertTrue(AbilitySupport.canHit(player, zombie), "an ability may not strike a zombie");
        helper.assertTrue(AbilitySupport.isAlly(player, villager), "a villager is not a support target");
        helper.assertFalse(AbilitySupport.isAlly(player, zombie), "a zombie counted as an ally");
        villager.discard(); stand.discard(); golem.discard(); wolf.discard(); cow.discard(); zombie.discard();
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "weapon_policy_dash")
    public static void aRefusedDashStrikesNothing(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        player.setYRot(-90f); // facing +X
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(5, 2, 12));
        zombie.setNoAi(true);
        float before = zombie.getHealth();
        UUID id = player.getUUID();
        Consumer<EntityTeleportEvent> refuse = event -> {
            if (event.getEntity().getUUID().equals(id)) event.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, EntityTeleportEvent.class, refuse);
        boolean used;
        try {
            used = new DashAbility().execute(helper.getLevel(), player, new ItemStack(ModItems.WARBLADE_OF_KHELR.get()),
                    JsonParser.parseString("{\"distance\":6,\"damage\":10,\"fire_seconds\":6}").getAsJsonObject());
        } finally {
            NeoForge.EVENT_BUS.unregister(refuse);
        }
        helper.assertFalse(used, "a dash a listener refused still counted as used");
        helper.assertTrue(zombie.getHealth() == before && !zombie.isOnFire(), "a refused dash struck the zombie");
        zombie.discard();
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "weapon_policy_lifesteal")
    public static void theSanguinePactHealsAtMostThreeHeartsASecond(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        ItemStack scythe = new ItemStack(ModItems.SOUL_SCYTHE.get());
        CompoundTag flags = new CompoundTag();
        flags.putLong("SanguinePact_expiry", DivineCooldowns.now(player) + 200L);
        com.otectus.runic_gods.util.ItemDataUtil.setDivineFlags(scythe, flags);
        player.setItemInHand(InteractionHand.MAIN_HAND, scythe);
        player.setHealth(4f);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(4, 2, 12));
        zombie.setNoAi(true);
        zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
        zombie.setHealth(200f);
        zombie.hurt(player.damageSources().playerAttack(player), 60f);
        zombie.invulnerableTime = 0;
        zombie.hurt(player.damageSources().playerAttack(player), 60f);
        helper.assertTrue(player.getHealth() <= 10.01f,
                "two big hits inside a second healed " + (player.getHealth() - 4f) + ", above the 6-per-second cap");
        helper.assertTrue(player.getHealth() > 4f, "the pact healed nothing");
        zombie.discard();
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "weapon_policy_support")
    public static void stormstrikeHealsAnAllyInsteadOfHarmingIt(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        Villager villager = helper.spawn(EntityType.VILLAGER, new BlockPos(6, 2, 12));
        villager.setHealth(10f);
        Arrow arrow = new Arrow(helper.getLevel(), player, new ItemStack(net.minecraft.world.item.Items.ARROW), null);
        arrow.addTag("stormstrike_arrow");
        villager.hurt(helper.getLevel().damageSources().arrow(arrow, player), 6f);
        helper.assertTrue(villager.getHealth() > 10f, "the support arrow harmed or failed to heal the villager: "
                + villager.getHealth());
        villager.discard();
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "weapon_policy_infinity")
    public static void infinityAloneCannotDrawTheLifewoodBow(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        ItemStack bow = new ItemStack(ModItems.LIFEWOOD_BOW.get());
        bow.enchant(helper.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.INFINITY), 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        player.gameMode.useItem(player, helper.getLevel(), bow, InteractionHand.MAIN_HAND);
        helper.assertFalse(player.isUsingItem(), "an Infinity bow drew with no arrow in the inventory");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "weapon_policy_failure")
    public static void anAbilityWithNoTargetCostsNothing(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        // "No target" must hold for the barrage's whole reach, which spans a neighbouring test's ground.
        helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                player.getBoundingBox().inflate(20), entity -> !(entity instanceof net.minecraft.world.entity.player.Player))
                .forEach(net.minecraft.world.entity.Entity::discard);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        ItemStack staff = new ItemStack(ModItems.STAFF_OF_THE_VEIL.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        player.gameMode.useItem(player, helper.getLevel(), staff, InteractionHand.MAIN_HAND);
        helper.assertFalse(DivineCooldowns.active(player, staff, 280), "a barrage with no target started its cooldown");
        helper.assertTrue(staff.getDamageValue() == 0, "a barrage with no target cost durability");
        helper.succeed();
    }
}
