package com.otectus.runic_gods.registry;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.recipe.BindRuneRecipe;
import com.otectus.runic_gods.recipe.BindRuneRecipeSerializer;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModRecipeSerializers {
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, RunicGodsMod.MODID);

    /** Binds an unbound rune to one god; NBT-sensitive, so it cannot be shapeless. */
    public static final RegistryObject<RecipeSerializer<BindRuneRecipe>> BIND_RUNE =
            RECIPE_SERIALIZERS.register("bind_rune", BindRuneRecipeSerializer::new);

    private ModRecipeSerializers() {
    }
}
