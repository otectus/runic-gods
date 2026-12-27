package com.otectus.runic_gods.compat;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.devotion.DevotionEvents;
import com.otectus.runic_gods.offering.EvidenceTracker;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Optional reflection listeners for the Immersive progression mods:
 * Brewing, Enchanting, Tanning, and Jewelry.
 *
 * Their custom stations bypass vanilla cauldron/enchant/crafting listeners or
 * mint distinct equipment, so these bridges forward valid completed results to
 * {@link DevotionEvents} and {@link EvidenceTracker}.
 */
public final class ImmersiveCompat {

    private static volatile boolean initialized;

    private static volatile IntegrationRegistry.State brewingState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String brewingDetail = "-";

    private static volatile IntegrationRegistry.State enchantingState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String enchantingDetail = "-";

    private static volatile IntegrationRegistry.State tanningState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String tanningDetail = "-";

    private static volatile IntegrationRegistry.State jewelryState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String jewelryDetail = "-";

    private static volatile IntegrationRegistry.State woolState = IntegrationRegistry.State.NOT_INSTALLED;
    private static volatile String woolDetail = "-";

    private ImmersiveCompat() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        initBrewing();
        initEnchanting();
        initTanning();
        initJewelry();
        initWool();
    }

    private static boolean modLoaded(String modId) {
        return ModList.get() != null && ModList.get().isLoaded(modId);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Event> void subscribe(Class<?> rawEventClass, Consumer<T> handler) {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, (Class<T>) rawEventClass, handler);
    }

    private static void initBrewing() {
        if (!modLoaded("immersive_brewing")) {
            brewingState = IntegrationRegistry.State.NOT_INSTALLED;
            brewingDetail = "-";
            return;
        }
        try {
            Class<?> brewPostCls = Class.forName("com.otectus.immersivebrewing.api.event.BrewResultEvent$Post");
            Method brewPlayer = brewPostCls.getMethod("player");
            Method brewOutput = brewPostCls.getMethod("output");
            subscribe(brewPostCls, event -> {
                try {
                    handleBrew(brewPlayer.invoke(event), brewOutput.invoke(event));
                } catch (Throwable ignored) {
                }
            });

            Class<?> batchCls = Class.forName("com.otectus.immersivebrewing.api.event.BatchRefinedEvent");
            Method batchPlayer = batchCls.getMethod("player");
            Method batchOutput = batchCls.getMethod("output");
            subscribe(batchCls, event -> {
                try {
                    handleBrew(batchPlayer.invoke(event), batchOutput.invoke(event));
                } catch (Throwable ignored) {
                }
            });

            brewingState = IntegrationRegistry.State.ACTIVE;
            brewingDetail = "kettle brews and alembic batches credit Nyxara brewing devotion";
        } catch (Throwable t) {
            brewingState = IntegrationRegistry.State.FAILED;
            brewingDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
            RunicGodsMod.LOGGER.warn("[RunicGods] Immersive Brewing adapter failed: {}", brewingDetail);
        }
    }

    private static void handleBrew(@Nullable Object rawPlayer, @Nullable Object rawStack) {
        if (!(rawPlayer instanceof ServerPlayer player) || !(rawStack instanceof ItemStack stack) || stack.isEmpty()) {
            return;
        }
        List<MobEffectInstance> effects = PotionUtils.getMobEffects(stack);
        if (effects.isEmpty()) {
            return;
        }
        String customFallback = effects.stream()
                .map(inst -> String.valueOf(BuiltInRegistries.MOB_EFFECT.getKey(inst.getEffect())))
                .sorted()
                .collect(Collectors.joining("+"));
        ResourceLocation itemKey = ForgeRegistries.ITEMS.getKey(stack.getItem());
        String key = itemKey == null ? customFallback : itemKey + "|" + customFallback;
        DevotionEvents.creditBrewed(player, stack, key);
    }

    private static void initEnchanting() {
        if (!modLoaded("immersive_enchanting")) {
            enchantingState = IntegrationRegistry.State.NOT_INSTALLED;
            enchantingDetail = "-";
            return;
        }
        try {
            Class<?> resultPostCls = firstExisting(
                    "com.otectus.immersiveenchanting.api.event.RitualResultEvent$Post",
                    "com.otectus.immersiveenchantment.api.event.RitualResultEvent$Post");
            Method getPlayer = resultPostCls.getMethod("getPlayer");
            Method getApplyResult = resultPostCls.getMethod("getApplyResult");
            Class<?> applyResultCls = getApplyResult.getReturnType();
            Method appliedMethod = applyResultCls.getMethod("applied");
            Method resultStackMethod = applyResultCls.getMethod("resultStack");

            subscribe(resultPostCls, event -> {
                try {
                    Object rawPlayer = getPlayer.invoke(event);
                    Object applyResult = getApplyResult.invoke(event);
                    if (rawPlayer instanceof ServerPlayer player && applyResult != null
                            && Boolean.TRUE.equals(appliedMethod.invoke(applyResult))) {
                        Object rawStack = resultStackMethod.invoke(applyResult);
                        if (rawStack instanceof ItemStack stack && !stack.isEmpty()) {
                            DevotionEvents.creditEnchanted(player, stack);
                        }
                    }
                } catch (Throwable ignored) {
                }
            });

            enchantingState = IntegrationRegistry.State.ACTIVE;
            enchantingDetail = "enchanting rituals credit Nyxara arcane breadth devotion";
        } catch (Throwable t) {
            enchantingState = IntegrationRegistry.State.FAILED;
            enchantingDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
            RunicGodsMod.LOGGER.warn("[RunicGods] Immersive Enchanting adapter failed: {}", enchantingDetail);
        }
    }

    private static void initTanning() {
        if (!modLoaded("immersive_tanning")) {
            tanningState = IntegrationRegistry.State.NOT_INSTALLED;
            tanningDetail = "-";
            return;
        }
        try {
            Class<?> stitchCls = Class.forName("com.otectus.immersivetanning.api.event.LeatherworkStitchedEvent");
            Method getEntity = stitchCls.getMethod("getEntity");
            Method getItem = stitchCls.getMethod("getItem");
            subscribe(stitchCls, event -> {
                try {
                    Object rawPlayer = getEntity.invoke(event);
                    Object rawStack = getItem.invoke(event);
                    if (rawPlayer instanceof ServerPlayer player && rawStack instanceof ItemStack stack && !stack.isEmpty()) {
                        EvidenceTracker.creditCrafted(player, stack);
                        DevotionEvents.creditCrafted(player, stack);
                    }
                } catch (Throwable ignored) {
                }
            });

            tanningState = IntegrationRegistry.State.ACTIVE;
            tanningDetail = "leatherwork stitching credits Aurex craft evidence and equipment devotion";
        } catch (Throwable t) {
            tanningState = IntegrationRegistry.State.FAILED;
            tanningDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
            RunicGodsMod.LOGGER.warn("[RunicGods] Immersive Tanning adapter failed: {}", tanningDetail);
        }
    }

    private static void initJewelry() {
        if (!modLoaded("immersive_jewelry")) {
            jewelryState = IntegrationRegistry.State.NOT_INSTALLED;
            jewelryDetail = "-";
            return;
        }
        try {
            Class<?> craftedCls = Class.forName("com.otectus.immersivejewelry.api.event.JewelryCraftedEvent");
            Method getEntity = craftedCls.getMethod("getEntity");
            Method getItem = craftedCls.getMethod("getItem");
            subscribe(craftedCls, event -> {
                try {
                    Object rawPlayer = getEntity.invoke(event);
                    Object rawStack = getItem.invoke(event);
                    if (rawPlayer instanceof ServerPlayer player && rawStack instanceof ItemStack stack && !stack.isEmpty()) {
                        EvidenceTracker.creditCrafted(player, stack);
                        DevotionEvents.creditCrafted(player, stack);
                    }
                } catch (Throwable ignored) {
                }
            });

            jewelryState = IntegrationRegistry.State.ACTIVE;
            jewelryDetail = "jewelry crafting credits Aurex craft evidence and equipment devotion";
        } catch (Throwable t) {
            jewelryState = IntegrationRegistry.State.FAILED;
            jewelryDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
            RunicGodsMod.LOGGER.warn("[RunicGods] Immersive Jewelry adapter failed: {}", jewelryDetail);
        }
    }

    private static void initWool() {
        if (!modLoaded("immersive_wool")) {
            woolState = IntegrationRegistry.State.NOT_INSTALLED;
            woolDetail = "-";
            return;
        }
        try {
            Class<?> wovenCls = Class.forName("com.otectus.immersivewool.api.TextileWovenEvent");
            Method wovenFinisher = wovenCls.getMethod("finisher");
            Method wovenOutput = wovenCls.getMethod("output");
            Method wovenPractice = wovenCls.getMethod("practice");
            subscribe(wovenCls, event -> {
                try {
                    if (Boolean.TRUE.equals(wovenPractice.invoke(event))) return;
                    creditWool(wovenFinisher.invoke(event), wovenOutput.invoke(event));
                } catch (Throwable ignored) {
                }
            });

            Class<?> spunCls = Class.forName("com.otectus.immersivewool.api.WoolSpunEvent");
            Method spunFinisher = spunCls.getMethod("finisher");
            Method spunOutput = spunCls.getMethod("output");
            Method spunPractice = spunCls.getMethod("practice");
            subscribe(spunCls, event -> {
                try {
                    if (Boolean.TRUE.equals(spunPractice.invoke(event))) return;
                    creditWool(spunFinisher.invoke(event), spunOutput.invoke(event));
                } catch (Throwable ignored) {
                }
            });
            woolState = IntegrationRegistry.State.ACTIVE;
            woolDetail = "woven textiles and spun wool credit Aurex craft evidence and equipment devotion";
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            woolState = IntegrationRegistry.State.UNSUPPORTED_VERSION;
            woolDetail = "Immersive Wool TextileWovenEvent/WoolSpunEvent API not found";
        } catch (Throwable t) {
            woolState = IntegrationRegistry.State.FAILED;
            woolDetail = t.getClass().getSimpleName() + ": " + t.getMessage();
            RunicGodsMod.LOGGER.warn("[RunicGods] Immersive Wool adapter failed: {}", woolDetail);
        }
    }

    private static void creditWool(@Nullable Object rawUuid, @Nullable Object rawStack) {
        if (!(rawUuid instanceof java.util.UUID uuid) || !(rawStack instanceof ItemStack stack) || stack.isEmpty()) {
            return;
        }
        var server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        ServerPlayer player = server.getPlayerList().getPlayer(uuid);
        if (player == null) return;
        EvidenceTracker.creditCrafted(player, stack);
        DevotionEvents.creditCrafted(player, stack);
    }

    private static Class<?> firstExisting(String primary, String secondary) throws ClassNotFoundException {
        try {
            return Class.forName(primary);
        } catch (ClassNotFoundException firstMiss) {
            return Class.forName(secondary);
        }
    }

    public static IntegrationRegistry.State brewingStatus() {
        if (!initialized) init();
        return brewingState;
    }

    public static String brewingDetail() {
        if (!initialized) init();
        return brewingDetail;
    }

    public static IntegrationRegistry.State enchantingStatus() {
        if (!initialized) init();
        return enchantingState;
    }

    public static String enchantingDetail() {
        if (!initialized) init();
        return enchantingDetail;
    }

    public static IntegrationRegistry.State tanningStatus() {
        if (!initialized) init();
        return tanningState;
    }

    public static String tanningDetail() {
        if (!initialized) init();
        return tanningDetail;
    }

    public static IntegrationRegistry.State jewelryStatus() {
        if (!initialized) init();
        return jewelryState;
    }

    public static String jewelryDetail() {
        if (!initialized) init();
        return jewelryDetail;
    }

    public static IntegrationRegistry.State woolStatus() {
        if (!initialized) init();
        return woolState;
    }

    public static String woolDetail() {
        if (!initialized) init();
        return woolDetail;
    }
}
