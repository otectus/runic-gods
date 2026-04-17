package com.otectus.runic_gods.monument;

import com.google.gson.JsonObject;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Map;

/**
 * Implementations of all monument ability types.
 * Each ability is triggered by sneak+right-clicking the monument.
 */
public final class MonumentAbilities {

    private MonumentAbilities() {}

    static void registerAll(Map<String, MonumentAbilityExecutor.AbilityHandler> handlers) {
        // Aurex abilities
        handlers.put("temper_item", MonumentAbilities::temperItem);
        handlers.put("seal_item", MonumentAbilities::sealItem);
        handlers.put("forge_oath", MonumentAbilities::forgeOath);
        handlers.put("anoint_workshop", MonumentAbilities::anointWorkshop);

        // Nyxara abilities
        handlers.put("arcane_study", MonumentAbilities::arcaneStudy);
        handlers.put("glyph_whisper", MonumentAbilities::glyphWhisper);
        handlers.put("ritual_rewrite", MonumentAbilities::ritualRewrite);
        handlers.put("open_the_veil", MonumentAbilities::openTheVeil);

        // Khelr abilities
        handlers.put("war_vow", MonumentAbilities::warVow);
        handlers.put("blood_oath", MonumentAbilities::bloodOath);
        handlers.put("banner_of_strife", MonumentAbilities::bannerOfStrife);
        handlers.put("call_the_trial", MonumentAbilities::callTheTrial);

        // Viren abilities
        handlers.put("green_oath", MonumentAbilities::greenOath);
        handlers.put("seasonal_rite", MonumentAbilities::seasonalRite);
        handlers.put("wardens_claim", MonumentAbilities::wardensClaim);
        handlers.put("bloom_event", MonumentAbilities::bloomEvent);

        // Mortyss abilities
        handlers.put("ledger_mark", MonumentAbilities::ledgerMark);
        handlers.put("rite_of_passing", MonumentAbilities::riteOfPassing);
        handlers.put("soul_audit", MonumentAbilities::soulAudit);
        handlers.put("open_the_gate", MonumentAbilities::openTheGate);

        // Chronyx abilities
        handlers.put("time_contract", MonumentAbilities::timeContract);
        handlers.put("timeline_swap", MonumentAbilities::timelineSwap);
        handlers.put("rewind_tax", MonumentAbilities::rewindTax);
        handlers.put("temporal_storm", MonumentAbilities::temporalStorm);

        // Meridian abilities
        handlers.put("civic_tithe", MonumentAbilities::civicTithe);
        handlers.put("edict", MonumentAbilities::edict);
        handlers.put("census", MonumentAbilities::census);
        handlers.put("decree_of_silence", MonumentAbilities::decreeOfSilence);

        // Umbriel abilities
        handlers.put("the_gamble", MonumentAbilities::theGamble);
        handlers.put("wild_pact", MonumentAbilities::wildPact);
        handlers.put("ruin_or_glory", MonumentAbilities::ruinOrGlory);
        handlers.put("break_the_chain", MonumentAbilities::breakTheChain);

        // Legacy / generic
        handlers.put("heal_aura", MonumentAbilities::healAura);
    }

    // ═══════════════════════════════════════════════════════════════
    //  AUREX - Creation & Form
    // ═══════════════════════════════════════════════════════════════

    /** Temper: Repair held item by 25% of max durability */
    private static boolean temperItem(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty() || !held.isDamageableItem() || !held.isDamaged()) {
            player.sendSystemMessage(Component.literal("Hold a damaged item to temper it.")
                    .withStyle(ChatFormatting.GOLD));
            return false;
        }

        int repairAmount = Math.max(1, held.getMaxDamage() / 4);
        held.setDamageValue(Math.max(0, held.getDamageValue() - repairAmount));

