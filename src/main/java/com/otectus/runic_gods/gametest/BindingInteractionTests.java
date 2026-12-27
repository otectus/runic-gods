package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.content.MonumentBlock;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.content.MonumentDeity;
import com.otectus.runic_gods.content.RuneItem;
import com.otectus.runic_gods.item.DeitySigilItem;
import com.otectus.runic_gods.monument.PendingConfirmation;
import com.otectus.runic_gods.registry.ModBlocks;
import com.otectus.runic_gods.registry.ModItems;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Binding through the route a real client takes.
 *
 * A vanilla client right-clicking an armor stand sends only the precise-hit
 * interact packet: the stand consumes the click client-side before the plain
 * interact packet the rune's item hook needs would be sent. These tests feed
 * that exact packet through the server's own packet handler, so the whole
 * dispatch - reach check, Forge event, stand handler - runs as it does in play.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class BindingInteractionTests {

    private static final BlockPos STAND_POS = new BlockPos(3, 2, 3);
    private static final BlockPos PLAYER_POS = new BlockPos(4, 2, 3);
    private static final ResourceLocation AUREX = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "aurex");
    private static final ResourceLocation VIREN = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "viren");

    /** The precise-hit packet binds, spends one rune and turns the stand into a monument. */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "binding_precise_hit")
    public static void preciseHitPacketBindsAnEmptyStand(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        ItemStack runes = RuneItem.createForGod(AUREX);
        runes.setCount(3);
        player.setItemInHand(InteractionHand.MAIN_HAND, runes);
        ArmorStand stand = spawnStand(helper);

        sendPreciseHit(player, stand, InteractionHand.MAIN_HAND);

        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        helper.assertTrue(AUREX.toString().equals(data.getChosenGodId()),
                "the precise-hit route did not bind; chosen god is " + data.getChosenGodId());
        helper.assertTrue(data.getBlessingState() == BlessingState.ACTIVE, "binding left the player " + data.getBlessingState());
        helper.assertTrue(player.getMainHandItem().getCount() == 2,
                "binding spent " + (3 - player.getMainHandItem().getCount()) + " runes instead of one");
        helper.assertTrue(stand.isRemoved(), "the armor stand survived the binding");
        BlockPos monumentPos = helper.absolutePos(STAND_POS);
        helper.assertTrue(helper.getLevel().getBlockEntity(monumentPos) instanceof MonumentBlockEntity monument
                        && AUREX.toString().equals(monument.getGodId())
                        && player.getUUID().equals(monument.getOwner()),
                "no owned aurex monument stands where the stand was");
        helper.assertTrue(helper.getLevel().getBlockState(monumentPos).getValue(MonumentBlock.DEITY) == MonumentDeity.AUREX,
                "the monument does not carry its god's carving");
        helper.assertTrue(data.getHomeMonument() != null && data.getHomeMonument().pos().equals(monumentPos),
                "the binding did not record its home monument");
        player.discard();
        helper.succeed();
    }

    /** Both interaction routes arriving for one click commit once. */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "binding_double_route")
    public static void doubledPacketsCommitOnce(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        ItemStack runes = RuneItem.createForGod(AUREX);
        runes.setCount(4);
        player.setItemInHand(InteractionHand.MAIN_HAND, runes);
        ArmorStand stand = spawnStand(helper);

        sendPreciseHit(player, stand, InteractionHand.MAIN_HAND);
        // A second stand at the same spot would be a second monument; the plain
        // packet for the same click must not reach a second binding either.
        player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(
                stand, false, InteractionHand.MAIN_HAND));

        helper.assertTrue(player.getMainHandItem().getCount() == 3,
                "a doubled click spent " + (4 - player.getMainHandItem().getCount()) + " runes");
        player.discard();
        helper.succeed();
    }

    /** An equipped stand is refused and keeps every item; the rune is not spent. */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "binding_equipped")
    public static void equippedStandIsRefusedIntact(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        player.setItemInHand(InteractionHand.MAIN_HAND, RuneItem.createForGod(AUREX));
        ArmorStand stand = spawnStand(helper);
        stand.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));

        sendPreciseHit(player, stand, InteractionHand.MAIN_HAND);

        helper.assertFalse(stand.isRemoved(), "an equipped stand was consumed");
        helper.assertTrue(stand.getItemBySlot(EquipmentSlot.HEAD).is(Items.DIAMOND_HELMET),
                "the stand lost its helmet");
        helper.assertTrue(player.getMainHandItem().getItem() instanceof RuneItem,
                "the rune was spent on a refused binding");
        helper.assertTrue(PlayerDivinityCapability.getOrCreate(player).getChosenGodId() == null,
                "a refused binding still bound the player");
        helper.assertFalse(helper.getLevel().getBlockState(helper.absolutePos(STAND_POS)).is(ModBlocks.MONUMENT.get()),
                "a refused binding still raised a monument");
        stand.discard();
        player.discard();
        helper.succeed();
    }

    /** A marker stand is decorative and refused. */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "binding_marker")
    public static void markerStandIsRefused(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        player.setItemInHand(InteractionHand.MAIN_HAND, RuneItem.createForGod(AUREX));
        ArmorStand stand = spawnStand(helper);
        CompoundTag tag = new CompoundTag();
        stand.addAdditionalSaveData(tag);
        tag.putBoolean("Marker", true);
        stand.readAdditionalSaveData(tag);

        // A marker has no hitbox a client could aim at, so the shared transaction
        // is driven directly - a command or automation can still reach it.
        com.otectus.runic_gods.binding.BindingService.Outcome outcome =
                com.otectus.runic_gods.binding.BindingService.bind(player, stand, InteractionHand.MAIN_HAND);

        helper.assertTrue(outcome.failure() == com.otectus.runic_gods.binding.BindingService.Failure.STAND_MARKER,
                "a marker stand was not refused as a marker: " + outcome.failure());
        helper.assertTrue(player.getMainHandItem().getItem() instanceof RuneItem, "the rune was spent on a marker");
        stand.discard();
        player.discard();
        helper.succeed();
    }

    /** Binding to a second god is refused while the first binding stands. */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "binding_other_god")
    public static void boundPlayerCannotBindAnotherGod(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.ADMIN_COMMAND, VIREN.toString()));
        player.setItemInHand(InteractionHand.MAIN_HAND, RuneItem.createForGod(AUREX));
        ArmorStand stand = spawnStand(helper);

        sendPreciseHit(player, stand, InteractionHand.MAIN_HAND);

        helper.assertTrue(VIREN.toString().equals(PlayerDivinityCapability.getOrCreate(player).getChosenGodId()),
                "binding a second god replaced the first");
        helper.assertFalse(stand.isRemoved(), "a refused binding consumed the stand");
        stand.discard();
        player.discard();
        helper.succeed();
    }

    /** A matching rune raises a replacement monument without touching favor. */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "binding_replacement")
    public static void replacementMonumentKeepsFavor(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.ADMIN_COMMAND, AUREX.toString()));
        WorshipService.submit(WorshipRequest.addFavor(player, WorshipCause.ADMIN_COMMAND, 20.0f));
        float favor = PlayerDivinityCapability.getOrCreate(player).getFavor();
        player.setItemInHand(InteractionHand.MAIN_HAND, RuneItem.createForGod(AUREX));
        ArmorStand stand = spawnStand(helper);

        sendPreciseHit(player, stand, InteractionHand.MAIN_HAND);

        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        helper.assertTrue(stand.isRemoved(), "the replacement monument was not raised");
        helper.assertTrue(Math.abs(data.getFavor() - favor) < 0.001f,
                "a replacement monument changed favor from " + favor + " to " + data.getFavor());
        helper.assertTrue(AUREX.toString().equals(data.getChosenGodId()), "the replacement changed the binding");
        player.discard();
        helper.succeed();
    }

    /** Creative binding keeps the rune; survival spends it. */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "binding_creative")
    public static void creativeBindingKeepsTheRune(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        player.setGameMode(GameType.CREATIVE);
        player.setItemInHand(InteractionHand.MAIN_HAND, RuneItem.createForGod(AUREX));
        ArmorStand stand = spawnStand(helper);

        sendPreciseHit(player, stand, InteractionHand.MAIN_HAND);

        helper.assertTrue(stand.isRemoved(), "creative binding did not raise the monument");
        helper.assertTrue(player.getMainHandItem().getItem() instanceof RuneItem,
                "creative binding consumed the rune");
        player.discard();
        helper.succeed();
    }

    /** A stand standing in water leaves the water and the rune exactly as they were. */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "binding_water")
    public static void standInWaterIsRefusedWithoutChanges(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        player.setItemInHand(InteractionHand.MAIN_HAND, RuneItem.createForGod(AUREX));
        helper.setBlock(STAND_POS, Blocks.WATER);
        helper.setBlock(STAND_POS.above(), Blocks.WATER);
        ArmorStand stand = spawnStand(helper);

        sendPreciseHit(player, stand, InteractionHand.MAIN_HAND);

        helper.assertTrue(helper.getLevel().getBlockState(helper.absolutePos(STAND_POS)).is(Blocks.WATER),
                "the water under a refused binding was replaced");
        helper.assertFalse(stand.isRemoved(), "a refused binding consumed the stand");
        helper.assertTrue(player.getMainHandItem().getItem() instanceof RuneItem, "the rune was spent");
        stand.discard();
        player.discard();
        helper.succeed();
    }

    /**
     * Sneak-use with a matching sigil reaches the monument's ritual gesture
     * rather than the sigil's own rematch. Vanilla skips a block's use while
     * the player sneaks with an item; the monument opts back in.
     */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 100, batch = "monument_sneak_sigil")
    public static void sneakSigilReachesTheMonument(GameTestHelper helper) {
        ServerPlayer player = GameTestSupport.mockServerPlayer(helper, PLAYER_POS);
        WorshipService.submit(WorshipRequest.bind(player, WorshipCause.ADMIN_COMMAND, AUREX.toString()));
        WorshipService.submit(WorshipRequest.addFavor(player, WorshipCause.ADMIN_COMMAND, 20.0f));
        BlockPos monumentPos = helper.absolutePos(STAND_POS);
        helper.getLevel().setBlock(monumentPos, MonumentBlock.stateFor(AUREX, Direction.NORTH), 3);
        MonumentBlockEntity monument = (MonumentBlockEntity) helper.getLevel().getBlockEntity(monumentPos);
        monument.initialize(player.getUUID(), "gametest", AUREX.toString(), java.util.UUID.randomUUID(),
                java.util.UUID.randomUUID(), 1L);
        ItemStack sigil = DeitySigilItem.createForGod(AUREX);
        player.setItemInHand(InteractionHand.MAIN_HAND, sigil);
        // Aurex's Initiate ritual tempers the offhand workpiece with its own material.
        ItemStack workpiece = new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE);
        workpiece.setDamageValue(50);
        player.setItemInHand(InteractionHand.OFF_HAND, workpiece);
        player.getInventory().add(new ItemStack(net.minecraft.world.item.Items.IRON_INGOT));
        player.setShiftKeyDown(true);

        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(monumentPos), Direction.EAST, monumentPos, false);
        player.gameMode.useItemOn(player, helper.getLevel(), sigil, InteractionHand.MAIN_HAND, hit);

        helper.assertTrue(PendingConfirmation.hasPending(player.getUUID(),
                        PendingConfirmation.MonumentToken.of(helper.getLevel(), monument),
                        PendingConfirmation.Action.ABILITY),
                "sneak-use with the sigil never reached the monument's ritual preview");
        helper.assertTrue(player.getMainHandItem().is(ModItems.DEITY_SIGIL.get()), "the sigil was consumed");
        player.discard();
        helper.succeed();
    }

    private static ArmorStand spawnStand(GameTestHelper helper) {
        ArmorStand stand = EntityType.ARMOR_STAND.create(helper.getLevel());
        Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(STAND_POS));
        stand.moveTo(pos.x, pos.y, pos.z, 0.0f, 0.0f);
        helper.getLevel().addFreshEntity(stand);
        return stand;
    }

    /** The packet a vanilla client sends for a right-click on an armor stand. */
    private static void sendPreciseHit(ServerPlayer player, ArmorStand stand, InteractionHand hand) {
        Vec3 local = new Vec3(0.0, 1.0, 0.0);
        player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(
                stand, false, hand, local));
    }
}
