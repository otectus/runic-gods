package com.otectus.runic_gods.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.NonNullList;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraftforge.common.crafting.CraftingHelper;

/**
 * Reads a {@code runic_gods:bind_rune} recipe. The god id is carried as a plain
 * string field so a custom god ships its own recipe with no new schema key.
 */
public class BindRuneRecipeSerializer implements RecipeSerializer<BindRuneRecipe> {

    @Override
    public BindRuneRecipe fromJson(ResourceLocation id, JsonObject json) {
        String group = GsonHelper.getAsString(json, "group", "");
        String godId = GsonHelper.getAsString(json, "god");

        NonNullList<Ingredient> ingredients = NonNullList.create();
        JsonArray declared = GsonHelper.getAsJsonArray(json, "ingredients");
        for (JsonElement element : declared) {
            Ingredient ingredient = Ingredient.fromJson(element, false);
            if (!ingredient.isEmpty()) {
                ingredients.add(ingredient);
            }
        }

        ItemStack result = CraftingHelper.getItemStack(GsonHelper.getAsJsonObject(json, "result"), true, true);
        return new BindRuneRecipe(id, group, godId, ingredients, result);
    }

    @Override
    public BindRuneRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
        String group = buf.readUtf();
        String godId = buf.readUtf();

        int size = buf.readVarInt();
        NonNullList<Ingredient> ingredients = NonNullList.withSize(size, Ingredient.EMPTY);
        for (int i = 0; i < size; i++) {
            ingredients.set(i, Ingredient.fromNetwork(buf));
        }

        ItemStack result = buf.readItem();
        return new BindRuneRecipe(id, group, godId, ingredients, result);
    }

    @Override
    public void toNetwork(FriendlyByteBuf buf, BindRuneRecipe recipe) {
        buf.writeUtf(recipe.getGroup());
        buf.writeUtf(recipe.godId());

        NonNullList<Ingredient> ingredients = recipe.declaredIngredients();
        buf.writeVarInt(ingredients.size());
        for (Ingredient ingredient : ingredients) {
            ingredient.toNetwork(buf);
        }

        buf.writeItem(recipe.getResultItem(null));
    }
}
