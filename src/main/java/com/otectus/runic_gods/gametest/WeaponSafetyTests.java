package com.otectus.runic_gods.gametest;

import com.google.gson.JsonParser;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.item.DivineCooldowns;
import com.otectus.runic_gods.item.ability.AbilitySupport;
import com.otectus.runic_gods.item.ability.impl.SelfBuffAbility;
import com.otectus.runic_gods.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class WeaponSafetyTests {
    @GameTest(template = "gametest_arena", batch = "weapon_cooldown_persistence")
    public static void cooldownBlocksFreshStacksAndPlayerClones(GameTestHelper helper) {
        var player = GameTestSupport.mockServerPlayer(helper, new BlockPos(3, 2, 3));
        var stack = new ItemStack(ModItems.WORLDSHAPER_HAMMER.get());
        DivineCooldowns.start(player, stack, 480);
        player.getCooldowns().removeCooldown(stack.getItem());
        helper.assertTrue(DivineCooldowns.active(player, new ItemStack(stack.getItem()), 480),
                "A fresh weapon bypassed its wielder's saved cooldown");
        var clone = GameTestSupport.mockServerPlayer(helper, new BlockPos(3, 2, 3));
        DivineCooldowns.copy(player, clone);
        helper.assertTrue(DivineCooldowns.active(clone, new ItemStack(stack.getItem()), 480),
                "A player clone reset the saved cooldown");
        var recipient = GameTestSupport.mockServerPlayer(helper, new BlockPos(3, 2, 3));
        helper.assertTrue(DivineCooldowns.active(recipient, stack.copy(), 480),
                "Transferring a used weapon reset its cooldown");
        player.discard(); clone.discard(); recipient.discard(); helper.succeed();
    }

    @GameTest(template = "gametest_arena", batch = "weapon_body_collision")
    public static void movementSweepStopsAtBodyObstructions(GameTestHelper helper) {
        var player = GameTestSupport.mockServerPlayer(helper, new BlockPos(3, 2, 3));
        // A low block missed by an eye ray still obstructs the player's legs.
        helper.setBlock(new BlockPos(5, 2, 3), Blocks.STONE);
        Vec3 destination = AbilitySupport.safeDestination(helper.getLevel(), player, new Vec3(1, 0, 0), 6);
        helper.assertTrue(destination.x < helper.absolutePos(new BlockPos(5, 2, 3)).getX(),
                "Movement passed through a block below eye level");
        helper.assertTrue(helper.getLevel().noCollision(player, player.getBoundingBox().move(destination.subtract(player.position()))),
                "Destination intersects a collision shape");
        player.discard(); helper.succeed();
    }

    @GameTest(template = "gametest_arena", batch = "weapon_buff_expiry", timeoutTicks = 40)
    public static void sanguinePactExpiresWithoutInventoryTicks(GameTestHelper helper) {
        var player = GameTestSupport.mockServerPlayer(helper, new BlockPos(3, 2, 3));
        var stack = new ItemStack(ModItems.SOUL_SCYTHE.get());
        float before = player.getHealth();
        var parameters = JsonParser.parseString("""
                {"sacrifice_health":2,"nbt_flags":[{"key":"SanguinePact","duration_ticks":4}]}
                """).getAsJsonObject();
        helper.assertTrue(new SelfBuffAbility().execute(helper.getLevel(), player, stack, parameters), "Buff failed");
        helper.assertTrue(player.getHealth() == before - 2, "Health sacrifice was absorbed or waived");
        // Stack deliberately never enters inventory, representing an item stored in a container.
        helper.runAfterDelay(8, () -> {
            helper.assertTrue(com.otectus.runic_gods.util.ItemDataUtil.getDivineFlagLong(stack, "SanguinePact_expiry") <= DivineCooldowns.now(player),
                    "Stored item kept its temporary buff alive");
            player.discard(); helper.succeed();
        });
    }
}
