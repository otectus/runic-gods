package com.otectus.runic_gods.recipe;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.content.RuneItem;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.item.GodLocatorItem;
import com.otectus.runic_gods.registry.ModItems;
import com.otectus.runic_gods.registry.ModRecipeSerializers;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Binds an unbound rune to one god.
 *
 * A shapeless recipe cannot express this: vanilla ingredient matching ignores
 * NBT, so an already-bound rune would match its own recipe and a player could
 * re-bind at will, walking around apostasy entirely. The rune slot is therefore
 * matched by hand and admits only a rune carrying no {@code GodId} tag.
 */
public class BindRuneRecipe implements CraftingRecipe {

    private final ResourceLocation id;
    private final String group;
    private final String godId;
    /** The declared extras - locator, gold, domain item. The rune is matched separately. */
    private final NonNullList<Ingredient> ingredients;
    private final ItemStack result;

    public BindRuneRecipe(ResourceLocation id, String group, String godId,
                          NonNullList<Ingredient> ingredients, ItemStack result) {
        this.id = id;
        this.group = group;
        this.godId = godId;
        this.ingredients = ingredients;
        this.result = result;
    }

    public String godId() {
        return godId;
    }

    /** Only a rune that carries no {@code GodId} tag at all, corrupt values included. */
    public static boolean isUnboundRune(ItemStack stack) {
        return isUnboundRune(stack.getItem() instanceof RuneItem, stack.getTag());
    }

    /**
     * The rune-slot rule itself. Split from the stack so it can be tested without
     * a live item registry, which is where the whole re-binding hole lived.
     */
    public static boolean isUnboundRune(boolean isRuneItem, @Nullable CompoundTag tag) {
        return isRuneItem && !(tag != null && tag.contains(RuneItem.TAG_GOD_ID));
    }

    @Override
    public boolean matches(CraftingContainer container, Level level) {
        List<Ingredient> remaining = new ArrayList<>(ingredients);
        int runes = 0;

        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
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

    /**
     * The god id is checked against the live snapshot here, not at load time: a
     * definition removed or renamed by a datapack reload must not still mint a
     * rune bound to a god that no longer exists.
     */
    @Override
    public ItemStack assemble(CraftingContainer container, RegistryAccess registries) {
        if (!godExists()) {
            RunicGodsMod.LOGGER.warn("Recipe {} names unknown god '{}' - refusing to bind a rune", id, godId);
            return ItemStack.EMPTY;
        }
        return result.copy();
    }

    private boolean godExists() {
        return RunicIds.tryResolve(godId, RunicGodsMod.MODID)
                .map(resolved -> RunicGodsDataManager.getGods().containsKey(resolved))
                .orElse(false);
    }

    /**
     * The locator stays in its slot: binding spends the rune, the gold and the
     * domain offering, but the locator is also the god's ritual relic, and a
     * player who has never fought the avatar would otherwise lose the only key
     * to their own rituals. Anything else keeps its ordinary remainder.
     */
    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingContainer container) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(container.getContainerSize(), ItemStack.EMPTY);
        for (int slot = 0; slot < remaining.size(); slot++) {
            ItemStack stack = container.getItem(slot);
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
    public ItemStack getResultItem(RegistryAccess registries) {
        return result;
    }

    /** Display only - the rune slot's real rule is in {@link #matches}. */
    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> all = NonNullList.create();
        all.add(Ingredient.of(ModItems.RUNE.get()));
        all.addAll(ingredients);
        return all;
    }

    /** The declared extras, without the display-only rune slot. */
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
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipeSerializers.BIND_RUNE.get();
    }
}
