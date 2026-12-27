package com.otectus.runic_gods.entity;

import com.otectus.runic_gods.apostasy.Atonement;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.item.OrderInsigniaItem;
import com.otectus.runic_gods.item.SanctuaryScrollItem;
import com.otectus.runic_gods.monument.MonumentGestures;
import com.otectus.runic_gods.order.OrderService;
import com.otectus.runic_gods.order.OrderStandingState;
import com.otectus.runic_gods.quest.DivineQuestDefinition;
import com.otectus.runic_gods.quest.DivineQuestManager;
import com.otectus.runic_gods.registry.ModItems;
import com.otectus.runic_gods.rivalry.RivalryService;
import com.otectus.runic_gods.site.SacredSiteRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraftforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Temple caretaker, priest, or pilgrim NPC associated with one deity and its
 * religious order. Provides lore, divine quests, ceremonial goods exchange,
 * Order Insignia issuance, and atonement guidance without coercing faith.
 */
public class DivineAcolyteEntity extends PathfinderMob {

    public enum Role {
        PRIEST, CARETAKER, PILGRIM;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Role parse(String raw) {
            if (raw == null) return PRIEST;
            for (Role r : values()) {
                if (r.name().equalsIgnoreCase(raw)) return r;
            }
            return PRIEST;
        }
    }

