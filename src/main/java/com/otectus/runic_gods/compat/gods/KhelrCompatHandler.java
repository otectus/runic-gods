package com.otectus.runic_gods.compat.gods;

import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.compat.ModCompatHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Khelr (War) compat: combat bonuses with Better Combat, Epic Fight, SimplySwords.
 * Bonus XP on kills as a vanilla-compatible war reward.
 */
public class KhelrCompatHandler extends GodCompatHandler {

    public KhelrCompatHandler() {
        super("khelr", "Khelr");
    }

    @Override
    public void register() {
        MinecraftForge.EVENT_BUS.register(this);
        if (ModCompatHandler.BETTER_COMBAT_LOADED) logInit("Better Combat combo damage");
        if (ModCompatHandler.EPIC_FIGHT_LOADED) logInit("Epic Fight stagger resistance");
        if (ModCompatHandler.SIMPLY_SWORDS_LOADED) logInit("SimplySwords weapon procs");
    }

    @SubscribeEvent
    public void onMobKilled(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        if (!isActiveFollowerAtTier(player, DivineTier.INITIATE)) return;

        // Khelr followers gain bonus XP from combat kills
        LivingEntity killed = event.getEntity();
        if (killed instanceof net.minecraft.world.entity.monster.Monster) {
            int bonusXp = isActiveFollowerAtTier(player, DivineTier.EXALTED) ? 5 : 2;
            player.giveExperiencePoints(bonusXp);
        }
    }
}
