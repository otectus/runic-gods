package com.otectus.runic_gods.compat.ecosystem;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.compat.IntegrationRegistry;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;

/**
 * Optional reflection bridges for MagicNPCs and Ars 'n Spells (Forge 1.20.1).
 */
public final class MagicEcosystemCompat {

    private static volatile boolean initialized;
    private static volatile IntegrationRegistry.State magicNpcsState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String magicNpcsDetail = "-";
    private static volatile IntegrationRegistry.State arsNSpellsState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String arsNSpellsDetail = "-";

    @Nullable
    private static Method schoolGetMethod;
    @Nullable
    private static Method addManaMethod;
    @Nullable
    private static Method ironsOwnsSharedPool;
    @Nullable
    private static Object arsManaUnit;
    @Nullable
    private static Object ironsManaUnit;

    private MagicEcosystemCompat() {
    }

    public static synchronized void init() {
        if (initialized) return;
        initialized = true;
        if (!RunicSuiteCompat.enabled()) {
            magicNpcsState = modLoaded("magicnpcs") ? IntegrationRegistry.State.DISABLED : IntegrationRegistry.State.NOT_INSTALLED;
            arsNSpellsState = modLoaded("ars_n_spells") ? IntegrationRegistry.State.DISABLED : IntegrationRegistry.State.NOT_INSTALLED;
            magicNpcsDetail = arsNSpellsDetail = "ecosystemIntegrationEnabled = false";
            return;
        }
        initMagicNpcs();
        initArsNSpells();
    }

    private static boolean modLoaded(String id) {
        return ModList.get() != null && ModList.get().isLoaded(id);
    }

    private static void initMagicNpcs() {
        if (!modLoaded("magicnpcs")) return;
        try {
            Class<?> schoolData = Class.forName("com.otectus.magicnpcs.core.SchoolData");
            schoolGetMethod = schoolData.getMethod("getSchool", Entity.class);
            magicNpcsState = IntegrationRegistry.State.ACTIVE;
            magicNpcsDetail = "reads MagicNPCs caster schools cleanly alongside divine ally/devotion checks";
        } catch (ClassNotFoundException e) {
            magicNpcsState = IntegrationRegistry.State.UNSUPPORTED_VERSION;
            magicNpcsDetail = "MagicNPCs SchoolData not found";
        } catch (Throwable t) {
            magicNpcsState = IntegrationRegistry.State.FAILED;
            magicNpcsDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
            RunicGodsMod.LOGGER.warn("[RunicGods] MagicNPCs adapter failed: {}", magicNpcsDetail);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void initArsNSpells() {
        if (!modLoaded("ars_n_spells")) return;
        try {
            Class<?> bridge = Class.forName("com.otectus.arsnspells.bridge.BridgeManager");
            Class<?> unitCls = Class.forName("com.otectus.arsnspells.contract.ResourceUnit");
            arsManaUnit = Enum.valueOf((Class<Enum>) unitCls, "ARS_MANA");
            ironsManaUnit = Enum.valueOf((Class<Enum>) unitCls, "IRONS_MANA");
            addManaMethod = bridge.getMethod("addManaForMode", Player.class, float.class, unitCls);
            try {
                ironsOwnsSharedPool = bridge.getMethod("ironsOwnsSharedPool");
            } catch (NoSuchMethodException ignored) {
            }
            arsNSpellsState = IntegrationRegistry.State.ACTIVE;
            arsNSpellsDetail = "ceremonies and Nyxara rites restore unified Ars 'n Spells mana";
            MinecraftForge.EVENT_BUS.addListener(MagicEcosystemCompat::onCeremony);
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            arsNSpellsState = IntegrationRegistry.State.UNSUPPORTED_VERSION;
            arsNSpellsDetail = "Ars 'n Spells 3.5+ BridgeManager contract not recognized";
        } catch (Throwable t) {
            arsNSpellsState = IntegrationRegistry.State.FAILED;
            arsNSpellsDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
            RunicGodsMod.LOGGER.warn("[RunicGods] Ars 'n Spells adapter failed: {}", arsNSpellsDetail);
        }
    }

    @Nullable
    public static ResourceLocation getMagicNpcSchool(@Nullable Entity entity) {
        if (entity == null || magicNpcsState != IntegrationRegistry.State.ACTIVE || schoolGetMethod == null) {
            return null;
        }
        try {
            return (ResourceLocation) schoolGetMethod.invoke(null, entity);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static boolean restoreUnifiedMana(ServerPlayer player, float amount) {
        if (arsNSpellsState != IntegrationRegistry.State.ACTIVE || addManaMethod == null || amount <= 0f) {
            return false;
        }
        try {
            Object unit = arsManaUnit;
            if (ironsOwnsSharedPool != null && Boolean.TRUE.equals(ironsOwnsSharedPool.invoke(null)) && ironsManaUnit != null) {
                unit = ironsManaUnit;
            }
            addManaMethod.invoke(null, player, amount, unit);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void onCeremony(RunicGodsEvents.CeremonyCompletedEvent event) {
        float restore = event.getGodId().endsWith(":nyxara") ? 60.0f : 25.0f;
        restoreUnifiedMana(event.getPlayer(), restore);
    }

    public static IntegrationRegistry.State magicNpcsStatus() { if (!initialized) init(); return magicNpcsState; }
    public static String magicNpcsDetail() { if (!initialized) init(); return magicNpcsDetail; }
    public static IntegrationRegistry.State arsNSpellsStatus() { if (!initialized) init(); return arsNSpellsState; }
    public static String arsNSpellsDetail() { if (!initialized) init(); return arsNSpellsDetail; }
}
