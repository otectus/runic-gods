package com.otectus.runic_gods.compat;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.devotion.DevotionEvents;
import com.otectus.runic_gods.offering.EvidenceTracker;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.alchemy.PotionContents;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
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
    }

    private static boolean modLoaded(String modId) {
        return ModList.get() != null && ModList.get().isLoaded(modId);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Event> void subscribe(Class<?> rawEventClass, Consumer<T> handler) {
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, (Class<T>) rawEventClass, handler);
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
        PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        List<MobEffectInstance> effects = new java.util.ArrayList<>();
        contents.getAllEffects().forEach(effects::add);
        if (effects.isEmpty()) {
            return;
        }
        String customFallback = effects.stream()
                .map(inst -> String.valueOf(BuiltInRegistries.MOB_EFFECT.getKey(inst.getEffect().value())))
                .sorted()
                .collect(Collectors.joining("+"));
        ResourceLocation itemKey = BuiltInRegistries.ITEM.getKey(stack.getItem());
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
}