    private static final EntityDataAccessor<String> DATA_GOD_ID =
            SynchedEntityData.defineId(DivineAcolyteEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_ROLE =
            SynchedEntityData.defineId(DivineAcolyteEntity.class, EntityDataSerializers.STRING);

    private String orderId = "";
    @Nullable
    private UUID siteId;
    @Nullable
    private BlockPos homePos;

    public DivineAcolyteEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 30.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.ARMOR, 4.0);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_GOD_ID, "runic_gods:aurex");
        this.entityData.define(DATA_ROLE, Role.PRIEST.name());
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.65));
        this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));
    }

    public void configure(String godId, String orderId, @Nullable UUID siteId, @Nullable BlockPos homePos, Role role) {
        this.entityData.set(DATA_GOD_ID, godId == null ? "runic_gods:aurex" : godId);
        this.entityData.set(DATA_ROLE, (role == null ? Role.PRIEST : role).name());
        this.orderId = orderId == null ? "" : orderId;
        this.siteId = siteId;
        this.homePos = homePos == null ? null : homePos.immutable();
        if (this.homePos != null) {
            this.restrictTo(this.homePos, 14);
        }
        this.setCustomName(Component.translatable("entity.runic_gods.acolyte.titled",
                Component.translatable("runic_gods.acolyte.role." + getRole().key()),
                MonumentGestures.godName(getGodId())));
    }

    public String getGodId() {
        return this.entityData.get(DATA_GOD_ID);
    }

    public Role getRole() {
        return Role.parse(this.entityData.get(DATA_ROLE));
    }

    public String getOrderId() {
        return orderId.isEmpty() ? OrderService.orderIdForGod(getGodId()) : orderId;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // Protected sanctuary caretakers resist environmental chip damage so temples stay inhabited.
        if (!source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)
                && source.getEntity() == null) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (this.level().isClientSide()) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.PASS;

        String godId = getGodId();
        String resolvedOrder = getOrderId();
        GodDefinition godDef = MonumentGestures.resolveGod(godId);
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(serverPlayer);
        ItemStack held = serverPlayer.getItemInHand(hand);

        // 1. Ceremonial supply exchange: Emerald -> Sanctuary Scroll; Gold Ingot -> 2 Ceremonial Incense
        if (held.is(Items.EMERALD) && godDef != null) {
            if (!serverPlayer.getAbilities().instabuild) held.shrink(1);
            ItemHandlerHelper.giveItemToPlayer(serverPlayer,
                    SanctuaryScrollItem.create(godDef.id(), SacredSiteRegistry.SiteKind.TEMPLE));
            OrderService.grantStanding(serverPlayer, resolvedOrder, 3);
            playChime();
            serverPlayer.sendSystemMessage(Component.translatable("runic_gods.acolyte.exchange.scroll",
                    godDef.displayName()).withStyle(ChatFormatting.GOLD));
            return InteractionResult.CONSUME;
        }
        if (held.is(Items.GOLD_INGOT)) {
            if (!serverPlayer.getAbilities().instabuild) held.shrink(1);
            ItemHandlerHelper.giveItemToPlayer(serverPlayer, new ItemStack(ModItems.CEREMONIAL_INCENSE.get(), 2));
            OrderService.grantStanding(serverPlayer, resolvedOrder, 2);
            playChime();
            serverPlayer.sendSystemMessage(Component.translatable("runic_gods.acolyte.exchange.incense")
                    .withStyle(ChatFormatting.GOLD));
            return InteractionResult.CONSUME;
        }

        // 2. Sneak-interact: Accept available deity quest or join order / claim insignia
        if (serverPlayer.isShiftKeyDown()) {
            if (!OrderService.grantInsigniaIfEligible(serverPlayer, resolvedOrder)) {
                List<DivineQuestDefinition> quests = DivineQuestManager.availableFor(serverPlayer, godId);
                if (!quests.isEmpty()) {
                    DivineQuestManager.accept(serverPlayer, quests.get(0).id());
                    playChime();
                    return InteractionResult.CONSUME;
                }
                if (data.getOrders().rank(resolvedOrder) == OrderStandingState.Rank.OUTSIDER) {
                    serverPlayer.sendSystemMessage(OrderService.joinOrder(serverPlayer, resolvedOrder));
                    OrderService.grantInsigniaIfEligible(serverPlayer, resolvedOrder);
                    playChime();
                    return InteractionResult.CONSUME;
                }
                serverPlayer.sendSystemMessage(Component.translatable("runic_gods.acolyte.no_quests",
                        MonumentGestures.godName(godId)).withStyle(ChatFormatting.GRAY));
            }
            return InteractionResult.CONSUME;
        }

        // 3. Plain interact: contextual greeting (aligned / rival / scarred / unaffiliated / class & race flavor)
        playChime();
        boolean aligned = godId.equals(data.getChosenGodId());
        boolean rival = data.getChosenGodId() != null && godDef != null
                && RivalryService.rivalsOf(godDef).stream().anyMatch(r -> r.id().toString().equals(data.getChosenGodId()));
        boolean scarred = Atonement.hasSomethingToAtone(data);

        if (aligned) {
            OrderStandingState.Rank rank = data.getOrders().rank(resolvedOrder);
            serverPlayer.sendSystemMessage(Component.translatable("runic_gods.acolyte.greet.aligned",
                    OrderService.displayName(resolvedOrder),
                    Component.translatable("runic_gods.order.rank." + rank.key()),
                    MonumentGestures.godName(godId)).withStyle(ChatFormatting.GOLD));
        } else if (rival) {
            serverPlayer.sendSystemMessage(Component.translatable("runic_gods.acolyte.greet.rival",
                    MonumentGestures.godName(godId)).withStyle(ChatFormatting.YELLOW));
        } else if (scarred) {
            serverPlayer.sendSystemMessage(Component.translatable("runic_gods.acolyte.greet.atonement",
                    MonumentGestures.godName(godId)).withStyle(ChatFormatting.LIGHT_PURPLE));
        } else {
            serverPlayer.sendSystemMessage(Component.translatable("runic_gods.acolyte.greet.visitor",
                    MonumentGestures.godName(godId), OrderService.displayName(resolvedOrder))
                    .withStyle(ChatFormatting.AQUA));
        }
        // Optional cultural / class flavor hook when RunicClasses or RunicRaces is installed
        Component flavor = com.otectus.runic_gods.compat.ecosystem.RunicSuiteCompat.acolyteFlavor(serverPlayer, godId);
        if (flavor != null) {
            serverPlayer.sendSystemMessage(flavor);
        }
        if (godDef != null && !godDef.philosophy().isEmpty()) {
            serverPlayer.sendSystemMessage(Component.literal("“" + godDef.philosophy() + "”")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
        serverPlayer.sendSystemMessage(Component.translatable("runic_gods.acolyte.hint")
                .withStyle(ChatFormatting.DARK_GRAY));
        return InteractionResult.CONSUME;
    }

    private void playChime() {
        this.level().playSound(null, this.blockPosition(),
                SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 0.8f, 1.0f);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("GodId", getGodId());
        tag.putString("Role", getRole().name());
        if (!orderId.isEmpty()) tag.putString("OrderId", orderId);
        if (siteId != null) tag.putUUID("SiteId", siteId);
        if (homePos != null) {
            tag.putInt("HomeX", homePos.getX());
            tag.putInt("HomeY", homePos.getY());
            tag.putInt("HomeZ", homePos.getZ());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("GodId", Tag.TAG_STRING)) {
            this.entityData.set(DATA_GOD_ID, tag.getString("GodId"));
        }
        if (tag.contains("Role", Tag.TAG_STRING)) {
            this.entityData.set(DATA_ROLE, tag.getString("Role"));
        }
        if (tag.contains("OrderId", Tag.TAG_STRING)) {
            orderId = tag.getString("OrderId");
        }
        if (tag.hasUUID("SiteId")) {
            siteId = tag.getUUID("SiteId");
        }
        if (tag.contains("HomeX")) {
            homePos = new BlockPos(tag.getInt("HomeX"), tag.getInt("HomeY"), tag.getInt("HomeZ"));
            this.restrictTo(homePos, 14);
        }
    }
}
