package com.otectus.runic_gods.item;

import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.site.SacredSiteRegistry;
import com.otectus.runic_gods.site.SacredSiteService;
import com.otectus.runic_gods.vfx.CosmeticBursts;
import com.otectus.runic_gods.vfx.CosmeticCategory;
import com.otectus.runic_gods.worldstate.GodWorldState;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * Pilgrim's Lantern: guides both devoted and unaffiliated travellers toward
 * Sacred Sites and Temple Sanctuaries without making exploration trivial.
 * Grants gentle sanctuary sight when carried inside holy grounds.
 */
public class PilgrimLanternItem extends Item {

    public PilgrimLanternItem(Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.UNCOMMON));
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
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(serverPlayer);
        String preferGod = serverPlayer.isShiftKeyDown() ? null : data.getChosenGodId();

        Optional<SacredSiteRegistry.Record> site = SacredSiteService.locateNearestSite(
                serverLevel, serverPlayer.blockPosition(), preferGod, null, true);
        if (site.isEmpty() && preferGod != null) {
            site = SacredSiteService.locateNearestSite(serverLevel, serverPlayer.blockPosition(), null, null, true);
        }

        if (site.isEmpty()) {
            serverPlayer.displayClientMessage(Component.translatable("runic_gods.item.pilgrim_lantern.none")
                    .withStyle(ChatFormatting.GRAY), true);
            serverPlayer.getCooldowns().addCooldown(this, 100);
            return InteractionResultHolder.consume(stack);
        }

        SacredSiteRegistry.Record found = site.get();
        BlockPos at = found.center();
        int dist = (int) Math.sqrt(at.distSqr(serverPlayer.blockPosition()));
        Component dir = direction(at.getX() - serverPlayer.getBlockX(), at.getZ() - serverPlayer.getBlockZ());
        Component godName = com.otectus.runic_gods.monument.MonumentGestures.godName(found.godId());
        Component kindName = Component.translatable("runic_gods.site.kind." + found.kind().key());

        // Guide wisp particles toward the site
        Vec3 from = serverPlayer.getEyePosition();
        Vec3 towards = Vec3.atCenterOf(at).subtract(from).normalize();
        for (int i = 1; i <= 6; i++) {
            Vec3 p = from.add(towards.scale(i * 0.9));
            CosmeticBursts.burst(serverLevel, CosmeticCategory.RITUAL, serverPlayer.getId() + i,
                    ParticleTypes.END_ROD, p, 2, 0.15, 0.01);
        }
        serverLevel.playSound(null, serverPlayer.blockPosition(),
                SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.7f, 1.4f);

        serverPlayer.sendSystemMessage(Component.translatable("runic_gods.item.pilgrim_lantern.found",
                kindName, godName, dist, dir).withStyle(ChatFormatting.GOLD));
        serverPlayer.getCooldowns().addCooldown(this, 120);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide() || !(entity instanceof ServerPlayer player)) return;
        if (player.getMainHandItem() != stack && player.getOffhandItem() != stack) return;
        if (player.tickCount % 60 != 0 || player.getServer() == null) return;
        GodWorldState state = GodWorldState.get(player.getServer());
        if (state.sacredSites().findAt(level.dimension().location().toString(), player.blockPosition()).isPresent()) {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, true, false));
        }
    }

    private static Component direction(int dx, int dz) {
        String[] names = {"east", "south_east", "south", "south_west", "west", "north_west", "north", "north_east"};
        int index = (int) Math.round(Math.atan2(dz, dx) / (Math.PI / 4.0)) & 7;
        return Component.translatable("runic_gods.direction." + names[index]);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("runic_gods.item.pilgrim_lantern.desc")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("runic_gods.item.pilgrim_lantern.hint")
                .withStyle(ChatFormatting.GOLD));
    }
}
