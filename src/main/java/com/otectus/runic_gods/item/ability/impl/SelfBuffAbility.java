package com.otectus.runic_gods.item.ability.impl;

import com.google.gson.JsonObject;
import com.otectus.runic_gods.item.DivineCooldowns;
import com.otectus.runic_gods.item.ability.DivineAbility;
import com.otectus.runic_gods.util.ItemDataUtil;
import com.otectus.runic_gods.vfx.VfxShape;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import static com.otectus.runic_gods.item.ability.AbilitySupport.*;

public class SelfBuffAbility implements DivineAbility {
    @Override
    public boolean execute(ServerLevel level, ServerPlayer player, ItemStack weapon, JsonObject p) {
        float sacrifice = (float) number(p, "sacrifice_health", 0, 0, 100);
        if (player.getHealth() <= sacrifice) return false;
        if (sacrifice > 0) player.setHealth(player.getHealth() - sacrifice);
        effects(p, "effects", player, player);
        effects(p, "self_effects", player, player);
        if (p.has("nbt_flags") && p.get("nbt_flags").isJsonArray()) {
            var flags = p.getAsJsonArray("nbt_flags");
            CompoundTag tag = ItemDataUtil.getDivineFlagsCopy(weapon);
            for (int i = 0; i < Math.min(16, flags.size()); i++) {
                if (!flags.get(i).isJsonObject()) continue;
                var flag = flags.get(i).getAsJsonObject();
                if (!flag.has("key")) continue;
                String key = text(flag, "key", "");
                if (key.isBlank() || key.length() > 64 || key.endsWith("_expiry")) continue;
                var value = flag.get("value");
                tag.putString(key, value != null && value.isJsonPrimitive() ? value.getAsString() : "true");
                tag.putLong(key + "_expiry", DivineCooldowns.now(player) + (int) number(flag, "duration_ticks", 200, 1, 72000));
            }
            ItemDataUtil.setDivineFlags(weapon, tag);
        }
        visual(level, player, weapon, VfxShape.RING, player.position(), player.position(), 1.5);
        return true;
    }

    @Override
    public String getType() {
        return "self_buff";
    }
}
