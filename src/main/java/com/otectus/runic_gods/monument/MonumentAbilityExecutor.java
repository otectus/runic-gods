package com.otectus.runic_gods.monument;

import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.monument.ritual.RitualService;
import net.minecraft.server.level.ServerPlayer;

import java.util.Set;

/**
 * The 0.2 entry points for monument abilities, now rituals. Kept so content
 * validation and existing callers still link; everything is decided by
 * {@link RitualService}.
 */
public final class MonumentAbilityExecutor {

    private MonumentAbilityExecutor() {
    }

    /** Every ritual type a god definition may name. */
    public static Set<String> knownTypes() {
        return RitualService.knownTypes();
    }

    /** Plans and performs the player's selected ritual at once. */
    public static boolean tryExecute(ServerPlayer player, MonumentBlockEntity monument) {
        return RitualService.execute(player, monument);
    }

    /** Remaining cooldown of the selected ritual in seconds; -1 when none is unlocked. */
    public static long cooldownRemainingSeconds(ServerPlayer player, MonumentBlockEntity monument) {
        return RitualService.selectedCooldownSeconds(player);
    }
}
