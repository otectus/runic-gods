package com.otectus.runic_gods.compat.mca;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.compat.IntegrationRegistry;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.order.OrderService;
import com.otectus.runic_gods.order.OrderStandingState;
import com.otectus.runic_gods.order.SettlementFaithService;
import com.otectus.runic_gods.site.SacredSiteRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Reflection-isolated optional bridges for the MCA ecosystem add-ons (Forge 1.20.1).
 * Verified against MCAConversations 2.1.x, MCAQuests 2.0.x, MCAReputation 0.7.x,
 * MCAKingdoms 0.6/0.7.x, MCACrime 1.0.x, and MCAActivities 0.1/0.2.x.
 */
public final class McaEcosystemCompat {

    private static final ResourceLocation RUNES_SOURCE_ID = new ResourceLocation(RunicGodsMod.MODID, "living_pantheon");

    private static volatile boolean initialized;

    private static volatile IntegrationRegistry.State conversationsState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String conversationsDetail = "-";

    private static volatile IntegrationRegistry.State questsState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String questsDetail = "-";

    private static volatile IntegrationRegistry.State reputationState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String reputationDetail = "-";

    private static volatile IntegrationRegistry.State kingdomsState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String kingdomsDetail = "-";

    private static volatile IntegrationRegistry.State crimeState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String crimeDetail = "-";

    private static volatile IntegrationRegistry.State activitiesState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String activitiesDetail = "-";

    // MCA: Conversations v1 API handles
    @Nullable private static Method convIsAvailable;
    @Nullable private static Method convPublishExternal;
    @Nullable private static Constructor<?> socialEventViewCtor;
    @Nullable private static Object socialMilestoneType;
    @Nullable private static Object socialLocalVisibility;

    // MCA: Reputation API handles
    @Nullable private static Method repResolveCommunity;
    @Nullable private static Method repGetScoreOrZero;

    // MCA: Kingdoms API handles
    @Nullable private static Method kingdomsGetApi;
    @Nullable private static Method kingdomsSettlementAt;

    private McaEcosystemCompat() {
    }

    public static boolean enabled() {
        try {
            return RunicGodsConfig.COMMON.mcaIntegrationEnabled.get();
        } catch (RuntimeException e) {
            return true;
        }
    }

    public static synchronized void init() {
        if (initialized) return;
        initialized = true;
        if (!enabled()) {
            disableAll();
            return;
        }
        initConversations();
        initQuests();
        initReputation();
        initKingdoms();
        initCrime();
        initActivities();
    }

    private static void disableAll() {
        conversationsState = modLoaded("mcaconversations") ? IntegrationRegistry.State.DISABLED : IntegrationRegistry.State.NOT_INSTALLED;
        questsState = modLoaded("mcaquests") ? IntegrationRegistry.State.DISABLED : IntegrationRegistry.State.NOT_INSTALLED;
        reputationState = modLoaded("mcareputation") ? IntegrationRegistry.State.DISABLED : IntegrationRegistry.State.NOT_INSTALLED;
        kingdomsState = modLoaded("mcakingdoms") ? IntegrationRegistry.State.DISABLED : IntegrationRegistry.State.NOT_INSTALLED;
        crimeState = modLoaded("mcacrime") ? IntegrationRegistry.State.DISABLED : IntegrationRegistry.State.NOT_INSTALLED;
        activitiesState = modLoaded("mcaactivities") ? IntegrationRegistry.State.DISABLED : IntegrationRegistry.State.NOT_INSTALLED;
        conversationsDetail = questsDetail = reputationDetail = kingdomsDetail = crimeDetail = activitiesDetail = "mcaIntegrationEnabled = false";
    }

