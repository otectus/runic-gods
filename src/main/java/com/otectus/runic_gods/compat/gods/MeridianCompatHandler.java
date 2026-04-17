package com.otectus.runic_gods.compat.gods;

import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.compat.ModCompatHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Meridian (Order) compat: trade efficiency with MineColonies, Guard Villagers.
 * XP bonus from villager-related activities.
 */
public class MeridianCompatHandler extends GodCompatHandler {

    public MeridianCompatHandler() {
        super("meridian", "Meridian");
    }

    @Override
    public void register() {
        MinecraftForge.EVENT_BUS.register(this);
        if (ModCompatHandler.MINECOLONIES_LOADED) logInit("MineColonies colony efficiency");
        if (ModCompatHandler.GUARD_VILLAGERS_LOADED) logInit("Guard Villagers effectiveness");
    }

    @SubscribeEvent
    public void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!isActiveFollowerAtTier(player, DivineTier.DEVOUT)) return;

        // Meridian followers gain bonus XP from crafting (systematic industry)
        int bonusXp = isActiveFollowerAtTier(player, DivineTier.EXALTED) ? 3 : 1;
        player.giveExperiencePoints(bonusXp);
    }
}
