package com.otectus.runic_gods.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.Level;

import java.util.List;

public class DivineCrossbowItem extends CrossbowItem {

    private static final int ABILITY_COOLDOWN_TICKS = 320;

    public DivineCrossbowItem() {
        super(new Item.Properties()
                .stacksTo(1)
                .rarity(Rarity.EPIC)
                .fireResistant()
                .durability(3000));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (player.isShiftKeyDown() && CrossbowItem.isCharged(stack)) {
            if (level.isClientSide()) {
                return InteractionResultHolder.success(stack);
            }
            if (DivineCooldowns.active(player, stack, ABILITY_COOLDOWN_TICKS)) {
                DivineCooldowns.showRemaining(player, stack, ABILITY_COOLDOWN_TICKS,
                        Component.translatable("runic_gods.weapon.lifewood_crossbow.ability"));
                return super.use(level, player, hand);
            }
            return abilityEnsnaringShot((ServerLevel) level, (ServerPlayer) player, stack, hand);
        }

        return super.use(level, player, hand);
    }

    private InteractionResultHolder<ItemStack> abilityEnsnaringShot(ServerLevel level, ServerPlayer player,
                                                                     ItemStack stack, InteractionHand hand) {
        Arrow bolt = new Arrow(level, player, new ItemStack(Items.ARROW), stack);
        bolt.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f, 3.15f, 0.5f);
        int attune = DivineAttunement.activeTier(player, "runic_gods:viren");
        bolt.setBaseDamage(3.5 + (attune > 0 ? 0.35 * attune : 0.0));
        bolt.setCritArrow(true);
        bolt.addTag("ensnaring_bolt");
        bolt.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        if (!level.addFreshEntity(bolt)) return InteractionResultHolder.fail(stack);

        stack.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY);

        com.otectus.runic_gods.item.ability.AbilitySupport.visual(level, player, stack,
                com.otectus.runic_gods.vfx.VfxShape.LINE, player.getEyePosition(),
                player.getEyePosition().add(player.getLookAngle().scale(3)), 0.5);

        level.playSound(null, player.blockPosition(),
                SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1.0F, 0.8F);
        level.playSound(null, player.blockPosition(),
                SoundEvents.BIG_DRIPLEAF_TILT_UP, SoundSource.PLAYERS, 0.8F, 1.2F);

        DivineCooldowns.startAbility(player, stack, ABILITY_COOLDOWN_TICKS);
        stack.hurtAndBreak(3, player, LivingEntity.getSlotForHand(hand));
        return InteractionResultHolder.consume(stack);
    }

    public static void onEnsnaringBoltHit(AbstractArrow arrow, LivingEntity hitEntity) {
        if (arrow.getTags().contains("ensnaring_bolt") && arrow.level() instanceof ServerLevel serverLevel) {
            Entity source = arrow.getOwner() != null ? arrow.getOwner() : arrow;
            hitEntity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 127, false, true), source);
            hitEntity.addEffect(new MobEffectInstance(MobEffects.POISON, 120, 1, false, true), source);
            arrow.removeTag("ensnaring_bolt");
            if (arrow.getOwner() instanceof ServerPlayer player) {
                com.otectus.runic_gods.item.ability.AbilitySupport.impact(serverLevel, player,
                        new ItemStack(com.otectus.runic_gods.registry.ModItems.LIFEWOOD_CROSSBOW.get()),
                        hitEntity.position(), 2);
            }
            serverLevel.playSound(null, hitEntity.blockPosition(),
                    SoundEvents.AZALEA_LEAVES_BREAK, SoundSource.NEUTRAL, 1.0F, 0.7F);
        }
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide()) return;
        LegacyAbilityCooldown.migrate(stack, entity, this, ABILITY_COOLDOWN_TICKS);
        if (entity instanceof Player player) {
            if (player.tickCount % 40 == 0 || (player.getMainHandItem() == stack && player.tickCount % 20 == 0)) {
                DivineAttunement.syncStackDisplay(player, stack);
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("runic_gods.weapon.lifewood_crossbow.ability")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        tooltip.add(Component.translatable("runic_gods.weapon.lifewood_crossbow.ability.desc")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("runic_gods.weapon.cooldown", String.format("%.1f", ABILITY_COOLDOWN_TICKS / 20.0))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("runic_gods.weapon.affinity",
                com.otectus.runic_gods.data.DisplayNames.god(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("runic_gods", "viren")))
                .withStyle(ChatFormatting.GRAY));
        DivineAttunement.appendTooltip(stack, tooltip);
        super.appendHoverText(stack, context, tooltip, flag);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public int getEnchantmentValue() {
        return 22;
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repair) {
        return repair.getItem() == com.otectus.runic_gods.registry.ModItems.RUNIC_FRAGMENT.get();
    }
}
