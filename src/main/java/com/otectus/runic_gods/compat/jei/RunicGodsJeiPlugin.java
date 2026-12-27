package com.otectus.runic_gods.compat.jei;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.compat.IntegrationRegistry;
import com.otectus.runic_gods.recipe.BindRuneRecipe;
import com.otectus.runic_gods.registry.ModItems;
import com.otectus.runic_gods.util.ItemDataUtil;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@JeiPlugin
public final class RunicGodsJeiPlugin implements IModPlugin {

    private static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "jei");

    private static final ISubtypeInterpreter<ItemStack> BY_GOD = new ISubtypeInterpreter<>() {
        @Override
        public @Nullable Object getSubtypeData(ItemStack ingredient, UidContext context) {
            return ItemDataUtil.getGodIdRaw(ingredient);
        }

        @Override
        public String getLegacyStringSubtypeInfo(ItemStack ingredient, UidContext context) {
            String raw = ItemDataUtil.getGodIdRaw(ingredient);
            return raw != null ? raw : "";
        }
    };

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        if (!IntegrationRegistry.mayHook(IntegrationRegistry.Integration.JEI)) return;
        registration.registerSubtypeInterpreter(ModItems.RUNE.get(), BY_GOD);
        registration.registerSubtypeInterpreter(ModItems.DEITY_SIGIL.get(), BY_GOD);
        registration.registerSubtypeInterpreter(ModItems.CHALLENGE_TOKEN.get(), BY_GOD);
    }

    @Override
    public void registerVanillaCategoryExtensions(IVanillaCategoryExtensionRegistration registration) {
        if (!IntegrationRegistry.mayHook(IntegrationRegistry.Integration.JEI)) return;
        registration.getCraftingCategory().addExtension(BindRuneRecipe.class, new BindRuneExtension());
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        if (!IntegrationRegistry.mayHook(IntegrationRegistry.Integration.JEI)) return;
        registration.addIngredientInfo(ModItems.DIVINE_CODEX.get(), Component.translatable("runic_gods.jei.codex"));
        registration.addIngredientInfo(ModItems.RUNE.get(), Component.translatable("runic_gods.jei.rune"));
        registration.addIngredientInfo(ModItems.MONUMENT.get(), Component.translatable("runic_gods.jei.monument"));
        registration.addIngredientInfo(ModItems.RUNIC_FRAGMENT.get(), Component.translatable("runic_gods.jei.fragment"));
        registration.addIngredientInfo(ModItems.CHALLENGE_TOKEN.get(), Component.translatable("runic_gods.jei.token"));
        registration.addIngredientInfo(ModItems.DEITY_SIGIL.get(), Component.translatable("runic_gods.jei.sigil"));
        registration.addIngredientInfo(ModItems.RUINED_IDOL.get(), Component.translatable("runic_gods.jei.idol"));
        List<ItemStack> locators = new ArrayList<>();
        for (DeferredItem<Item> locator : ModItems.getAllLocators()) {
            locators.add(new ItemStack(locator.get()));
        }
        registration.addItemStackInfo(locators, Component.translatable("runic_gods.jei.locator"));
        IntegrationRegistry.markHooked(IntegrationRegistry.Integration.JEI, "rune binding, subtypes and item notes");
    }

    private static final class BindRuneExtension implements ICraftingCategoryExtension<BindRuneRecipe> {
        @Override
        public void setRecipe(RecipeHolder<BindRuneRecipe> holder, IRecipeLayoutBuilder builder,
                              ICraftingGridHelper grid, IFocusGroup focuses) {
            BindRuneRecipe recipe = holder.value();
            List<List<ItemStack>> inputs = new ArrayList<>();
            inputs.add(List.of(new ItemStack(ModItems.RUNE.get())));
            for (Ingredient ingredient : recipe.declaredIngredients()) {
                inputs.add(List.of(ingredient.getItems()));
            }
            ItemStack result = recipe.getResultItem(RegistryAccess.EMPTY);
            grid.createAndSetInputs(builder, VanillaTypes.ITEM_STACK, inputs, 0, 0);
            grid.createAndSetOutputs(builder, VanillaTypes.ITEM_STACK, List.of(result));
        }

        @Override
        public Optional<ResourceLocation> getRegistryName(RecipeHolder<BindRuneRecipe> holder) {
            return Optional.of(holder.id());
        }
    }
}
