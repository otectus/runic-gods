package com.otectus.runic_gods.compat.gods;

import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.compat.ModCompatHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.CropBlock;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Viren (Life) compat: crop yield bonuses with Farmer's Delight, Botania.
 * Double-drop chance on harvesting mature crops.
 */
public class VirenCompatHandler extends GodCompatHandler {

    public VirenCompatHandler() {
        super("viren", "Viren");
    }

    @Override
    public void register() {
        MinecraftForge.EVENT_BUS.register(this);
        if (ModCompatHandler.FARMERS_DELIGHT_LOADED) logInit("Farmer's Delight crop yields");
        if (ModCompatHandler.BOTANIA_LOADED) logInit("Botania mana flower growth");
    }

    @SubscribeEvent
    public void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        if (!isActiveFollowerAtTier(player, DivineTier.INITIATE)) return;

        // Viren followers have a chance for bonus crop drops
        if (event.getState().getBlock() instanceof CropBlock crop) {
            if (crop.isMaxAge(event.getState())) {
                float chance = isActiveFollowerAtTier(player, DivineTier.EXALTED) ? 0.35f : 0.15f;
                if (player.getRandom().nextFloat() < chance) {
                    // Drop an extra of the first crop drop
                    var drops = net.minecraft.world.level.block.Block.getDrops(
                            event.getState(), player.serverLevel(), event.getPos(), null);
                    if (!drops.isEmpty()) {
                        ItemStack bonus = drops.get(0).copy();
                        bonus.setCount(1);
                        net.minecraft.world.entity.item.ItemEntity itemEntity =
                                new net.minecraft.world.entity.item.ItemEntity(
                                        player.level(), event.getPos().getX() + 0.5,
                                        event.getPos().getY() + 0.5, event.getPos().getZ() + 0.5, bonus);
                        player.level().addFreshEntity(itemEntity);
                    }
                }
            }
        }
    }
}
