package com.otectus.runic_gods.monument;

import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.monument.ritual.RitualService;
import net.minecraft.server.level.ServerPlayer;

/** The ritual relic gestures: a plain use selects, a sneak-use previews and then performs. */
public final class MonumentRituals {

    private MonumentRituals() {
    }

    public static void gesture(ServerPlayer player, MonumentBlockEntity monument,
                               PendingConfirmation.MonumentToken token) {
        RitualService.gesture(player, monument, token);
    }

    public static void select(ServerPlayer player, MonumentBlockEntity monument) {
        RitualService.cycle(player, monument);
    }
}
