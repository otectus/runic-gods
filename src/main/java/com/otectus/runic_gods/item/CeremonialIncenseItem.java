package com.otectus.runic_gods.item;

import com.otectus.runic_gods.vfx.CosmeticBursts;
import com.otectus.runic_gods.vfx.CosmeticCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Ceremonial Incense: lit before prayer, offerings, or rituals to fragrance an altar,
 * ignite nearby sacred braziers, and grant a +25% devotional resonance boost to the
 * next completed prayer or ceremony within five minutes.
 */
public class CeremonialIncenseItem extends Item {

    public static final String TAG_INCENSE_UNTIL = "runic_gods_incense_until";
    public static final long DURATION_TICKS = 6000L; // 5 minutes

    public CeremonialIncenseItem(Properties properties) {
        super(properties.stacksTo(16).rarity(Rarity.UNCOMMON));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) {
            return InteractionResultHolder.success(stack);
        }
        if (!(player instanceof ServerPlayer serverPlayer) || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.pass(stack);
        }
        long now = serverLevel.getServer().overworld().getGameTime();
        serverPlayer.getPersistentData().putLong(TAG_INCENSE_UNTIL, now + DURATION_TICKS);

        int lit = igniteNearbyBraziers(serverLevel, serverPlayer.blockPosition(), 8);
        CosmeticBursts.burst(serverLevel, CosmeticCategory.RITUAL, serverPlayer.getId(),
                ParticleTypes.CAMPFIRE_COSY_SMOKE, serverPlayer.position().add(0, 1.1, 0), 18, 0.5, 0.02);
        CosmeticBursts.burst(serverLevel, CosmeticCategory.RITUAL, serverPlayer.getId() ^ 17,
                ParticleTypes.END_ROD, serverPlayer.position().add(0, 1.2, 0), 10, 0.6, 0.03);
        serverLevel.playSound(null, serverPlayer.blockPosition(),
                SoundEvents.FLINTANDSTEEL_USE, SoundSource.PLAYERS, 0.8f, 1.3f);
        serverLevel.playSound(null, serverPlayer.blockPosition(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.2f);

        if (lit > 0) {
            serverPlayer.displayClientMessage(Component.translatable("runic_gods.item.ceremonial_incense.lit_braziers", lit)
                    .withStyle(ChatFormatting.GOLD), true);
        } else {
            serverPlayer.displayClientMessage(Component.translatable("runic_gods.item.ceremonial_incense.lit")
                    .withStyle(ChatFormatting.GOLD), true);
        }

        if (!serverPlayer.getAbilities().instabuild) {
            stack.shrink(1);
        }
        serverPlayer.getCooldowns().addCooldown(this, 60);
        return InteractionResultHolder.consume(stack);
    }

    /** Consumes active incense resonance if present and returns the favor multiplier (1.25 or 1.0). */
    public static float consumeResonanceMultiplier(ServerPlayer player) {
        if (player.getServer() == null) return 1.0f;
        long until = player.getPersistentData().getLong(TAG_INCENSE_UNTIL);
        long now = player.getServer().overworld().getGameTime();
        if (until > now) {
            player.getPersistentData().remove(TAG_INCENSE_UNTIL);
            return 1.25f;
        }
        return 1.0f;
    }

    public static boolean hasActiveIncense(ServerPlayer player) {
        if (player.getServer() == null) return false;
        return player.getPersistentData().getLong(TAG_INCENSE_UNTIL) > player.getServer().overworld().getGameTime();
    }

    public static int igniteNearbyBraziers(ServerLevel level, BlockPos center, int radius) {
        int lit = 0;
        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-radius, -3, -radius), center.offset(radius, 3, radius))) {
            if (!level.isLoaded(pos)) continue;
            var state = level.getBlockState(pos);
            if (state.getBlock() instanceof com.otectus.runic_gods.content.SacredBrazierBlock brazier) {
                if (brazier.ignite(level, pos, state)) {
                    lit++;
                }
            }
        }
        return lit;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("runic_gods.item.ceremonial_incense.desc")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("runic_gods.item.ceremonial_incense.hint")
                .withStyle(ChatFormatting.GOLD));
    }
}