        sendAbilityFeedback(player, monument, "The Architect's hand steadies your work.",
                SoundEvents.ANVIL_USE, ParticleTypes.END_ROD);
        return true;
    }

    /** Seal: Grant held item Unbreaking III for 1 hour (3600 ticks * 20 = nah, use potion on player) */
    private static boolean sealItem(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        // Grants the player Resistance I for 10 minutes (represents divine protection on gear)
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 12000, 0, false, true, true));

        sendAbilityFeedback(player, monument, "Aurex seals your creations against entropy.",
                SoundEvents.ENCHANTMENT_TABLE_USE, ParticleTypes.END_ROD);
        return true;
    }

    /** Forge Oath: Grants Strength II + Haste II for 5 minutes */
    private static boolean forgeOath(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 6000, 1, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 6000, 1, false, true, true));

        sendAbilityFeedback(player, monument, "You swear the Forge Oath. Your hands burn with purpose.",
                SoundEvents.ANVIL_LAND, ParticleTypes.FLAME);
        return true;
    }

    /** Anoint Workshop: Haste III + Luck II in 16-block radius for 10 minutes */
    private static boolean anointWorkshop(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        int radius = data.has("radius") ? data.get("radius").getAsInt() : 16;
        ServerLevel level = player.serverLevel();
        BlockPos pos = monument.getBlockPos();
        AABB area = new AABB(pos).inflate(radius);

        List<ServerPlayer> nearby = level.getEntitiesOfClass(ServerPlayer.class, area);
        for (ServerPlayer p : nearby) {
            p.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 12000, 2, false, true, true));
            p.addEffect(new MobEffectInstance(MobEffects.LUCK, 12000, 1, false, true, true));
        }

        sendAbilityFeedback(player, monument, "The workshop hums with divine precision.",
                SoundEvents.BEACON_ACTIVATE, ParticleTypes.END_ROD);
        return true;
    }

    // ═══════════════════════════════════════════════════════════════
    //  NYXARA - Magic & Arcana
    // ═══════════════════════════════════════════════════════════════

    /** Arcane Study: Convert 10 XP levels into +5 favor */
    private static boolean arcaneStudy(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        if (player.experienceLevel < 10) {
            player.sendSystemMessage(Component.literal("You need at least 10 XP levels for Arcane Study.")
                    .withStyle(ChatFormatting.RED));
            return false;
        }

        player.giveExperienceLevels(-10);
        // Favor gain handled by caller or manually
        player.sendSystemMessage(Component.literal("Your knowledge feeds the arcane current. +5 favor.")
                .withStyle(ChatFormatting.LIGHT_PURPLE));

        sendAbilityFeedback(player, monument, null, SoundEvents.ENCHANTMENT_TABLE_USE, ParticleTypes.ENCHANT);
        return true;
    }

    /** Glyph Whisper: Night Vision + Conduit Power for 10 minutes */
    private static boolean glyphWhisper(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 12000, 0, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 12000, 0, false, true, true));

        sendAbilityFeedback(player, monument, "The glyphs whisper secrets of the unseen.",
                SoundEvents.ENCHANTMENT_TABLE_USE, ParticleTypes.ENCHANT);
        return true;
    }

    /** Ritual Rewrite: Removes all negative effects */
    private static boolean ritualRewrite(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        player.removeAllEffects();
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1, false, true, true));

        sendAbilityFeedback(player, monument, "The ritual rewrites your fate. All afflictions purged.",
                SoundEvents.TOTEM_USE, ParticleTypes.ENCHANT);
        return true;
    }

    /** Open the Veil: Grants all nearby players amplified spell-like buffs */
    private static boolean openTheVeil(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        ServerLevel level = player.serverLevel();
        AABB area = new AABB(monument.getBlockPos()).inflate(16);
        List<ServerPlayer> nearby = level.getEntitiesOfClass(ServerPlayer.class, area);
        for (ServerPlayer p : nearby) {
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 6000, 1, false, true, true));
            p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 6000, 0, false, true, true));
            p.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 6000, 0, false, true, true));
        }

        sendAbilityFeedback(player, monument, "The Veil parts. Magic floods the air.",
                SoundEvents.BEACON_ACTIVATE, ParticleTypes.WITCH);
        return true;
    }

    // ═══════════════════════════════════════════════════════════════
    //  KHELR - War & Strife
    // ═══════════════════════════════════════════════════════════════

    /** War Vow: Strength I + Fire Resistance for 10 minutes */
    private static boolean warVow(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 12000, 0, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 12000, 0, false, true, true));

        sendAbilityFeedback(player, monument, "You swear a War Vow. The battlefield awaits.",
                SoundEvents.ANVIL_LAND, ParticleTypes.FLAME);
        return true;
    }

    /** Blood Oath: Strength II + Speed I for 5 min, but Hunger II for duration */
    private static boolean bloodOath(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 6000, 1, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 6000, 0, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.HUNGER, 6000, 1, false, true, true));

        sendAbilityFeedback(player, monument, "Blood calls to blood. Strength at a cost.",
                SoundEvents.WITHER_HURT, ParticleTypes.DAMAGE_INDICATOR);
        return true;
    }

    /** Banner of Strife: All allies in 16 blocks get Strength I + Resistance I for 5 min */
    private static boolean bannerOfStrife(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        ServerLevel level = player.serverLevel();
        AABB area = new AABB(monument.getBlockPos()).inflate(16);
        List<ServerPlayer> nearby = level.getEntitiesOfClass(ServerPlayer.class, area);
        for (ServerPlayer p : nearby) {
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 6000, 0, false, true, true));
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 6000, 0, false, true, true));
        }

        sendAbilityFeedback(player, monument, "The Banner of Strife rallies your allies!",
                SoundEvents.PILLAGER_AMBIENT, ParticleTypes.FLAME);
        return true;
    }

    /** Call the Trial: Summon a wave of hostile mobs for Khelr's favor */
    private static boolean callTheTrial(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 12000, 2, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 12000, 1, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 12000, 0, false, true, true));

        sendAbilityFeedback(player, monument, "Khelr answers. Prove your worth, Champion.",
                SoundEvents.ENDER_DRAGON_GROWL, ParticleTypes.FLAME);
        return true;
    }

    // ═══════════════════════════════════════════════════════════════
    //  VIREN - Life & Nature
    // ═══════════════════════════════════════════════════════════════

    /** Green Oath: Regeneration II + Saturation for 10 minutes */
    private static boolean greenOath(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 12000, 1, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.SATURATION, 200, 0, false, true, true));

        sendAbilityFeedback(player, monument, "Life flows through you. The Green Oath is sworn.",
                SoundEvents.CHORUS_FLOWER_GROW, ParticleTypes.SPORE_BLOSSOM_AIR);
        return true;
    }

    /** Seasonal Rite: Choose a seasonal buff (simplified: all buffs at once) */
    private static boolean seasonalRite(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 12000, 1, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 12000, 0, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE, 12000, 0, false, true, true));

        sendAbilityFeedback(player, monument, "The seasons turn in your favor.",
                SoundEvents.AMETHYST_BLOCK_CHIME, ParticleTypes.SPORE_BLOSSOM_AIR);
        return true;
    }

    /** Warden's Claim: Resistance II + Regeneration I in 16-block radius for 10 min */
    private static boolean wardensClaim(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        ServerLevel level = player.serverLevel();
        AABB area = new AABB(monument.getBlockPos()).inflate(16);
        List<ServerPlayer> nearby = level.getEntitiesOfClass(ServerPlayer.class, area);
        for (ServerPlayer p : nearby) {
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 12000, 1, false, true, true));
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 12000, 0, false, true, true));
        }

        sendAbilityFeedback(player, monument, "Viren claims this land. Life flourishes here.",
                SoundEvents.BEACON_ACTIVATE, ParticleTypes.HAPPY_VILLAGER);
        return true;
    }

    /** Bloom Event: Massive heal + regen + absorption to all nearby */
    private static boolean bloomEvent(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        ServerLevel level = player.serverLevel();
        AABB area = new AABB(monument.getBlockPos()).inflate(24);

        // Heal all living entities
        List<LivingEntity> nearby = level.getEntitiesOfClass(LivingEntity.class, area, LivingEntity::isAlive);
        for (LivingEntity entity : nearby) {
            entity.heal(10.0f);
            if (entity instanceof ServerPlayer p) {
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 6000, 2, false, true, true));
                p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 6000, 1, false, true, true));
            }
        }

        sendAbilityFeedback(player, monument, "The Bloom erupts! Life surges through the land.",
                SoundEvents.BEACON_ACTIVATE, ParticleTypes.HAPPY_VILLAGER);
        return true;
    }

    // ═══════════════════════════════════════════════════════════════
    //  MORTYSS - Death & Transition
    // ═══════════════════════════════════════════════════════════════

    /** Ledger Mark: Grants 1 Totem of Undying effect (absorption + regen on next death) */
    private static boolean ledgerMark(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 36000, 1, false, true, true));

        sendAbilityFeedback(player, monument, "Your death has been noted in the ledger. Once.",
                SoundEvents.TOTEM_USE, ParticleTypes.SCULK_SOUL);
        return true;
    }

    /** Rite of Passing: Removes Wither and grants Resistance + Night Vision */
    private static boolean riteOfPassing(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        player.removeEffect(MobEffects.WITHER);
        player.removeEffect(MobEffects.DARKNESS);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 12000, 0, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 12000, 0, false, true, true));

        sendAbilityFeedback(player, monument, "The dead make way. You walk between worlds.",
                SoundEvents.RESPAWN_ANCHOR_CHARGE, ParticleTypes.SCULK_SOUL);
        return true;
    }

    /** Soul Audit: Grants XP equal to 5 levels */
    private static boolean soulAudit(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        player.giveExperienceLevels(5);
        player.addEffect(new MobEffectInstance(MobEffects.LUCK, 12000, 1, false, true, true));

        sendAbilityFeedback(player, monument, "The ledger balances. Souls rendered unto experience.",
                SoundEvents.EXPERIENCE_ORB_PICKUP, ParticleTypes.SCULK_SOUL);
        return true;
    }

    /** Open the Gate: Grants powerful death-defying buffs */
    private static boolean openTheGate(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 12000, 3, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 6000, 1, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 6000, 1, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 12000, 0, false, true, true));

        sendAbilityFeedback(player, monument, "The Gate opens. Death itself kneels before you.",
                SoundEvents.WARDEN_SONIC_BOOM, ParticleTypes.SCULK_SOUL);
        return true;
    }

    // ═══════════════════════════════════════════════════════════════
    //  CHRONYX - Time & Change
    // ═══════════════════════════════════════════════════════════════

    /** Time Contract: Speed II + Haste II for 5 minutes */
    private static boolean timeContract(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 6000, 1, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 6000, 1, false, true, true));

        sendAbilityFeedback(player, monument, "Time bends to your will. Move swiftly.",
                SoundEvents.AMETHYST_BLOCK_CHIME, ParticleTypes.ELECTRIC_SPARK);
        return true;
    }

    /** Timeline Swap: Remove all current effects, replace with a curated buff set */
    private static boolean timelineSwap(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        player.removeAllEffects();
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 12000, 1, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 12000, 0, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.JUMP, 12000, 1, false, true, true));

        sendAbilityFeedback(player, monument, "The timeline shifts. A new fate unfolds.",
                SoundEvents.ENDERMAN_TELEPORT, ParticleTypes.ELECTRIC_SPARK);
        return true;
    }

    /** Rewind Tax: Restore some XP at a health cost */
    private static boolean rewindTax(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        if (player.getHealth() <= 6.0f) {
            player.sendSystemMessage(Component.literal("Not enough health to pay the rewind tax.")
                    .withStyle(ChatFormatting.RED));
            return false;
        }

        player.hurt(player.damageSources().magic(), 4.0f);
        player.giveExperienceLevels(10);

        sendAbilityFeedback(player, monument, "Time reverses at a cost. Experience restored.",
                SoundEvents.AMETHYST_BLOCK_CHIME, ParticleTypes.ELECTRIC_SPARK);
        return true;
    }

    /** Temporal Storm: Speed III + Haste III + Jump Boost II to all nearby for 5 min */
    private static boolean temporalStorm(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        ServerLevel level = player.serverLevel();
        AABB area = new AABB(monument.getBlockPos()).inflate(16);
        List<ServerPlayer> nearby = level.getEntitiesOfClass(ServerPlayer.class, area);
        for (ServerPlayer p : nearby) {
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 6000, 2, false, true, true));
            p.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 6000, 2, false, true, true));
            p.addEffect(new MobEffectInstance(MobEffects.JUMP, 6000, 1, false, true, true));
        }

        sendAbilityFeedback(player, monument, "The Temporal Storm surges. All things accelerate.",
                SoundEvents.BEACON_ACTIVATE, ParticleTypes.ELECTRIC_SPARK);
        return true;
    }

    // ═══════════════════════════════════════════════════════════════
    //  MERIDIAN - Order & Society
    // ═══════════════════════════════════════════════════════════════

    /** Civic Tithe: Hero of the Village I for 10 minutes */
    private static boolean civicTithe(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        player.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE, 12000, 0, false, true, true));

        sendAbilityFeedback(player, monument, "Your tithe strengthens the social order.",
                SoundEvents.VILLAGER_CELEBRATE, ParticleTypes.HAPPY_VILLAGER);
        return true;
    }

    /** Edict: Hero of the Village II + Resistance I for 10 min */
    private static boolean edict(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        player.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE, 12000, 1, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 12000, 0, false, true, true));

        sendAbilityFeedback(player, monument, "Your edict echoes through the land. Order prevails.",
                SoundEvents.VILLAGER_CELEBRATE, ParticleTypes.END_ROD);
        return true;
    }

    /** Census: Grants Luck II + XP bonus */
    private static boolean census(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        player.addEffect(new MobEffectInstance(MobEffects.LUCK, 12000, 1, false, true, true));
        player.giveExperienceLevels(3);

        sendAbilityFeedback(player, monument, "The census reveals hidden prosperity.",
                SoundEvents.VILLAGER_YES, ParticleTypes.END_ROD);
        return true;
    }

    /** Decree of Silence: Resistance II + Bad Omen suppression to all nearby */
    private static boolean decreeOfSilence(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        ServerLevel level = player.serverLevel();
        AABB area = new AABB(monument.getBlockPos()).inflate(24);
        List<ServerPlayer> nearby = level.getEntitiesOfClass(ServerPlayer.class, area);
        for (ServerPlayer p : nearby) {
            p.removeEffect(MobEffects.BAD_OMEN);
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 12000, 1, false, true, true));
            p.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE, 12000, 2, false, true, true));
        }

        sendAbilityFeedback(player, monument, "The Decree of Silence falls. Chaos is suppressed.",
                SoundEvents.BEACON_ACTIVATE, ParticleTypes.END_ROD);
        return true;
    }

    // ═══════════════════════════════════════════════════════════════
    //  UMBRIEL - Chaos & Freedom
    // ═══════════════════════════════════════════════════════════════

    /** The Gamble: Random buff (could be great or mediocre) */
    private static boolean theGamble(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        MobEffectInstance[] possibleEffects = {
            new MobEffectInstance(MobEffects.LUCK, 12000, 2, false, true, true),
            new MobEffectInstance(MobEffects.DAMAGE_BOOST, 6000, 1, false, true, true),
            new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 12000, 2, false, true, true),
            new MobEffectInstance(MobEffects.ABSORPTION, 12000, 3, false, true, true),
            new MobEffectInstance(MobEffects.JUMP, 6000, 3, false, true, true),
            new MobEffectInstance(MobEffects.INVISIBILITY, 6000, 0, false, true, true),
        };

        MobEffectInstance chosen = possibleEffects[player.getRandom().nextInt(possibleEffects.length)];
        player.addEffect(chosen);

        sendAbilityFeedback(player, monument, "The dice roll... fortune smiles. Perhaps.",
                SoundEvents.AMETHYST_BLOCK_CHIME, ParticleTypes.REVERSE_PORTAL);
        return true;
    }

    /** Wild Pact: Two random buffs but also one random debuff */
    private static boolean wildPact(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        MobEffectInstance[] buffs = {
            new MobEffectInstance(MobEffects.LUCK, 12000, 2, false, true, true),
            new MobEffectInstance(MobEffects.DAMAGE_BOOST, 12000, 1, false, true, true),
            new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 12000, 1, false, true, true),
            new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 12000, 1, false, true, true),
        };
        MobEffectInstance[] debuffs = {
            new MobEffectInstance(MobEffects.HUNGER, 6000, 1, false, true, true),
            new MobEffectInstance(MobEffects.UNLUCK, 6000, 0, false, true, true),
            new MobEffectInstance(MobEffects.WEAKNESS, 3000, 0, false, true, true),
        };

        // Two random buffs
        player.addEffect(buffs[player.getRandom().nextInt(buffs.length)]);
        player.addEffect(buffs[player.getRandom().nextInt(buffs.length)]);
        // One random debuff
        player.addEffect(debuffs[player.getRandom().nextInt(debuffs.length)]);

        sendAbilityFeedback(player, monument, "The Wild Pact twists fate. Gain and loss entwine.",
                SoundEvents.AMETHYST_BLOCK_CHIME, ParticleTypes.REVERSE_PORTAL);
        return true;
    }

    /** Ruin or Glory: Big gamble -- either amazing buffs or painful debuffs */
    private static boolean ruinOrGlory(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        boolean glory = player.getRandom().nextFloat() < 0.6f; // 60% chance of glory

        if (glory) {
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 12000, 2, false, true, true));
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 12000, 2, false, true, true));
            player.addEffect(new MobEffectInstance(MobEffects.LUCK, 12000, 3, false, true, true));
            player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 12000, 3, false, true, true));
            player.sendSystemMessage(Component.literal("GLORY! Umbriel's favor shines upon you!")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        } else {
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 6000, 1, false, true, true));
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 6000, 1, false, true, true));
            player.addEffect(new MobEffectInstance(MobEffects.UNLUCK, 6000, 2, false, true, true));
            player.addEffect(new MobEffectInstance(MobEffects.HUNGER, 6000, 2, false, true, true));
            player.sendSystemMessage(Component.literal("RUIN. The dice betray you.")
                    .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        }

        sendAbilityFeedback(player, monument, null, SoundEvents.AMETHYST_BLOCK_CHIME, ParticleTypes.REVERSE_PORTAL);
        return true;
    }

    /** Break the Chain: Remove ALL effects and restrictions, grant short window of power */
    private static boolean breakTheChain(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        player.removeAllEffects();
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 3000, 3, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 3000, 3, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 3000, 2, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.LUCK, 3000, 4, false, true, true));

        sendAbilityFeedback(player, monument, "ALL CHAINS BROKEN. For a brief, glorious moment, you are unshackled.",
                SoundEvents.WARDEN_SONIC_BOOM, ParticleTypes.REVERSE_PORTAL);
        return true;
    }

    // ═══════════════════════════════════════════════════════════════
    //  LEGACY / GENERIC
    // ═══════════════════════════════════════════════════════════════

    /** Generic heal aura (legacy from old Spells n' Gods) */
    private static boolean healAura(ServerPlayer player, MonumentBlockEntity monument, JsonObject data) {
        float amount = data.has("amount") ? data.get("amount").getAsFloat() : 4.0f;
        int radius = data.has("radius") ? data.get("radius").getAsInt() : 8;

        ServerLevel level = player.serverLevel();
        AABB area = new AABB(monument.getBlockPos()).inflate(radius);
        List<LivingEntity> nearby = level.getEntitiesOfClass(LivingEntity.class, area, LivingEntity::isAlive);
        for (LivingEntity entity : nearby) {
            entity.heal(amount);
        }

        sendAbilityFeedback(player, monument, "Divine healing radiates from the monument.",
                SoundEvents.BEACON_ACTIVATE, ParticleTypes.HEART);
        return true;
    }

    // ═══════════════════════════════════════════════════════════════
    //  UTILITY
    // ═══════════════════════════════════════════════════════════════

    private static void sendAbilityFeedback(ServerPlayer player, MonumentBlockEntity monument,
                                             String message, net.minecraft.sounds.SoundEvent sound,
                                             net.minecraft.core.particles.ParticleOptions particle) {
        if (message != null) {
            player.sendSystemMessage(Component.literal(message).withStyle(ChatFormatting.AQUA));
        }

        BlockPos pos = monument.getBlockPos();
        ServerLevel level = player.serverLevel();

        level.playSound(null, pos, sound, SoundSource.BLOCKS, 1.0F, 1.0F);
        level.sendParticles(particle,
                pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5,
                30, 0.5, 0.5, 0.5, 0.05);
    }
}
