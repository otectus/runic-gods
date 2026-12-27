package com.otectus.runic_gods.effect;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.effect.effects.TradeEfficiencyEffect;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.MerchantOffer;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

import java.util.List;

/**
 * MERIDIAN - reliable trade terms, applied where vanilla applies its own.
 *
 * A villager prices a trade for the player in front of it: reputation and Hero
 * of the Village go into each offer's special price difference when trading
 * starts, and the villager resets them when trading stops. The blessing adds
 * its discount at the same point - after the trading screen opened, before the
 * offers are sent - so it never leaks to the next customer, preserves demand,
 * restocks and every other discount, and never goes below the configured floor
 * or a price of one.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class TradeDiscounts {

    /** The most any combination of discounts may take off a trade's base price. */
    public static final float MAX_TOTAL_DISCOUNT = 0.6f;

    private TradeDiscounts() {
    }

    @SubscribeEvent
    public static void onContainerOpen(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || !(event.getContainer() instanceof MerchantMenu menu)) {
            return;
        }
        float discount = discountFor(player);
        if (discount <= 0f) {
            return;
        }
        // Only villagers reset their special prices when trading stops; a wandering
        // trader would carry this player's discount to the next one.
        List<Villager> trading = player.level().getEntitiesOfClass(Villager.class,
                player.getBoundingBox().inflate(8.0), villager -> villager.getTradingPlayer() == player);
        if (trading.isEmpty()) {
            return;
        }
        for (MerchantOffer offer : menu.getOffers()) {
            offer.addToSpecialPriceDiff(-reduction(offer.getBaseCostA().getCount(),
                    offer.getCostA().getCount(), discount));
        }
    }

    /**
     * How many items to take off one offer: the blessing's share of the base
     * price, limited so the final price never drops below one item or below
     * {@code 1 - MAX_TOTAL_DISCOUNT} of the base.
     */
    public static int reduction(int baseCount, int currentPrice, float discount) {
        if (baseCount <= 0 || discount <= 0f) {
            return 0;
        }
        int wanted = (int) Math.floor(baseCount * Math.min(discount, MAX_TOTAL_DISCOUNT));
        int floor = Math.max(1, (int) Math.ceil(baseCount * (1.0f - MAX_TOTAL_DISCOUNT)));
        int room = Math.max(0, currentPrice - floor);
        return Math.max(0, Math.min(wanted, room));
    }

    static float discountFor(ServerPlayer player) {
        EffectProfile profile = EffectProfileCache.get(player);
        if (profile == null) return 0f;
        float best = 0f;
        for (TierEffect effect : profile.getActiveEffects()) {
            if (effect instanceof TradeEfficiencyEffect trade) {
                best = Math.max(best, trade.getTradeDiscount());
            }
        }
        return best;
    }
}
