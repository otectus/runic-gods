package com.otectus.runic_gods.capability;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.registry.ModAttachments;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.Optional;

/**
 * Compatibility facade over the {@link ModAttachments#DIVINITY} NeoForge data attachment.
 */
public final class PlayerDivinityCapability {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "divinity");

    private PlayerDivinityCapability() {
    }

    public static Optional<PlayerDivinityData> get(Player player) {
        if (player == null) {
            return Optional.empty();
        }
        return Optional.of(player.getData(ModAttachments.DIVINITY.get()));
    }

    public static PlayerDivinityData getOrCreate(Player player) {
        if (player == null) {
            return new PlayerDivinityData();
        }
        return player.getData(ModAttachments.DIVINITY.get());
    }
}
