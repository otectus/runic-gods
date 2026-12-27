package com.otectus.runic_gods.item;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.CapabilityHandler;
import com.otectus.runic_gods.capability.DivineTier;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.devotion.DevotionService;
import com.otectus.runic_gods.network.DivineVfxPacket;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.util.RunicIds;
import com.otectus.runic_gods.worldstate.GodWorldState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Optional Divine Weapon Attunement progression (Tiers 1-3: Devoted, Exalted, Ascendant).
 * Players aligned with a weapon's deity can attune their armament at a Monument or Sacred Altar.
 * Bonuses are strictly active while aligned with that patron so divine gear rewards devotion
 * without mandating universal best-in-slot switching.
 */
public final class DivineAttunement {

    public static final String TAG_ATTUNED_TIER = "RunicAttunedTier";
    public static final String TAG_ATTUNED_GOD = "RunicAttunedGod";

    private DivineAttunement() {
    }

    @Nullable
    public static String weaponGodId(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.getItem() instanceof DivineWeaponItem weapon) {
            return canonical(weapon.getGodId());
        }
        if (stack.getItem() instanceof DivineBowItem || stack.getItem() instanceof DivineCrossbowItem) {
            return "runic_gods:viren";
        }
        return null;
    }

    public static String canonical(String raw) {
        return raw.contains(":") ? raw : RunicGodsMod.MODID + ":" + raw;
    }

    /** Active attunement tier (0..3) for this player wielding a weapon of {@code godId}. */
    public static int activeTier(@Nullable Player player, @Nullable String godId) {
        if (player == null || godId == null || godId.isEmpty()) return 0;
        String canon = canonical(godId);
        PlayerDivinityData data = PlayerDivinityCapability.get(player).orElse(null);
        if (data == null || data.getBlessingState() != BlessingState.ACTIVE) return 0;
        if (!canon.equals(data.getChosenGodId())) return 0;
        return data.getAttunements().tier(canon);
    }

    public static float bonusDamage(int tier) {
        return switch (Math.max(0, Math.min(3, tier))) {
            case 1 -> 1.0f;
            case 2 -> 2.0f;
            case 3 -> 3.0f;
            default -> 0.0f;
        };
    }

    public static double cooldownMultiplier(int tier) {
        return switch (Math.max(0, Math.min(3, tier))) {
            case 1 -> 0.90;
            case 2 -> 0.82;
            case 3 -> 0.75;
            default -> 1.0;
        };
    }

    public static String tierKey(int tier) {
        return switch (tier) {
            case 1 -> "devoted";
            case 2 -> "exalted";
            case 3 -> "ascendant";
            default -> "unattuned";
        };
    }

    /** Mirrors the player's unlocked attunement tier onto the held stack for client tooltip visibility. */
    public static void syncStackDisplay(Player player, ItemStack stack) {
        String godId = weaponGodId(stack);
        if (godId == null) return;
        int tier = activeTier(player, godId);
        int current = stack.hasTag() ? stack.getTag().getInt(TAG_ATTUNED_TIER) : 0;
        if (current != tier) {
            if (tier <= 0) {
                if (stack.hasTag()) {
                    stack.getTag().remove(TAG_ATTUNED_TIER);
                    stack.getTag().remove(TAG_ATTUNED_GOD);
                }
            } else {
                stack.getOrCreateTag().putInt(TAG_ATTUNED_TIER, tier);
                stack.getOrCreateTag().putString(TAG_ATTUNED_GOD, godId);
            }
        }
    }

    public static void appendTooltip(ItemStack stack, List<Component> tooltip) {
        if (!stack.hasTag() || !stack.getTag().contains(TAG_ATTUNED_TIER)) return;
        int tier = stack.getTag().getInt(TAG_ATTUNED_TIER);
        if (tier <= 0) return;
        ChatFormatting color = tier >= 3 ? ChatFormatting.GOLD : tier == 2 ? ChatFormatting.AQUA : ChatFormatting.GREEN;
        tooltip.add(Component.translatable("runic_gods.weapon.attunement.line",
                Component.translatable("runic_gods.weapon.attunement." + tierKey(tier)),
                String.format("+%.0f", bonusDamage(tier)),
                String.valueOf(Math.round((1.0 - cooldownMultiplier(tier)) * 100)))
                .withStyle(color));
    }

    /**
     * Attempts to advance the player's attunement for the held divine weapon.
     * Returns true when a new attunement tier was unlocked.
     */
    public static boolean tryAttune(ServerPlayer player, ItemStack stack) {
        String godId = weaponGodId(stack);
        if (godId == null) {
            player.displayClientMessage(Component.translatable("runic_gods.attunement.not_divine")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        if (!godId.equals(data.getChosenGodId()) || data.getBlessingState() != BlessingState.ACTIVE) {
            player.displayClientMessage(Component.translatable("runic_gods.attunement.wrong_patron",
                    com.otectus.runic_gods.monument.MonumentGestures.godName(godId))
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        int current = data.getAttunements().tier(godId);
        if (current >= AttunementState.MAX_TIER) {
            player.displayClientMessage(Component.translatable("runic_gods.attunement.max")
                    .withStyle(ChatFormatting.GOLD), true);
            return false;
        }
        int next = current + 1;
        Component requirement = unmetRequirement(player, data, godId, next);
        if (requirement != null) {
            player.sendSystemMessage(requirement.copy().withStyle(ChatFormatting.YELLOW));
            return false;
        }
        data.getAttunements().setTier(godId, next);
        syncStackDisplay(player, stack);
        CapabilityHandler.syncToClient(player);

        GodDefinition god = RunicIds.tryResolve(godId, RunicGodsMod.MODID)
                .map(id -> RunicGodsDataManager.getGods().get(id)).orElse(null);
        String domain = god != null ? god.divineDomain() : "creation";
        ModNetwork.sendToPlayer(player, new DivineVfxPacket(
                DivineVfxPacket.VfxType.TIER_UP,
                player.getX(), player.getY(), player.getZ(), domain, next));
        player.serverLevel().playSound(null, player.blockPosition(),
                SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0f, 1.1f + next * 0.12f);
        player.sendSystemMessage(Component.translatable("runic_gods.attunement.unlocked",
                stack.getHoverName(),
                Component.translatable("runic_gods.weapon.attunement." + tierKey(next)))
                .withStyle(ChatFormatting.GOLD));
        MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.WeaponAttunedEvent(player, godId, stack.copy(), next));
        return true;
    }

    @Nullable
    private static Component unmetRequirement(ServerPlayer player, PlayerDivinityData data, String godId, int targetTier) {
        ResourceLocation godLoc = ResourceLocation.tryParse(godId);
        GodDefinition god = godLoc == null ? null : RunicGodsDataManager.getGods().get(godLoc);
        GodWorldState world = player.getServer() == null ? null : GodWorldState.get(player.getServer());
        int kills = (world == null || godLoc == null) ? 0 : world.getProgress(player.getUUID(), godLoc).kills();

        if (targetTier == 1) {
            if (data.getCurrentTier().getLevel() < DivineTier.DEVOUT.getLevel() && kills < 1) {
                return Component.translatable("runic_gods.attunement.req.devoted");
            }
            return null;
        }
        if (targetTier == 2) {
            boolean visitedSite = world != null && world.sacredSites().sitesForGod(godId).stream()
                    .anyMatch(s -> data.getPilgrimages().hasDiscovered(s.siteId().toString()));
            if (data.getCurrentTier().getLevel() < DivineTier.EXALTED.getLevel()
                    || (!visitedSite && kills < 2)) {
                return Component.translatable("runic_gods.attunement.req.exalted");
            }
            return null;
        }
        boolean featDone = god != null && DevotionService.ascendantUnlocked(data, god);
        if (data.getCurrentTier().getLevel() < DivineTier.ASCENDANT.getLevel() || !featDone) {
            return Component.translatable("runic_gods.attunement.req.ascendant");
        }
        return null;
    }
}
