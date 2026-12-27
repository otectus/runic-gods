package com.otectus.runic_gods.devotion;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.compat.ModEntityRelations;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.offering.EvidenceTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MilkBucketItem;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.brewing.PlayerBrewedPotionEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.AnvilRepairEvent;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.TradeWithVillagerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Translates what the server sees happen into devotion progress.
 *
 * Every handler credits only a real player (never a machine's fake player),
 * only for an act the player performed, and only through
 * {@link DevotionService}, which owns the accounting. Transient correlation
 * state - a harvest waiting for its replant, an open enchanting table, who
 * last healed whom - is bounded and cleared on logout and server stop.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class DevotionEvents {

    private record PendingPlot(String dimension, BlockPos pos, long gameTime) {
    }

    private record HealMark(UUID healer, long untilTick) {
    }

    private static final int MAX_PLOTS = 16;
    private static final int MAX_RECENT_DROPS = 128;
    private static final Map<UUID, Integer> ENCHANT_SEEDS = new ConcurrentHashMap<>();
    private static final Map<UUID, Deque<PendingPlot>> HARVESTS = new ConcurrentHashMap<>();
    private static final Map<UUID, HealMark> HEAL_MARKS = new ConcurrentHashMap<>();
    private static final Map<UUID, java.util.List<UUID>> RECENT_DROPS = new ConcurrentHashMap<>();
    private static final Map<UUID, String> LAST_CRAFT_CREDIT = new ConcurrentHashMap<>();
    private static final Map<UUID, String> LAST_ENCHANT_CREDIT = new ConcurrentHashMap<>();

    private static final TagKey<net.minecraft.world.level.block.Block> NATURAL_GROUND = TagKey.create(
            Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "natural_ground"));
    private static final TagKey<net.minecraft.world.item.Item> TRADE_CURRENCY = TagKey.create(
            Registries.ITEM, ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "trade_currency"));

    private DevotionEvents() {
    }

    @Nullable
    private static ServerPlayer real(@Nullable Entity entity) {
        return entity instanceof ServerPlayer player && !(player instanceof FakePlayer) ? player : null;
    }

    private static long gameTime(ServerPlayer player) {
        return player.serverLevel().getServer().overworld().getGameTime();
    }

    private static String itemId(ItemStack stack) {
        return String.valueOf(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    /** The first of the objective's category tags the stack carries, or null. */
    @Nullable
    public static String categoryOf(ObjectiveSpec spec, ItemStack stack) {
        if (!spec.params().has("categories")) {
            return null;
        }
        for (var element : spec.params().getAsJsonArray("categories")) {
            String raw = element.getAsString();
            ResourceLocation id = ResourceLocation.tryParse(raw.startsWith("#") ? raw.substring(1) : raw);
            if (id != null && stack.is(TagKey.create(Registries.ITEM, id))) {
                return raw;
            }
        }
        return null;
    }

    // --- Crafting, repair, enchanting, brewing -----------------------------------------

    @SubscribeEvent
    public static void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        ServerPlayer player = real(event.getEntity());
        ItemStack crafted = event.getCrafting();
        if (player == null || crafted.isEmpty()) {
            return;
        }
        creditCrafted(player, crafted);
    }

    /** Shared crafting progression for vanilla tables and Immersive crafting benches. */
    public static void creditCrafted(ServerPlayer player, ItemStack crafted) {
        if (player instanceof FakePlayer || crafted.isEmpty()) {
            return;
        }
        String id = itemId(crafted);
        String stamp = System.identityHashCode(crafted) + "@" + gameTime(player);
        if (stamp.equals(LAST_CRAFT_CREDIT.put(player.getUUID(), stamp))) {
            return;
        }
        DevotionService.progress(player, ObjectiveType.CRAFT_CATEGORY, spec -> categoryOf(spec, crafted), 1);
        DevotionService.contractProgress(player, ObjectiveType.COMMISSION, crafted.getCount(),
                contract -> id.equals(contract.data.getString("Item")));
    }

    /** Shared enchanting progression for the vanilla table and Immersive Enchanting rituals. */
    public static void creditEnchanted(ServerPlayer player, ItemStack enchanted) {
        if (player instanceof FakePlayer || enchanted.isEmpty()
                || (!enchanted.isEnchanted() && !enchanted.is(Items.ENCHANTED_BOOK))) {
            return;
        }
        String stamp = System.identityHashCode(enchanted) + "@" + gameTime(player);
        if (stamp.equals(LAST_ENCHANT_CREDIT.put(player.getUUID(), stamp))) {
            return;
        }
        DevotionService.progress(player, ObjectiveType.ENCHANT_CATEGORY,
                spec -> categoryOf(spec, enchanted), 1);
    }

    /** Shared brewing progression for vanilla stands and Immersive Brewing vessels. */
    public static void creditBrewed(ServerPlayer player, ItemStack stack, @Nullable String fallbackKey) {
        if (player instanceof FakePlayer || stack.isEmpty()) {
            return;
        }
        PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        if (!contents.hasEffects()) {
            return;
        }
        String key = contents.potion()
                .map(holder -> holder.unwrapKey().map(k -> k.location().toString()).orElse(null))
                .orElse(fallbackKey);
        if (key != null && !key.isBlank()) {
            DevotionService.progress(player, ObjectiveType.BREW_DISTINCT, key, 1, spec -> true);
        }
    }

    @SubscribeEvent
    public static void onAnvil(AnvilRepairEvent event) {
        ServerPlayer player = real(event.getEntity());
        if (player == null) {
            return;
        }
        ItemStack left = event.getLeft();
        ItemStack right = event.getRight();
        ItemStack output = event.getOutput();
        // A repair with a real cost: the item was damaged, something was spent on it, and it came out less damaged.
        if (left.isDamageableItem() && left.isDamaged() && !right.isEmpty()
                && output.getDamageValue() < left.getDamageValue()) {
            DevotionService.progress(player, ObjectiveType.REPAIR, itemId(left), 1, spec -> true);
        }
        if (output.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).size()
                > left.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).size()) {
            DevotionService.progress(player, ObjectiveType.ENCHANT_CATEGORY, spec -> categoryOf(spec, left), 1);
        }
    }

    @SubscribeEvent
    public static void onBrewed(PlayerBrewedPotionEvent event) {
        ServerPlayer player = real(event.getEntity());
        if (player != null) {
            creditBrewed(player, event.getStack(), null);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        
        ServerPlayer player = real(event.getEntity());
        if (player == null) {
            return;
        }
        // The enchanting table raises no event; its seed changes on every enchantment it performs.
        if (player.containerMenu instanceof EnchantmentMenu menu) {
            int seed = player.getEnchantmentSeed();
            Integer previous = ENCHANT_SEEDS.put(player.getUUID(), seed);
            if (previous != null && previous != seed) {
                creditEnchanted(player, menu.getSlot(0).getItem());
            }
        } else if (!ENCHANT_SEEDS.isEmpty()) {
            ENCHANT_SEEDS.remove(player.getUUID());
        }
        if (player.tickCount % 20 == 0) {
            DevotionService.tick(player);
        }
    }

    // --- Combat ---------------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) {
            return;
        }
        ServerPlayer dead = real(victim);
        if (dead != null) {
            onPlayerDeath(dead);
            return;
        }
        if (!(victim instanceof Enemy)) {
            onAllyDeath(victim);
        }
        if (!EvidenceTracker.qualifies(victim)) {
            return;
        }
        ServerPlayer player = EvidenceTracker.creditedPlayer(event.getSource(), victim);
        if (player == null || player instanceof FakePlayer) {
            return;
        }
        ServerLevel level = player.serverLevel();
        String type = String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()));

        DevotionService.progress(player, ObjectiveType.DISTINCT_KILLS, spec -> killCounts(spec, victim, level) ? type : null, 1);
        DevotionService.progress(player, ObjectiveType.SETTLEMENT_DEFENSE, spec -> nearMeetingPoint(level, victim.blockPosition(),
                spec.intParam("radius", 48)) ? victim.getUUID().toString() : null, 1);
        for (String risk : risks(player)) {
            DevotionService.progress(player, ObjectiveType.RISK_KILLS, spec -> riskAllowed(spec, risk) ? risk : null, 1);
        }

        DevotionService.contractProgress(player, ObjectiveType.HOLD_GROUND, 1, contract -> {
            double dx = victim.getX() - contract.data.getInt("CX");
            double dz = victim.getZ() - contract.data.getInt("CZ");
            int radius = contract.data.getInt("Radius");
            return contract.dimension.equals(level.dimension().location().toString()) && dx * dx + dz * dz <= (double) radius * radius;
        });
        DevotionService.contractProgress(player, ObjectiveType.PROTECT_WARD, 1, contract -> threatenedWard(contract, victim, level));
        DevotionService.contractProgress(player, ObjectiveType.WAGER, 1, contract -> true);
        DevotionService.contractProgress(player, ObjectiveType.MARKED_HUNT, 1, contract -> {
            ResourceLocation markId = ResourceLocation.tryParse(contract.data.getString("Mark"));
            return markId != null && BuiltInRegistries.MOB_EFFECT.getHolder(markId).map(player::hasEffect).orElse(false);
        });
    }

    private static boolean killCounts(ObjectiveSpec spec, LivingEntity victim, ServerLevel level) {
        String tag = spec.stringParam("tag");
        if (tag != null) {
            ResourceLocation id = ResourceLocation.tryParse(tag.startsWith("#") ? tag.substring(1) : tag);
            if (id == null || !victim.getType().is(TagKey.create(Registries.ENTITY_TYPE, id))) {
                return false;
            }
        }
        String mobType = spec.stringParam("mob_type");
        if (mobType != null) {
            boolean matchesType = switch (mobType) {
                case "undead" -> victim.getType().is(EntityTypeTags.UNDEAD);
                case "arthropod" -> victim.getType().is(EntityTypeTags.ARTHROPOD);
                case "illager" -> victim.getType().is(EntityTypeTags.ILLAGER);
                case "water" -> victim.getType().is(EntityTypeTags.AQUATIC);
                default -> false;
            };
            if (!matchesType) {
                return false;
            }
        }
        String condition = spec.stringParam("condition");
        if ("night".equals(condition) && level.isDay()) {
            return false;
        }
        return !"day".equals(condition) || level.isDay();
    }

    private static boolean nearMeetingPoint(ServerLevel level, BlockPos pos, int radius) {
        return level.getPoiManager().findClosest(holder -> holder.is(PoiTypes.MEETING), pos, radius,
                PoiManager.Occupancy.ANY).isPresent();
    }

    /** The risks a player is taking at this moment. */
    static java.util.List<String> risks(ServerPlayer player) {
        java.util.List<String> risks = new java.util.ArrayList<>();
        if (player.getHealth() <= player.getMaxHealth() * 0.3f) risks.add("low_health");
        boolean armored = false;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            armored |= !player.getItemBySlot(slot).isEmpty();
        }
        if (!armored) risks.add("unarmored");
        if (player.level().getMaxLocalRawBrightness(player.blockPosition()) <= 3) risks.add("darkness");
        if (player.isOnFire()) risks.add("burning");
        if (!player.onGround() && player.fallDistance > 2.0f && !player.getAbilities().flying) risks.add("airborne");
        return risks;
    }

    private static boolean riskAllowed(ObjectiveSpec spec, String risk) {
        if (!spec.params().has("risks")) {
            return true;
        }
        for (var element : spec.params().getAsJsonArray("risks")) {
            if (risk.equals(element.getAsString())) {
                return true;
            }
        }
        return false;
    }

    private static boolean threatenedWard(DevotionState.Contract contract, LivingEntity victim, ServerLevel level) {
        if (!contract.data.hasUUID("Ward")) {
            return false;
        }
        UUID ward = contract.data.getUUID("Ward");
        if (victim instanceof Mob mob && mob.getTarget() != null && ward.equals(mob.getTarget().getUUID())) {
            return true;
        }
        long now = level.getServer().overworld().getGameTime();
        long memoryTicks = contract.data.contains("AttackerMemoryTicks")
                ? Math.max(20L, contract.data.getLong("AttackerMemoryTicks")) : 200L;
        ListTag attackers = contract.data.getList("Attackers", Tag.TAG_STRING);
        for (int i = 0; i < attackers.size(); i++) {
            String[] parts = attackers.getString(i).split("@");
            if (parts.length == 2 && parts[0].equals(victim.getUUID().toString())
                    && now - Long.parseLong(parts[1]) <= memoryTicks) {
                return true;
            }
        }
        return false;
    }

    private static void onAllyDeath(LivingEntity victim) {
        var server = victim.level().getServer();
        if (server == null) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            DevotionState.Contract contract = DevotionService.activeContract(player, ObjectiveType.PROTECT_WARD);
            if (contract != null && contract.data.hasUUID("Ward") && contract.data.getUUID("Ward").equals(victim.getUUID())) {
                DevotionService.failActive(player, ObjectiveType.PROTECT_WARD, "runic_gods.devotion.reason.ward_fell");
            }
            DevotionState.Vow vow = DevotionService.activeVow(player, VowType.KEEP_WARD);
            if (vow != null && vow.data.hasUUID("Ward") && vow.data.getUUID("Ward").equals(victim.getUUID())) {
                DevotionService.violate(player, VowType.KEEP_WARD, "runic_gods.vow.reason.ward_fell");
            }
        }
    }

    private static void onPlayerDeath(ServerPlayer player) {
        DevotionService.violate(player, VowType.NO_DEATH, "runic_gods.vow.reason.died");
        for (ObjectiveType combat : new ObjectiveType[]{ObjectiveType.HOLD_GROUND, ObjectiveType.WAGER, ObjectiveType.MARKED_HUNT}) {
            DevotionService.failActive(player, combat, "runic_gods.devotion.reason.fell");
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHurt(LivingDamageEvent.Pre event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || event.getNewDamage() <= 0f) {
            return;
        }
        Entity attacker = event.getSource().getEntity();
        var server = target.level().getServer();
        // Remember who struck a ward, so killing its attacker counts as defending it.
        if (attacker != null && server != null && !(target instanceof Enemy)) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                PlayerDivinityData div = PlayerDivinityCapability.get(player).orElse(null);
                if (div == null || div.getDevotion().contract() == null) {
                    continue;
                }
                DevotionState.Contract contract = DevotionService.activeContract(player, ObjectiveType.PROTECT_WARD);
                if (contract != null && contract.data.hasUUID("Ward") && contract.data.getUUID("Ward").equals(target.getUUID())) {
                    ListTag attackers = contract.data.getList("Attackers", Tag.TAG_STRING);
                    attackers.add(StringTag.valueOf(attacker.getUUID() + "@" + server.overworld().getGameTime()));
                    while (attackers.size() > 8) {
                        attackers.remove(0);
                    }
                    contract.data.put("Attackers", attackers);
                }
            }
        }
        ServerPlayer player = real(attacker);
        if (player == null || target == player) {
            return;
        }
        VowType violated = harmVowViolation(target, player);
        if (violated == VowType.HARM_NO_CITIZEN) {
            DevotionService.violate(player, VowType.HARM_NO_CITIZEN, "runic_gods.vow.reason.harmed_citizen");
        } else if (violated == VowType.HARM_NO_WILDLIFE) {
            DevotionService.violate(player, VowType.HARM_NO_WILDLIFE, "runic_gods.vow.reason.harmed_wildlife");
        }
    }

    @Nullable
    public static VowType harmVowViolation(LivingEntity target, ServerPlayer player) {
        if (ModEntityRelations.isFriendlyCitizen(target, player)) {
            return VowType.HARM_NO_CITIZEN;
        }
        if (target instanceof Animal && !(target instanceof Enemy)) {
            return VowType.HARM_NO_WILDLIFE;
        }
        return null;
    }

    // --- Trade -----------------------------------------------------------------------------

    @SubscribeEvent
    public static void onTrade(TradeWithVillagerEvent event) {
        ServerPlayer player = real(event.getEntity());
        if (player == null) {
            return;
        }
        var offer = event.getMerchantOffer();
        String result = itemId(offer.getResult());
        ObjectiveProgress progress = DevotionService.progressFor(player, ObjectiveType.VARIED_TRADES);
        if (progress == null) {
            return;
        }
        ListTag sold = progress.scratch().getList("Sold", Tag.TAG_STRING);
        boolean reversed = false;
        for (int i = 0; i < sold.size(); i++) {
            reversed |= sold.getString(i).equals(result);
        }
        for (ItemStack cost : new ItemStack[]{offer.getCostA(), offer.getCostB()}) {
            // Preserve exact cost.is(Items.EMERALD) call site for RunecraftCore's DevotionTradeCoinsMixin @Redirect.
            if (!cost.isEmpty() && !cost.is(Items.EMERALD) && !cost.is(TRADE_CURRENCY)) {
                sold.add(StringTag.valueOf(itemId(cost)));
            }
        }
        while (sold.size() > ObjectiveProgress.MAX_KEYS) {
            sold.remove(0);
        }
        progress.scratch().put("Sold", sold);
        // Buying back what you just sold is an exchange loop, not commerce.
        if (!reversed) {
            DevotionService.progress(player, ObjectiveType.VARIED_TRADES, result, 1, spec -> true);
        }
    }

    // --- Harvest, planting, memorials ------------------------------------------------------

    static boolean matureCrop(BlockState state) {
        if (state.getBlock() instanceof CropBlock crop) {
            return crop.isMaxAge(state);
        }
        if (state.getBlock() instanceof NetherWartBlock) {
            return state.getValue(NetherWartBlock.AGE) >= 3;
        }
        if (state.getBlock() instanceof CocoaBlock) {
            return state.getValue(CocoaBlock.AGE) >= 2;
        }
        return false;
    }

    static boolean crop(BlockState state) {
        return state.getBlock() instanceof CropBlock || state.getBlock() instanceof NetherWartBlock
                || state.getBlock() instanceof CocoaBlock;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        ServerPlayer player = real(event.getPlayer());
        if (player == null || event.isCanceled() || !matureCrop(event.getState())) {
            return;
        }
        Deque<PendingPlot> plots = HARVESTS.computeIfAbsent(player.getUUID(), id -> new ArrayDeque<>());
        plots.addLast(new PendingPlot(player.level().dimension().location().toString(), event.getPos().immutable(),
                gameTime(player)));
        while (plots.size() > MAX_PLOTS) {
            plots.removeFirst();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        ServerPlayer player = real(event.getEntity());
        if (player == null || event.isCanceled()) {
            return;
        }
        BlockState placed = event.getPlacedBlock();
        BlockPos pos = event.getPos();
        String dimension = player.level().dimension().location().toString();

        if (crop(placed)) {
            Deque<PendingPlot> plots = HARVESTS.get(player.getUUID());
            ObjectiveSpec spec = DevotionService.activeSpec(player, ObjectiveType.HARVEST_REPLANT);
            if (plots != null) {
                long now = gameTime(player);
                long window = spec == null ? 1200L : spec.intParam("replant_ticks", 1200);
                PendingPlot match = null;
                for (PendingPlot plot : plots) {
                    if (plot.dimension().equals(dimension) && plot.pos().equals(pos) && now - plot.gameTime() <= window) {
                        match = plot;
                    }
                }
                if (match != null) {
                    plots.remove(match);
                    com.otectus.runic_gods.monument.ritual.RitualService.taskProgress(player, "replant", 1);
                    // One plot counts once per window, so instant regrowth cannot be farmed.
                    DevotionService.progress(player, ObjectiveType.HARVEST_REPLANT,
                            "plot:" + dimension + ":" + pos.toShortString(), 1, s -> true);
                }
            }
        }

        DevotionService.progress(player, ObjectiveType.MEMORIAL, spec -> memorialKey(spec, player, placed, pos), 1);

        ObjectiveSpec habitat = DevotionService.activeSpec(player, ObjectiveType.PLANT_HABITAT);
        if (habitat != null && inTags(habitat, "blocks", placed, "#minecraft:saplings", "#minecraft:flowers")
                && player.level().getBlockState(pos.below()).is(groundTag(habitat))) {
            ObjectiveProgress progress = DevotionService.progressFor(player, ObjectiveType.PLANT_HABITAT);
            String block = String.valueOf(BuiltInRegistries.BLOCK.getKey(placed.getBlock()));
            if (progress != null && !progress.seen().contains("pos:" + dimension + ":" + pos.toShortString())) {
                progress.addKind(block);
            }
            DevotionService.progress(player, ObjectiveType.PLANT_HABITAT,
                    "pos:" + dimension + ":" + pos.toShortString(), 1, s -> true);
        }
    }

    @Nullable
    private static String memorialKey(ObjectiveSpec spec, ServerPlayer player, BlockState placed, BlockPos pos) {
        if (!inTags(spec, "blocks", placed, "#minecraft:candles", "#minecraft:flowers")) {
            return null;
        }
        GlobalPos death = player.getLastDeathLocation().orElse(null);
        if (death == null || !death.dimension().equals(player.level().dimension())) {
            return null;
        }
        int radius = spec.intParam("radius", 4);
        return death.pos().distSqr(pos) <= (double) radius * radius
                ? "death:" + death.dimension().location() + ":" + death.pos().toShortString() : null;
    }

    private static boolean inTags(ObjectiveSpec spec, String key, BlockState state, String... defaults) {
        java.util.List<String> tags = new java.util.ArrayList<>();
        if (spec.params().has(key)) {
            spec.params().getAsJsonArray(key).forEach(element -> tags.add(element.getAsString()));
        } else {
            tags.addAll(java.util.List.of(defaults));
        }
        for (String raw : tags) {
            ResourceLocation id = ResourceLocation.tryParse(raw.startsWith("#") ? raw.substring(1) : raw);
            if (id != null && state.is(TagKey.create(Registries.BLOCK, id))) {
                return true;
            }
        }
        return false;
    }

    private static TagKey<net.minecraft.world.level.block.Block> groundTag(ObjectiveSpec spec) {
        String raw = spec.stringParam("ground");
        ResourceLocation id = raw == null ? null : ResourceLocation.tryParse(raw.startsWith("#") ? raw.substring(1) : raw);
        return id == null ? NATURAL_GROUND : TagKey.create(Registries.BLOCK, id);
    }

    // --- Effects, healing, projectiles ------------------------------------------------------

    @Nullable
    private static ServerPlayer effectSourcePlayer(@Nullable Entity source) {
        if (source instanceof Projectile projectile) {
            return real(projectile.getOwner());
        }
        if (source instanceof AreaEffectCloud cloud) {
            return real(cloud.getOwner());
        }
        return real(source);
    }

    @SubscribeEvent
    public static void onEffectAdded(MobEffectEvent.Added event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) {
            return;
        }
        ServerPlayer player = effectSourcePlayer(event.getEffectSource());
        MobEffectInstance instance = event.getEffectInstance();
        if (player == null || target == player || instance == null) {
            return;
        }
        var effectHolder = instance.getEffect();
        MobEffect effect = effectHolder.value();
        if (target instanceof Enemy && effect.getCategory() == MobEffectCategory.HARMFUL) {
            var id = BuiltInRegistries.MOB_EFFECT.getKey(effect);
            if (id != null) {
                DevotionService.progress(player, ObjectiveType.AFFLICT_DISTINCT, id.toString(), 1, spec -> true);
            }
        }
        if (effectHolder.is(MobEffects.REGENERATION) && DevotionService.isLegitimateAlly(target)) {
            long now = gameTime(player);
            if (HEAL_MARKS.size() > 256) {
                HEAL_MARKS.values().removeIf(mark -> now > mark.untilTick());
            }
            HEAL_MARKS.put(target.getUUID(), new HealMark(player.getUUID(), now + instance.getDuration()));
        }
    }

    @SubscribeEvent
    public static void onImpact(ProjectileImpactEvent event) {
        Projectile projectile = event.getProjectile();
        if (projectile.level().isClientSide()) {
            return;
        }
        ServerPlayer owner = real(projectile.getOwner());
        if (owner == null) {
            return;
        }
        if (projectile instanceof ThrownPotion potion) {
            boolean heals = false;
            for (MobEffectInstance eff : potion.getItem().getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).getAllEffects()) {
                if (eff.getEffect().is(MobEffects.HEAL)) {
                    heals = true;
                    break;
                }
            }
            if (heals) {
                long until = gameTime(owner) + 2L;
                for (LivingEntity ally : projectile.level().getEntitiesOfClass(LivingEntity.class,
                        projectile.getBoundingBox().inflate(4.0, 2.0, 4.0),
                        entity -> entity != owner && DevotionService.isLegitimateAlly(entity))) {
                    HEAL_MARKS.put(ally.getUUID(), new HealMark(owner.getUUID(), until));
                }
            }
        }
        if (event.getRayTraceResult() instanceof BlockHitResult hit
                && projectile.level().getBlockState(hit.getBlockPos()).is(Blocks.TARGET)) {
            strikeTarget(owner);
        }
    }

    /** One strike of the Chronyx cadence: each must land within the window after the last. */
    private static void strikeTarget(ServerPlayer player) {
        ObjectiveSpec spec = DevotionService.activeSpec(player, ObjectiveType.RHYTHM);
        ObjectiveProgress progress = DevotionService.progressFor(player, ObjectiveType.RHYTHM);
        if (spec == null || progress == null) {
            return;
        }
        double leniency = DevotionService.timingLeniency();
        long minGap = Math.round(spec.intParam("min_gap_ticks", 30) / leniency);
        long maxGap = Math.round(spec.intParam("max_gap_ticks", 90) * leniency);
        long now = gameTime(player);
        long last = progress.scratch().contains("LastStrike") ? progress.scratch().getLong("LastStrike") : Long.MIN_VALUE;
        progress.scratch().putLong("LastStrike", now);
        long gap = last == Long.MIN_VALUE ? -1L : now - last;
        if (progress.progress() > 0 && (gap < minGap || gap > maxGap)) {
            progress.resetProgress();
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("runic_gods.devotion.rhythm_broken",
                    String.format("%.1f", minGap / 20.0), String.format("%.1f", maxGap / 20.0))
                    .withStyle(net.minecraft.ChatFormatting.GRAY), true);
        }
        DevotionService.progress(player, ObjectiveType.RHYTHM, "strike", 1, s -> true);
    }

    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || event.getAmount() <= 0f || HEAL_MARKS.isEmpty()) {
            return;
        }
        HealMark mark = HEAL_MARKS.get(target.getUUID());
        var server = target.level().getServer();
        if (mark == null || server == null) {
            return;
        }
        if (server.overworld().getGameTime() > mark.untilTick()) {
            HEAL_MARKS.remove(target.getUUID());
            return;
        }
        ServerPlayer healer = real(server.getPlayerList().getPlayer(mark.healer()));
        // Only health that was actually missing counts, and never the healer's own.
        float credited = Math.min(event.getAmount(), target.getMaxHealth() - target.getHealth());
        if (healer != null && healer != target && credited > 0f) {
            DevotionService.progressPartial(healer, ObjectiveType.HEAL_ALLIES, target.getUUID().toString(), credited);
        }
    }

    // --- Belongings --------------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerDrops(LivingDropsEvent event) {
        ServerPlayer player = real(event.getEntity());
        if (player == null || event.isCanceled() || event.getDrops().isEmpty()) {
            return;
        }
        recordRecentDrops(player, event.getDrops());
        ObjectiveProgress progress = DevotionService.progressFor(player, ObjectiveType.RECOVER_BELONGINGS);
        ObjectiveSpec spec = DevotionService.activeSpec(player, ObjectiveType.RECOVER_BELONGINGS);
        if (progress == null || spec == null) {
            return;
        }
        ListTag drops = new ListTag();
        for (ItemEntity drop : event.getDrops()) {
            if (drops.size() < 64) {
                drops.add(StringTag.valueOf(drop.getUUID().toString()));
            }
        }
        long within = 20L * 600L;
        if (spec.params().has("within")) {
            var parsed = com.otectus.runic_gods.util.Durations.parse(spec.params().get("within"), 20L * 86400L);
            within = parsed == null ? within : parsed.ticks();
        }
        progress.scratch().put("Drops", drops);
        progress.scratch().putInt("Total", drops.size());
        progress.scratch().putInt("Recovered", 0);
        progress.scratch().putLong("Until", gameTime(player) + within);
        progress.scratch().putString("Death", player.getUUID() + "@" + gameTime(player));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPickup(ItemEntityPickupEvent.Post event) {
        ServerPlayer player = real(event.getPlayer());
        if (player == null) {
            return;
        }
        ObjectiveProgress progress = DevotionService.progressFor(player, ObjectiveType.RECOVER_BELONGINGS);
        ObjectiveSpec spec = DevotionService.activeSpec(player, ObjectiveType.RECOVER_BELONGINGS);
        if (progress == null || spec == null || !progress.scratch().contains("Drops")) {
            return;
        }
        if (gameTime(player) > progress.scratch().getLong("Until")) {
            progress.scratch().remove("Drops");
            return;
        }
        ListTag drops = progress.scratch().getList("Drops", Tag.TAG_STRING);
        String picked = event.getItemEntity().getUUID().toString();
        for (int i = 0; i < drops.size(); i++) {
            if (drops.getString(i).equals(picked)) {
                drops.remove(i);
                int recovered = progress.scratch().getInt("Recovered") + 1;
                progress.scratch().putInt("Recovered", recovered);
                int total = Math.max(1, progress.scratch().getInt("Total"));
                if (recovered >= Math.ceil(total * spec.doubleParam("fraction", 0.5))) {
                    String death = progress.scratch().getString("Death");
                    progress.scratch().remove("Drops");
                    DevotionService.progress(player, ObjectiveType.RECOVER_BELONGINGS, death, spec.goal(), s -> true);
                }
                return;
            }
        }
    }

    // --- Vows ----------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onItemBroken(PlayerDestroyItemEvent event) {
        ServerPlayer player = real(event.getEntity());
        if (player != null && event.getOriginal().isDamageableItem()) {
            DevotionService.violate(player, VowType.NO_ITEM_BREAK, "runic_gods.vow.reason.item_broke");
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTeleport(EntityTeleportEvent event) {
        ServerPlayer player = real(event.getEntity());
        if (player != null && !event.isCanceled() && !(event instanceof EntityTeleportEvent.EnderEntity)) {
            DevotionService.violate(player, VowType.NO_TELEPORT, "runic_gods.vow.reason.teleported");
        }
    }

    @SubscribeEvent
    public static void onUseFinish(LivingEntityUseItemEvent.Finish event) {
        ServerPlayer player = real(event.getEntity());
        if (player == null) {
            return;
        }
        ItemStack used = event.getItem();
        if (used.getItem() instanceof PotionItem || used.is(Items.GOLDEN_APPLE) || used.is(Items.ENCHANTED_GOLDEN_APPLE)) {
            DevotionService.violate(player, VowType.NO_POTIONS, "runic_gods.vow.reason.drank");
        }
        if (used.getItem() instanceof MilkBucketItem) {
            DevotionService.violate(player, VowType.CARRY_MARK, "runic_gods.vow.reason.cured");
            DevotionService.failActive(player, ObjectiveType.MARKED_HUNT, "runic_gods.devotion.reason.cured");
        }
    }

    // --- Mastery and lifecycle ----------------------------------------------------------------

    @SubscribeEvent
    public static void onOffered(RunicGodsEvents.OfferingEvent.Post event) {
        PlayerDivinityData data = PlayerDivinityCapability.get(event.getPlayer()).orElse(null);
        String god = data == null ? null : DevotionService.godKey(data);
        if (god != null) {
            data.getDevotion().mastery(god).offering();
        }
    }

    @SubscribeEvent
    public static void onPrayed(RunicGodsEvents.PrayerCompleteEvent event) {
        PlayerDivinityData data = PlayerDivinityCapability.get(event.getPlayer()).orElse(null);
        String god = data == null ? null : DevotionService.godKey(data);
        if (god != null) {
            data.getDevotion().mastery(god).prayer();
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        ENCHANT_SEEDS.remove(id);
        HARVESTS.remove(id);
        HEAL_MARKS.values().removeIf(mark -> mark.healer().equals(id));
        RECENT_DROPS.remove(id);
        LAST_CRAFT_CREDIT.remove(id);
        LAST_ENCHANT_CREDIT.remove(id);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ENCHANT_SEEDS.clear();
        HARVESTS.clear();
        HEAL_MARKS.clear();
        RECENT_DROPS.clear();
        LAST_CRAFT_CREDIT.clear();
        LAST_ENCHANT_CREDIT.clear();
    }

    private static void recordRecentDrops(ServerPlayer player, java.util.Collection<ItemEntity> dropped) {
        java.util.List<UUID> merged = new java.util.ArrayList<>();
        java.util.List<UUID> previous = RECENT_DROPS.get(player.getUUID());
        ServerLevel level = player.serverLevel();
        if (previous != null) {
            for (UUID id : previous) {
                if (level.getEntity(id) instanceof ItemEntity item && item.isAlive()) {
                    merged.add(id);
                }
            }
        }
        for (ItemEntity item : dropped) {
            if (!item.getItem().isEmpty()) {
                merged.add(item.getUUID());
            }
        }
        while (merged.size() > MAX_RECENT_DROPS) {
            merged.remove(0);
        }
        RECENT_DROPS.put(player.getUUID(), merged);
    }

    /** Alive dropped items still present in {@code level} from the player's recent deaths. */
    public static java.util.List<ItemEntity> recentDrops(ServerPlayer player, ServerLevel level) {
        java.util.List<UUID> ids = RECENT_DROPS.get(player.getUUID());
        if (ids == null || ids.isEmpty()) {
            return java.util.List.of();
        }
        java.util.List<ItemEntity> alive = new java.util.ArrayList<>();
        for (UUID id : ids) {
            if (level.getEntity(id) instanceof ItemEntity item && item.isAlive()) {
                alive.add(item);
            }
        }
        return alive;
    }

    /** Who is credited with healing {@code target} right now, or null. */
    @Nullable
    public static UUID healerOf(UUID target, long now) {
        HealMark mark = HEAL_MARKS.get(target);
        return mark != null && now <= mark.untilTick() ? mark.healer() : null;
    }

    /** Credits the next heals on {@code target}, until {@code untilTick}, to {@code healer}. */
    public static void markHeal(UUID target, UUID healer, long untilTick) {
        HEAL_MARKS.put(target, new HealMark(healer, untilTick));
    }

    static int transientSizeForTests() {
        return ENCHANT_SEEDS.size() + HARVESTS.size() + HEAL_MARKS.size();
    }
}
