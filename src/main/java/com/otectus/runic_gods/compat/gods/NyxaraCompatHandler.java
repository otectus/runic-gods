package com.otectus.runic_gods.compat.gods;

import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.compat.ModCompatHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerXpEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Nyxara (Arcana) compat: mana efficiency with Iron's Spells, Ars Nouveau.
 * XP gain bonus as a vanilla-compatible magic research reward.
 */
public class NyxaraCompatHandler extends GodCompatHandler {

    public NyxaraCompatHandler() {
        super("nyxara", "Nyxara");
    }

    @Override
    public void register() {
        MinecraftForge.EVENT_BUS.register(this);
        if (ModCompatHandler.IRONS_SPELLS_LOADED) logInit("Iron's Spells mana efficiency");
        if (ModCompatHandler.ARS_NOUVEAU_LOADED) logInit("Ars Nouveau mana efficiency");
    }

    @SubscribeEvent
    public void onXpGain(PlayerXpEvent.XpChange event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (event.getAmount() <= 0) return;
        if (!isActiveFollowerAtTier(player, DivineTier.INITIATE)) return;

        // Nyxara followers gain bonus XP (arcane research)
        float bonus = isActiveFollowerAtTier(player, DivineTier.EXALTED) ? 0.20f : 0.10f;
        event.setAmount((int) (event.getAmount() * (1f + bonus)));
    }
}
