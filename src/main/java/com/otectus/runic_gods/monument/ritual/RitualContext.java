package com.otectus.runic_gods.monument.ritual;

import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.monument.RitualDeclaration;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Everything a ritual reads: the player, the monument, the god and the declaration being performed. */
public record RitualContext(ServerPlayer player, MonumentBlockEntity monument, PlayerDivinityData data,
                            GodDefinition god, RitualDeclaration ritual) {

    public RitualState state() {
        return data.getRituals();
    }

    public String godKey() {
        return god.id().toString();
    }

    public ServerLevel level() {
        return player.serverLevel();
    }

    /** Server game time, the clock every ritual timer runs on. */
    public long gameTime() {
        return player.serverLevel().getServer().overworld().getGameTime();
    }

    /**
     * The documented workpiece slot: the offhand. The relic that activates a
     * ritual is in the main hand and is never the thing a ritual works on.
     */
    public ItemStack workpiece() {
        return player.getOffhandItem();
    }

    public int intParam(String key, int fallback) {
        return ritual.parameters().has(key) && ritual.parameters().get(key).isJsonPrimitive()
                ? ritual.parameters().get(key).getAsInt() : fallback;
    }
}
