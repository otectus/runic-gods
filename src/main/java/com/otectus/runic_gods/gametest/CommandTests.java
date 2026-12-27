package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.content.MonumentBlock;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.registry.ModItems;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * RG-15: the command surface. A player without operator rights reaches every
 * public command and none of the operator ones; the commands act through the
 * same services as the gestures.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class CommandTests {

    private static final BlockPos AT = new BlockPos(12, 2, 12);
    private static final ResourceLocation AUREX = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "aurex");

    private static int run(ServerPlayer player, String command) {
        CommandSourceStack source = player.createCommandSourceStack().withSuppressedOutput().withPermission(0);
        try {
            return player.getServer().getCommands().getDispatcher().execute(command, source);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            return 0;
        }
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "commands_public")
    public static void aPlayerReachesThePublicCommandsAndNotTheOperatorOnes(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, AT);
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.ADMIN_COMMAND, AUREX.toString()));
        WorshipService.submit(WorshipRequest.setFavor(player, WorshipCause.ADMIN_COMMAND, 40f));

        for (String command : new String[]{"runic_gods help", "runic_gods gods", "runic_gods god runic_gods:aurex",
                "runic_gods offerings", "runic_gods devotion", "runic_gods trials status", "runic_gods title",
                "runic_gods atone", "runic_gods rewards", "runic_gods status"}) {
            helper.assertTrue(run(player, command) > 0, "/" + command + " failed for a player");
        }
        helper.assertTrue(run(player, "runic_gods admin config effective") == 0, "a player reached an operator command");
        helper.assertTrue(run(player, "runic_gods setfavor 90") == 0, "a player set their own favor");
        helper.assertTrue(Math.abs(PlayerDivinityCapability.getOrCreate(player).getFavor() - 40f) < 0.5f,
                "the refused operator command changed favor");
        helper.succeed();
    }

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "commands_actions")
    public static void publicCommandsActThroughTheServices(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, AT);
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.ADMIN_COMMAND, AUREX.toString()));
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);

        helper.assertTrue(run(player, "runic_gods codex") > 0, "the codex command gave nothing");
        helper.assertTrue(player.getInventory().hasAnyMatching(stack -> stack.is(ModItems.DIVINE_CODEX.get())),
                "no codex in the inventory");
        helper.assertTrue(run(player, "runic_gods codex") == 0, "a second codex was handed out");

        helper.assertTrue(run(player, "runic_gods ritual option edict vigil") > 0
                && "vigil".equals(data.getRituals().option("edict")), "the ritual option was not set");
        run(player, "runic_gods ritual option edict nonsense");
        helper.assertTrue("vigil".equals(data.getRituals().option("edict")), "an invalid option replaced a valid one");

        BlockPos at = helper.absolutePos(new BlockPos(9, 2, 12));
        helper.getLevel().setBlock(at, MonumentBlock.stateFor(AUREX, Direction.EAST), 3);
        MonumentBlockEntity monument = (MonumentBlockEntity) helper.getLevel().getBlockEntity(at);
        monument.initialize(player.getUUID(), "gametest", AUREX.toString(), UUID.randomUUID(), UUID.randomUUID(), 1L);
        data.setHomeMonument(new PlayerDivinityData.HomeMonument(monument.getMonumentId(),
                helper.getLevel().dimension().location().toString(), at, monument.getBindingId()));
        helper.assertTrue(run(player, "runic_gods monument access faith") > 0
                && monument.getAccessMode() == MonumentBlockEntity.AccessMode.FAITH, "the access mode was not set");
        helper.getLevel().removeBlock(at, false);
        helper.succeed();
    }
}
