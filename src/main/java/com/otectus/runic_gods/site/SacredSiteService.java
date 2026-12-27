package com.otectus.runic_gods.site;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.arena.ChallengeRite;
import com.otectus.runic_gods.boss.BossSpawnAnimationHandler;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.CapabilityHandler;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.ceremony.CeremonyManager;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.content.InscribedSteleBlock;
import com.otectus.runic_gods.content.InscribedSteleBlockEntity;
import com.otectus.runic_gods.content.MonumentDeity;
import com.otectus.runic_gods.content.SacredAltarBlockEntity;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.entity.DivineAcolyteEntity;
import com.otectus.runic_gods.item.CeremonialIncenseItem;
import com.otectus.runic_gods.item.ChallengeTokenItem;
import com.otectus.runic_gods.item.DivineAttunement;
import com.otectus.runic_gods.monument.MonumentGestures;
import com.otectus.runic_gods.network.DivineVfxPacket;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.offering.OfferingCatalog;
import com.otectus.runic_gods.offering.OfferingService;
import com.otectus.runic_gods.order.OrderService;
import com.otectus.runic_gods.order.SettlementFaithService;
import com.otectus.runic_gods.quest.DivineQuestDefinition;
import com.otectus.runic_gods.quest.DivineQuestManager;
import com.otectus.runic_gods.registry.ModEntities;
import com.otectus.runic_gods.util.RunicIds;
import com.otectus.runic_gods.vfx.CosmeticBursts;
import com.otectus.runic_gods.vfx.CosmeticCategory;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.TowerAssignment;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipResult;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Coordinates Sacred Site registration, player discovery, pilgrimages,
 * Sacred Altar ceremonies, standalone Temple Sanctuary avatar summoning,
 * Inscribed Stele lore reading, and bounded structure lookup.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class SacredSiteService {

    private static final long PILGRIMAGE_COOLDOWN_TICKS = 24_000L; // 1 Minecraft day
    private static final long TEMPLE_SUMMON_COOLDOWN_TICKS = 6_000L; // 5 minutes between temple summons

    private SacredSiteService() {
    }

    public static boolean enabled() {
        try {
            return RunicGodsConfig.SERVER.sacredSitesEnabled.get();
        } catch (RuntimeException e) {
            return true;
        }
    }

    @Nullable
    public static SacredSiteRegistry.Record ensureRegistered(ServerLevel level, BlockPos pos, SacredAltarBlockEntity altar) {
        if (level.getServer() == null) return null;
        String godId = altar.getGodId();
        if (godId == null || godId.isEmpty()) return null;
        GodWorldState world = GodWorldState.get(level.getServer());
        SacredSiteDefinition def = findDefinition(godId, altar.getSiteKind());
        int radius = def != null ? def.radius() : (altar.getSiteKind() == SacredSiteRegistry.SiteKind.TEMPLE ? 18 : 10);
        String name = altar.getSiteName();
        SacredSiteRegistry.Record record = world.sacredSites().registerOrGet(
                altar.getOrCreateSiteId(), godId, altar.getSiteKind(),
                level.dimension().location().toString(), pos, radius, name,
                level.getServer().overworld().getGameTime());
        world.setDirty();
        SettlementFaithService.noteSacredSite(level, record);
        return record;
    }

    public static void ensureTempleCaretaker(ServerLevel level, BlockPos pos, SacredAltarBlockEntity altar) {
        if (!enabled() || altar.isCaretakerSpawned()) return;
        try {
            if (!RunicGodsConfig.SERVER.acolyteSpawnsEnabled.get()) return;
        } catch (RuntimeException ignored) {
        }
        String godId = altar.getGodId();
        if (godId == null || godId.isEmpty()) return;
        // Deduplicate: never spawn a second caretaker if one already tends this temple.
        List<DivineAcolyteEntity> nearby = level.getEntitiesOfClass(
                DivineAcolyteEntity.class, new AABB(pos).inflate(18.0));
        for (DivineAcolyteEntity existing : nearby) {
            if (godId.equals(existing.getGodId())) {
                altar.markCaretakerSpawned();
                return;
            }
        }
        DivineAcolyteEntity acolyte = ModEntities.DIVINE_ACOLYTE.get().create(level);
        if (acolyte == null) return;
        BlockPos spawnPos = pos.offset(2, 0, 2);
        if (!level.getBlockState(spawnPos).isAir()) {
            spawnPos = pos.above();
        }
        acolyte.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5, 0.0f, 0.0f);
        acolyte.configure(godId, OrderService.orderIdForGod(godId), altar.getOrCreateSiteId(),
                pos, DivineAcolyteEntity.Role.PRIEST);
        if (level.addFreshEntity(acolyte)) {
            altar.markCaretakerSpawned();
        }
    }

    /** Periodic proximity discovery check when a player walks into a registered sacred site. */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if (player.tickCount % 40 != 0 || player.getServer() == null || !enabled()) return;
        GodWorldState state = GodWorldState.get(player.getServer());
        String dim = player.level().dimension().location().toString();
        Optional<SacredSiteRegistry.Record> siteOpt = state.sacredSites().findAt(dim, player.blockPosition());
        if (siteOpt.isEmpty()) return;
        recordDiscovery(player, state, siteOpt.get());
    }

    public static boolean recordDiscovery(ServerPlayer player, GodWorldState state, SacredSiteRegistry.Record site) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        String siteIdStr = site.siteId().toString();
        boolean firstForPlayer = data.getPilgrimages().markDiscovered(siteIdStr);
        if (!site.discoveredBy().contains(player.getUUID())) {
            state.sacredSites().put(site.withDiscovery(player.getUUID()));
            state.setDirty();
        }
        if (firstForPlayer) {
            Component kind = Component.translatable("runic_gods.site.kind." + site.kind().key());
            Component god = MonumentGestures.godName(site.godId());
            player.sendSystemMessage(Component.translatable("runic_gods.site.discovered", kind, god)
                    .withStyle(ChatFormatting.GOLD));
            player.serverLevel().playSound(null, player.blockPosition(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.15f);
            OrderService.grantStanding(player, OrderService.orderIdForGod(site.godId()), 5);
            CapabilityHandler.syncToClient(player);
            MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.SacredSiteDiscoveredEvent(
                    player, site.godId(), site.siteId(), site.kind(), site.center()));
            DivineQuestManager.onProgress(player, DivineQuestDefinition.StageType.VISIT_SITE, site.godId(), 1);
            com.otectus.runic_gods.compat.ecosystem.RpgLoreCompat.unlockSiteLore(player, site.godId(), site.kind());
            com.otectus.runic_gods.compat.mca.TownsteadCompat.emitSacredDiscovery(player, site);
            com.otectus.runic_gods.compat.mca.McaEcosystemCompat.publishSiteDiscovered(player, site);
        }
        return firstForPlayer;
    }

    /** Server-authoritative interaction with a Sacred Altar block. */
    public static void interactAltar(ServerPlayer player, ServerLevel level, BlockPos pos,
                                     SacredAltarBlockEntity altar, InteractionHand hand) {
        if (!enabled()) {
            player.displayClientMessage(Component.translatable("runic_gods.site.disabled")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        String godId = altar.getGodId();
        if (godId == null || godId.isEmpty()) {
            player.displayClientMessage(Component.translatable("runic_gods.monument.unconsecrated")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        SacredSiteRegistry.Record site = ensureRegistered(level, pos, altar);
        GodWorldState world = GodWorldState.get(level.getServer());
        if (site != null) {
            recordDiscovery(player, world, site);
        }

        ItemStack held = player.getItemInHand(hand);

        // 1. Ceremonial Incense ignites braziers & activates resonance directly
        if (held.getItem() instanceof CeremonialIncenseItem) {
            held.use(level, player, hand);
            return;
        }

        // 2. Sneak-use with matching Divine Weapon -> staged Divine Attunement
        if (player.isShiftKeyDown() && DivineAttunement.weaponGodId(held) != null) {
            String weaponGod = DivineAttunement.weaponGodId(held);
            if (!godId.equals(weaponGod)) {
                player.displayClientMessage(Component.translatable("runic_gods.attunement.wrong_altar",
                        MonumentGestures.godName(weaponGod)).withStyle(ChatFormatting.RED), true);
                return;
            }
            ItemStack preview = held.copyWithCount(1);
            CeremonyManager.begin(player, pos, godId, preview, CeremonyManager.configuredDurationTicks(),
                    () -> {
                        if (DivineAttunement.tryAttune(player, player.getMainHandItem())) {
                            MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.CeremonyCompletedEvent(
                                    player, godId, "attunement", pos));
                        }
                    }, null);
            return;
        }

        // 3. Sneak-use with matching Challenge Token at a Temple Sanctuary -> standalone Avatar Summon
        if (player.isShiftKeyDown() && held.getItem() instanceof ChallengeTokenItem) {
            summonTempleAvatar(player, level, pos, altar, site, hand, held);
            return;
        }

        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        boolean aligned = godId.equals(data.getChosenGodId())
                && data.getBlessingState() != BlessingState.UNBOUND
                && data.getBlessingState() != BlessingState.UNBOUND_COOLDOWN;

        // 4. Aligned worshipper holding an accepted offering -> staged consecrated offering
        if (aligned && !held.isEmpty() && OfferingCatalog.matches(player, godId, held)) {
            int units = player.isShiftKeyDown() ? Math.min(held.getCount(), 16) : 1;
            ItemStack display = held.copyWithCount(1);
            CeremonyManager.begin(player, pos, godId, display, CeremonyManager.configuredDurationTicks(),
                    () -> {
                        float incense = CeremonialIncenseItem.consumeResonanceMultiplier(player);
                        OfferingService.Result res = OfferingService.commit(player, hand, units);
                        if (res.successful()) {
                            // Sacred site + optional incense resonance bonus via WorshipService
                            float bonus = res.favorGained() * (0.25f + (incense - 1.0f));
                            if (bonus > 0.05f) {
                                WorshipService.submit(WorshipRequest.devotion(player, bonus));
                            }
                            OrderService.grantStanding(player, OrderService.orderIdForGod(godId), 4);
                            MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.CeremonyCompletedEvent(
                                    player, godId, "sacred_offering", pos));
                        } else {
                            player.displayClientMessage(res.message().copy().withStyle(ChatFormatting.RED), true);
                        }
                    }, null);
            return;
        }

        // 5. Pilgrimage & Sanctuary Benediction (works for BOTH aligned worshippers AND unaffiliated travellers!)
        performPilgrimage(player, level, pos, godId, site, aligned);
    }

    private static void performPilgrimage(ServerPlayer player, ServerLevel level, BlockPos pos,
                                          String godId, @Nullable SacredSiteRegistry.Record site, boolean aligned) {
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        long now = level.getServer().overworld().getGameTime();
        String siteKey = site != null ? site.siteId().toString() : (level.dimension().location() + "|" + pos.asLong());
        if (!data.getPilgrimages().canPilgrimage(siteKey, now, PILGRIMAGE_COOLDOWN_TICKS)) {
            long rem = PILGRIMAGE_COOLDOWN_TICKS - (now - data.getPilgrimages().lastPilgrimageTick(siteKey));
            player.displayClientMessage(Component.translatable("runic_gods.site.pilgrimage.cooldown",
                    com.otectus.runic_gods.worship.FaithClock.describeTicks(rem)).withStyle(ChatFormatting.GRAY), true);
            return;
        }

        SacredSiteDefinition def = findDefinition(godId, site != null ? site.kind() : SacredSiteRegistry.SiteKind.SHRINE);
        float baseFavor = def != null ? def.pilgrimageFavor() : 4.0f;
        int standingGain = def != null ? def.orderStanding() : 6;
        ItemStack icon = new ItemStack(com.otectus.runic_gods.registry.ModItems.RUNIC_FRAGMENT.get());

        CeremonyManager.begin(player, pos, godId, icon, CeremonyManager.configuredDurationTicks(), () -> {
            long commitTick = level.getServer().overworld().getGameTime();
            data.getPilgrimages().markPilgrimage(siteKey, commitTick);
            float incense = CeremonialIncenseItem.consumeResonanceMultiplier(player);
            if (aligned) {
                WorshipResult res = WorshipService.submit(WorshipRequest.devotion(player, baseFavor * incense));
                float gained = res.accepted() ? Math.max(0f, res.newFavor() - res.oldFavor()) : 0f;
                player.sendSystemMessage(Component.translatable("runic_gods.site.pilgrimage.devout",
                        MonumentGestures.godName(godId), String.format("%.1f", gained)).withStyle(ChatFormatting.GOLD));
            } else {
                // Respectful unaffiliated / visitor pilgrimage: benediction & standing, never forces conversion.
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 300, 0), player);
                player.addEffect(new MobEffectInstance(MobEffects.SATURATION, 40, 0), player);
                player.sendSystemMessage(Component.translatable("runic_gods.site.pilgrimage.visitor",
                        MonumentGestures.godName(godId)).withStyle(ChatFormatting.AQUA));
            }
            int civicBonus = com.otectus.runic_gods.compat.mca.McaEcosystemCompat.queryCommunityReputation(player, pos) >= 20 ? 2 : 0;
            OrderService.grantStanding(player, OrderService.orderIdForGod(godId), standingGain + civicBonus);
            CapabilityHandler.syncToClient(player);

            GodDefinition godDef = MonumentGestures.resolveGod(godId);
            ModNetwork.sendToPlayer(player, new DivineVfxPacket(
                    DivineVfxPacket.VfxType.OFFERING_ACCEPTED,
                    pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                    godDef != null ? godDef.divineDomain() : "creation", 50));
            MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.CeremonyCompletedEvent(
                    player, godId, "pilgrimage", pos));
            DivineQuestManager.onProgress(player, DivineQuestDefinition.StageType.PRAY, godId, 1);
            DivineQuestManager.onProgress(player, DivineQuestDefinition.StageType.VISIT_SITE, godId, 1);
        }, null);
    }

    private static void summonTempleAvatar(ServerPlayer player, ServerLevel level, BlockPos pos,
                                           SacredAltarBlockEntity altar, @Nullable SacredSiteRegistry.Record site,
                                           InteractionHand hand, ItemStack tokenStack) {
        if (altar.getSiteKind() != SacredSiteRegistry.SiteKind.TEMPLE
                && altar.getSiteKind() != SacredSiteRegistry.SiteKind.SANCTUARY) {
            player.sendSystemMessage(Component.translatable("runic_gods.site.summon.needs_temple")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        String altarGod = altar.getGodId();
        ResourceLocation tokenGod = ChallengeTokenItem.getGodId(tokenStack);
        if (tokenGod == null || !tokenGod.toString().equals(altarGod)) {
            player.sendSystemMessage(Component.translatable("runic_gods.monument.wrong_token",
                    MonumentGestures.godName(tokenGod), MonumentGestures.godName(altarGod))
                    .withStyle(ChatFormatting.RED));
            return;
        }
        if (!RunicGodsConfig.COMMON.bossesEnabled.get() || level.getDifficulty() == Difficulty.PEACEFUL) {
            player.sendSystemMessage(Component.translatable("runic_gods.challenge.peaceful")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        GodWorldState world = GodWorldState.get(level.getServer());
        long now = level.getServer().overworld().getGameTime();
        if (site != null && site.lastSummonTick() > 0L && now - site.lastSummonTick() < TEMPLE_SUMMON_COOLDOWN_TICKS) {
            long rem = TEMPLE_SUMMON_COOLDOWN_TICKS - (now - site.lastSummonTick());
            player.sendSystemMessage(Component.translatable("runic_gods.site.summon.cooldown",
                    com.otectus.runic_gods.worship.FaithClock.describeTicks(rem)).withStyle(ChatFormatting.YELLOW));
            return;
        }
        // Prevent duplicate live avatars at this temple sanctuary
        String dim = level.dimension().location().toString();
        for (TowerAssignment arena : world.getAllArenas()) {
            if (arena.dimension().equals(dim) && arena.center().distSqr(pos) < 32 * 32 && arena.bossAlive()) {
                player.sendSystemMessage(Component.translatable("runic_gods.site.summon.already_active")
                        .withStyle(ChatFormatting.RED));
                return;
            }
        }
        GodDefinition god = MonumentGestures.resolveGod(altarGod);
        if (god == null) return;

        CeremonyManager.begin(player, pos, altarGod, tokenStack.copyWithCount(1),
                CeremonyManager.configuredDurationTicks(), () -> {
                    // Re-verify arena availability and token possession at commit time (prevents drop-mid-ceremony exploit)
                    for (TowerAssignment arena : world.getAllArenas()) {
                        if (arena.dimension().equals(dim) && arena.center().distSqr(pos) < 32 * 32 && arena.bossAlive()) {
                            player.sendSystemMessage(Component.translatable("runic_gods.site.summon.already_active")
                                    .withStyle(ChatFormatting.RED));
                            return;
                        }
                    }
                    ItemStack toConsume = null;
                    if (!player.getAbilities().instabuild) {
                        ItemStack inHand = player.getItemInHand(hand);
                        if (matchesChallengeToken(inHand, altarGod)) {
                            toConsume = inHand;
                        } else {
                            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                                ItemStack slot = player.getInventory().getItem(i);
                                if (matchesChallengeToken(slot, altarGod)) {
                                    toConsume = slot;
                                    break;
                                }
                            }
                        }
                        if (toConsume == null) {
                            player.displayClientMessage(Component.translatable("runic_gods.ceremony.interrupted")
                                    .withStyle(ChatFormatting.RED), true);
                            return;
                        }
                    }
                    BlockPos spawn = pos.above(1);
                    net.minecraft.world.level.levelgen.structure.BoundingBox bounds =
                            site != null ? site.bounds() : new net.minecraft.world.level.levelgen.structure.BoundingBox(
                                    pos.getX() - 16, pos.getY() - 4, pos.getZ() - 16,
                                    pos.getX() + 16, pos.getY() + 16, pos.getZ() + 16);
                    TowerAssignment record = TowerAssignment.rite(UUID.randomUUID(), god.id().toString(),
                            spawn, bounds, dim, player.getUUID());
                    Optional<UUID> spawned = BossSpawnAnimationHandler.beginSpawnSequence(level, record);
                    if (spawned.isEmpty()) {
                        player.sendSystemMessage(Component.translatable("runic_gods.challenge.failed")
                                .withStyle(ChatFormatting.RED));
                        return;
                    }
                    world.putArena(record.markAlive(spawned.get()));
                    if (site != null) {
                        world.sacredSites().put(site.withLastSummonTick(level.getServer().overworld().getGameTime()));
                    }
                    world.setDirty();
                    if (toConsume != null && !toConsume.isEmpty()) {
                        toConsume.shrink(1);
                    }
                    MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.BossSpawnedEvent(god.id().toString(), spawn));
                    MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.CeremonyCompletedEvent(
                            player, altarGod, "temple_summon", pos));
                    player.sendSystemMessage(Component.translatable("runic_gods.site.summon.begun",
                            god.displayName()).withStyle(ChatFormatting.GOLD));
                }, null);
    }

    private static boolean matchesChallengeToken(ItemStack stack, String altarGod) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ChallengeTokenItem)) return false;
        ResourceLocation tokenGod = ChallengeTokenItem.getGodId(stack);
        return tokenGod != null && tokenGod.toString().equals(altarGod);
    }

    /** Reads an Inscribed Stele: reveals myth/lore, grants first-read standing & XP, advances quests & RPGLore. */
    public static void readStele(ServerPlayer player, ServerLevel level, BlockPos pos,
                                 BlockState state, @Nullable InscribedSteleBlockEntity stele) {
        String godId = stele != null ? stele.getGodId() : null;
        if (godId == null && state.hasProperty(InscribedSteleBlock.DEITY)) {
            MonumentDeity deity = state.getValue(InscribedSteleBlock.DEITY);
            if (deity != MonumentDeity.NONE && deity != MonumentDeity.OTHER) {
                godId = "runic_gods:" + deity.getSerializedName();
            }
        }
        String variant = stele != null ? stele.getLoreVariant() : "shrine";
        String godPath = godId != null && godId.contains(":") ? godId.substring(godId.indexOf(':') + 1) : "pantheon";

        player.sendSystemMessage(Component.translatable("runic_gods.stele.header",
                MonumentGestures.godName(godId)).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        player.sendSystemMessage(Component.translatableWithFallback(
                "runic_gods.stele." + godPath + "." + variant,
                "An ancient inscription weathered by time, bearing the mark of the pantheon.")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.9f, 0.95f);
        CosmeticBursts.burst(level, CosmeticCategory.RITUAL, pos.hashCode(),
                ParticleTypes.ENCHANT, Vec3.atCenterOf(pos).add(0, 0.8, 0), 10, 0.4, 0.04);

        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        String steleKey = godPath + ":" + variant + ":" + level.dimension().location() + ":" + pos.asLong();
        if (data.getPilgrimages().markSteleRead(steleKey)) {
            player.giveExperiencePoints(15);
            if (godId != null) {
                OrderService.grantStanding(player, OrderService.orderIdForGod(godId), 3);
                DivineQuestManager.onProgress(player, DivineQuestDefinition.StageType.READ_STELE, godId, 1);
                com.otectus.runic_gods.compat.ecosystem.RpgLoreCompat.unlockSteleLore(player, godId, variant);
            }
            CapabilityHandler.syncToClient(player);
        }
    }

    /**
     * Locates the nearest Sacred Site matching optional {@code godId} and {@code kind}.
     * Checks {@code GodWorldState.sacredSites()} first; if none are nearby and
     * {@code searchStructures} is true, performs a bounded structure search so existing
     * and fresh worlds can discover newly generated shrines and temples safely.
     */
    public static Optional<SacredSiteRegistry.Record> locateNearestSite(
            ServerLevel level, BlockPos origin, @Nullable String godId,
            @Nullable SacredSiteRegistry.SiteKind kind, boolean searchStructures) {
        if (level.getServer() == null) return Optional.empty();
        GodWorldState state = GodWorldState.get(level.getServer());
        String dim = level.dimension().location().toString();

        Optional<SacredSiteRegistry.Record> existing = state.sacredSites().nearest(godId, dim, origin, kind);
        if (existing.isPresent() && existing.get().center().distSqr(origin) <= 1024 * 1024) {
            return existing;
        }

        if (searchStructures && enabled()) {
            Optional<SacredSiteRegistry.Record> fromGen = searchWorldgenStructure(level, origin, godId, kind);
            if (fromGen.isPresent()) {
                return fromGen;
            }
        }
        return existing;
    }

    private static Optional<SacredSiteRegistry.Record> searchWorldgenStructure(
            ServerLevel level, BlockPos origin, @Nullable String godId,
            @Nullable SacredSiteRegistry.SiteKind kind) {
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        List<Holder<Structure>> candidates = new ArrayList<>();
        Map<ResourceLocation, SacredSiteDefinition> defs = RunicGodsDataManager.getSacredSites();
        for (SacredSiteDefinition def : defs.values()) {
            if (godId != null && !godId.isEmpty() && !def.godId().toString().equals(godId)) continue;
            if (kind != null && def.kind() != kind) continue;
            registry.getHolder(net.minecraft.resources.ResourceKey.create(Registries.STRUCTURE, def.structureId()))
                    .ifPresent(candidates::add);
        }
        if (candidates.isEmpty()) return Optional.empty();
        var found = level.getChunkSource().getGenerator().findNearestMapStructure(
                level, HolderSet.direct(candidates), origin, 48, false);
        if (found == null) return Optional.empty();

        BlockPos pos = found.getFirst();
        ResourceLocation matchedStruct = found.getSecond().unwrapKey().map(k -> k.location()).orElse(null);
        SacredSiteDefinition matchedDef = null;
        if (matchedStruct != null) {
            for (SacredSiteDefinition def : defs.values()) {
                if (def.structureId().equals(matchedStruct)) {
                    matchedDef = def;
                    break;
                }
            }
        }
        String resolvedGod = matchedDef != null ? matchedDef.godId().toString()
                : (godId != null ? godId : "runic_gods:aurex");
        SacredSiteRegistry.SiteKind resolvedKind = matchedDef != null ? matchedDef.kind()
                : (kind != null ? kind : SacredSiteRegistry.SiteKind.SHRINE);
        int radius = matchedDef != null ? matchedDef.radius() : 14;
        GodWorldState world = GodWorldState.get(level.getServer());
        SacredSiteRegistry.Record registered = world.sacredSites().registerOrGet(
                null, resolvedGod, resolvedKind, level.dimension().location().toString(),
                pos, radius, "", level.getServer().overworld().getGameTime());
        world.setDirty();
        return Optional.of(registered);
    }

    @Nullable
    public static SacredSiteDefinition findDefinition(String godId, SacredSiteRegistry.SiteKind kind) {
        for (SacredSiteDefinition def : RunicGodsDataManager.getSacredSites().values()) {
            if (def.godId().toString().equals(godId) && def.kind() == kind) {
                return def;
            }
        }
        return null;
    }
}
