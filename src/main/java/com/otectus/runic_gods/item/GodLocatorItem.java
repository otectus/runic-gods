package com.otectus.runic_gods.item;

import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.TowerAssignment;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

public class GodLocatorItem extends Item {

    private final String godId;

    public GodLocatorItem(Properties properties, String godId) {
        super(properties.stacksTo(1).rarity(Rarity.RARE));
        this.godId = godId;
    }

    public String getGodId() {
        return godId;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (level.isClientSide()) {
            return InteractionResultHolder.success(stack);
        }

        ServerPlayer serverPlayer = (ServerPlayer) player;
        // Sneak-use in the air: a ritual's return or a pact's early end, when one is waiting.
        if (serverPlayer.isShiftKeyDown()
                && com.otectus.runic_gods.monument.ritual.RitualRecall.tryUse(serverPlayer)) {
            return InteractionResultHolder.consume(stack);
        }
        GodWorldState state = GodWorldState.get(serverPlayer.getServer());
        String dimKey = level.dimension().location().toString();
        BlockPos playerPos = serverPlayer.blockPosition();
        String godName = resolveGodName();

        // The locator reads the world's arena records. It never searches for, or
        // claims to have found, a structure nobody has reached yet.
        Optional<TowerAssignment> nearest = state.nearestArena(this.godId, dimKey, playerPos);
        if (nearest.isPresent()) {
            TowerAssignment record = nearest.get();
            BlockPos at = record.center();
            int distance = (int) Math.sqrt(at.distSqr(playerPos));
            Component direction = direction(at.getX() - playerPos.getX(), at.getZ() - playerPos.getZ());
            serverPlayer.sendSystemMessage(Component.translatable("runic_gods.locator.found", godName, distance,
                    direction, at.getX(), at.getY(), at.getZ()).withStyle(ChatFormatting.GOLD));
            long now = level.getGameTime();
            Component status;
            if (record.bossAlive()) {
                status = Component.translatable("runic_gods.locator.status.present");
            } else if (record.awaitingPlayerSpawn()) {
                status = Component.translatable("runic_gods.locator.status.waiting");
            } else {
                status = Component.translatable("runic_gods.locator.status.cooldown",
                        com.otectus.runic_gods.worship.FaithClock.describeTicks(record.respawnDueTime() - now));
            }
            serverPlayer.sendSystemMessage(status.copy().withStyle(ChatFormatting.GRAY));
        } else if (!state.arenasFor(this.godId).isEmpty()) {
            TowerAssignment elsewhere = state.arenasFor(this.godId).get(0);
            serverPlayer.sendSystemMessage(Component.translatable("runic_gods.locator.other_dimension", godName,
                    elsewhere.dimension()).withStyle(ChatFormatting.GRAY));
        } else {
            // Standalone Living Pantheon route: guide the player to the god's Temple Sanctuary or Shrine.
            var sacredSite = com.otectus.runic_gods.site.SacredSiteService.locateNearestSite(
                    serverPlayer.serverLevel(), playerPos, this.godId,
                    com.otectus.runic_gods.site.SacredSiteRegistry.SiteKind.TEMPLE, true);
            if (sacredSite.isEmpty()) {
                sacredSite = com.otectus.runic_gods.site.SacredSiteService.locateNearestSite(
                        serverPlayer.serverLevel(), playerPos, this.godId, null, true);
            }
            if (sacredSite.isPresent()) {
                var site = sacredSite.get();
                BlockPos at = site.center();
                int distance = (int) Math.sqrt(at.distSqr(playerPos));
                Component direction = direction(at.getX() - playerPos.getX(), at.getZ() - playerPos.getZ());
                serverPlayer.sendSystemMessage(Component.translatable("runic_gods.locator.sacred_site",
                        Component.translatable("runic_gods.site.kind." + site.kind().key()),
                        godName, distance, direction, at.getX(), at.getY(), at.getZ()).withStyle(ChatFormatting.GOLD));
            } else if (com.otectus.runic_gods.compat.BrassAmberBattletowersCompat.status()
                    == com.otectus.runic_gods.compat.BrassAmberBattletowersCompat.AdapterStatus.ACTIVE) {
                serverPlayer.sendSystemMessage(Component.translatable("runic_gods.locator.undiscovered", godName, godName)
                        .withStyle(ChatFormatting.GRAY));
            } else {
                serverPlayer.sendSystemMessage(Component.translatable("runic_gods.locator.no_provider", godName, godName)
                        .withStyle(ChatFormatting.GRAY));
            }
        }

        player.getCooldowns().addCooldown(this, RunicGodsConfig.COMMON.locatorCooldownTicks.get());
        return InteractionResultHolder.consume(stack);
    }

    /**
     * Resolves the god's display name from the data manager,
     * falling back to the raw god ID if the definition isn't available.
     */
    private String resolveGodName() {
        GodDefinition god = RunicGodsDataManager.getGods().get(new ResourceLocation(this.godId));
        return god != null ? god.displayName() : this.godId;
    }

    /** A localized compass direction; +X is east and +Z is south. */
    private static Component direction(int dx, int dz) {
        String[] names = {"east", "south_east", "south", "south_west", "west", "north_west", "north", "north_east"};
        int index = (int) Math.round(Math.atan2(dz, dx) / (Math.PI / 4.0)) & 7;
        return Component.translatable("runic_gods.direction." + names[index]);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level,
                                 List<Component> tooltip, TooltipFlag flag) {
        // Per-god thematic description (e.g. "runic_gods.locator.desc.aurex")
        ResourceLocation godLoc = new ResourceLocation(this.godId);
        tooltip.add(Component.translatable("runic_gods.locator.desc." + godLoc.getPath())
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        // Functional hint
        String godName = resolveGodName();
        tooltip.add(Component.translatable("runic_gods.locator.tooltip.god", godName, godName)
                .withStyle(ChatFormatting.GRAY));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
