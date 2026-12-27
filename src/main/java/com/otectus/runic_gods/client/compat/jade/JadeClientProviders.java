package com.otectus.runic_gods.client.compat.jade;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.client.ClientGodDataCache;
import com.otectus.runic_gods.compat.IntegrationRegistry;
import com.otectus.runic_gods.content.MonumentBlock;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.content.RuinedIdolBlock;
import com.otectus.runic_gods.content.RuinedIdolBlockEntity;
import com.otectus.runic_gods.data.DisplaySnapshot;
import com.otectus.runic_gods.monument.MonumentActionResolver;
import com.otectus.runic_gods.monument.MonumentGestures;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.config.IPluginConfig;

import java.util.Locale;

/**
 * Client-only Jade block component providers so {@code RunicGodsJadePlugin}
 * never references {@code Minecraft} or client caches when scanned on a dedicated server.
 */
public final class JadeClientProviders {

    private static final ResourceLocation MONUMENT = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "monument");
    private static final ResourceLocation IDOL = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "ruined_idol");

    private JadeClientProviders() {
    }

    public static void register(IWailaClientRegistration registration) {
        registration.registerBlockComponent(Monument.INSTANCE, MonumentBlock.class);
        registration.registerBlockComponent(Idol.INSTANCE, RuinedIdolBlock.class);
        IntegrationRegistry.markHooked(IntegrationRegistry.Integration.JADE, "monument and ruined idol tooltips");
    }

    static Component godName(String godId) {
        ResourceLocation id = godId == null ? null : ResourceLocation.tryParse(godId);
        if (id == null) return Component.literal("?");
        String name = DisplaySnapshot.client().displayName(id);
        if (name == null && ClientGodDataCache.get(id) != null) name = ClientGodDataCache.get(id).displayName();
        return Component.literal(name == null ? id.getPath() : name);
    }

    enum Monument implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            if (!(accessor.getBlockEntity() instanceof MonumentBlockEntity monument)) return;
            if (monument.getGodId() == null || monument.getGodId().isEmpty()) {
                tooltip.add(Component.translatable("runic_gods.jade.unconsecrated").withStyle(ChatFormatting.GRAY));
                return;
            }
            tooltip.add(Component.translatable("runic_gods.jade.deity", godName(monument.getGodId())).withStyle(ChatFormatting.GOLD));
            if (!monument.getOwnerName().isEmpty()) {
                tooltip.add(Component.translatable("runic_gods.jade.keeper", monument.getOwnerName()));
            }
            tooltip.add(Component.translatable("runic_gods.jade.access",
                    Component.translatable("runic_gods.monument.access." + monument.getAccessMode().key())));
            var player = Minecraft.getInstance().player;
            if (player != null) {
                MonumentActionResolver.Standing standing = MonumentGestures.standing(player, monument);
                tooltip.add(Component.translatable("runic_gods.jade.standing." + standing.name().toLowerCase(Locale.ROOT))
                        .withStyle(standing == MonumentActionResolver.Standing.WORSHIPPER ? ChatFormatting.GREEN : ChatFormatting.GRAY));
            }
            if (monument.hasHalo()) {
                tooltip.add(Component.translatable("runic_gods.jade.halo").withStyle(ChatFormatting.YELLOW));
            }
        }

        @Override
        public ResourceLocation getUid() {
            return MONUMENT;
        }
    }

    enum Idol implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            if (!(accessor.getBlockEntity() instanceof RuinedIdolBlockEntity idol) || idol.getOriginalGodId() == null) return;
            tooltip.add(Component.translatable("runic_gods.jade.idol", godName(idol.getOriginalGodId())).withStyle(ChatFormatting.GRAY));
            if (!idol.getOriginalOwnerName().isEmpty()) {
                tooltip.add(Component.translatable("runic_gods.jade.idol_keeper", idol.getOriginalOwnerName()));
            }
            var player = Minecraft.getInstance().player;
            if (player != null && player.getUUID().equals(idol.getOriginalOwner())) {
                tooltip.add(Component.translatable("runic_gods.ruined_idol.return_hint").withStyle(ChatFormatting.GRAY));
            }
        }

        @Override
        public ResourceLocation getUid() {
            return IDOL;
        }
    }
}
