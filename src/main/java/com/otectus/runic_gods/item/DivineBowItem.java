package com.otectus.runic_gods.item;

import net.minecraft.ChatFormatting;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Viren's Lifewood Bow — divine bow of the life domain.
 * - 30% faster draw speed
 * - Arrows have no gravity (fly straight)
 * - Arrow base damage +1 over the arrow's own (a plain arrow: 3.0, about 9 at a full draw,
 *   since arrow damage is base damage times speed)
 * - Passive: Speed I while held in mainhand
 * - Special (Shift+Right-click): Stormstrike - an instant arrow; on a hostile it adds 6 damage
 *   and roots, on an ally it does no harm and heals instead. 12s cooldown
 */
public class DivineBowItem extends BowItem {

    private static final int ABILITY_COOLDOWN_TICKS = 240; // 12 seconds
    /**
     * Added to the arrow's own base damage. Arrow damage is base damage times
     * speed (about 3 at a full draw), so the 0.2 flat base of 9 dealt roughly 27.
     */
    private static final float ARROW_DAMAGE_BONUS = 1.0f;

    public DivineBowItem() {
        super(new Item.Properties()
                .stacksTo(1)
                .rarity(Rarity.EPIC)
                .fireResistant()
                .durability(3000));
    }

    // ─── Faster draw: arrows reach full power 30% sooner ───

    /**
     * Override to get power level — we scale so full power is reached at ~14 ticks
     * instead of vanilla's ~20 ticks (30% faster).
     */
    public static float getDivinePowerForTime(int useTicks) {
        // Vanilla: power = ticks / 20, capped at 1.0
        // Divine: power = ticks / 14, capped at 1.0
        float power = (float) useTicks / 14.0f;
        power = (power * power + power * 2.0f) / 3.0f;
        return Math.min(power, 1.0f);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity shooter, int timeLeft) {
        if (!(shooter instanceof Player player)) return;

        boolean hasInfinity = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.INFINITY_ARROWS, stack) > 0;
        int useDuration = this.getUseDuration(stack) - timeLeft;
        useDuration = net.minecraftforge.event.ForgeEventFactory.onArrowLoose(stack, level, player, useDuration,
                !player.getProjectile(stack).isEmpty() || player.getAbilities().instabuild || hasInfinity);
        if (useDuration < 0) return;
        float power = getDivinePowerForTime(useDuration);
        if (power < 0.1f) return;

        ItemStack arrowStack = player.getProjectile(stack);

