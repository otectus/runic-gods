package com.otectus.runic_gods;

import com.otectus.runic_gods.binding.BindingService;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.effect.EffectProfileCache;
import com.otectus.runic_gods.effect.effects.ConditionalCombatEffect;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

/**
 * The one place static server state is dropped when a server stops.
 *
 * An integrated client runs many servers in one JVM: leave a world and open
 * another, and anything static from the first - its gods, its cached effect
 * profiles, its in-flight guards - would otherwise leak into the second. Each
 * subsystem with its own lifecycle listener keeps it; the rest are cleared here.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class ServerLifecycleCleanup {

    private ServerLifecycleCleanup() {
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        RunicGodsDataManager.clear();
        EffectProfileCache.invalidateAll();
        BindingService.clear();
        ConditionalCombatEffect.clearCache();
        com.otectus.runic_gods.effect.DeathRetention.clearTransient();
        com.otectus.runic_gods.effect.VanillaCooldownReduction.clearAll();
        com.otectus.runic_gods.effect.effects.ReactiveEffectsEffect.clearAll();
        com.otectus.runic_gods.apostasy.LatentCurseManager.clearAll();
        com.otectus.runic_gods.rivalry.EventExecutor.clearAll();
        com.otectus.runic_gods.monument.ritual.RitualService.clearTransientState();
        com.otectus.runic_gods.network.StatusRequestPacket.clearAll();
        com.otectus.runic_gods.network.CodexRequestPacket.clearAll();
        com.otectus.runic_gods.prayer.PrayerManager.clearCompletedNonces();
        com.otectus.runic_gods.ceremony.CeremonyManager.clearAll();
        com.otectus.runic_gods.compat.mca.TownsteadCompat.clearOnServerStop();
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        ConditionalCombatEffect.forget(event.getEntity().getUUID());
        com.otectus.runic_gods.effect.DeathRetention.forget(event.getEntity().getUUID());
        com.otectus.runic_gods.network.StatusRequestPacket.forget(event.getEntity().getUUID());
        com.otectus.runic_gods.network.CodexRequestPacket.forget(event.getEntity().getUUID());
    }
}
