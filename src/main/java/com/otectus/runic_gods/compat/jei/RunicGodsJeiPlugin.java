package com.otectus.runic_gods.compat.jei;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.compat.IntegrationRegistry;
import com.otectus.runic_gods.content.RuneItem;
import com.otectus.runic_gods.item.ChallengeTokenItem;
import com.otectus.runic_gods.item.DeitySigilItem;
import com.otectus.runic_gods.recipe.BindRuneRecipe;
import com.otectus.runic_gods.registry.ModItems;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;

/**
 * JEI: each god's rune, sigil and challenge token is its own entry; the rune
 * binding recipe shows the unbound rune it needs, which vanilla matching
 * cannot express; and the items whose use is a gesture rather than a recipe
 * carry a short note. Discovered by JEI's own scan, so it never loads without JEI.
 */
@JeiPlugin
public final class RunicGodsJeiPlugin implements IModPlugin {

    private static final ResourceLocation UID = new ResourceLocation(RunicGodsMod.MODID, "jei");

    /** The god an item is bound to, as JEI's subtype key. */
    private static final IIngredientSubtypeInterpreter<ItemStack> BY_GOD = (stack, context) ->
            stack.hasTag() && stack.getTag().contains(RuneItem.TAG_GOD_ID)
                    ? stack.getTag().getString(RuneItem.TAG_GOD_ID) : IIngredientSubtypeInterpreter.NONE;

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
        registration.getCraftingCategory().addCategoryExtension(BindRuneRecipe.class, BindRune::new);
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
        for (RegistryObject<net.minecraft.world.item.Item> locator : ModItems.getAllLocators()) {
            locators.add(new ItemStack(locator.get()));
        }
        registration.addItemStackInfo(locators, Component.translatable("runic_gods.jei.locator"));
        IntegrationRegistry.markHooked(IntegrationRegistry.Integration.JEI, "rune binding, subtypes and item notes");
    }

    /** The binding recipe in the crafting grid: the unbound rune first, then the god's extras. */
    private record BindRune(BindRuneRecipe recipe) implements ICraftingCategoryExtension {
        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
            List<List<ItemStack>> inputs = new ArrayList<>();
            inputs.add(List.of(new ItemStack(ModItems.RUNE.get())));
            for (Ingredient ingredient : recipe.getIngredients()) {
                inputs.add(List.of(ingredient.getItems()));
            }
            ItemStack result = recipe.getResultItem(RegistryAccess.EMPTY);
            grid.createAndSetInputs(builder, VanillaTypes.ITEM_STACK, inputs, 0, 0);
            grid.createAndSetOutputs(builder, VanillaTypes.ITEM_STACK, List.of(result));
        }

        @Override
        public ResourceLocation getRegistryName() {
            return recipe.getId();
        }
    }
}