    private static boolean modLoaded(String id) {
        return ModList.get() != null && ModList.get().isLoaded(id);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Event> void subscribe(Class<?> rawEventClass, Consumer<T> handler) {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, (Class<T>) rawEventClass, handler);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void initConversations() {
        if (!modLoaded("mcaconversations")) return;
        try {
            Class<?> api = Class.forName("dev.otectus.mcaconversations.api.v1.McaConversationsApi");
            Class<?> eventViewCls = Class.forName("dev.otectus.mcaconversations.api.v1.event.SocialEventView");
            Class<?> eventTypeCls = Class.forName("dev.otectus.mcaconversations.api.v1.event.SocialEventType");
            Class<?> visibilityCls = Class.forName("dev.otectus.mcaconversations.api.v1.event.SocialEventVisibility");

            convIsAvailable = api.getMethod("isAvailable");
            convPublishExternal = api.getMethod("publishExternalEvent", MinecraftServer.class, eventViewCls);
            socialEventViewCtor = eventViewCls.getConstructor(
                    UUID.class, eventTypeCls, ResourceLocation.class,
                    Optional.class, Optional.class, Set.class, Optional.class,
                    long.class, long.class, Optional.class, int.class,
                    visibilityCls, Map.class);
            socialMilestoneType = Enum.valueOf((Class<Enum>) eventTypeCls, "PERSONAL_MILESTONE_ACHIEVED");
            socialLocalVisibility = Enum.valueOf((Class<Enum>) visibilityCls, "LOCAL_SETTLEMENT");

            conversationsState = IntegrationRegistry.State.ACTIVE;
            conversationsDetail = "publishes divine milestone social events via McaConversationsApi v1";
            MinecraftForge.EVENT_BUS.addListener(McaEcosystemCompat::onPlayerBound);
            MinecraftForge.EVENT_BUS.addListener(McaEcosystemCompat::onTierChange);
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            conversationsState = IntegrationRegistry.State.UNSUPPORTED_VERSION;
            conversationsDetail = "McaConversationsApi v1 not found (requires MCAConversations 2.1+)";
        } catch (Throwable t) {
            conversationsState = IntegrationRegistry.State.FAILED;
            conversationsDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
            RunicGodsMod.LOGGER.warn("[RunicGods] MCA:Conversations adapter failed: {}", conversationsDetail);
        }
    }

    private static void initQuests() {
        if (!modLoaded("mcaquests")) return;
        try {
            Class<?> completed = Class.forName("dev.otectus.mcaquests.api.event.QuestCompletedEvent");
            Method getPlayer = findPlayerGetter(completed);
            if (getPlayer == null) {
                questsState = IntegrationRegistry.State.UNSUPPORTED_VERSION;
                questsDetail = "QuestCompletedEvent#getPlayer() not found";
                return;
            }
            subscribe(completed, event -> {
                try {
                    Object raw = getPlayer.invoke(event);
                    if (raw instanceof ServerPlayer player) {
                        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
                        if (data != null && data.isBound()) {
                            OrderService.grantStanding(player, OrderService.orderIdForGod(data.getChosenGodId()), 4);
                        }
                    }
                } catch (Throwable ignored) {
                }
            });
            questsState = IntegrationRegistry.State.ACTIVE;
            questsDetail = "completed MCA settlement quests grant patron order standing";
        } catch (ClassNotFoundException e) {
            questsState = IntegrationRegistry.State.UNSUPPORTED_VERSION;
            questsDetail = "MCAQuests QuestCompletedEvent not found";
        } catch (Throwable t) {
            questsState = IntegrationRegistry.State.FAILED;
            questsDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
        }
    }

    private static void initReputation() {
        if (!modLoaded("mcareputation")) return;
        try {
            Class<?> api = Class.forName("dev.otectus.mcareputation.api.McaReputationApi");
            Class<?> communityKeyCls = Class.forName("dev.otectus.mcareputation.community.CommunityKey");
            repResolveCommunity = api.getMethod("resolveCommunity", ServerLevel.class, BlockPos.class, int.class);
            repGetScoreOrZero = api.getMethod("getScoreOrZero", MinecraftServer.class, UUID.class, communityKeyCls);
            reputationState = IntegrationRegistry.State.ACTIVE;
            reputationDetail = "settlement religious patronage reads MCA reputation standing";
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            reputationState = IntegrationRegistry.State.UNSUPPORTED_VERSION;
            reputationDetail = "McaReputationApi community standing query not found";
        } catch (Throwable t) {
            reputationState = IntegrationRegistry.State.FAILED;
            reputationDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
        }
    }

    private static void initKingdoms() {
        if (!modLoaded("mcakingdoms")) return;
        try {
            Class<?> api = Class.forName("dev.otectus.mcakingdoms.api.McaKingdomsApi");
            kingdomsGetApi = api.getMethod("get", MinecraftServer.class);
            Class<?> serviceCls = kingdomsGetApi.getReturnType();
            kingdomsSettlementAt = serviceCls.getMethod("getSettlementAt", ServerLevel.class, BlockPos.class);
            kingdomsState = IntegrationRegistry.State.ACTIVE;
            kingdomsDetail = "binds settlement patronage to authoritative MCAKingdoms settlements";
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            kingdomsState = IntegrationRegistry.State.UNSUPPORTED_VERSION;
            kingdomsDetail = "MCAKingdoms KingdomsService#getSettlementAt not found";
        } catch (Throwable t) {
            kingdomsState = IntegrationRegistry.State.FAILED;
            kingdomsDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void initCrime() {
        if (!modLoaded("mcacrime")) return;
        try {
            Class<?> api = Class.forName("dev.otectus.mcacrime.api.McaCrimeApi");
            Class<?> providerIface = Class.forName("dev.otectus.mcacrime.api.CombatExemptionProvider");
            Class<?> decisionCls = Class.forName("dev.otectus.mcacrime.api.model.CombatExemptionDecision");
            Class<?> actViewCls = Class.forName("dev.otectus.mcacrime.api.model.CombatActView");
            Class<?> actKindCls = Class.forName("dev.otectus.mcacrime.api.model.CombatActKind");

            Method registerExemption = api.getMethod("registerCombatExemptionProvider", ResourceLocation.class, providerIface);
            Method actActorId = actViewCls.getMethod("actorId");
            Method actVictimId = actViewCls.getMethod("victimId");
            Method actDimension = actViewCls.getMethod("dimension");
            Method actGameTime = actViewCls.getMethod("gameTime");
            Constructor<?> decisionCtor = decisionCls.getConstructor(
                    ResourceLocation.class, String.class, ResourceLocation.class,
                    Set.class, Set.class, long.class, String.class);
            Set<?> allKinds = EnumSet.allOf((Class<Enum>) actKindCls);

            Object proxy = Proxy.newProxyInstance(providerIface.getClassLoader(), new Class<?>[]{providerIface},
                    (p, method, args) -> {
                        if (!"decide".equals(method.getName()) || args == null || args.length != 1 || args[0] == null) {
                            return Optional.empty();
                        }
                        try {
                            Object act = args[0];
                            UUID actorId = (UUID) actActorId.invoke(act);
                            UUID victimId = (UUID) actVictimId.invoke(act);
                            ResourceLocation dim = (ResourceLocation) actDimension.invoke(act);
                            long gameTime = (long) actGameTime.invoke(act);
                            if (isDivineEncounterCombat(dim, actorId, victimId)) {
                                Set<UUID> participants = new java.util.LinkedHashSet<>();
                                if (actorId != null) participants.add(actorId);
                                if (victimId != null) participants.add(victimId);
                                Object decision = decisionCtor.newInstance(
                                        RUNES_SOURCE_ID, "divine_encounter", dim, allKinds,
                                        participants, gameTime + 200L, "Runic Gods avatar or apostasy trial");
                                return Optional.of(decision);
                            }
                        } catch (Throwable ignored) {
                        }
                        return Optional.empty();
                    });
            registerExemption.invoke(null, RUNES_SOURCE_ID, proxy);
            crimeState = IntegrationRegistry.State.ACTIVE;
            crimeDetail = "divine avatar and trial encounters exempt from MCA Crime flags";
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            crimeState = IntegrationRegistry.State.UNSUPPORTED_VERSION;
            crimeDetail = "MCACrime CombatExemptionProvider API not recognized";
        } catch (Throwable t) {
            crimeState = IntegrationRegistry.State.FAILED;
            crimeDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
        }
    }

    private static boolean isDivineEncounterCombat(@Nullable ResourceLocation dim, @Nullable UUID actorId, @Nullable UUID victimId) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || dim == null) return false;
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, dim));
        if (level == null) return false;
        for (UUID id : new UUID[]{actorId, victimId}) {
            if (id == null) continue;
            Entity e = level.getEntity(id);
            if (e instanceof GodBossEntity) return true;
            if (e != null && e.getTags().contains("runic_gods_trial_summon")) return true;
            if (e instanceof ServerPlayer sp) {
                PlayerDivinityData d = PlayerDivinityCapability.get(sp).orElse(null);
                if (d != null && d.isInApostasyTrial()) return true;
            }
        }
        return false;
    }

    private static void initActivities() {
        if (!modLoaded("mcaactivities")) return;
        try {
            Class<?> eventsCls = Class.forName("dev.otectus.mcaactivities.api.event.ActivityEvents$ActivityCompletedEvent");
            Method getParticipants = eventsCls.getMethod("getParticipants");
            subscribe(eventsCls, event -> {
                try {
                    MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
                    if (server == null) return;
                    Object raw = getParticipants.invoke(event);
                    if (raw instanceof List<?> list) {
                        for (Object item : list) {
                            if (item instanceof UUID uuid) {
                                ServerPlayer player = server.getPlayerList().getPlayer(uuid);
                                if (player != null) {
                                    PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
                                    if (data != null && data.isBound()) {
                                        OrderService.grantStanding(player, OrderService.orderIdForGod(data.getChosenGodId()), 2);
                                    }
                                }
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            });
            activitiesState = IntegrationRegistry.State.ACTIVE;
            activitiesDetail = "settlement activities respect active leases and grant modest order standing";
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            activitiesState = IntegrationRegistry.State.UNSUPPORTED_VERSION;
            activitiesDetail = "MCAActivities ActivityCompletedEvent not found";
        } catch (Throwable t) {
            activitiesState = IntegrationRegistry.State.FAILED;
            activitiesDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
        }
    }

    public static boolean hasActiveMcaLease(Entity entity) {
        var tag = com.otectus.runic_gods.util.PersistentData.peek(entity);
        if (tag == null) return false;
        return tag.contains("mcacrime:detained")
                || tag.contains("mcakingdoms:duty")
                || tag.contains("mcaquests:escort")
                || tag.contains("mcaactivities:active");
    }

    public static int queryCommunityReputation(ServerPlayer player, BlockPos pos) {
        if (reputationState != IntegrationRegistry.State.ACTIVE || repResolveCommunity == null
                || repGetScoreOrZero == null || player.getServer() == null) {
            return 0;
        }
        try {
            Object opt = repResolveCommunity.invoke(null, player.serverLevel(), pos, 64);
            if (opt instanceof Optional<?> o && o.isPresent()) {
                Object score = repGetScoreOrZero.invoke(null, player.getServer(), player.getUUID(), o.get());
                if (score instanceof Integer i) return i;
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    public static Optional<SettlementFaithService.ExternalSettlement> findKingdomSettlement(ServerLevel level, BlockPos pos) {
        if (kingdomsState != IntegrationRegistry.State.ACTIVE || kingdomsGetApi == null || kingdomsSettlementAt == null
                || level.getServer() == null) {
            return Optional.empty();
        }
        try {
            Object api = kingdomsGetApi.invoke(null, level.getServer());
            if (api == null) return Optional.empty();
            Object raw = kingdomsSettlementAt.invoke(api, level, pos);
            Object settlement = raw instanceof Optional<?> opt ? opt.orElse(null) : raw;
            if (settlement == null) return Optional.empty();
            Object idObj = invokeFirst(settlement, "id", "getId", "uuid", "getUuid");
            Object nameObj = invokeFirst(settlement, "displayName", "name", "getName");
            Object anchorObj = invokeFirst(settlement, "anchor", "center");
            if (idObj == null) return Optional.empty();
            String id = idObj.toString();
            String name = nameObj == null ? id : nameObj.toString();
            BlockPos center = anchorObj instanceof BlockPos bp ? bp.immutable() : pos.immutable();
            return Optional.of(new SettlementFaithService.ExternalSettlement("mcakingdoms:" + id, name, center));
        } catch (Throwable ignored) {
            return Optional.empty();
        }
    }

    private static void onPlayerBound(RunicGodsEvents.PlayerBoundEvent event) {
        publishEvent(event.getPlayer(), "runic_gods:patron_bound", Map.of("god", event.getGodId()));
    }

    private static void onTierChange(RunicGodsEvents.TierChangeEvent event) {
        if (event.isPromotion() && event.getGod() != null) {
            publishEvent(event.getPlayer(), "runic_gods:tier_promoted",
                    Map.of("god", event.getGod().id().toString(), "tier", event.getNewTier().getTierKey()));
        }
    }

    public static void publishSiteDiscovered(ServerPlayer player, SacredSiteRegistry.Record site) {
        publishEvent(player, "runic_gods:sacred_site_discovered",
                Map.of("god", site.godId(), "kind", site.kind().key()));
    }

    public static void publishOrderRankChanged(ServerPlayer player, String orderId, OrderStandingState.Rank rank) {
        publishEvent(player, "runic_gods:order_rank_changed",
                Map.of("order", orderId, "rank", rank.key()));
    }

    public static boolean publishEvent(ServerPlayer player, String eventType, Map<String, String> payload) {
        if (conversationsState != IntegrationRegistry.State.ACTIVE || convPublishExternal == null
                || socialEventViewCtor == null || player.getServer() == null) {
            return false;
        }
        try {
            if (convIsAvailable != null && !Boolean.TRUE.equals(convIsAvailable.invoke(null))) {
                return false;
            }
            long gameTime = player.serverLevel().getGameTime();
            long gameDay = player.serverLevel().getDayTime() / 24000L;
            Map<String, String> copy = new LinkedHashMap<>();
            copy.put("event_type", eventType);
            copy.putAll(payload);
            Object view = socialEventViewCtor.newInstance(
                    UUID.randomUUID(),
                    socialMilestoneType,
                    RUNES_SOURCE_ID,
                    Optional.of(player.getUUID()),
                    Optional.empty(),
                    Set.of(player.getUUID()),
                    Optional.empty(),
                    gameDay,
                    gameTime,
                    Optional.empty(),
                    0,
                    socialLocalVisibility,
                    copy);
            return Boolean.TRUE.equals(convPublishExternal.invoke(null, player.getServer(), view));
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Nullable
    private static Method findPlayerGetter(Class<?> cls) {
        for (String name : new String[]{"getPlayer", "player", "getEntity"}) {
            try {
                return cls.getMethod(name);
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    @Nullable
    private static Object invokeFirst(Object target, String... names) {
        for (String n : names) {
            try {
                return target.getClass().getMethod(n).invoke(target);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    public static IntegrationRegistry.State conversationsStatus() { if (!initialized) init(); return conversationsState; }
    public static String conversationsDetail() { if (!initialized) init(); return conversationsDetail; }
    public static IntegrationRegistry.State questsStatus() { if (!initialized) init(); return questsState; }
    public static String questsDetail() { if (!initialized) init(); return questsDetail; }
    public static IntegrationRegistry.State reputationStatus() { if (!initialized) init(); return reputationState; }
    public static String reputationDetail() { if (!initialized) init(); return reputationDetail; }
    public static IntegrationRegistry.State kingdomsStatus() { if (!initialized) init(); return kingdomsState; }
    public static String kingdomsDetail() { if (!initialized) init(); return kingdomsDetail; }
    public static IntegrationRegistry.State crimeStatus() { if (!initialized) init(); return crimeState; }
    public static String crimeDetail() { if (!initialized) init(); return crimeDetail; }
    public static IntegrationRegistry.State activitiesStatus() { if (!initialized) init(); return activitiesState; }
    public static String activitiesDetail() { if (!initialized) init(); return activitiesDetail; }
}
