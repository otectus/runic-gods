package com.otectus.runic_gods.item;

import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.item.ability.DivineAbility;
import com.otectus.runic_gods.item.ability.DivineAbilityDefinition;
import com.otectus.runic_gods.item.ability.DivineAbilityRegistry;
import com.otectus.runic_gods.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Base class for the 7 melee divine weapons. Each god's weapon has unique stats,
 * a right-click special ability, and passive on-hit effects.
 * <p>
 * Weapons: Worldshaper Hammer (Aurex), Staff of the Veil (Nyxara),
 * Warblade of Khelr (Khelr), Soul Scythe (Mortyss), Chrono Rapier (Chronyx),
 * Gavel of Order (Meridian), Entropy Blade (Umbriel).
 */
public class DivineWeaponItem extends SwordItem {

    private final String godId;
    private final int abilityCooldownTicks;
    private final String abilityName;
    private final String abilityDesc;
    private final String passiveDesc;

    public DivineWeaponItem(String godId, int attackDamage, float attackSpeed,
                            int abilityCooldownTicks, String abilityName,
                            String abilityDesc, String passiveDesc) {
        super(DivineTier.INSTANCE, attackDamage - (int) DivineTier.INSTANCE.getAttackDamageBonus(),
                attackSpeed - 4.0f, // SwordItem constructor offsets by 4.0
                new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
        this.godId = godId;
        this.abilityCooldownTicks = abilityCooldownTicks;
        this.abilityName = abilityName;
        this.abilityDesc = abilityDesc;
        this.passiveDesc = passiveDesc;
    }

    public String getGodId() {
        return godId;
    }

    // ─── Right-click Ability ───

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) {
            return InteractionResultHolder.pass(stack);
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.pass(stack);
        }

