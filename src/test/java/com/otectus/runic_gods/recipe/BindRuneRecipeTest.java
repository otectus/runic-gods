package com.otectus.runic_gods.recipe;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.otectus.runic_gods.TestBootstrap;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The binding recipe is the whole survival path to a bound rune, so it has two
 * jobs a shapeless recipe cannot do: refuse a rune that is already bound, and
 * refuse to mint a rune for a god the live datapack no longer defines.
 *
 * The rune-slot rule is tested through {@link BindRuneRecipe#isUnboundRune} and
 * not through a crafting grid: a stack of a modded item needs a registry that no
 * unit test has, and the rule, not the lookup, is where the hole was.
 */
class BindRuneRecipeTest {

    static {
        TestBootstrap.ensure();
    }

    private static final Path RECIPES = Path.of("src/main/resources/data/runic_gods/recipe");
    private static final Path GODS = Path.of("src/main/resources/data/runic_gods/runic_gods/gods");

    private static final List<String> GOD_PATHS = List.of(
            "aurex", "chronyx", "khelr", "meridian", "mortyss", "nyxara", "umbriel", "viren");

    @AfterEach
    void clearGods() {
        RunicGodsDataManager.setGods(Map.of());
    }

    @Test
    void anUnboundRuneIsTheOnlyAcceptedRune() {
        assertTrue(BindRuneRecipe.isUnboundRune(true, null),
                "a rune with no tag at all is unbound");
        assertTrue(BindRuneRecipe.isUnboundRune(true, new CompoundTag()),
                "a rune with an empty tag is still unbound");
    }

    @Test
    void aBoundRuneIsNotAValidInput() {
        CompoundTag bound = new CompoundTag();
        bound.putString("GodId", "runic_gods:aurex");
        assertFalse(BindRuneRecipe.isUnboundRune(true, bound),
                "a bound rune must not match its own binding recipe");

        CompoundTag corrupt = new CompoundTag();
        corrupt.putString("GodId", "not a resource location");
        assertFalse(BindRuneRecipe.isUnboundRune(true, corrupt),
                "a corrupt binding is still a binding");
    }

    @Test
    void anythingThatIsNotARuneIsRejected() {
        assertFalse(BindRuneRecipe.isUnboundRune(false, null));
    }

    @Test
    void anUnknownGodYieldsAnEmptyStack() {
        RunicGodsDataManager.setGods(Map.of());

        // assemble reads the live snapshot and never the container, so the grid
        // is irrelevant to the decision under test.
        assertTrue(recipe("runic_gods:aurex").assemble(null, null).isEmpty(),
                "a recipe naming an undefined god minted a rune anyway");
    }

    @Test
    void aDefinedGodYieldsTheDeclaredResult() {
        ResourceLocation aurex = ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex");
        RunicGodsDataManager.setGods(Map.of(aurex, parse(aurex)));

        ItemStack assembled = recipe("runic_gods:aurex").assemble(null, null);
        assertFalse(assembled.isEmpty(), "a defined god should still yield a rune");
        assertEquals(Items.PAPER, assembled.getItem());
    }

    @Test
    void everyBindRecipeNamesARealGodAndItsOwnLocator() {
        Assumptions.assumeTrue(Files.isDirectory(RECIPES),
                "recipes not found at " + RECIPES.toAbsolutePath());

        for (String god : GOD_PATHS) {
            Path file = RECIPES.resolve("bind_rune_" + god + ".json");
            assertTrue(Files.isRegularFile(file), "missing bind recipe " + file);
            JsonObject json = readJson(file);

            assertEquals("runic_gods:bind_rune", json.get("type").getAsString(),
                    file + " is not a bind_rune recipe");
            assertEquals("runic_gods:" + god, json.get("god").getAsString(),
                    file + " names the wrong god");
            assertTrue(Files.isRegularFile(GODS.resolve(god + ".json")),
                    file + " names god " + god + " with no definition file");

            JsonObject result = json.getAsJsonObject("result");
            assertEquals("runic_gods:rune", result.get("id").getAsString(),
                    file + " does not produce a rune");
            assertEquals("runic_gods:" + god,
                    result.getAsJsonObject("components").get("runic_gods:god_id").getAsString(),
                    file + " does not bind " + god);

            List<String> ingredients = new ArrayList<>();
            for (var element : json.getAsJsonArray("ingredients")) {
                ingredients.add(element.getAsJsonObject().get("item").getAsString());
            }
            assertTrue(ingredients.contains(locatorOf(god)),
                    file + " does not cost the locator of " + god + " (" + locatorOf(god) + ")");
            assertTrue(ingredients.contains("minecraft:gold_ingot"),
                    file + " does not cost gold");
        }
    }

    /** The locator a god already claims through its sigil recipe. */
    private static String locatorOf(String god) {
        JsonObject key = readJson(RECIPES.resolve("deity_sigil_" + god + ".json")).getAsJsonObject("key");
        return key.getAsJsonObject("L").get("item").getAsString();
    }

    private static BindRuneRecipe recipe(String godId) {
        NonNullList<Ingredient> ingredients = NonNullList.create();
        ingredients.add(Ingredient.of(Items.GOLD_INGOT));
        return new BindRuneRecipe("", godId,
                ingredients, new ItemStack(Items.PAPER));
    }

    private static GodDefinition parse(ResourceLocation id) {
        JsonObject json = new JsonObject();
        json.addProperty("id", id.toString());
        json.add("boss", new JsonObject());
        return GodDefinition.fromJson(id, json).orElseThrow();
    }

    private static JsonObject readJson(Path file) {
        try {
            return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
