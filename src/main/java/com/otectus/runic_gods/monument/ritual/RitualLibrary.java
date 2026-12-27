package com.otectus.runic_gods.monument.ritual;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.devotion.DevotionEvents;
import com.otectus.runic_gods.devotion.DevotionService;
import com.otectus.runic_gods.devotion.DevotionState;
import com.otectus.runic_gods.devotion.ObjectiveProgress;
import com.otectus.runic_gods.devotion.ObjectiveSpec;
import com.otectus.runic_gods.devotion.ObjectiveType;
import com.otectus.runic_gods.effect.OwnedEffectLedger;
import com.otectus.runic_gods.monument.MonumentCooldowns;
import com.otectus.runic_gods.worship.FaithClock;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipResult;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Every ritual the built-in gods declare, plus the legacy {@code heal_aura}.
 *
 * The audit behind this file (0.3.0): each named ritual either does what its
 * name promises now, or carries a name and description that say exactly what
 * it does. None grants free experience; every area ritual reaches only the
 * caster's allies; nothing heals a hostile creature; every cost is in the
 * preview and is paid only by a ritual that completes.
 */
final class RitualLibrary {

    private RitualLibrary() {
    }

    private static final int MINUTE = 1200;

    /** One effect a ritual grants. */
    record Fx(Holder<MobEffect> effect, int amplifier, int ticks) {
        MobEffectInstance instance() {
            return new MobEffectInstance(effect, ticks, amplifier, false, true, true);
        }

        Component describe() {
            Component level = amplifier == 0 ? Component.empty()
                    : Component.literal(" ").append(Component.translatable("enchantment.level." + (amplifier + 1)));
            return Component.translatable("runic_gods.ritual.effect_line", Component.translatable(effect.value().getDescriptionId()),
                    level, FaithClock.describeTicks(ticks));
        }
    }

    private static Fx fx(Holder<MobEffect> effect, int amplifier, int ticks) {
        return new Fx(effect, amplifier, ticks);
    }

    static void registerAll(Map<String, Ritual> rituals) {
        // --- Aurex ---
        rituals.put("temper_item", new Temper());
        rituals.put("seal_item", buff(false, 0, SoundEvents.ENCHANTMENT_TABLE_USE, ParticleTypes.END_ROD,
                fx(MobEffects.DAMAGE_RESISTANCE, 0, 10 * MINUTE)));
        rituals.put("forge_oath", buff(false, 0, SoundEvents.ANVIL_LAND, ParticleTypes.FLAME,
                fx(MobEffects.DIG_SPEED, 1, 5 * MINUTE), fx(MobEffects.DAMAGE_BOOST, 0, 5 * MINUTE)));
        rituals.put("anoint_workshop", aura(RitualAuras.Rule.NONE, true, 16, 10 * MINUTE, ParticleTypes.END_ROD,
                SoundEvents.BEACON_ACTIVATE, fx(MobEffects.DIG_SPEED, 1, 60)));

        // --- Chronyx ---
        rituals.put("time_contract", new BeginContract("route_runner"));
        rituals.put("timeline_swap", new TimelineSwap());
        rituals.put("rewind_tax", new RewindTax());
        rituals.put("temporal_storm", buff(true, 16, SoundEvents.BEACON_ACTIVATE, ParticleTypes.ELECTRIC_SPARK,
                fx(MobEffects.MOVEMENT_SPEED, 1, 5 * MINUTE), fx(MobEffects.DIG_SPEED, 1, 5 * MINUTE),
                fx(MobEffects.JUMP, 0, 5 * MINUTE)));

        // --- Khelr ---
        rituals.put("war_vow", new BeginContract("hold_the_line"));
        rituals.put("blood_oath", buff(false, 0, SoundEvents.WITHER_HURT, ParticleTypes.DAMAGE_INDICATOR,
                fx(MobEffects.DAMAGE_BOOST, 1, 5 * MINUTE), fx(MobEffects.MOVEMENT_SPEED, 0, 5 * MINUTE),
                fx(MobEffects.HUNGER, 1, 5 * MINUTE)));
        rituals.put("banner_of_strife", aura(RitualAuras.Rule.NONE, false, 12, 3 * MINUTE, ParticleTypes.FLAME,
                SoundEvents.PILLAGER_AMBIENT, fx(MobEffects.DAMAGE_BOOST, 0, 60), fx(MobEffects.DAMAGE_RESISTANCE, 0, 60)));
        rituals.put("call_the_trial", buff(false, 0, SoundEvents.ENDER_DRAGON_GROWL, ParticleTypes.FLAME,
                fx(MobEffects.DAMAGE_BOOST, 1, 10 * MINUTE), fx(MobEffects.DAMAGE_RESISTANCE, 0, 10 * MINUTE),
                fx(MobEffects.GLOWING, 0, 10 * MINUTE)));

        // --- Meridian ---
        rituals.put("civic_tithe", new CivicTithe());
        rituals.put("edict", new Edict());
        rituals.put("census", new Census());
        rituals.put("decree_of_silence", new DecreeOfSilence());

        // --- Mortyss ---
        rituals.put("ledger_mark", new LedgerMark());
        rituals.put("rite_of_passing", new RiteOfPassing());
        rituals.put("soul_audit", new SoulAudit());
        rituals.put("open_the_gate", buff(false, 0, SoundEvents.RESPAWN_ANCHOR_CHARGE, ParticleTypes.SCULK_SOUL,
                fx(MobEffects.ABSORPTION, 1, 10 * MINUTE), fx(MobEffects.DAMAGE_RESISTANCE, 0, 10 * MINUTE),
                fx(MobEffects.NIGHT_VISION, 0, 10 * MINUTE)));

        // --- Nyxara ---
        rituals.put("arcane_study", new ArcaneStudy());
        rituals.put("glyph_whisper", buff(false, 0, SoundEvents.ENCHANTMENT_TABLE_USE, ParticleTypes.ENCHANT,
                fx(MobEffects.NIGHT_VISION, 0, 10 * MINUTE), fx(MobEffects.CONDUIT_POWER, 0, 10 * MINUTE)));
        rituals.put("ritual_rewrite", new RitualRewrite());
        rituals.put("open_the_veil", buff(true, 16, SoundEvents.BEACON_ACTIVATE, ParticleTypes.WITCH,
                fx(MobEffects.DAMAGE_BOOST, 0, 5 * MINUTE), fx(MobEffects.NIGHT_VISION, 0, 5 * MINUTE),
                fx(MobEffects.CONDUIT_POWER, 0, 5 * MINUTE)));

        // --- Umbriel ---
        rituals.put("the_gamble", new TheGamble());
        rituals.put("wild_pact", new WildPact());
        rituals.put("ruin_or_glory", new RuinOrGlory());
        rituals.put("break_the_chain", new BreakTheChain());

        // --- Viren ---
        rituals.put("green_oath", new GreenOath());
        rituals.put("seasonal_rite", new SeasonalRite());
        rituals.put("wardens_claim", aura(RitualAuras.Rule.NONE, true, 16, 10 * MINUTE, ParticleTypes.HAPPY_VILLAGER,
                SoundEvents.BEACON_ACTIVATE, fx(MobEffects.DAMAGE_RESISTANCE, 0, 60), fx(MobEffects.REGENERATION, 0, 60)));
        rituals.put("bloom_event", new BloomEvent());

        // --- Legacy ---
        rituals.put("heal_aura", new HealAura());
    }

