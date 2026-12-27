package com.otectus.runic_gods.item;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

/** Tells a wielder, once, when a divine weapon's ability is ready again. */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class WeaponReadyNotifier {

    private WeaponReadyNotifier() {
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || player.tickCount % 10 != 0) {
            return;
        }
        for (String id : DivineCooldowns.takeExpired(player)) {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(id));
            if (item == null || !carriesItem(player, item)) {
                continue;
            }
            Component ability = abilityName(new ItemStack(item));
            if (ability == null) {
                continue;
            }
            player.displayClientMessage(Component.translatable("runic_gods.weapon.ready", ability)
                    .withStyle(ChatFormatting.GREEN), true);
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP,
                    SoundSource.PLAYERS, 0.35f, 1.6f);
        }
    }

    private static boolean carriesItem(ServerPlayer player, Item item) {
        return player.getMainHandItem().is(item)
                || player.getOffhandItem().is(item)
                || player.getInventory().hasAnyMatching(stack -> stack.is(item));
    }

    static Component abilityName(ItemStack stack) {
        if (stack.getItem() instanceof DivineWeaponItem weapon) {
            return weapon.abilityName(stack);
        }
        if (stack.is(ModItems.LIFEWOOD_BOW.get())) {
            return Component.translatable("runic_gods.weapon.lifewood_bow.ability");
        }
        if (stack.is(ModItems.LIFEWOOD_CROSSBOW.get())) {
            return Component.translatable("runic_gods.weapon.lifewood_crossbow.ability");
        }
        return null;
    }
}
