package com.otectus.runic_gods.offering;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.function.BiPredicate;

/**
 * Whether a stack is the kind of thing a god accepts, judged on the item alone.
 *
 * The monument's gesture classification needs this on both sides: the server
 * reads its own compiled validators, and the client reads the offering summary
 * the server synchronized. Evidence checks (who crafted it, who killed for it)
 * belong to the full evaluation at commit, never to classification.
 */
public final class OfferingCatalog {

    /** Installed by the client display cache once a server summary has arrived. */
    private static volatile BiPredicate<String, ItemStack> clientSource = (godId, stack) -> false;

    private OfferingCatalog() {
    }

    public static void installClientSource(BiPredicate<String, ItemStack> source) {
        clientSource = source == null ? (godId, stack) -> false : source;
    }

    public static boolean matches(Player player, String godId, ItemStack stack) {
        if (stack.isEmpty() || godId == null) {
            return false;
        }
        return player.level().isClientSide() ? clientSource.test(godId, stack) : serverMatches(godId, stack);
    }

    /** Server side: the god's own validator, item-level rules only. */
    public static boolean serverMatches(String godId, ItemStack stack) {
        GodDefinition god = RunicIds.tryResolve(godId, RunicGodsMod.MODID)
                .map(id -> RunicGodsDataManager.getGods().get(id))
                .orElse(null);
        if (god == null) {
            return false;
        }
        return OfferingValidatorRegistry.getValidator(god.worship().offering().validator(), god.id())
                .matchesItem(stack);
    }
}