        if (!(player instanceof ServerPlayer serverPlayer) || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.pass(stack);
        }
        var definition = definition();
        if (definition == null || DivineCooldowns.active(player, stack, definition.cooldownTicks())) {
            return InteractionResultHolder.pass(stack);
        }
        DivineAbility ability = DivineAbilityRegistry.get(definition.type());
        if (ability != null && ability.execute(serverLevel, serverPlayer, stack, definition.parameters())) {
            DivineCooldowns.startAbility(player, stack, definition.cooldownTicks());
            stack.hurtAndBreak(2, player, p -> p.broadcastBreakEvent(hand));
            return InteractionResultHolder.consume(stack);
        }
        // Nothing legal to do: no cooldown, no durability, and the reason in the action bar.
        player.displayClientMessage(Component.translatable(failureKey(definition.type()), abilityName(stack))
                .withStyle(ChatFormatting.GRAY), true);
        return InteractionResultHolder.pass(stack);
    }

    private static String failureKey(String type) {
        return switch (type) {
            case "dash", "teleport" -> "runic_gods.weapon.fail.no_path";
            case "summon" -> "runic_gods.weapon.fail.no_space";
            case "self_buff" -> "runic_gods.weapon.fail.too_weak";
            default -> "runic_gods.weapon.fail.no_target";
        };
    }

    /** The ability's name, localized for the built-in weapons, a pack's own name otherwise. */
    public Component abilityName(ItemStack stack) {
        var definition = definition();
        String fallback = definition == null ? abilityName : definition.name();
        return Component.translatableWithFallback("runic_gods.weapon." + bareGod() + ".ability", fallback);
    }

    private String bareGod() {
        return godId.contains(":") ? godId.substring(godId.indexOf(':') + 1) : godId;
    }

    private DivineAbilityDefinition definition() {
        ResourceLocation id = ResourceLocation.tryParse(godId.contains(":") ? godId : "runic_gods:" + godId);
        GodDefinition god = id == null ? null : RunicGodsDataManager.getGods().get(id);
        return god != null && god.weaponAbility() != null ? god.weaponAbility()
                : com.otectus.runic_gods.item.ability.DefaultWeaponAbilities.get(godId);
    }

    // ─── Passive On-Hit ───

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        boolean result = super.hurtEnemy(stack, target, attacker);

        if (attacker.level().isClientSide()) return result;
        switch (godId) {
            // Aurex bonus damage and Mortyss actual-damage lifesteal are handled
            // in damage events, avoiding hurt immunity swallowing a second hit.
            case "khelr" -> {
                // Set target on fire for 3 seconds
                target.setSecondsOnFire(3);
            }
            case "umbriel" -> {
                // Slowness I for 2 seconds
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0), attacker);
            }
        }
        return result;
    }

    // ─── Held-in-hand Passives (tick-based) ───

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide() || !(entity instanceof Player player)) return;
        // Absolute expiry continues in inventory and containers; migrate the old held-only timer once.
        if (stack.hasTag() && stack.getTag().getBoolean("SanguinePact")) {
            var tag = stack.getTag();
            var flags = tag.getCompound("DivineFlags");
            flags.putLong("SanguinePact_expiry", DivineCooldowns.now(player)
                    + Math.max(0, Math.min(160, tag.getInt("SanguinePactTicks"))));
            tag.put("DivineFlags", flags);
            tag.remove("SanguinePact");
            tag.remove("SanguinePactTicks");
        }
        if (player.getMainHandItem() != stack) return;
        if (godId.equals("meridian") && (player.tickCount + player.getId()) % 20 == 0) {
            level.getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class,
                    player.getBoundingBox().inflate(8), e -> e.isAlive() && player.hasLineOfSight(e))
                    .forEach(mob -> mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false), player));
        }
    }

    // ─── Kill Tracking (Mortyss passive: kill = +1 heart) ───

    /**
     * Called from a Forge LivingDeathEvent listener to grant Mortyss's kill-heal passive.
     */
    public static void onKillWithDivineWeapon(Player player, LivingEntity killed) {
        ItemStack mainhand = player.getMainHandItem();
        // Only a worthy kill feeds the scythe: a hostile creature from no spawner, never a pet, summon or bystander.
        if (mainhand.getItem() instanceof DivineWeaponItem divine && divine.godId.equals("mortyss")
                && com.otectus.runic_gods.offering.EvidenceTracker.qualifies(killed)
                && !com.otectus.runic_gods.util.PersistentData.hasUUID(killed, com.otectus.runic_gods.item.ability.WeaponSummons.OWNER)) {
            player.heal(2.0f); // 1 heart
        }
    }

    // ─── Tooltip ───

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level,
                                 List<Component> tooltip, TooltipFlag flag) {
        var definition = definition();
        String god = bareGod();
        tooltip.add(abilityName(stack).copy().withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        String description = definition != null && !definition.description().isBlank() ? definition.description() : abilityDesc;
        tooltip.add(Component.translatableWithFallback("runic_gods.weapon." + god + ".ability.desc", description)
                .withStyle(ChatFormatting.GRAY));
        WeaponTooltips.abilityNumbers(definition, tooltip);
        int cooldown = definition == null ? abilityCooldownTicks : definition.cooldownTicks();
        tooltip.add(Component.translatable("runic_gods.weapon.cooldown", String.format("%.1f", cooldown / 20.0))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("runic_gods.weapon.affinity", com.otectus.runic_gods.data.DisplayNames.god(
                ResourceLocation.tryParse(godId.contains(":") ? godId : "runic_gods:" + godId)))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("runic_gods.weapon.passive",
                Component.translatableWithFallback("runic_gods.weapon." + god + ".passive", passiveDesc))
                .withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    /**
     * Custom tier for divine weapons. Above netherite: 3000 durability,
     * repairable with Runic Fragments.
     */
    public enum DivineTier implements Tier {
        INSTANCE;

        @Override public int getUses() { return 3000; }
        @Override public float getSpeed() { return 10.0f; }
        @Override public float getAttackDamageBonus() { return 0; } // Handled per-weapon in constructor
        @Override public int getLevel() { return 5; } // Above netherite (4)
        @Override public int getEnchantmentValue() { return 22; }
        @Override public Ingredient getRepairIngredient() {
            return Ingredient.of(ModItems.RUNIC_FRAGMENT.get());
        }
    }
}
