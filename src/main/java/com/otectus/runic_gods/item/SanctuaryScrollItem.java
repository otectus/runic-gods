package com.otectus.runic_gods.item;

import com.otectus.runic_gods.data.DisplayNames;
import com.otectus.runic_gods.registry.ModItems;
import com.otectus.runic_gods.site.SacredSiteRegistry;
import com.otectus.runic_gods.site.SacredSiteService;
import com.otectus.runic_gods.util.ItemDataUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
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
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * Sanctuary Scroll (NeoForge 1.21.1, DataComponents-backed).
 */
public class SanctuaryScrollItem extends Item {

    public SanctuaryScrollItem(Properties properties) {
        super(properties.stacksTo(16).rarity(Rarity.RARE));
    }

    public static ItemStack create(ResourceLocation godId, SacredSiteRegistry.SiteKind kind) {
        ItemStack stack = new ItemStack(ModItems.SANCTUARY_SCROLL.get());
        ItemDataUtil.setGodIdRaw(stack, godId.toString());
        ItemDataUtil.setSiteKind(stack, kind.name());
        return stack;
    }

    @Nullable
    public static ResourceLocation getGodId(ItemStack stack) {
        String raw = ItemDataUtil.getGodIdRaw(stack);
        return raw == null || raw.isEmpty() ? null : ResourceLocation.tryParse(raw);
    }

    public static SacredSiteRegistry.SiteKind getSiteKind(ItemStack stack) {
        String raw = ItemDataUtil.getSiteKind(stack);
        return raw == null || raw.isEmpty() ? SacredSiteRegistry.SiteKind.TEMPLE : SacredSiteRegistry.SiteKind.parse(raw);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)
                || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.success(stack);
        }
        ResourceLocation godId = getGodId(stack);
        SacredSiteRegistry.SiteKind kind = getSiteKind(stack);
        String godStr = godId == null ? null : godId.toString();

        Optional<SacredSiteRegistry.Record> site = SacredSiteService.locateNearestSite(
                serverLevel, serverPlayer.blockPosition(), godStr, kind, true);
        if (site.isEmpty() && kind != null) {
            site = SacredSiteService.locateNearestSite(serverLevel, serverPlayer.blockPosition(), godStr, null, true);
        }
        if (site.isEmpty()) {
            serverPlayer.sendSystemMessage(Component.translatable("runic_gods.item.sanctuary_scroll.not_found")
                    .withStyle(ChatFormatting.GRAY));
            serverPlayer.getCooldowns().addCooldown(this, 60);
            return InteractionResultHolder.pass(stack);
        }

        SacredSiteRegistry.Record found = site.get();
        BlockPos at = found.center();
        serverLevel.playSound(null, serverPlayer.blockPosition(),
                SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 1.0f);
        serverLevel.playSound(null, serverPlayer.blockPosition(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.25f);
        serverPlayer.sendSystemMessage(Component.translatable("runic_gods.item.sanctuary_scroll.revealed",
                Component.translatable("runic_gods.site.kind." + found.kind().key()),
                com.otectus.runic_gods.monument.MonumentGestures.godName(found.godId()),
                at.getX(), at.getY(), at.getZ()).withStyle(ChatFormatting.GOLD));

        com.otectus.runic_gods.compat.ecosystem.RpgLoreCompat.unlockSiteLore(serverPlayer, found.godId(), found.kind());

        if (!serverPlayer.getAbilities().instabuild) {
            stack.shrink(1);
        }
        serverPlayer.getCooldowns().addCooldown(this, 40);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public Component getName(ItemStack stack) {
        ResourceLocation godId = getGodId(stack);
        if (godId != null) {
            return Component.translatable("item.runic_gods.sanctuary_scroll.named", DisplayNames.god(godId));
        }
        return super.getName(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ResourceLocation godId = getGodId(stack);
        if (godId != null) {
            tooltip.add(Component.translatable("runic_gods.item.sanctuary_scroll.god",
                    DisplayNames.god(godId)).withStyle(ChatFormatting.GOLD));
        }
        tooltip.add(Component.translatable("runic_gods.item.sanctuary_scroll.desc")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }
}
