package com.otectus.runic_gods.registry;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.recipe.BindRuneRecipe;
import com.otectus.runic_gods.recipe.BindRuneRecipeSerializer;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModRecipeSerializers {
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, RunicGodsMod.MODID);

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<BindRuneRecipe>> BIND_RUNE =
            RECIPE_SERIALIZERS.register("bind_rune", BindRuneRecipeSerializer::new);

    private ModRecipeSerializers() {
    }
}
