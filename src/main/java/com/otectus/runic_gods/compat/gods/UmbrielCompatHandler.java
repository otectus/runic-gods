package com.otectus.runic_gods.compat.gods;

import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.compat.ModCompatHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Umbriel (Chaos) compat: loot manipulation with Lootr.
 * Extra random loot drops from mob kills.
 */
public class UmbrielCompatHandler extends GodCompatHandler {

    public UmbrielCompatHandler() {
        super("umbriel", "Umbriel");
    }

    @Override
    public void register() {
        MinecraftForge.EVENT_BUS.register(this);
        if (ModCompatHandler.LOOTR_LOADED) logInit("Lootr enhanced loot");
    }

    @SubscribeEvent
    public void onMobDrops(LivingDropsEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        if (!isActiveFollowerAtTier(player, DivineTier.DEVOUT)) return;

        // Umbriel followers have a chance for extra random drops
        float chance = isActiveFollowerAtTier(player, DivineTier.ASCENDANT) ? 0.25f : 0.10f;
        if (player.getRandom().nextFloat() < chance) {
            // Duplicate a random drop
            var drops = event.getDrops();
            if (!drops.isEmpty()) {
                var randomDrop = drops.stream().findAny().orElse(null);
                if (randomDrop != null) {
                    ItemStack bonus = randomDrop.getItem().copy();
                    bonus.setCount(1);
                    randomDrop.getItem().grow(1);
                }
            }
        }
    }
}
