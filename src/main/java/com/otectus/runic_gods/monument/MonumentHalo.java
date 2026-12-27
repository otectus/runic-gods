package com.otectus.runic_gods.monument;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.devotion.Mastery;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

/**
 * The Ascendant's halo: a purely cosmetic mark over the home monument of a
 * player who completed their god's feat. Refreshed when the feat is
 * completed and whenever its owner logs in.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class MonumentHalo {

    private MonumentHalo() {
    }

    @SubscribeEvent
    public static void onFeat(RunicGodsEvents.AscendantFeatEvent event) {
        refresh(event.getPlayer());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            refresh(player);
        }
    }

    /** Sets the halo on the player's home monument, if it is loaded, from their mastery with its god. */
    public static void refresh(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        PlayerDivinityData.HomeMonument home = data.getHomeMonument();
        if (home == null || player.getServer() == null) return;
        ResourceLocation dimension = ResourceLocation.tryParse(home.dimension());
        ServerLevel level = dimension == null ? null
                : player.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
        if (level == null || !level.isLoaded(home.pos())) return;
        if (!(level.getBlockEntity(home.pos()) instanceof MonumentBlockEntity monument)
                || !player.getUUID().equals(monument.getOwner()) || monument.getGodId() == null) return;
        Mastery mastery = data.getDevotion().peekMastery(monument.getGodId());
        monument.setHalo(mastery != null && mastery.feat());
    }
}
