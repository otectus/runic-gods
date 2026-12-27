package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.item.DivineCrossbowItem;
import com.otectus.runic_gods.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * The divine crossbow: previously shipped unregistered despite having a
 * live event-handler caller. Ability deadlines must not suppress native loading/drawing.
 *
 * The player here is {@link GameTestSupport#mockServerPlayer}, a directly
 * constructed {@code ServerPlayer} rather than the harness one, whose login dies
 * on a connection with no channel.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class DivineWeaponTests {

    private static final BlockPos PLAYER_POS = new BlockPos(3, 2, 3);
    private static final BlockPos TARGET_POS = new BlockPos(5, 2, 3);

    /** Everything scoped to this arena, so a neighbouring test's entities cannot answer. */
    private static AABB arena(GameTestHelper helper) {
        return new AABB(helper.absolutePos(PLAYER_POS)).inflate(12.0);
    }

    /**
     * The registered crossbow's ensnaring shot still reaches
     * the successful-damage handler through the Forge bus.
     */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "divine_crossbow")
    public static void ensnaringBoltReachesTheImpactHandler(GameTestHelper helper) {
        helper.assertTrue(ModItems.LIFEWOOD_CROSSBOW.get() instanceof DivineCrossbowItem,
                "the divine crossbow is not registered");

        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        ItemStack crossbow = new ItemStack(ModItems.LIFEWOOD_CROSSBOW.get());
        crossbow.set(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES,
                net.minecraft.world.item.component.ChargedProjectiles.of(new ItemStack(net.minecraft.world.item.Items.ARROW)));
        player.setItemInHand(InteractionHand.MAIN_HAND, crossbow);
        player.setShiftKeyDown(true);

        crossbow.getItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);

        List<AbstractArrow> bolts = helper.getLevel().getEntitiesOfClass(
                AbstractArrow.class, arena(helper), a -> a.getTags().contains("ensnaring_bolt"));
        helper.assertTrue(bolts.size() == 1, "the ensnaring shot fired " + bolts.size() + " bolts");

        // A pig, not a zombie: the undead are immune to poison, which would make
        // the second half of this assertion prove nothing.
        Pig target = helper.spawn(EntityType.PIG, TARGET_POS);
        NeoForge.EVENT_BUS.post(new ProjectileImpactEvent(
                bolts.get(0), new EntityHitResult(target)));
        helper.assertFalse(target.hasEffect(MobEffects.POISON), "impact before successful damage applied poison");
        target.hurt(helper.getLevel().damageSources().arrow(bolts.get(0), player), 3);

        assertEffect(helper, target, "root");
        helper.assertTrue(target.hasEffect(MobEffects.POISON), "the bolt did not poison its target");
        helper.assertTrue(com.otectus.runic_gods.item.DivineCooldowns.active(player, crossbow, 320),
                "the ability did not start a persisted cooldown");
        helper.assertFalse(player.getCooldowns().isOnCooldown(ModItems.LIFEWOOD_CROSSBOW.get()),
                "the ability cooldown blocks the native crossbow loading/firing pipeline");

        // The stored charge has to go with the charge flag, or a reload duplicates it.
        helper.assertFalse(CrossbowItem.isCharged(crossbow), "the crossbow stayed charged");
        helper.assertTrue(crossbow.getOrDefault(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES,
                        net.minecraft.world.item.component.ChargedProjectiles.EMPTY).isEmpty(),
                "the fired charge was left on the stack");

        bolts.get(0).discard();
        target.discard();
        player.discard();
        helper.succeed();
    }

    private static void assertEffect(GameTestHelper helper, LivingEntity target, String what) {
        var root = target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        helper.assertTrue(root != null && root.getAmplifier() == 127,
                "the bolt did not " + what + " its target");
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 100, batch = "divine_ranged_native")
    public static void normalRangedUsePassesNativeCooldownGate(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        // Keep ammunition outside the selected slot, which each weapon replaces.
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(net.minecraft.world.item.Items.ARROW, 8));
        for (var item : List.of(ModItems.LIFEWOOD_BOW.get(), ModItems.LIFEWOOD_CROSSBOW.get())) {
            ItemStack stack = new ItemStack(item);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            player.setShiftKeyDown(false);
            com.otectus.runic_gods.item.DivineCooldowns.start(player, stack, 240);
            helper.assertTrue(com.otectus.runic_gods.item.DivineCooldowns.active(player, stack, 240),
                    "the ranged special has no persisted deadline");
            var result = player.gameMode.useItem(player, helper.getLevel(), stack, InteractionHand.MAIN_HAND);
            helper.assertTrue(result.consumesAction() && player.isUsingItem(),
                    "the native server useItem path blocked normal ranged draw/loading during ability cooldown");
            player.stopUsingItem();
        }
        player.discard();
        helper.succeed();
    }
}
