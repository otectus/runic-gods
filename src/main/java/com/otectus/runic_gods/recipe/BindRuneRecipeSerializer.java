package com.otectus.runic_gods.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;

import java.util.List;

public class BindRuneRecipeSerializer implements RecipeSerializer<BindRuneRecipe> {

    public static final MapCodec<BindRuneRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.STRING.optionalFieldOf("group", "").forGetter(BindRuneRecipe::getGroup),
            Codec.STRING.fieldOf("god").forGetter(BindRuneRecipe::godId),
            Ingredient.CODEC_NONEMPTY.listOf().fieldOf("ingredients")
                    .xmap(BindRuneRecipeSerializer::toNonNullList, List::copyOf)
                    .forGetter(BindRuneRecipe::declaredIngredients),
            ItemStack.STRICT_CODEC.fieldOf("result").forGetter(BindRuneRecipe::rawResult)
    ).apply(instance, BindRuneRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, BindRuneRecipe> STREAM_CODEC =
            StreamCodec.of(BindRuneRecipeSerializer::toNetwork, BindRuneRecipeSerializer::fromNetwork);

    private static NonNullList<Ingredient> toNonNullList(List<Ingredient> list) {
        NonNullList<Ingredient> out = NonNullList.create();
        out.addAll(list);
        return out;
    }

    private static BindRuneRecipe fromNetwork(RegistryFriendlyByteBuf buf) {
        String group = buf.readUtf();
        String godId = buf.readUtf();
        int size = buf.readVarInt();
        NonNullList<Ingredient> ingredients = NonNullList.withSize(size, Ingredient.EMPTY);
        for (int i = 0; i < size; i++) {
            ingredients.set(i, Ingredient.CONTENTS_STREAM_CODEC.decode(buf));
        }
        ItemStack result = ItemStack.STREAM_CODEC.decode(buf);
        return new BindRuneRecipe(group, godId, ingredients, result);
    }

    private static void toNetwork(RegistryFriendlyByteBuf buf, BindRuneRecipe recipe) {
        buf.writeUtf(recipe.getGroup());
        buf.writeUtf(recipe.godId());
        NonNullList<Ingredient> ingredients = recipe.declaredIngredients();
        buf.writeVarInt(ingredients.size());
        for (Ingredient ingredient : ingredients) {
            Ingredient.CONTENTS_STREAM_CODEC.encode(buf, ingredient);
        }
        ItemStack.STREAM_CODEC.encode(buf, recipe.rawResult());
    }

    @Override
    public MapCodec<BindRuneRecipe> codec() {
        return CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, BindRuneRecipe> streamCodec() {
        return STREAM_CODEC;
    }
}
