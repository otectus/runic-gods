package com.otectus.runic_gods.quest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.CapabilityHandler;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.item.OrderInsigniaItem;
import com.otectus.runic_gods.item.SanctuaryScrollItem;
import com.otectus.runic_gods.offering.EvidenceTracker;
import com.otectus.runic_gods.order.OrderService;
import com.otectus.runic_gods.site.SacredSiteRegistry;
import com.otectus.runic_gods.util.RunicIds;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.RewardDelivery;
import com.otectus.runic_gods.worldstate.RewardLedger;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Server-authoritative manager for datapack-defined Divine Quests and Pilgrimages.
 * Delivers item rewards idempotently through {@code RewardLedger} so restarts,
 * full inventories, or re-triggers can never duplicate rewards.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class DivineQuestManager {

    private DivineQuestManager() {
    }

    public static boolean enabled() {
        try {
            return RunicGodsConfig.SERVER.divineQuestsEnabled.get();
        } catch (RuntimeException e) {
            return true;
        }
    }

    public static List<DivineQuestDefinition> availableFor(ServerPlayer player, @Nullable String filterGodId) {
        List<DivineQuestDefinition> out = new ArrayList<>();
        if (!enabled()) return out;
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        long now = player.getServer() == null ? 0L : player.getServer().overworld().getGameTime();
        for (DivineQuestDefinition def : RunicGodsDataManager.getQuests().values()) {
            if (filterGodId != null && !filterGodId.isEmpty()
                    && def.godId() != null && !def.godId().toString().equals(filterGodId)) {
                continue;
            }
            if (!canAccept(data, def, now)) continue;
            out.add(def);
        }
        return out;
    }

    public static boolean canAccept(PlayerDivinityData data, DivineQuestDefinition def, long nowTick) {
        if (data.getQuests().hasActiveQuest()) return false;
        String idStr = def.id().toString();
        if (!def.repeatable() && data.getQuests().isCompleted(idStr)) return false;
        if (data.getQuests().isOnCooldown(idStr, nowTick)) return false;
        if (def.minTier() > 0) {
            if (data.getCurrentTier().getLevel() < def.minTier()) return false;
            if (def.godId() != null && !def.godId().toString().equals(data.getChosenGodId())) return false;
        }
        return true;
    }

    public static Component accept(ServerPlayer player, ResourceLocation questId) {
        if (!enabled()) {
            return Component.translatable("runic_gods.quest.disabled").withStyle(ChatFormatting.RED);
        }
        DivineQuestDefinition def = RunicGodsDataManager.getQuests().get(questId);
        if (def == null) {
            return Component.translatable("runic_gods.quest.unknown", questId.toString()).withStyle(ChatFormatting.RED);
        }
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        long now = player.getServer() == null ? 0L : player.getServer().overworld().getGameTime();
        if (data.getQuests().hasActiveQuest()) {
            return Component.translatable("runic_gods.quest.already_active").withStyle(ChatFormatting.YELLOW);
        }
        if (!canAccept(data, def, now)) {
            return Component.translatable("runic_gods.quest.ineligible",
                    Component.translatable(def.titleKey())).withStyle(ChatFormatting.RED);
        }
        data.getQuests().start(def.id().toString(), now);
        CapabilityHandler.syncToClient(player);
        DivineQuestDefinition.Stage first = def.stages().get(0);
        player.serverLevel().playSound(null, player.blockPosition(),
                SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.9f, 1.1f);
        player.sendSystemMessage(Component.translatable("runic_gods.quest.accepted",
                Component.translatable(def.titleKey())).withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.translatable("runic_gods.quest.stage.current",
                1, def.stages().size(), Component.translatable(first.descriptionKey()), 0, first.count())
                .withStyle(ChatFormatting.GRAY));
        return Component.translatable("runic_gods.quest.accepted", Component.translatable(def.titleKey()));
    }

    public static Component abandon(ServerPlayer player) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        if (!data.getQuests().hasActiveQuest()) {
            return Component.translatable("runic_gods.quest.none_active").withStyle(ChatFormatting.GRAY);
        }
        String prev = data.getQuests().activeQuestId();
        data.getQuests().clearActive();
        CapabilityHandler.syncToClient(player);
        return Component.translatable("runic_gods.quest.abandoned", prev == null ? "" : prev)
                .withStyle(ChatFormatting.YELLOW);
    }

    @Nullable
    public static DivineQuestDefinition activeDefinition(PlayerDivinityData data) {
        if (!data.getQuests().hasActiveQuest()) return null;
        ResourceLocation id = RunicIds.tryResolve(data.getQuests().activeQuestId(), RunicGodsMod.MODID).orElse(null);
        return id == null ? null : RunicGodsDataManager.getQuests().get(id);
    }

    /** Short HUD summary of the player's active quest stage, or empty string when none. */
    public static String hudSummary(PlayerDivinityData data) {
        DivineQuestDefinition def = activeDefinition(data);
        if (def == null) return "";
        int idx = data.getQuests().stageIndex();
        if (idx < 0 || idx >= def.stages().size()) return "";
        DivineQuestDefinition.Stage stage = def.stages().get(idx);
        return def.id().getPath() + "|" + (idx + 1) + "/" + def.stages().size() + "|"
                + data.getQuests().stageProgress() + "/" + stage.count();
    }

    public static void onProgress(ServerPlayer player, DivineQuestDefinition.StageType type,
                                  @Nullable String contextTarget, int amount) {
        if (!enabled() || amount <= 0) return;
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null || !data.getQuests().hasActiveQuest()) return;
        DivineQuestDefinition def = activeDefinition(data);
        if (def == null) return;
        int idx = data.getQuests().stageIndex();
        if (idx < 0 || idx >= def.stages().size()) return;
        DivineQuestDefinition.Stage stage = def.stages().get(idx);
        if (stage.type() != type) return;
        if (!stage.target().isEmpty() && contextTarget != null && !stage.target().equals(contextTarget)
                && !("runic_gods:" + stage.target()).equals(contextTarget)) {
            return;
        }
        data.getQuests().addProgress(amount);
        int progress = data.getQuests().stageProgress();
        if (progress < stage.count()) {
            player.displayClientMessage(Component.translatable("runic_gods.quest.stage.progress",
                    Component.translatable(stage.descriptionKey()), progress, stage.count())
                    .withStyle(ChatFormatting.AQUA), true);
            CapabilityHandler.syncToClient(player);
            return;
        }

        // Advance stage or complete quest
        int nextIdx = idx + 1;
        if (nextIdx < def.stages().size()) {
            data.getQuests().setStage(nextIdx, 0);
            DivineQuestDefinition.Stage next = def.stages().get(nextIdx);
            player.serverLevel().playSound(null, player.blockPosition(),
                    SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.7f, 1.3f);
            player.sendSystemMessage(Component.translatable("runic_gods.quest.stage.complete",
                    Component.translatable(def.titleKey()), nextIdx + 1, def.stages().size())
                    .withStyle(ChatFormatting.GREEN));
            player.sendSystemMessage(Component.translatable("runic_gods.quest.stage.current",
                    nextIdx + 1, def.stages().size(), Component.translatable(next.descriptionKey()), 0, next.count())
                    .withStyle(ChatFormatting.GRAY));
            CapabilityHandler.syncToClient(player);
            return;
        }

        completeQuest(player, data, def);
    }

    private static void completeQuest(ServerPlayer player, PlayerDivinityData data, DivineQuestDefinition def) {
        long now = player.getServer() == null ? 0L : player.getServer().overworld().getGameTime();
        long cdEnd = def.cooldownTicks() > 0L ? now + def.cooldownTicks() : 0L;
        data.getQuests().markCompleted(def.id().toString(), cdEnd);

        // Favor via WorshipService (when bound)
        if (def.rewards().favor() > 0f && data.isBound()) {
            WorshipService.submit(WorshipRequest.devotion(player, def.rewards().favor()));
        }
        // Order standing
        if (def.rewards().orderStanding() > 0 && def.godId() != null) {
            OrderService.grantStanding(player, OrderService.orderIdForGod(def.godId().toString()),
                    def.rewards().orderStanding());
        }
        // Idempotent item delivery via RewardLedger
        if (player.getServer() != null && !def.rewards().items().isEmpty()) {
            GodWorldState state = GodWorldState.get(player.getServer());
            String runTag = def.repeatable() ? String.valueOf(now / Math.max(1L, def.cooldownTicks())) : "once";
            int index = 0;
            for (DivineQuestDefinition.RewardItem ri : def.rewards().items()) {
                ItemStack stack = buildRewardStack(ri, def.godId());
                if (stack.isEmpty()) continue;
                String claimId = "quest/" + def.id() + "/" + player.getUUID() + "/" + runTag + "/" + (index++);
                state.rewards().grant(claimId, player.getUUID(),
                        def.godId() == null ? "" : def.godId().toString(),
                        RewardLedger.Kind.QUEST_REWARD, stack, now);
            }
            state.setDirty();
            RewardDelivery.deliver(player);
        }

        CapabilityHandler.syncToClient(player);
        player.serverLevel().playSound(null, player.blockPosition(),
                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.85f, 1.15f);
        player.sendSystemMessage(Component.translatable("runic_gods.quest.completed",
                Component.translatable(def.titleKey())).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.DivineQuestCompletedEvent(
                player, def.id().toString(), def.godId() == null ? "" : def.godId().toString()));
    }

    private static ItemStack buildRewardStack(DivineQuestDefinition.RewardItem ri, @Nullable ResourceLocation questGod) {
        Item item = ForgeRegistries.ITEMS.getValue(ri.itemId());
        if (item == null || item == net.minecraft.world.item.Items.AIR) return ItemStack.EMPTY;
        ResourceLocation tagGod = ri.godTag() != null ? ResourceLocation.tryParse(ri.godTag()) : questGod;
        if (item instanceof SanctuaryScrollItem && tagGod != null) {
            ItemStack s = SanctuaryScrollItem.create(tagGod, SacredSiteRegistry.SiteKind.TEMPLE);
            s.setCount(ri.count());
            return s;
        }
        if (item instanceof OrderInsigniaItem && tagGod != null) {
            return OrderInsigniaItem.createForOrder(tagGod, OrderService.orderIdForGod(tagGod.toString()));
        }
        return new ItemStack(item, ri.count());
    }

    // --- Event hooks ---

    @SubscribeEvent
    public static void onPrayer(RunicGodsEvents.PrayerCompleteEvent event) {
        onProgress(event.getPlayer(), DivineQuestDefinition.StageType.PRAY, event.getGod().id().toString(), 1);
    }

    @SubscribeEvent
    public static void onOffering(RunicGodsEvents.OfferingEvent.Post event) {
        onProgress(event.getPlayer(), DivineQuestDefinition.StageType.OFFER, event.getGod().id().toString(), 1);
    }

    @SubscribeEvent
    public static void onCeremony(RunicGodsEvents.CeremonyCompletedEvent event) {
        onProgress(event.getPlayer(), DivineQuestDefinition.StageType.PERFORM_RITUAL, event.getGodId(), 1);
    }

    @SubscribeEvent
    public static void onAtonement(RunicGodsEvents.AtonementEvent event) {
        onProgress(event.getPlayer(), DivineQuestDefinition.StageType.ATONE, "", 1);
    }

    @SubscribeEvent
    public static void onReconcile(RunicGodsEvents.ReconciliationEvent event) {
        onProgress(event.getFirst(), DivineQuestDefinition.StageType.RECONCILE, event.getFirstGodId(), 1);
        onProgress(event.getSecond(), DivineQuestDefinition.StageType.RECONCILE, event.getSecondGodId(), 1);
    }

    @SubscribeEvent
    public static void onBossDefeated(RunicGodsEvents.BossDefeatedEvent event) {
        if (event.getKiller() != null) {
            onProgress(event.getKiller(), DivineQuestDefinition.StageType.DEFEAT_AVATAR, event.getGodId(), 1);
        }
    }

    @SubscribeEvent
    public static void onWorthyKill(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        LivingEntity victim = event.getEntity();
        if (!EvidenceTracker.qualifies(victim)) return;
        onProgress(player, DivineQuestDefinition.StageType.DEFEAT_WORTHY, "", 1);
    }
}
