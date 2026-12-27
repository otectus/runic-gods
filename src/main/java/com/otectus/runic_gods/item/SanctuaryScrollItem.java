package com.otectus.runic_gods.item;

import com.otectus.runic_gods.data.DisplayNames;
import com.otectus.runic_gods.registry.ModItems;
import com.otectus.runic_gods.site.SacredSiteRegistry;
import com.otectus.runic_gods.site.SacredSiteService;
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
 * Sanctuary Scroll: an ancient devotional chart naming a deity's Temple Sanctuary
 * or Sacred Shrine. Reading it locates and registers the nearest sanctuary in the
 * current dimension and unlocks its sacred lore.
 */
public class SanctuaryScrollItem extends Item {

    public static final String TAG_GOD_ID = "GodId";
    public static final String TAG_SITE_KIND = "SiteKind";

    public SanctuaryScrollItem(Properties properties) {
        super(properties.stacksTo(16).rarity(Rarity.RARE));
    }

    public static ItemStack create(ResourceLocation godId, SacredSiteRegistry.SiteKind kind) {
        ItemStack stack = new ItemStack(ModItems.SANCTUARY_SCROLL.get());
        stack.getOrCreateTag().putString(TAG_GOD_ID, godId.toString());
        stack.getOrCreateTag().putString(TAG_SITE_KIND, kind.name());
        return stack;
    }

    @Nullable
    public static ResourceLocation getGodId(ItemStack stack) {
        if (!stack.hasTag() || !stack.getTag().contains(TAG_GOD_ID)) return null;
        return ResourceLocation.tryParse(stack.getTag().getString(TAG_GOD_ID));
    }

    public static SacredSiteRegistry.SiteKind getSiteKind(ItemStack stack) {
        if (!stack.hasTag() || !stack.getTag().contains(TAG_SITE_KIND)) {
            return SacredSiteRegistry.SiteKind.TEMPLE;
        }
        return SacredSiteRegistry.SiteKind.parse(stack.getTag().getString(TAG_SITE_KIND));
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
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        ResourceLocation godId = getGodId(stack);
        if (godId != null) {
            tooltip.add(Component.translatable("runic_gods.item.sanctuary_scroll.god",
                    DisplayNames.god(godId)).withStyle(ChatFormatting.GOLD));
        }
        tooltip.add(Component.translatable("runic_gods.item.sanctuary_scroll.desc")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }
}
