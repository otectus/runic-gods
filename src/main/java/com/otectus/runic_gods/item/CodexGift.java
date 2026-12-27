package com.otectus.runic_gods.item;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/**
 * A player's first join hands them the Divine Codex, once. The mark lives in
 * the persisted subtag, so a death or an End return never repeats the gift.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID)
public final class CodexGift {

    private static final String GIVEN = "runic_gods:codex_given";

    private CodexGift() {
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            give(player);
        }
    }

    /** @return whether the codex was given now */
    public static boolean give(ServerPlayer player) {
        boolean enabled;
        try {
            enabled = RunicGodsConfig.SERVER.giveCodexOnFirstJoin.get();
        } catch (RuntimeException e) {
            enabled = true;
        }
        CompoundTag persisted = persisted(player);
        if (!enabled || persisted.getBoolean(GIVEN)) {
            return false;
        }
        persisted.putBoolean(GIVEN, true);
        ItemHandlerHelper.giveItemToPlayer(player, new ItemStack(ModItems.DIVINE_CODEX.get()));
        return true;
    }

    private static CompoundTag persisted(Player player) {
        CompoundTag root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) {
            root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }
}