    // ═══ Shared shapes ═══════════════════════════════════════════════════════════

    /** Effects for the caster alone, or for the caster's allies around the monument. */
    static Ritual buff(boolean allies, double radius, SoundEvent sound, ParticleOptions particle, Fx... effects) {
        List<Fx> list = List.of(effects);
        return new Ritual() {
            @Override
            public RitualPlan plan(RitualContext context) {
                List<Component> details = new ArrayList<>();
                list.forEach(effect -> details.add(effect.describe()));
                if (allies) {
                    int count = RitualTargets.allies(context.player(), context.monument(), center(context), radius).size();
                    details.add(Component.translatable("runic_gods.ritual.targets.allies", count, (int) radius));
                } else {
                    details.add(Component.translatable("runic_gods.ritual.targets.self"));
                }
                return RitualPlan.of("buff", details);
            }

            @Override
            public boolean perform(RitualContext context, RitualPlan plan) {
                List<ServerPlayer> recipients = allies
                        ? RitualTargets.allies(context.player(), context.monument(), center(context), radius)
                        : List.of(context.player());
                for (ServerPlayer recipient : recipients) {
                    list.forEach(effect -> recipient.addEffect(effect.instance(), context.player()));
                }
                feedback(context, sound, particle);
                return true;
            }
        };
    }

    /** An owned area: refreshed effects (and a rule) for the caster's allies inside it until it expires. */
    static Ritual aura(RitualAuras.Rule rule, boolean atMonument, double radius, int ticks, ParticleOptions particle,
                       SoundEvent sound, Fx... effects) {
        List<Fx> list = List.of(effects);
        return new Ritual() {
            @Override
            public RitualPlan plan(RitualContext context) {
                List<Component> details = new ArrayList<>();
                for (Fx effect : list) {
                    details.add(Component.translatable("runic_gods.ritual.aura_effect",
                            Component.translatable(effect.effect().value().getDescriptionId()),
                            effect.amplifier() == 0 ? Component.empty()
                                    : Component.literal(" ").append(Component.translatable("enchantment.level." + (effect.amplifier() + 1)))));
                }
                details.add(Component.translatable(atMonument ? "runic_gods.ritual.aura.monument"
                        : "runic_gods.ritual.aura.here", (int) radius, FaithClock.describeTicks(ticks)));
                details.add(Component.translatable("runic_gods.ritual.aura.recipients"));
                return RitualPlan.of("aura", details);
            }

            @Override
            public boolean perform(RitualContext context, RitualPlan plan) {
                Vec3 center = atMonument ? center(context) : context.player().position();
                List<MobEffectInstance> instances = new ArrayList<>();
                list.forEach(effect -> instances.add(new MobEffectInstance(effect.effect(), 60, effect.amplifier())));
                RitualAuras.add(new RitualAuras.Aura(context.player().getUUID(), context.ritual().type(),
                        context.level().dimension(), center, radius, context.gameTime() + ticks, instances, rule,
                        atMonument ? context.monument().getBlockPos() : null, particle));
                feedback(context, sound, particle);
                return true;
            }
        };
    }

    static Vec3 center(RitualContext context) {
        return Vec3.atCenterOf(context.monument().getBlockPos());
    }

    static void feedback(RitualContext context, SoundEvent sound, ParticleOptions particle) {
        BlockPos pos = context.monument().getBlockPos();
        ServerLevel level = context.level();
        level.playSound(null, pos, sound, SoundSource.BLOCKS, 1.0F, 1.0F);
        // Decoration: each client expands it under its own particle settings and shared budget.
        com.otectus.runic_gods.vfx.CosmeticBursts.burst(level, com.otectus.runic_gods.vfx.CosmeticCategory.RITUAL,
                pos.hashCode(), particle, new Vec3(pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5), 30, 0.5, 0.05);
        context.player().sendSystemMessage(Component.translatable("runic_gods.ritual." + context.ritual().type() + ".done")
                .withStyle(ChatFormatting.AQUA));
    }

