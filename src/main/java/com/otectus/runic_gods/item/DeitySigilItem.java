package com.otectus.runic_gods.item;

import com.otectus.runic_gods.boss.BossSpawnAnimationHandler;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.util.ItemDataUtil;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.TowerAssignment;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class DeitySigilItem extends Item {

    private static final double SUMMON_RANGE = 48.0;

    public DeitySigilItem(Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.EPIC));
    }

    public static ItemStack createForGod(ResourceLocation godId) {
        ItemStack stack = new ItemStack(com.otectus.runic_gods.registry.ModItems.DEITY_SIGIL.get());
        ItemDataUtil.setGodIdRaw(stack, godId.toString());
        return stack;
    }

    @Nullable
    public static ResourceLocation getGodId(ItemStack stack) {
        String raw = ItemDataUtil.getGodIdRaw(stack);
        return raw != null ? ResourceLocation.tryParse(raw) : null;
    }

    private static Component godName(ResourceLocation godId) {
        return Component.translatable("god." + godId.getNamespace() + "." + godId.getPath());
    }

    @Override
    public Component getName(ItemStack stack) {
        ResourceLocation godId = getGodId(stack);
        if (godId == null) {
            return super.getName(stack);
        }
        return Component.translatable("item.runic_gods.deity_sigil.bound", godName(godId));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        ResourceLocation godId = getGodId(stack);
        if (godId != null) {
            tooltip.add(godName(godId).copy().withStyle(ChatFormatting.GOLD));
        }
        tooltip.add(Component.translatable("item.runic_gods.deity_sigil.tooltip")
                .withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (level.isClientSide()) {
            return InteractionResultHolder.success(stack);
        }

        if (player.isShiftKeyDown() && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                && com.otectus.runic_gods.monument.ritual.RitualRecall.tryUse(serverPlayer)) {
            return InteractionResultHolder.consume(stack);
        }

        if (!RunicGodsConfig.COMMON.sigilSummonEnabled.get()) {
            return refuse(player, stack, "disabled");
        }

        ResourceLocation godId = getGodId(stack);
        if (godId == null) {
            return refuse(player, stack, "unbound");
        }

        ServerLevel serverLevel = (ServerLevel) level;
        GodWorldState state = GodWorldState.get(serverLevel.getServer());
        String godIdKey = godId.toString();
        String dimension = serverLevel.dimension().location().toString();

        Optional<TowerAssignment> recordOpt = state.nearestArena(godIdKey, dimension, player.blockPosition())
                .filter(TowerAssignment::respawns);
        if (recordOpt.isEmpty()) {
            return refuse(player, stack, state.arenasFor(godIdKey).isEmpty() ? "no_tower" : "too_far");
        }

        TowerAssignment record = recordOpt.get();
        if (!isAtTower(player, record)) {
            return refuse(player, stack, "too_far");
        }
        if (record.bossAlive()) {
            return refuse(player, stack, "boss_alive");
        }

        Optional<UUID> bossUUID = BossSpawnAnimationHandler.beginSpawnSequence(serverLevel, record);
        if (bossUUID.isEmpty()) {
            return refuse(player, stack, "failed");
        }

        state.putArena(record.markAlive(bossUUID.get()));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                new com.otectus.runic_gods.compat.RunicGodsEvents.BossSpawnedEvent(
                        godIdKey, record.center()));

        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        serverLevel.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                SoundSource.PLAYERS, 1.0F, 0.8F);
        player.displayClientMessage(
                Component.translatable("message.runic_gods.sigil.summoned", godName(godId))
                        .withStyle(ChatFormatting.GOLD), true);
        return InteractionResultHolder.consume(stack);
    }

    private static boolean isAtTower(Player player, TowerAssignment record) {
        return record.bounds().isInside(player.blockPosition())
                || record.center().distSqr(player.blockPosition()) <= SUMMON_RANGE * SUMMON_RANGE;
    }

    private static InteractionResultHolder<ItemStack> refuse(Player player, ItemStack stack, String reason) {
        player.displayClientMessage(
                Component.translatable("message.runic_gods.sigil." + reason)
                        .withStyle(ChatFormatting.RED), true);
        return InteractionResultHolder.fail(stack);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
