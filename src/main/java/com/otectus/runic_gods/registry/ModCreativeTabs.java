package com.otectus.runic_gods.registry;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.item.DeitySigilItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModCreativeTabs {

    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, RunicGodsMod.MODID);

    public static final RegistryObject<CreativeModeTab> RUNIC_GODS_TAB = CREATIVE_TABS.register("runic_gods_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.runic_gods"))
                    .icon(() -> new ItemStack(ModItems.RUNE.get()))
                    .displayItems((params, output) -> {
                        RunicGodsMod.LOGGER.debug("[RunicGods] Creative tab displayItems called");
                        output.accept(ModItems.DIVINE_CODEX.get());
                        output.accept(ModItems.RUNE.get());
                        output.accept(ModItems.RUNIC_FRAGMENT.get());
                        // One sigil and one challenge token per known god. The display snapshot is
                        // what a dedicated-server client has; the server registries are empty there.
                        java.util.List<ResourceLocation> gods = new java.util.ArrayList<>(
                                com.otectus.runic_gods.data.DisplaySnapshot.current().gods().keySet());
                        gods.sort(java.util.Comparator.comparing(ResourceLocation::toString));
                        for (ResourceLocation godId : gods) {
                            output.accept(DeitySigilItem.createForGod(godId));
                        }
                        for (ResourceLocation godId : gods) {
                            output.accept(com.otectus.runic_gods.item.ChallengeTokenItem.createForGod(godId));
                        }
                        // God-specific temple locators
                        for (RegistryObject<Item> locator : ModItems.getAllLocators()) {
                            output.accept(locator.get());
                        }
                        output.accept(ModItems.MONUMENT.get());
                        output.accept(ModItems.RUINED_IDOL.get());
                        output.accept(ModItems.SACRED_ALTAR.get());
                        output.accept(ModItems.SACRED_BRAZIER.get());
                        output.accept(ModItems.INSCRIBED_STELE.get());
                        output.accept(ModItems.SANCTUARY_PILLAR.get());
                        output.accept(ModItems.CEREMONIAL_INCENSE.get());
                        output.accept(ModItems.PILGRIM_LANTERN.get());
                        output.accept(ModItems.ORDER_INSIGNIA.get());
                        output.accept(ModItems.SANCTUARY_SCROLL.get());
                        // Divine weapons
                        for (RegistryObject<Item> weapon : ModItems.getAllDivineWeapons()) {
                            output.accept(weapon.get());
                        }
                    })
                    .build());

    /**
     * Called from the mod bus to add items via the Forge event as a secondary mechanism.
     */
    public static void onBuildContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTab() == RUNIC_GODS_TAB.get()) {
            RunicGodsMod.LOGGER.debug("[RunicGods] BuildCreativeModeTabContentsEvent fired for Runic Gods tab");
        }
    }

    private ModCreativeTabs() {
    }
}
