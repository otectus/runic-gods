package com.otectus.runic_gods.registry;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, RunicGodsMod.MODID);

    private ModMenus() {
    }
}