        if (!arrowStack.isEmpty() || hasInfinity || player.getAbilities().instabuild) {
            if (arrowStack.isEmpty()) {
                arrowStack = new ItemStack(Items.ARROW);
            }

            if (!level.isClientSide()) {
                ArrowItem arrowItem = (ArrowItem) (arrowStack.getItem() instanceof ArrowItem
                        ? arrowStack.getItem() : Items.ARROW);
                AbstractArrow arrow = arrowItem.createArrow(level, arrowStack, player);
                arrow = customArrow(arrow);
                arrow.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f,
                        power * 3.0f, 0.5f);

                // Divine bow bonuses, on top of whatever the arrow itself brings
                int attune = DivineAttunement.activeTier(player, "runic_gods:viren");
                arrow.setBaseDamage(arrow.getBaseDamage() + ARROW_DAMAGE_BONUS + (attune > 0 ? 0.35 * attune : 0.0));
                arrow.setNoGravity(true);
                WeaponProjectiles.mark(arrow);

                if (power >= 1.0f) {
                    arrow.setCritArrow(true);
                }

                // Apply enchantments
                int powerEnch = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.POWER_ARROWS, stack);
                if (powerEnch > 0) {
                    arrow.setBaseDamage(arrow.getBaseDamage() + powerEnch * 0.5 + 0.5);
                }
                int punch = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.PUNCH_ARROWS, stack);
                if (punch > 0) {
                    arrow.setKnockback(punch);
                }
                if (EnchantmentHelper.getItemEnchantmentLevel(Enchantments.FLAMING_ARROWS, stack) > 0) {
                    arrow.setSecondsOnFire(100);
                }

                if (player.getAbilities().instabuild || arrowItem.isInfinite(arrowStack, stack, player)) {
                    arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
                }
                if (!level.addFreshEntity(arrow)) return;
                stack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(player.getUsedItemHand()));
                if (arrow.pickup != AbstractArrow.Pickup.CREATIVE_ONLY) {
                    arrowStack.shrink(1);
                    if (arrowStack.isEmpty()) player.getInventory().removeItem(arrowStack);
                }
                player.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(this));
            }

            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS,
                    1.0f, 1.0f / (level.getRandom().nextFloat() * 0.4f + 1.2f) + power * 0.5f);
        }
    }

    // ─── Shift+Right-click: Stormstrike ───

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        // Shift+right-click = ability
        if (player.isShiftKeyDown()) {
            if (level.isClientSide()) {
                return InteractionResultHolder.success(stack);
            }
            if (DivineCooldowns.active(player, stack, ABILITY_COOLDOWN_TICKS)) {
                DivineCooldowns.showRemaining(player, stack, ABILITY_COOLDOWN_TICKS,
                        Component.translatable("runic_gods.weapon.lifewood_bow.ability"));
                return InteractionResultHolder.pass(stack);
            }
            return abilityStormstrike((ServerLevel) level, (ServerPlayer) player, stack, hand);
        }

        // Normal right-click = draw bow (never blocked by ability cooldown). As in
        // vanilla, Infinity saves arrows but cannot draw without one.
        boolean hasAmmo = !player.getProjectile(stack).isEmpty();
        var hook = net.minecraftforge.event.ForgeEventFactory.onArrowNock(stack, level, player, hand, hasAmmo);
        if (hook != null) return hook;
        if (hasAmmo || player.getAbilities().instabuild) {
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }
        return InteractionResultHolder.fail(stack);
    }

    private InteractionResultHolder<ItemStack> abilityStormstrike(ServerLevel level, ServerPlayer player,
                                                                   ItemStack stack, InteractionHand hand) {
        // Fire an instant lightning arrow (no draw needed)
        Arrow arrow = new Arrow(level, player);
        arrow.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f, 3.0f, 0.0f);
        // The +6 Stormstrike bonus is added once, in the attributed hurt event.
        arrow.setBaseDamage(arrow.getBaseDamage() + ARROW_DAMAGE_BONUS);
        arrow.setNoGravity(true);
        WeaponProjectiles.mark(arrow);
        arrow.setCritArrow(true);
        // Tag the arrow so we can spawn lightning on impact (via event listener)
        arrow.addTag("stormstrike_arrow");
        arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        if (!level.addFreshEntity(arrow)) return InteractionResultHolder.fail(stack);

        // Grant Speed II for 4s
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 1));

        com.otectus.runic_gods.item.ability.AbilitySupport.visual(level, player, stack,
                com.otectus.runic_gods.vfx.VfxShape.LINE, player.getEyePosition(),
                player.getEyePosition().add(player.getLookAngle().scale(3)), 0.5);
        // Electric particles at bow


        level.playSound(null, player.blockPosition(),
                SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.6F, 1.5F);
        level.playSound(null, player.blockPosition(),
                SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.0F, 0.8F);

        DivineCooldowns.startAbility(player, stack, ABILITY_COOLDOWN_TICKS);
        stack.hurtAndBreak(3, player, p -> p.broadcastBreakEvent(hand));
        return InteractionResultHolder.consume(stack);
    }

    /**
     * Called after a successful Forge LivingDamageEvent to handle
     * Stormstrike lightning on impact. Should be called from an event handler.
     */
    public static void onStormstrikeArrowHit(AbstractArrow arrow, LivingEntity hitEntity) {
        if (arrow.getTags().contains("stormstrike_arrow") && arrow.level() instanceof ServerLevel serverLevel) {
            arrow.removeTag("stormstrike_arrow");
            if (arrow.getOwner() instanceof ServerPlayer player) {
                com.otectus.runic_gods.item.ability.AbilitySupport.impact(serverLevel, player,
                        new ItemStack(com.otectus.runic_gods.registry.ModItems.LIFEWOOD_BOW.get()),
                        hitEntity.position(), 2);
            }
            // Bonus damage was included in the attributed arrow LivingHurtEvent.

            // Electric particles


        }
    }

    // ─── Passive: Speed I while held ───

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide() || !(entity instanceof Player player)) return;

        // Persisted ability timers do not block the vanilla bow draw pipeline.
        LegacyAbilityCooldown.migrate(stack, entity, this, ABILITY_COOLDOWN_TICKS);

        if (player.tickCount % 40 == 0) {
            DivineAttunement.syncStackDisplay(player, stack);
        }
        if (player.getMainHandItem() != stack) return;
        if (player.tickCount % 20 == 0) {
            DivineAttunement.syncStackDisplay(player, stack);
        }

        // Speed I (refresh every 3 seconds to keep it active)
        if (level.getGameTime() % 60 == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 0, true, false));
        }
    }

    // ─── Tooltip ───

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level,
                                 List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("runic_gods.weapon.lifewood_bow.ability")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        tooltip.add(Component.translatable("runic_gods.weapon.lifewood_bow.ability.desc")
                .withStyle(ChatFormatting.GRAY));
        // Shift-use while recovering reports the authoritative remainder in the action bar.
        tooltip.add(Component.translatable("runic_gods.weapon.cooldown", String.format("%.1f", ABILITY_COOLDOWN_TICKS / 20.0))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("runic_gods.weapon.affinity",
                com.otectus.runic_gods.data.DisplayNames.god(new net.minecraft.resources.ResourceLocation("runic_gods", "viren")))
                .withStyle(ChatFormatting.GRAY));
        DivineAttunement.appendTooltip(stack, tooltip);
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("runic_gods.weapon.passive",
                Component.translatable("runic_gods.weapon.lifewood_bow.passive")).withStyle(ChatFormatting.LIGHT_PURPLE));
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