    static String stackKey(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()) + "x" + stack.getCount() + "#"
                + stack.getComponentsPatch().hashCode() + "d" + stack.getDamageValue();
    }

    static boolean pay(ServerPlayer player, float favor) {
        if (favor <= 0f) {
            return true;
        }
        WorshipResult result = WorshipService.submit(WorshipRequest.ritual(player, -favor));
        return result.accepted();
    }

    // ═══ Aurex ═════════════════════════════════════════════════════════════════════

    /** Temper: mend a quarter of the offhand workpiece's durability with one unit of its own repair material. */
    static final class Temper implements Ritual {
        @Override
        public RitualPlan plan(RitualContext context) {
            ItemStack work = context.workpiece();
            if (work.isEmpty() || !work.isDamageableItem() || !work.isDamaged()
                    || work.has(DataComponents.UNBREAKABLE)) {
                return RitualPlan.refuse(Component.translatable("runic_gods.ritual.temper_item.no_workpiece"));
            }
            int slot = materialSlot(context.player(), work);
            if (slot < 0) {
                return RitualPlan.refuse(Component.translatable("runic_gods.ritual.temper_item.no_material",
                        work.getHoverName()));
            }
            ItemStack material = context.player().getInventory().getItem(slot);
            int repair = Math.min(work.getDamageValue(), Math.max(1, work.getMaxDamage() / 4));
            CompoundTag data = new CompoundTag();
            data.putInt("Slot", slot);
            data.putInt("Repair", repair);
            return RitualPlan.of(stackKey(work) + "|" + slot + ":" + stackKey(material), data, List.of(
                    Component.translatable("runic_gods.ritual.workpiece", work.getHoverName()),
                    Component.translatable("runic_gods.ritual.temper_item.repair", repair, work.getMaxDamage()),
                    Component.translatable("runic_gods.ritual.cost.item", 1, material.getHoverName())));
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            ItemStack work = context.workpiece();
            ItemStack material = context.player().getInventory().getItem(plan.data().getInt("Slot"));
            if (material.isEmpty() || !work.getItem().isValidRepairItem(work, material)) {
                return false;
            }
            material.shrink(1);
            work.setDamageValue(Math.max(0, work.getDamageValue() - plan.data().getInt("Repair")));
            feedback(context, SoundEvents.ANVIL_USE, ParticleTypes.END_ROD);
            return true;
        }

        static int materialSlot(ServerPlayer player, ItemStack work) {
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.items.size(); i++) {
                ItemStack candidate = inventory.items.get(i);
                if (!candidate.isEmpty() && candidate != work && work.getItem().isValidRepairItem(work, candidate)) {
                    return i;
                }
            }
            return -1;
        }
    }

    // ═══ Contract rituals (Chronyx, Khelr) ════════════════════════════════════════

    /** Begins one of the god's devotion contracts with half again its favor. */
    static final class BeginContract implements Ritual {
        private final String fallbackObjective;

        BeginContract(String fallbackObjective) {
            this.fallbackObjective = fallbackObjective;
        }

        private String objective(RitualContext context) {
            return context.ritual().parameters().has("objective")
                    ? context.ritual().parameters().get("objective").getAsString() : fallbackObjective;
        }

        @Override
        public RitualPlan plan(RitualContext context) {
            ObjectiveSpec spec = DevotionService.definition(context.godKey()).objective(objective(context));
            if (spec == null || !spec.type().contract()) {
                return RitualPlan.refuse(Component.translatable("runic_gods.ritual.contract.unavailable"));
            }
            if (context.data().getDevotion().contract() != null) {
                return RitualPlan.refuse(Component.translatable("runic_gods.devotion.contract_active",
                        Component.literal(context.data().getDevotion().contract().objective)));
            }
            long now = context.data().getClock().onlineTicks();
            ObjectiveProgress progress = context.data().getDevotion().progress(spec.key());
            progress.roll(now, spec);
            ObjectiveProgress.Offer blocked = progress.blocked(now, spec);
            if (blocked == ObjectiveProgress.Offer.COOLDOWN) {
                return RitualPlan.refuse(Component.translatable("runic_gods.devotion.cooling",
                        com.otectus.runic_gods.devotion.DevotionText.name(spec),
                        FaithClock.describeTicks(progress.cooldownEnd() - now)));
            }
            if (blocked == ObjectiveProgress.Offer.LIMITED) {
                return RitualPlan.refuse(Component.translatable("runic_gods.devotion.limited",
                        com.otectus.runic_gods.devotion.DevotionText.name(spec)));
            }
            return RitualPlan.of(spec.key(), List.of(
                    Component.translatable("runic_gods.ritual.contract.begins",
                            com.otectus.runic_gods.devotion.DevotionText.name(spec)),
                    com.otectus.runic_gods.devotion.DevotionText.description(spec),
                    Component.translatable("runic_gods.ritual.contract.bonus")));
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            Component reply = DevotionService.begin(context.player(), objective(context), 1.5);
            DevotionState.Contract contract = context.data().getDevotion().contract();
            if (contract == null) {
                context.player().sendSystemMessage(reply);
                return false;
            }
            feedback(context, SoundEvents.AMETHYST_BLOCK_CHIME, ParticleTypes.ELECTRIC_SPARK);
            return true;
        }
    }

    // ═══ Chronyx ═══════════════════════════════════════════════════════════════════

    /** Timeline Swap: mark this place; within two minutes, sneak-use the relic in the air to return once. */
    static final class TimelineSwap implements Ritual {
        @Override
        public RitualPlan plan(RitualContext context) {
            return RitualPlan.of("anchor", List.of(Component.translatable("runic_gods.ritual.timeline_swap.terms",
                    FaithClock.describeTicks(2 * MINUTE))));
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            ServerPlayer player = context.player();
            context.state().setAnchor(new RitualState.Anchor(RitualState.Anchor.Kind.TIMELINE,
                    player.level().dimension().location().toString(), player.getX(), player.getY(), player.getZ(),
                    context.gameTime() + 2 * MINUTE, false));
            feedback(context, SoundEvents.ENDERMAN_TELEPORT, ParticleTypes.ELECTRIC_SPARK);
            return true;
        }
    }

    /** Rewind Tax: pay favor to recover the health you had at your best in the last thirty seconds. */
    static final class RewindTax implements Ritual {
        private static final float COST = 2.0f;

        @Override
        public RitualPlan plan(RitualContext context) {
            ServerPlayer player = context.player();
            float peak = RitualRecall.recentPeakHealth(player);
            float restored = peak - player.getHealth();
            if (restored < 1.0f) {
                return RitualPlan.refuse(Component.translatable("runic_gods.ritual.rewind_tax.nothing"));
            }
            if (context.data().getFavor() < COST) {
                return RitualPlan.refuse(Component.translatable("runic_gods.ritual.cost.not_enough_favor",
                        String.format("%.1f", COST)));
            }
            CompoundTag data = new CompoundTag();
            data.putFloat("Peak", peak);
            return RitualPlan.of("rewind:" + (int) peak, data, List.of(
                    Component.translatable("runic_gods.ritual.rewind_tax.terms", String.format("%.1f", restored / 2f)),
                    Component.translatable("runic_gods.ritual.cost.favor", String.format("%.1f", COST))));
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            if (!pay(context.player(), COST)) {
                return false;
            }
            ServerPlayer player = context.player();
            player.setHealth(Math.min(player.getMaxHealth(), Math.max(player.getHealth(), plan.data().getFloat("Peak"))));
            feedback(context, SoundEvents.AMETHYST_BLOCK_CHIME, ParticleTypes.ELECTRIC_SPARK);
            return true;
        }
    }

    // ═══ Meridian ═══════════════════════════════════════════════════════════════════

    /** Civic Tithe: four emeralds buy twenty minutes of Hero of the Village. */
    static final class CivicTithe implements Ritual {
        private static final int EMERALDS = 4;

        @Override
        public RitualPlan plan(RitualContext context) {
            int held = context.player().getInventory().countItem(Items.EMERALD);
            if (held < EMERALDS) {
                return RitualPlan.refuse(Component.translatable("runic_gods.ritual.civic_tithe.no_emeralds", EMERALDS));
            }
            return RitualPlan.of("tithe", List.of(
                    Component.translatable("runic_gods.ritual.cost.item", EMERALDS, Items.EMERALD.getDescription()),
                    fx(MobEffects.HERO_OF_THE_VILLAGE, 0, 20 * MINUTE).describe(),
                    Component.translatable("runic_gods.ritual.targets.self")));
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            var inventory = context.player().getInventory();
            if (inventory.countItem(Items.EMERALD) < EMERALDS) {
                return false;
            }
            int owed = EMERALDS;
            for (int i = 0; i < inventory.getContainerSize() && owed > 0; i++) {
                ItemStack stack = inventory.getItem(i);
                if (stack.is(Items.EMERALD)) {
                    int taken = Math.min(owed, stack.getCount());
                    stack.shrink(taken);
                    owed -= taken;
                }
            }
            context.player().addEffect(fx(MobEffects.HERO_OF_THE_VILLAGE, 0, 20 * MINUTE).instance());
            feedback(context, SoundEvents.VILLAGER_CELEBRATE, ParticleTypes.HAPPY_VILLAGER);
            return true;
        }
    }

    /** Edict: one protective rule over 24 blocks around the monument for ten minutes, for allies. */
    static final class Edict implements Ritual {
        static final List<String> RULES = List.of("shelter", "vigil", "sanctuary");

        static String rule(RitualContext context) {
            String chosen = context.state().option("edict");
            return chosen != null && RULES.contains(chosen) ? chosen : "shelter";
        }

        @Override
        public RitualPlan plan(RitualContext context) {
            String rule = rule(context);
            return RitualPlan.of("edict:" + rule, List.of(
                    Component.translatable("runic_gods.ritual.edict.rule." + rule),
                    Component.translatable("runic_gods.ritual.aura.monument", 24, FaithClock.describeTicks(10 * MINUTE)),
                    Component.translatable("runic_gods.ritual.aura.recipients"),
                    Component.translatable("runic_gods.ritual.edict.change")));
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            String rule = rule(context);
            List<MobEffectInstance> effects = "shelter".equals(rule)
                    ? List.of(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0)) : List.of();
            RitualAuras.Rule auraRule = switch (rule) {
                case "vigil" -> RitualAuras.Rule.VIGIL;
                case "sanctuary" -> RitualAuras.Rule.SANCTUARY;
                default -> RitualAuras.Rule.NONE;
            };
            RitualAuras.add(new RitualAuras.Aura(context.player().getUUID(), "edict", context.level().dimension(),
                    center(context), 24, context.gameTime() + 10 * MINUTE, effects, auraRule,
                    context.monument().getBlockPos(), ParticleTypes.END_ROD));
            feedback(context, SoundEvents.VILLAGER_CELEBRATE, ParticleTypes.END_ROD);
            return true;
        }
    }

    /** Census: count the settlement around the monument, and a little luck for the counting. */
    static final class Census implements Ritual {
        @Override
        public RitualPlan plan(RitualContext context) {
            return RitualPlan.of("census", List.of(Component.translatable("runic_gods.ritual.census.terms", 48),
                    fx(MobEffects.LUCK, 0, 10 * MINUTE).describe()));
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            ServerLevel level = context.level();
            BlockPos pos = context.monument().getBlockPos();
            AABB box = new AABB(pos).inflate(48);
            int villagers = level.getEntitiesOfClass(AbstractVillager.class, box).size();
            int golems = level.getEntitiesOfClass(IronGolem.class, box).size();
            PoiManager pois = level.getPoiManager();
            long beds = pois.getCountInRange(holder -> holder.is(PoiTypes.HOME), pos, 48, PoiManager.Occupancy.ANY);
            long bells = pois.getCountInRange(holder -> holder.is(PoiTypes.MEETING), pos, 48, PoiManager.Occupancy.ANY);
            long jobs = pois.getCountInRange(holder -> holder.is(net.minecraft.tags.PoiTypeTags.ACQUIRABLE_JOB_SITE),
                    pos, 48, PoiManager.Occupancy.ANY);
            context.player().sendSystemMessage(Component.translatable("runic_gods.ritual.census.result",
                    villagers, golems, beds, jobs, bells).withStyle(ChatFormatting.GOLD));
            context.player().addEffect(fx(MobEffects.LUCK, 0, 10 * MINUTE).instance());
            feedback(context, SoundEvents.VILLAGER_YES, ParticleTypes.END_ROD);
            return true;
        }
    }

    /** Decree of Silence: lift Bad Omen and ward allies around the monument. */
    static final class DecreeOfSilence implements Ritual {
        @Override
        public RitualPlan plan(RitualContext context) {
            int count = RitualTargets.allies(context.player(), context.monument(), center(context), 24).size();
            return RitualPlan.of("decree", List.of(Component.translatable("runic_gods.ritual.decree_of_silence.terms"),
                    fx(MobEffects.DAMAGE_RESISTANCE, 0, 10 * MINUTE).describe(),
                    fx(MobEffects.HERO_OF_THE_VILLAGE, 0, 10 * MINUTE).describe(),
                    Component.translatable("runic_gods.ritual.targets.allies", count, 24)));
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            for (ServerPlayer ally : RitualTargets.allies(context.player(), context.monument(), center(context), 24)) {
                ally.removeEffect(MobEffects.BAD_OMEN);
                ally.addEffect(fx(MobEffects.DAMAGE_RESISTANCE, 0, 10 * MINUTE).instance(), context.player());
                ally.addEffect(fx(MobEffects.HERO_OF_THE_VILLAGE, 0, 10 * MINUTE).instance(), context.player());
            }
            feedback(context, SoundEvents.BEACON_ACTIVATE, ParticleTypes.END_ROD);
            return true;
        }
    }

    // ═══ Mortyss ═══════════════════════════════════════════════════════════════════

    /** Ledger Mark: for the next hour, your next death is recorded; afterwards you may return to it once. */
    static final class LedgerMark implements Ritual {
        @Override
        public RitualPlan plan(RitualContext context) {
            return RitualPlan.of("ledger", List.of(Component.translatable("runic_gods.ritual.ledger_mark.terms",
                    FaithClock.describeTicks(60 * MINUTE), FaithClock.describeTicks(10 * MINUTE))));
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            ServerPlayer player = context.player();
            context.state().setAnchor(new RitualState.Anchor(RitualState.Anchor.Kind.LEDGER,
                    player.level().dimension().location().toString(), player.getX(), player.getY(), player.getZ(),
                    context.gameTime() + 60 * MINUTE, true));
            feedback(context, SoundEvents.TOTEM_USE, ParticleTypes.SCULK_SOUL);
            return true;
        }
    }

    /**
     * Rite of Passing: call your own dropped belongings, still lying in this
     * dimension (loose drops or a loaded Corpse container), to the monument.
     * Items and corpses are moved, never copied.
     */
    static final class RiteOfPassing implements Ritual {
        private static final float COST = 1.0f;

        static List<ItemEntity> belongings(RitualContext context) {
            Map<UUID, ItemEntity> unique = new LinkedHashMap<>();
            ObjectiveProgress progress = DevotionService.progressFor(context.player(), ObjectiveType.RECOVER_BELONGINGS);
            if (progress != null && progress.scratch().contains("Drops")) {
                ListTag drops = progress.scratch().getList("Drops", Tag.TAG_STRING);
                for (int i = 0; i < drops.size(); i++) {
                    try {
                        Entity entity = context.level().getEntity(UUID.fromString(drops.getString(i)));
                        if (entity instanceof ItemEntity item && item.isAlive()) {
                            unique.put(item.getUUID(), item);
                        }
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
            for (ItemEntity item : DevotionEvents.recentDrops(context.player(), context.level())) {
                unique.putIfAbsent(item.getUUID(), item);
            }
            return List.copyOf(unique.values());
        }

        static List<Entity> corpses(RitualContext context) {
            return com.otectus.runic_gods.compat.CorpseCompat.findPlayerCorpses(
                    context.level(), context.player().getUUID());
        }

        @Override
        public RitualPlan plan(RitualContext context) {
            List<ItemEntity> items = belongings(context);
            List<Entity> corpses = corpses(context);
            if (items.isEmpty() && corpses.isEmpty()) {
                return RitualPlan.refuse(Component.translatable("runic_gods.ritual.rite_of_passing.nothing"));
            }
            List<Component> details = new ArrayList<>();
            if (!items.isEmpty()) {
                details.add(Component.translatable("runic_gods.ritual.rite_of_passing.terms", items.size()));
            }
            if (!corpses.isEmpty()) {
                details.add(Component.translatable("runic_gods.ritual.rite_of_passing.corpse_terms", corpses.size()));
            }
            details.add(Component.translatable("runic_gods.ritual.cost.favor", String.format("%.1f", COST)));
            return RitualPlan.of("passing:" + items.size() + ":" + corpses.size(), details);
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            List<ItemEntity> items = belongings(context);
            List<Entity> corpses = corpses(context);
            if ((items.isEmpty() && corpses.isEmpty()) || !pay(context.player(), COST)) {
                return false;
            }
            Vec3 top = Vec3.atCenterOf(context.monument().getBlockPos()).add(0, 1.0, 0);
            for (ItemEntity item : items) {
                item.teleportTo(top.x, top.y, top.z);
                item.setDeltaMovement(Vec3.ZERO);
                item.setNoPickUpDelay();
            }
            for (Entity corpse : corpses) {
                corpse.teleportTo(top.x, top.y, top.z);
                corpse.setDeltaMovement(Vec3.ZERO);
            }
            feedback(context, SoundEvents.RESPAWN_ANCHOR_CHARGE, ParticleTypes.SCULK_SOUL);
            return true;
        }
    }

    /** Soul Audit: reveal the undead within 32 blocks for a minute. */
    static final class SoulAudit implements Ritual {
        @Override
        public RitualPlan plan(RitualContext context) {
            return RitualPlan.of("audit", List.of(Component.translatable("runic_gods.ritual.soul_audit.terms", 32,
                    FaithClock.describeTicks(MINUTE))));
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            List<LivingEntity> undead = context.level().getEntitiesOfClass(LivingEntity.class,
                    context.player().getBoundingBox().inflate(32),
                    entity -> entity.isAlive() && entity.getType().is(EntityTypeTags.UNDEAD));
            undead.forEach(entity -> entity.addEffect(new MobEffectInstance(MobEffects.GLOWING, MINUTE, 0, false, false), context.player()));
            context.player().sendSystemMessage(Component.translatable("runic_gods.ritual.soul_audit.result", undead.size())
                    .withStyle(ChatFormatting.DARK_AQUA));
            feedback(context, SoundEvents.SCULK_SHRIEKER_SHRIEK, ParticleTypes.SCULK_SOUL);
            return true;
        }
    }

    // ═══ Nyxara ════════════════════════════════════════════════════════════════════

    /**
     * Arcane Study: study the enchanted item or potion in your offhand for three
     * levels; it counts as research evidence for Nyxara's enchanting or brewing
     * objective. The workpiece is studied, not consumed.
     */
    static final class ArcaneStudy implements Ritual {
        static final int LEVELS = 3;

        @Override
        public RitualPlan plan(RitualContext context) {
            ItemStack work = context.workpiece();
            ServerPlayer player = context.player();
            if (player.experienceLevel < LEVELS) {
                return RitualPlan.refuse(Component.translatable("runic_gods.monument.ability.arcane_study.no_xp", LEVELS));
            }
            boolean enchanted = work.isEnchanted() || work.is(Items.ENCHANTED_BOOK);
            PotionContents contents = work.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
            boolean potion = contents.hasEffects();
            if (work.isEmpty() || (!enchanted && !potion)) {
                return RitualPlan.refuse(Component.translatable("runic_gods.ritual.arcane_study.no_workpiece"));
            }
            ObjectiveType type = enchanted ? ObjectiveType.ENCHANT_CATEGORY : ObjectiveType.BREW_DISTINCT;
            ObjectiveSpec spec = DevotionService.activeSpec(player, type);
            ObjectiveProgress progress = DevotionService.progressFor(player, type);
            String key = spec == null ? null : enchanted ? DevotionEvents.categoryOf(spec, work)
                    : contents.potion().flatMap(h -> h.unwrapKey().map(k -> k.location().toString())).orElse("minecraft:empty");
            if (spec == null || progress == null || key == null) {
                return RitualPlan.refuse(Component.translatable("runic_gods.ritual.arcane_study.not_research"));
            }
            long now = context.data().getClock().onlineTicks();
            progress.roll(now, spec);
            if (progress.seen().contains(key) || progress.blocked(now, spec) != null) {
                return RitualPlan.refuse(Component.translatable("runic_gods.ritual.arcane_study.already",
                        com.otectus.runic_gods.devotion.DevotionText.name(spec)));
            }
            CompoundTag data = new CompoundTag();
            data.putString("Type", type.name());
            data.putString("Key", key);
            return RitualPlan.of(stackKey(work), data, List.of(
                    Component.translatable("runic_gods.ritual.workpiece", work.getHoverName()),
                    Component.translatable("runic_gods.ritual.arcane_study.terms",
                            com.otectus.runic_gods.devotion.DevotionText.name(spec)),
                    Component.translatable("runic_gods.ritual.cost.levels", LEVELS)));
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            ServerPlayer player = context.player();
            if (player.experienceLevel < LEVELS) {
                return false;
            }
            ObjectiveType type = ObjectiveType.valueOf(plan.data().getString("Type"));
            String key = plan.data().getString("Key");
            player.giveExperienceLevels(-LEVELS);
            DevotionService.progress(player, type, key, 1, spec -> true);
            feedback(context, SoundEvents.ENCHANTMENT_TABLE_USE, ParticleTypes.ENCHANT);
            return true;
        }
    }

    /** Ritual Rewrite: pay favor to clear the cooldown of the last other ritual you performed. */
    static final class RitualRewrite implements Ritual {
        @Override
        public RitualPlan plan(RitualContext context) {
            String target = context.state().lastUsed(context.godKey());
            long now = context.gameTime();
            if (target == null || target.equals("ritual_rewrite")
                    || !MonumentCooldowns.isOnCooldown(context.data(), context.godKey(), target, now)) {
                return RitualPlan.refuse(Component.translatable("runic_gods.ritual.ritual_rewrite.nothing"));
            }
            long remaining = MonumentCooldowns.remainingTicks(context.data(), context.godKey(), target, now);
            float cost = Math.min(5f, 1f + (remaining / (float) MINUTE) / 15f);
            if (context.data().getFavor() < cost) {
                return RitualPlan.refuse(Component.translatable("runic_gods.ritual.cost.not_enough_favor",
                        String.format("%.1f", cost)));
            }
            CompoundTag data = new CompoundTag();
            data.putString("Target", target);
            data.putFloat("Cost", cost);
            return RitualPlan.of(target + ":" + String.format("%.1f", cost), data, List.of(
                    Component.translatable("runic_gods.ritual.ritual_rewrite.terms", RitualService.name(target),
                            FaithClock.describeTicks(remaining)),
                    Component.translatable("runic_gods.ritual.cost.favor", String.format("%.1f", cost))));
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            String target = plan.data().getString("Target");
            if (!MonumentCooldowns.isOnCooldown(context.data(), context.godKey(), target, context.gameTime())
                    || !pay(context.player(), plan.data().getFloat("Cost"))) {
                return false;
            }
            MonumentCooldowns.startTicks(context.data(), context.godKey(), target, 0L, context.gameTime());
            feedback(context, SoundEvents.ENCHANTMENT_TABLE_USE, ParticleTypes.ENCHANT);
            return true;
        }
    }

    // ═══ Umbriel ═══════════════════════════════════════════════════════════════════

    /** A seeded draw: the seed depends only on the player, the ritual and how often it has drawn. */
    static RandomSource draw(RitualContext context) {
        return RandomSource.create(seedOf(context.player().getUUID(), context.godKey() + "|" + context.ritual().type(),
                context.state().draws(context.godKey(), context.ritual().type())));
    }

    static long seedOf(UUID player, String key, int generation) {
        long seed = player.getMostSignificantBits() ^ Long.rotateLeft(player.getLeastSignificantBits(), 23);
        seed ^= key.hashCode() * 0x9E3779B97F4A7C15L;
        seed ^= (long) generation * 0xD1B54A32D192ED03L;
        return seed;
    }

    /** The Gamble: a published table of outcomes for one favor; the draw is fixed before you accept. */
    static final class TheGamble implements Ritual {
        private static final float STAKE = 1.0f;
        private static final List<Fx> OUTCOMES = List.of(
                fx(MobEffects.LUCK, 2, 10 * MINUTE), fx(MobEffects.DAMAGE_BOOST, 1, 5 * MINUTE),
                fx(MobEffects.MOVEMENT_SPEED, 2, 10 * MINUTE), fx(MobEffects.ABSORPTION, 3, 10 * MINUTE),
                fx(MobEffects.JUMP, 3, 5 * MINUTE), fx(MobEffects.INVISIBILITY, 0, 5 * MINUTE));

        @Override
        public RitualPlan plan(RitualContext context) {
            if (context.data().getFavor() < STAKE) {
                return RitualPlan.refuse(Component.translatable("runic_gods.ritual.cost.not_enough_favor",
                        String.format("%.1f", STAKE)));
            }
            List<Component> details = new ArrayList<>();
            details.add(Component.translatable("runic_gods.ritual.cost.favor", String.format("%.1f", STAKE)));
            details.add(Component.translatable("runic_gods.ritual.the_gamble.table", OUTCOMES.size() + 1));
            OUTCOMES.forEach(outcome -> details.add(outcome.describe()));
            details.add(Component.translatable("runic_gods.ritual.the_gamble.nothing"));
            int draw = context.state().draws(context.godKey(), "the_gamble");
            return RitualPlan.of("gamble#" + draw, details);
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            int index = draw(context).nextInt(OUTCOMES.size() + 1);
            if (!pay(context.player(), STAKE)) {
                return false;
            }
            context.state().drew(context.godKey(), "the_gamble");
            if (index < OUTCOMES.size()) {
                context.player().addEffect(OUTCOMES.get(index).instance());
                context.player().sendSystemMessage(Component.translatable("runic_gods.ritual.the_gamble.won",
                        OUTCOMES.get(index).describe()).withStyle(ChatFormatting.GOLD));
            } else {
                context.player().sendSystemMessage(Component.translatable("runic_gods.ritual.the_gamble.lost")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            }
            feedback(context, SoundEvents.AMETHYST_BLOCK_CHIME, ParticleTypes.REVERSE_PORTAL);
            return true;
        }
    }

    /** Wild Pact: two boons and one bane, drawn and shown before you accept, for a duration you choose. */
    static final class WildPact implements Ritual {
        static final List<Holder<MobEffect>> BOONS = List.of(MobEffects.LUCK, MobEffects.DAMAGE_BOOST,
                MobEffects.MOVEMENT_SPEED, MobEffects.DAMAGE_RESISTANCE);
        static final List<Holder<MobEffect>> BANES = List.of(MobEffects.HUNGER, MobEffects.UNLUCK, MobEffects.WEAKNESS);
        static final List<String> DURATIONS = List.of("5", "10", "15");

        static int minutes(RitualContext context) {
            String chosen = context.state().option("wild_pact");
            return chosen != null && DURATIONS.contains(chosen) ? Integer.parseInt(chosen) : 10;
        }

        static List<Fx> drawn(RitualContext context) {
            RandomSource random = draw(context);
            int ticks = minutes(context) * MINUTE;
            int first = random.nextInt(BOONS.size());
            int second = (first + 1 + random.nextInt(BOONS.size() - 1)) % BOONS.size();
            return List.of(fx(BOONS.get(first), 1, ticks), fx(BOONS.get(second), 1, ticks),
                    fx(BANES.get(random.nextInt(BANES.size())), 0, ticks));
        }

        @Override
        public RitualPlan plan(RitualContext context) {
            if (context.state().pact() != null) {
                return RitualPlan.refuse(Component.translatable("runic_gods.ritual.wild_pact.active"));
            }
            List<Fx> effects = drawn(context);
            List<Component> details = new ArrayList<>();
            effects.forEach(effect -> details.add(effect.describe()));
            details.add(Component.translatable("runic_gods.ritual.wild_pact.exit"));
            details.add(Component.translatable("runic_gods.ritual.wild_pact.duration", minutes(context)));
            return RitualPlan.of("pact#" + context.state().draws(context.godKey(), "wild_pact") + ":" + minutes(context),
                    details);
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            List<Fx> effects = drawn(context);
            List<String> applied = new ArrayList<>();
            for (Fx effect : effects) {
                context.player().addEffect(effect.instance());
                applied.add(BuiltInRegistries.MOB_EFFECT.getKey(effect.effect().value()) + "@" + effect.amplifier());
            }
            context.state().drew(context.godKey(), "wild_pact");
            context.state().setPact(new RitualState.Pact(List.copyOf(applied),
                    context.gameTime() + (long) minutes(context) * MINUTE));
            feedback(context, SoundEvents.AMETHYST_BLOCK_CHIME, ParticleTypes.REVERSE_PORTAL);
            return true;
        }
    }

    /** Ruin or Glory: published odds (three in five glory), the draw fixed before you accept. */
    static final class RuinOrGlory implements Ritual {
        private static final List<Fx> GLORY = List.of(fx(MobEffects.DAMAGE_BOOST, 2, 10 * MINUTE),
                fx(MobEffects.MOVEMENT_SPEED, 2, 10 * MINUTE), fx(MobEffects.LUCK, 3, 10 * MINUTE),
                fx(MobEffects.ABSORPTION, 3, 10 * MINUTE));
        private static final List<Fx> RUIN = List.of(fx(MobEffects.WEAKNESS, 1, 5 * MINUTE),
                fx(MobEffects.MOVEMENT_SLOWDOWN, 1, 5 * MINUTE), fx(MobEffects.UNLUCK, 2, 5 * MINUTE),
                fx(MobEffects.HUNGER, 2, 5 * MINUTE));

        @Override
        public RitualPlan plan(RitualContext context) {
            List<Component> details = new ArrayList<>();
            details.add(Component.translatable("runic_gods.ritual.ruin_or_glory.glory"));
            GLORY.forEach(effect -> details.add(effect.describe()));
            details.add(Component.translatable("runic_gods.ritual.ruin_or_glory.ruin"));
            RUIN.forEach(effect -> details.add(effect.describe()));
            return RitualPlan.of("ruin#" + context.state().draws(context.godKey(), "ruin_or_glory"), details);
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            boolean glory = draw(context).nextFloat() < 0.6f;
            context.state().drew(context.godKey(), "ruin_or_glory");
            (glory ? GLORY : RUIN).forEach(effect -> context.player().addEffect(effect.instance()));
            context.player().sendSystemMessage(Component.translatable(glory
                    ? "runic_gods.ritual.ruin_or_glory.won" : "runic_gods.ritual.ruin_or_glory.lost")
                    .withStyle(glory ? ChatFormatting.GOLD : ChatFormatting.RED));
            feedback(context, SoundEvents.AMETHYST_BLOCK_CHIME, ParticleTypes.REVERSE_PORTAL);
            return true;
        }
    }

    /** Break the Chain: cure every harmful effect, then a short burst of power. */
    static final class BreakTheChain implements Ritual {
        private static final List<Fx> BURST = List.of(fx(MobEffects.DAMAGE_BOOST, 2, 2 * MINUTE + 600),
                fx(MobEffects.MOVEMENT_SPEED, 2, 2 * MINUTE + 600), fx(MobEffects.DAMAGE_RESISTANCE, 1, 2 * MINUTE + 600));

        @Override
        public RitualPlan plan(RitualContext context) {
            List<Component> details = new ArrayList<>();
            details.add(Component.translatable("runic_gods.ritual.break_the_chain.terms"));
            BURST.forEach(effect -> details.add(effect.describe()));
            return RitualPlan.of("chain", details);
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            OwnedEffectLedger.purgeAfflictions(context.player());
            BURST.forEach(effect -> context.player().addEffect(effect.instance()));
            feedback(context, SoundEvents.WARDEN_SONIC_BOOM, ParticleTypes.REVERSE_PORTAL);
            return true;
        }
    }

    // ═══ Viren ════════════════════════════════════════════════════════════════════

    /** Green Oath: harvest and replant six plots within ten minutes for two favor. */
    static final class GreenOath implements Ritual {
        @Override
        public RitualPlan plan(RitualContext context) {
            if (context.state().task() != null) {
                return RitualPlan.refuse(Component.translatable("runic_gods.ritual.task.active"));
            }
            return RitualPlan.of("oath", List.of(Component.translatable("runic_gods.ritual.green_oath.terms", 6,
                    FaithClock.describeTicks(10 * MINUTE), "2.0")));
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            context.state().setTask(new RitualState.Task("replant", 6, 0, context.gameTime() + 10 * MINUTE, 2.0f));
            feedback(context, SoundEvents.CHORUS_FLOWER_GROW, ParticleTypes.SPORE_BLOSSOM_AIR);
            return true;
        }
    }

    /**
     * Seasonal Rite: advance each crop within eight blocks of the monument by
     * one stage - loaded blocks the player may change, at most 32 plots, and each
     * plot at most once a Minecraft day.
     */
    static final class SeasonalRite implements Ritual {
        private static final int RADIUS = 8;
        private static final int MAX_PLOTS = 32;
        private static final long PLOT_COOLDOWN = 24_000L;
        private static final Map<String, Long> GROWN_FALLBACK = new ConcurrentHashMap<>();

        static List<BlockPos> plots(RitualContext context) {
            List<BlockPos> plots = new ArrayList<>();
            ServerLevel level = context.level();
            BlockPos center = context.monument().getBlockPos();
            long now = context.gameTime();
            com.otectus.runic_gods.worldstate.GodWorldState worldState =
                    level.getServer() == null ? null : com.otectus.runic_gods.worldstate.GodWorldState.get(level.getServer());
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-RADIUS, -2, -RADIUS), center.offset(RADIUS, 2, RADIUS))) {
                if (plots.size() >= MAX_PLOTS) break;
                if (!level.isLoaded(pos) || !level.mayInteract(context.player(), pos)) continue;
                BlockState state = level.getBlockState(pos);
                if (!(state.getBlock() instanceof CropBlock crop) || crop.isMaxAge(state)) continue;
                String plotKey = key(level, pos);
                long last = worldState != null
                        ? worldState.seasonalPlotLastTick(plotKey)
                        : GROWN_FALLBACK.getOrDefault(plotKey, -1L);
                if (last >= 0L && now >= last && now - last < PLOT_COOLDOWN) continue;
                plots.add(pos.immutable());
            }
            return plots;
        }

        static String key(ServerLevel level, BlockPos pos) {
            return level.dimension().location() + ":" + pos.asLong();
        }

        @Override
        public RitualPlan plan(RitualContext context) {
            List<BlockPos> plots = plots(context);
            if (plots.isEmpty()) {
                return RitualPlan.refuse(Component.translatable("runic_gods.ritual.seasonal_rite.nothing", RADIUS));
            }
            return RitualPlan.of("season", List.of(Component.translatable("runic_gods.ritual.seasonal_rite.terms",
                    plots.size(), RADIUS)));
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            List<BlockPos> plots = plots(context);
            if (plots.isEmpty()) {
                return false;
            }
            ServerLevel level = context.level();
            long now = context.gameTime();
            com.otectus.runic_gods.worldstate.GodWorldState worldState =
                    level.getServer() == null ? null : com.otectus.runic_gods.worldstate.GodWorldState.get(level.getServer());
            if (worldState == null && GROWN_FALLBACK.size() > 4096) {
                GROWN_FALLBACK.entrySet().removeIf(entry -> now - entry.getValue() >= PLOT_COOLDOWN);
            }
            for (BlockPos pos : plots) {
                BlockState state = level.getBlockState(pos);
                if (state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state)) {
                    level.setBlock(pos, crop.getStateForAge(Math.min(crop.getMaxAge(), crop.getAge(state) + 1)), 2);
                    com.otectus.runic_gods.vfx.CosmeticBursts.burst(level, com.otectus.runic_gods.vfx.CosmeticCategory.RITUAL,
                            context.monument().getBlockPos().hashCode(), ParticleTypes.HAPPY_VILLAGER,
                            Vec3.atCenterOf(pos), 3, 0.3, 0);
                    String plotKey = key(level, pos);
                    if (worldState != null) {
                        worldState.recordSeasonalPlot(plotKey, now, PLOT_COOLDOWN);
                    } else {
                        GROWN_FALLBACK.put(plotKey, now);
                    }
                }
            }
            feedback(context, SoundEvents.AMETHYST_BLOCK_CHIME, ParticleTypes.SPORE_BLOSSOM_AIR);
            return true;
        }

        public static void clearForTests() {
            GROWN_FALLBACK.clear();
        }
    }

    /** Bloom: heal allies, villagers and tamed animals around the monument; never a hostile creature. */
    static final class BloomEvent implements Ritual {
        @Override
        public RitualPlan plan(RitualContext context) {
            int count = RitualTargets.livingAllies(context.player(), context.monument(), center(context), 24).size();
            return RitualPlan.of("bloom", List.of(Component.translatable("runic_gods.ritual.bloom_event.terms", 6, 24),
                    fx(MobEffects.REGENERATION, 1, 600).describe(), fx(MobEffects.ABSORPTION, 0, 5 * MINUTE).describe(),
                    Component.translatable("runic_gods.ritual.bloom_event.recipients", count)));
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            for (LivingEntity ally : RitualTargets.livingAllies(context.player(), context.monument(), center(context), 24)) {
                ally.heal(6.0f);
                if (ally instanceof ServerPlayer player) {
                    player.addEffect(fx(MobEffects.REGENERATION, 1, 600).instance(), context.player());
                    player.addEffect(fx(MobEffects.ABSORPTION, 0, 5 * MINUTE).instance(), context.player());
                }
            }
            feedback(context, SoundEvents.BEACON_ACTIVATE, ParticleTypes.HAPPY_VILLAGER);
            return true;
        }
    }

    /** Legacy heal aura, for packs that still name it: heals allies only. */
    static final class HealAura implements Ritual {
        @Override
        public RitualPlan plan(RitualContext context) {
            float amount = context.ritual().parameters().has("amount") ? context.ritual().parameters().get("amount").getAsFloat() : 4.0f;
            int radius = context.intParam("radius", 8);
            return RitualPlan.of("heal", List.of(Component.translatable("runic_gods.ritual.bloom_event.terms",
                    String.format("%.0f", amount), radius)));
        }

        @Override
        public boolean perform(RitualContext context, RitualPlan plan) {
            float amount = context.ritual().parameters().has("amount") ? context.ritual().parameters().get("amount").getAsFloat() : 4.0f;
            int radius = context.intParam("radius", 8);
            RitualTargets.livingAllies(context.player(), context.monument(), center(context), radius)
                    .forEach(ally -> ally.heal(amount));
            feedback(context, SoundEvents.BEACON_ACTIVATE, ParticleTypes.HEART);
            return true;
        }
    }
}
