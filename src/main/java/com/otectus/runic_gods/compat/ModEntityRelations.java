package com.otectus.runic_gods.compat;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.item.ability.WeaponSummons;
import com.otectus.runic_gods.offering.EvidenceTracker;
import com.otectus.runic_gods.util.PersistentData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.AnimalTameEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Optional;
import java.util.UUID;

/**
 * Unified companion, summon, and peaceful citizen resolution across vanilla and
 * Runecraft RPG optional mods ({@code petting}, {@code recruits}, {@code irons_spellbooks}
 * player summons, {@code ars_nouveau} familiars, and {@code mca} hostile villager checks),
 * plus untameable guards for avatars and runic summons.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class ModEntityRelations {

    static final String[] MCA_VILLAGER_CLASS_CANDIDATES = {
            "forge.net.conczin.mca.entity.VillagerEntityMCA",
            "net.conczin.mca.entity.VillagerEntityMCA",
            "forge.net.mca.entity.VillagerEntityMCA",
            "net.mca.entity.VillagerEntityMCA"
    };

    private static volatile boolean initialized;

    private static volatile IntegrationRegistry.State pettingState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String pettingDetail = "-";

    private static volatile IntegrationRegistry.State recruitsState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String recruitsDetail = "-";

    private static volatile IntegrationRegistry.State arsState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String arsDetail = "-";

    private static volatile IntegrationRegistry.State mcaState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String mcaDetail = "-";

    @Nullable
    private static Method pettingIsTamed;
    @Nullable
    private static Method pettingGetOwnerUuid;

    @Nullable
    private static Class<?> recruitClass;
    @Nullable
    private static Method recruitGetOwnerUuid;

    @Nullable
    private static Class<?> magicSummonClass;
    @Nullable
    private static Method magicSummonGetSummoner;

    @Nullable
    private static Class<?> familiarClass;
    @Nullable
    private static Method familiarGetOwnerId;

    @Nullable
    private static volatile McaHostileProbe mcaHostileProbe;

    record McaHostileProbe(Class<?> villagerClass, MethodHandle isHostileHandle) {
        boolean isHostile(@Nullable Object entity) {
            if (entity == null || !villagerClass.isInstance(entity)) {
                return false;
            }
            try {
                return (boolean) isHostileHandle.invokeExact(entity);
            } catch (Throwable ignored) {
                return false;
            }
        }
    }

    private ModEntityRelations() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initPetting();
        initRecruits();
        initIronsSummons();
        initArsFamiliars();
        initMca();
        initialized = true;
    }

    private static boolean modLoaded(String modId) {
        return ModList.get() != null && ModList.get().isLoaded(modId);
    }

    private static void initPetting() {
        if (!modLoaded("petting")) {
            pettingState = IntegrationRegistry.State.NOT_INSTALLED;
            pettingDetail = "-";
            return;
        }
        try {
            Class<?> helper = Class.forName("net.yigitguven.petting.util.PetHelper");
            pettingIsTamed = helper.getMethod("isTamed", LivingEntity.class);
            pettingGetOwnerUuid = helper.getMethod("getOwnerUUID", LivingEntity.class);
            pettingState = IntegrationRegistry.State.ACTIVE;
            pettingDetail = "tamed pets are protected allies; avatars and summons reject taming treats";
        } catch (Throwable t) {
            pettingState = IntegrationRegistry.State.FAILED;
            pettingDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
            RunicGodsMod.LOGGER.warn("[RunicGods] Petting relation adapter failed: {}", pettingDetail);
        }
    }

    private static void initRecruits() {
        if (!modLoaded("recruits")) {
            recruitsState = IntegrationRegistry.State.NOT_INSTALLED;
            recruitsDetail = "-";
            return;
        }
        try {
            Class<?> cls = Class.forName("com.talhanation.recruits.entities.AbstractRecruitEntity");
            recruitGetOwnerUuid = cls.getMethod("getOwnerUUID");
            recruitClass = cls;
            recruitsState = IntegrationRegistry.State.ACTIVE;
            recruitsDetail = "peaceful and owned recruits count as allies and credit their commander";
        } catch (Throwable t) {
            recruitsState = IntegrationRegistry.State.FAILED;
            recruitsDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
            RunicGodsMod.LOGGER.warn("[RunicGods] Recruits relation adapter failed: {}", recruitsDetail);
        }
    }

    private static void initIronsSummons() {
        if (!modLoaded("irons_spellbooks")) {
            return;
        }
        try {
            Class<?> cls = Class.forName("io.redspace.ironsspellbooks.entity.mobs.IMagicSummon");
            magicSummonGetSummoner = cls.getMethod("getSummoner");
            magicSummonClass = cls;
        } catch (Throwable t) {
            RunicGodsMod.LOGGER.warn("[RunicGods] Iron's Spellbooks summon reflection failed: {}", t.getMessage());
        }
    }

    private static void initArsFamiliars() {
        if (!modLoaded("ars_nouveau")) {
            arsState = IntegrationRegistry.State.NOT_INSTALLED;
            arsDetail = "-";
            return;
        }
        try {
            Class<?> cls = Class.forName("com.hollingsworth.arsnouveau.api.familiar.IFamiliar");
            familiarGetOwnerId = cls.getMethod("getOwnerID");
            familiarClass = cls;
            arsState = IntegrationRegistry.State.ACTIVE;
            arsDetail = "Ars Nouveau familiars are protected allies and credit their caster";
        } catch (Throwable t) {
            arsState = IntegrationRegistry.State.FAILED;
            arsDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
            RunicGodsMod.LOGGER.warn("[RunicGods] Ars Nouveau familiar adapter failed: {}", arsDetail);
        }
    }

    private static void initMca() {
        if (!modLoaded("mca")) {
            mcaHostileProbe = null;
            mcaState = IntegrationRegistry.State.NOT_INSTALLED;
            mcaDetail = "-";
            return;
        }
        try {
            McaHostileProbe probe = resolveMcaHostileProbe(MCA_VILLAGER_CLASS_CANDIDATES);
            if (probe == null) {
                mcaHostileProbe = null;
                mcaState = IntegrationRegistry.State.FAILED;
                mcaDetail = "VillagerEntityMCA#isHostile() not found";
                RunicGodsMod.LOGGER.warn("[RunicGods] MCA relation adapter failed: {}", mcaDetail);
                return;
            }
            mcaHostileProbe = probe;
            mcaState = IntegrationRegistry.State.ACTIVE;
            mcaDetail = "hostile MCA villagers excluded from citizen protection; MCA zombie villagers count as worthy foes";
        } catch (Throwable t) {
            mcaHostileProbe = null;
            mcaState = IntegrationRegistry.State.FAILED;
            mcaDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
            RunicGodsMod.LOGGER.warn("[RunicGods] MCA relation adapter failed: {}", mcaDetail);
        }
    }

    @Nullable
    static McaHostileProbe resolveMcaHostileProbe(String... candidateClassNames) {
        ClassLoader loader = ModEntityRelations.class.getClassLoader();
        for (String className : candidateClassNames) {
            try {
                Class<?> cls = Class.forName(className, false, loader);
                Method method = cls.getMethod("isHostile");
                if (Modifier.isStatic(method.getModifiers())
                        || (method.getReturnType() != boolean.class && method.getReturnType() != Boolean.class)) {
                    continue;
                }
                MethodHandle handle = MethodHandles.publicLookup()
                        .unreflect(method)
                        .asType(MethodType.methodType(boolean.class, Object.class));
                return new McaHostileProbe(cls, handle);
            } catch (ClassNotFoundException ignored) {
                // Probe next MCA package layout candidate.
            } catch (Throwable t) {
                RunicGodsMod.LOGGER.warn("[RunicGods] Failed to bind {}#isHostile(): {}", className, t.getMessage());
            }
        }
        return null;
    }

    static synchronized AutoCloseable withMcaHostileProbeForTests(@Nullable McaHostileProbe probe) {
        boolean prevInitialized = initialized;
        McaHostileProbe prevProbe = mcaHostileProbe;
        initialized = true;
        mcaHostileProbe = probe;
        return () -> {
            synchronized (ModEntityRelations.class) {
                mcaHostileProbe = prevProbe;
                initialized = prevInitialized;
            }
        };
    }

    public static IntegrationRegistry.State pettingStatus() {
        if (!initialized) init();
        return pettingState;
    }

    public static String pettingDetail() {
        if (!initialized) init();
        return pettingDetail;
    }

    public static IntegrationRegistry.State recruitsStatus() {
        if (!initialized) init();
        return recruitsState;
    }

    public static String recruitsDetail() {
        if (!initialized) init();
        return recruitsDetail;
    }

    public static IntegrationRegistry.State arsStatus() {
        if (!initialized) init();
        return arsState;
    }

    public static String arsDetail() {
        if (!initialized) init();
        return arsDetail;
    }

    public static IntegrationRegistry.State mcaStatus() {
        if (!initialized) init();
        return mcaState;
    }

    public static String mcaDetail() {
        if (!initialized) init();
        return mcaDetail;
    }

    /**
     * Resolves a player-like owner UUID for vanilla ownables, weapon summons,
     * Petting pets, Recruits, Ars Nouveau familiars, and Iron's Spellbooks
     * summons whose summoner is a Player (hostile mob summons return {@code null}).
     */
    @Nullable
    public static UUID companionOwnerUuid(@Nullable Entity entity) {
        if (entity == null) {
            return null;
        }
        if (entity instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) {
            return ownable.getOwnerUUID();
        }
        UUID weaponOwner = PersistentData.getUUID(entity, WeaponSummons.OWNER);
        if (weaponOwner != null) {
            return weaponOwner;
        }
        if (!initialized) {
            init();
        }
        if (entity instanceof LivingEntity living && pettingIsTamed != null && pettingGetOwnerUuid != null) {
            try {
                if (Boolean.TRUE.equals(pettingIsTamed.invoke(null, living))) {
                    Object raw = pettingGetOwnerUuid.invoke(null, living);
                    if (raw instanceof Optional<?> opt && opt.isPresent() && opt.get() instanceof UUID id) {
                        return id;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (recruitClass != null && recruitGetOwnerUuid != null && recruitClass.isInstance(entity)) {
            try {
                if (recruitGetOwnerUuid.invoke(entity) instanceof UUID id) {
                    return id;
                }
            } catch (Throwable ignored) {
            }
        }
        if (familiarClass != null && familiarGetOwnerId != null && familiarClass.isInstance(entity)) {
            try {
                if (familiarGetOwnerId.invoke(entity) instanceof UUID id) {
                    return id;
                }
            } catch (Throwable ignored) {
            }
        }
        if (magicSummonClass != null && magicSummonGetSummoner != null && magicSummonClass.isInstance(entity)) {
            try {
                // Only treat player-cast summons as player companions; boss/mob summons remain hostile.
                if (magicSummonGetSummoner.invoke(entity) instanceof Player owner) {
                    return owner.getUUID();
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    @Nullable
    public static ServerPlayer playerOwner(@Nullable Entity entity, @Nullable MinecraftServer server) {
        if (entity == null || server == null) {
            return null;
        }
        if (entity instanceof OwnableEntity ownable && ownable.getOwner() instanceof ServerPlayer owner) {
            return owner;
        }
        UUID ownerId = companionOwnerUuid(entity);
        return ownerId == null ? null : server.getPlayerList().getPlayer(ownerId);
    }

    public static boolean isCompanion(@Nullable Entity entity) {
        return companionOwnerUuid(entity) != null;
    }

    /**
     * True when {@code target} is a hostile MCA villager (such as an Outlaw/Bandit/Cultist)
     * as reported reflectively by {@code VillagerEntityMCA#isHostile()}.
     */
    public static boolean isHostileMcaVillager(@Nullable Entity target) {
        if (target == null) {
            return false;
        }
        if (!initialized) {
            init();
        }
        McaHostileProbe probe = mcaHostileProbe;
        return probe != null && probe.isHostile(target);
    }

    /** Peaceful village/settlement defender or citizen not currently hostile toward {@code actor}. */
    public static boolean isFriendlyCitizen(@Nullable Entity target, @Nullable LivingEntity actor) {
        if (target == null || target instanceof Enemy) {
            return false;
        }
        if (target instanceof Mob mob && actor != null && mob.getTarget() == actor) {
            return false;
        }
        if (target instanceof AbstractVillager) {
            return !isHostileMcaVillager(target);
        }
        if (target instanceof AbstractGolem) {
            return true;
        }
        return isFriendlyRecruit(target, actor);
    }

    /** True when {@code target} is a Recruits mod NPC not hostile toward {@code actor}. */
    public static boolean isFriendlyRecruit(@Nullable Entity target, @Nullable LivingEntity actor) {
        if (target == null || target instanceof Enemy) {
            return false;
        }
        if (target instanceof Mob mob && actor != null && mob.getTarget() == actor) {
            return false;
        }
        if (!initialized) {
            init();
        }
        return recruitClass != null && recruitClass.isInstance(target);
    }

    /** True when {@code target} belongs to a player companion/summon that {@code actor} should not harm. */
    public static boolean isProtectedCompanion(@Nullable Player actor, @Nullable Entity target) {
        if (target == null) {
            return false;
        }
        if (target instanceof Mob mob && actor != null && mob.getTarget() == actor) {
            return false;
        }
        return isCompanion(target);
    }

    private static boolean isUntameableRunicEntity(@Nullable Entity target) {
        return target instanceof GodBossEntity || (target != null && EvidenceTracker.isRunicSummon(target));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAnimalTame(AnimalTameEvent event) {
        if (isUntameableRunicEntity(event.getAnimal())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPettingTreatInteract(PlayerInteractEvent.EntityInteract event) {
        if (shouldCancelPettingInteract(event.getTarget(), event.getItemStack().getItem())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPettingTreatInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (shouldCancelPettingInteract(event.getTarget(), event.getItemStack().getItem())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    private static boolean shouldCancelPettingInteract(Entity target, net.minecraft.world.item.Item item) {
        if (!isUntameableRunicEntity(target)) {
            return false;
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(item);
        return itemId != null && "petting".equals(itemId.getNamespace());
    }
}
