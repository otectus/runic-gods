package com.otectus.runic_gods.recipe;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.content.RuneItem;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.item.GodLocatorItem;
import com.otectus.runic_gods.registry.ModItems;
import com.otectus.runic_gods.registry.ModRecipeSerializers;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Binds an unbound rune to one god.
 */
public class BindRuneRecipe implements CraftingRecipe {

    private final String group;
    private final String godId;
    private final NonNullList<Ingredient> ingredients;
    private final ItemStack result;

    public BindRuneRecipe(String group, String godId,
                          NonNullList<Ingredient> ingredients, ItemStack result) {
        this.group = group;
        this.godId = godId;
        this.ingredients = ingredients;
        this.result = result;
    }

    public String godId() {
        return godId;
    }

    /** Only a rune that carries no bound god component/tag at all. */
    public static boolean isUnboundRune(ItemStack stack) {
        return stack.getItem() instanceof RuneItem && !RuneItem.hasGodIdTag(stack);
    }

    /** Pure-Java seam kept for unit tests. */
    public static boolean isUnboundRune(boolean isRuneItem, @Nullable CompoundTag tag) {
        return isRuneItem && !(tag != null && tag.contains(RuneItem.TAG_GOD_ID));
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        List<Ingredient> remaining = new ArrayList<>(ingredients);
        int runes = 0;

        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (isUnboundRune(stack)) {
                runes++;
                continue;
            }
            int match = -1;
            for (int i = 0; i < remaining.size(); i++) {
                if (remaining.get(i).test(stack)) {
                    match = i;
                    break;
                }
            }
            if (match < 0) {
                return false;
            }
            remaining.remove(match);
        }

        return runes == 1 && remaining.isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        if (!godExists()) {
            RunicGodsMod.LOGGER.warn("BindRuneRecipe names unknown god '{}' - refusing to bind a rune", godId);
            return ItemStack.EMPTY;
        }
        return result.copy();
    }

    private boolean godExists() {
        return RunicIds.tryResolve(godId, RunicGodsMod.MODID)
                .map(resolved -> RunicGodsDataManager.getGods().containsKey(resolved))
                .orElse(false);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int slot = 0; slot < remaining.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (stack.getItem() instanceof GodLocatorItem) {
                remaining.set(slot, stack.copyWithCount(1));
            } else if (stack.hasCraftingRemainingItem()) {
                remaining.set(slot, stack.getCraftingRemainingItem());
            }
        }
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= ingredients.size() + 1;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result;
    }

    public ItemStack rawResult() {
        return result;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> all = NonNullList.create();
        all.add(Ingredient.of(ModItems.RUNE.get()));
        all.addAll(ingredients);
        return all;
    }

    public NonNullList<Ingredient> declaredIngredients() {
        return ingredients;
    }

    @Override
    public String getGroup() {
        return group;
    }

    @Override
    public CraftingBookCategory category() {
        return CraftingBookCategory.MISC;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipeSerializers.BIND_RUNE.get();
    }
}
