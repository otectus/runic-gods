package com.otectus.runic_gods.registry;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, RunicGodsMod.MODID);

    private ModMenus() {
    }
}
