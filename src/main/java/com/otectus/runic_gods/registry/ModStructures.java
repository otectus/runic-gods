package com.otectus.runic_gods.registry;

import com.mojang.serialization.Codec;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.structure.GodTempleStructure;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModStructures {
    public static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, RunicGodsMod.MODID);

    public static final RegistryObject<StructureType<GodTempleStructure>> GOD_TEMPLE =
            STRUCTURE_TYPES.register("god_temple", () -> () -> GodTempleStructure.CODEC);

    private ModStructures() {}
}
