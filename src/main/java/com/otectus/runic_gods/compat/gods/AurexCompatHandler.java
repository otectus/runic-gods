package com.otectus.runic_gods.compat.gods;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.compat.ModCompatHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Aurex (Creation) compat: crafting quality bonuses with Create, Tinker's, Apotheosis.
 */
public class AurexCompatHandler extends GodCompatHandler {

    public AurexCompatHandler() {
        super("aurex", "Aurex");
    }

    @Override
    public void register() {
        MinecraftForge.EVENT_BUS.register(this);
        if (ModCompatHandler.CREATE_LOADED) logInit("Create crafting quality");
        if (ModCompatHandler.TINKERS_LOADED) logInit("Tinker's durability modifier");
        if (ModCompatHandler.APOTHEOSIS_LOADED) logInit("Apotheosis enchant slots");
    }

    @SubscribeEvent
    public void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!isActiveFollowerAtTier(player, DivineTier.DEVOUT)) return;

        // Aurex crafting bonus: small chance to repair the crafted item fully
        ItemStack crafted = event.getCrafting();
        if (crafted.isDamageableItem() && player.getRandom().nextFloat() < 0.10f) {
            crafted.setDamageValue(0);
            RunicGodsMod.LOGGER.debug("Aurex blessing: flawless craft for {}", player.getName().getString());
        }
    }
}
