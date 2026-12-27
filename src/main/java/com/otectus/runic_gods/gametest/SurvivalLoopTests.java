package com.otectus.runic_gods.gametest;

import net.minecraft.core.registries.BuiltInRegistries;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.EvidenceLedger;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.content.RuneItem;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.monument.MonumentCooldowns;
import com.otectus.runic_gods.monument.PendingConfirmation;
import com.otectus.runic_gods.offering.OfferingValidator;
import com.otectus.runic_gods.offering.OfferingValidatorRegistry;
import com.otectus.runic_gods.offering.ValidationResult;
import com.otectus.runic_gods.recipe.BindRuneRecipe;
import com.otectus.runic_gods.registry.ModBlocks;
import com.otectus.runic_gods.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The survival loop 0.2.0 advertised and never connected: an unbound rune from
 * vanilla materials, a binding that needs no boss and no optional mod, offerings
 * a live datapack actually accepts, and gestures that cost nothing until they
 * are confirmed twice.
 *
 * Everything here runs without a server player on purpose: the mock server
 * player this version of the harness hands out has a connection with no channel,
 * so any path that syncs or messages a player crashes inside the helper rather
 * than in the code under test. The rules are therefore driven at the layer below
 * the packet - the validator, the recipe and the confirmation ledger.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class SurvivalLoopTests {

    private static final BlockPos MONUMENT_POS = new BlockPos(3, 2, 3);

    private static final List<String> GODS = List.of(
            "aurex", "chronyx", "khelr", "meridian", "mortyss", "nyxara", "umbriel", "viren");

    /** One offering per god that its own validator is meant to accept. */
    private static final Map<String, Item> VALID_OFFERINGS = new LinkedHashMap<>(Map.of(
            "aurex", Items.IRON_PICKAXE,
            "chronyx", Items.CLOCK,
            "khelr", Items.BONE,
            "meridian", Items.EMERALD,
            "mortyss", Items.BONE,
            "nyxara", Items.LAPIS_LAZULI,
            "umbriel", Items.ENDER_PEARL,
            "viren", Items.WHEAT));

    // --- Acquisition -------------------------------------------------------

    /**
     * The unbound rune and all eight bind recipes have to be loaded for a
     * standalone survival player to reach a binding at all.
     */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "survival_recipes")
    public static void everyBindRecipeIsLoaded(GameTestHelper helper) {
        var recipes = helper.getLevel().getServer().getRecipeManager();

        helper.assertTrue(recipes.byKey(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "rune")).isPresent(),
                "the unbound rune has no recipe, so it is unobtainable in survival");

        for (String god : GODS) {
            helper.assertTrue(bindRecipe(helper, god) != null, "no bind recipe loaded for " + god);
        }
        helper.succeed();
    }

    /**
     * Each bind recipe accepts an unbound rune alongside that god's own locator
     * and yields a rune bound to it - and refuses the same grid once the rune is
     * already bound, which is what keeps apostasy the only way to switch god.
     */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "survival_binding")
    public static void bindingAcceptsOnlyAnUnboundRune(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();

        for (String god : GODS) {
            BindRuneRecipe recipe = bindRecipe(helper, god);
            helper.assertTrue(recipe != null, "no bind recipe loaded for " + god);

            var grid = gridFor(recipe, new ItemStack(ModItems.RUNE.get()));
            helper.assertTrue(recipe.matches(grid, level),
                    "the survival grid for " + god + " was not accepted");

            ItemStack bound = recipe.assemble(grid, level.registryAccess());
            helper.assertTrue(!bound.isEmpty(), "binding " + god + " produced nothing");
            helper.assertTrue(RuneItem.getGodId(bound).map(id -> id.getPath().equals(god)).orElse(false),
                    "the rune from " + god + " is not bound to it");

            // The locator is the god's ritual relic: binding hands it back, and only it.
            var remaining = recipe.getRemainingItems(grid);
            for (int slot = 0; slot < grid.size(); slot++) {
                ItemStack in = grid.getItem(slot);
                boolean locator = in.getItem() instanceof com.otectus.runic_gods.item.GodLocatorItem;
                helper.assertTrue(locator ? ItemStack.isSameItemSameComponents(remaining.get(slot), in)
                                && remaining.get(slot).getCount() == 1 : remaining.get(slot).isEmpty(),
                        "binding " + god + " left the wrong remainder in slot " + slot + ": " + remaining.get(slot));
            }

            var rebind = gridFor(recipe,
                    RuneItem.createForGod(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, god)));
            helper.assertFalse(recipe.matches(rebind, level),
                    "an already bound rune matched the " + god + " binding recipe");
        }
        helper.succeed();
    }

    // --- Offerings ---------------------------------------------------------

    /**
     * Every god accepts something and refuses something, against the tags a live
     * server actually loaded. Ten validators named item tags that were never
     * authored, which made those gods refuse every stack in the game.
     */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "offering_validation")
    public static void everyGodAcceptsSomethingAndRefusesSomething(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);

        for (String god : GODS) {
            GodDefinition definition = RunicGodsDataManager.getGods()
                    .get(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, god));
            helper.assertTrue(definition != null, "no definition loaded for " + god);

            OfferingValidator validator = OfferingValidatorRegistry
                    .getValidator(definition.worship().offering().validator());

            ItemStack good = new ItemStack(VALID_OFFERINGS.get(god), 3);
            // Aurex asks for something the player made, Khelr for a kill's trophy,
            // Mortyss for a relic of the undead: credit lives on the player, not the item.
            PlayerDivinityData evidence = PlayerDivinityCapability.get(player).orElseThrow();
            String itemId = BuiltInRegistries.ITEM.getKey(good.getItem()).toString();
            ValidationResult unproven = validator.validate(good, player, definition);
            if (!validator.evidenceKinds().isEmpty()) {
                helper.assertFalse(unproven.valid(), god + " accepted an offering nobody earned");
            }
            for (EvidenceLedger.Kind kind : validator.evidenceKinds()) {
                evidence.getEvidence().add(kind, itemId, 3);
            }
            ValidationResult accepted = validator.validate(good, player, definition);
            helper.assertTrue(accepted.valid(),
                    god + " refused its own offering: " + accepted.message().getString());

            ItemStack junk = new ItemStack(Items.DIRT, 7);
            ValidationResult refused = validator.validate(junk, player, definition);
            helper.assertFalse(refused.valid(), god + " accepted a stack of dirt");

            // Validation is a read: neither stack may lose an item to it.
            helper.assertTrue(good.getCount() == 3, "validating an offering to " + god + " spent it");
            helper.assertTrue(junk.getCount() == 7, "a refusal by " + god + " still spent the stack");
        }
        helper.succeed();
    }

    // --- Gestures ----------------------------------------------------------

    /**
     * Every gesture that spends something previews first and commits on a repeat,
     * so a double click cannot spend twice: the second gesture consumes the
     * preview and a third finds nothing left to confirm.
     */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "gesture_confirm")
    public static void aGestureCommitsOnlyOnTheSecondUse(GameTestHelper helper) {
        UUID player = UUID.randomUUID();
        MonumentBlockEntity monument = placeMonument(helper, "runic_gods:aurex", 1000L);
        var token = PendingConfirmation.MonumentToken.of(helper.getLevel(), monument);

        helper.assertFalse(PendingConfirmation.confirm(player, token,
                        PendingConfirmation.Action.APOSTASY, "fragment"),
                "the first gesture committed instead of previewing");
        helper.assertTrue(PendingConfirmation.hasPending(player, token,
                        PendingConfirmation.Action.APOSTASY),
                "the first gesture left no preview behind");
        helper.assertTrue(PendingConfirmation.confirm(player, token,
                        PendingConfirmation.Action.APOSTASY, "fragment"),
                "the second gesture did not confirm the preview");
        helper.assertFalse(PendingConfirmation.confirm(player, token,
                        PendingConfirmation.Action.APOSTASY, "fragment"),
                "a third gesture confirmed a preview that was already spent");

        // A different item is a different promise, so it starts over.
        PendingConfirmation.confirm(player, token, PendingConfirmation.Action.OFFERING, "wheatx8");
        helper.assertFalse(PendingConfirmation.confirm(player, token,
                        PendingConfirmation.Action.OFFERING, "wheatx1"),
                "changing the offered count committed the previous preview");

        PendingConfirmation.clearForPlayer(player);
        helper.succeed();
    }

    /**
     * Breaking and replacing a monument gives a new monument: a preview taken
     * against the old one cannot be confirmed against its replacement.
     */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "gesture_replace")
    public static void previewsDoNotSurviveABreakAndReplace(GameTestHelper helper) {
        UUID player = UUID.randomUUID();

        MonumentBlockEntity first = placeMonument(helper, "runic_gods:aurex", 1000L);
        var oldToken = PendingConfirmation.MonumentToken.of(helper.getLevel(), first);
        PendingConfirmation.confirm(player, oldToken, PendingConfirmation.Action.ABILITY, "ability");

        helper.getLevel().destroyBlock(helper.absolutePos(MONUMENT_POS), false);
        MonumentBlockEntity second = placeMonument(helper, "runic_gods:aurex", 2000L);
        var newToken = PendingConfirmation.MonumentToken.of(helper.getLevel(), second);

        helper.assertFalse(PendingConfirmation.confirm(player, newToken,
                        PendingConfirmation.Action.ABILITY, "ability"),
                "a preview made against the old monument confirmed against the new one");
        helper.assertFalse(PendingConfirmation.hasPending(player, oldToken,
                        PendingConfirmation.Action.ABILITY),
                "the destroyed monument kept its previews");

        PendingConfirmation.clearForPlayer(player);
        helper.succeed();
    }

    /**
     * The ability cooldown belongs to the player, so breaking the monument and
     * placing a fresh one must not hand the ability back.
     */
    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
              timeoutTicks = 200, batch = "monument_cooldown")
    public static void abilityCooldownSurvivesABreakAndReplace(GameTestHelper helper) {
        PlayerDivinityData data = new PlayerDivinityData();
        long nowTick = helper.getLevel().getGameTime();

        placeMonument(helper, "runic_gods:aurex", 1000L);
        MonumentCooldowns.start(data, "runic_gods:aurex", "temper_item", 3600L, nowTick);
        helper.assertTrue(MonumentCooldowns.isOnCooldown(data, "runic_gods:aurex", "temper_item", nowTick),
                "the cooldown never started");

        helper.getLevel().destroyBlock(helper.absolutePos(MONUMENT_POS), false);
        placeMonument(helper, "runic_gods:aurex", 2000L);

        helper.assertTrue(MonumentCooldowns.isOnCooldown(data, "runic_gods:aurex", "temper_item", nowTick),
                "a replacement monument reset the ability cooldown");

        PlayerDivinityData reloaded = new PlayerDivinityData();
        reloaded.load(data.save());
        helper.assertTrue(MonumentCooldowns.isOnCooldown(reloaded, "runic_gods:aurex", "temper_item", nowTick),
                "the ability cooldown was lost writing the capability out and reading it back");
        helper.succeed();
    }

    // --- Helpers -----------------------------------------------------------

    /** An unowned monument dedicated to one god, inside this arena. */
    private static MonumentBlockEntity placeMonument(GameTestHelper helper, String godId, long createdAt) {
        helper.setBlock(MONUMENT_POS, ModBlocks.MONUMENT.get());
        MonumentBlockEntity monument =
                (MonumentBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(MONUMENT_POS));
        monument.setGodId(godId);
        monument.setCreatedAtEpochMs(createdAt);
        return monument;
    }

    /** The loaded bind recipe for a god, or null if the datapack has none. */
    private static BindRuneRecipe bindRecipe(GameTestHelper helper, String god) {
        return helper.getLevel().getServer().getRecipeManager()
                .byKey(ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "bind_rune_" + god))
                .map(net.minecraft.world.item.crafting.RecipeHolder::value)
                .filter(BindRuneRecipe.class::isInstance)
                .map(BindRuneRecipe.class::cast)
                .orElse(null);
    }

    private static net.minecraft.world.item.crafting.CraftingInput gridFor(BindRuneRecipe recipe, ItemStack rune) {
        List<ItemStack> items = new ArrayList<>(java.util.Collections.nCopies(9, ItemStack.EMPTY));
        items.set(0, rune);
        int slot = 1;
        for (Ingredient ingredient : recipe.declaredIngredients()) {
            items.set(slot++, ingredient.getItems()[0].copy());
        }
        return net.minecraft.world.item.crafting.CraftingInput.of(3, 3, items);
    }

    /**
     * The smallest crafting grid that satisfies the interface. A real one needs a
     * menu, and a menu needs a player screen handler no server-side test has.
     */
    private static final class Grid implements CraftingContainer {
        private final NonNullList<ItemStack> items = NonNullList.withSize(9, ItemStack.EMPTY);

        @Override
        public int getWidth() {
            return 3;
        }

        @Override
        public int getHeight() {
            return 3;
        }

        @Override
        public List<ItemStack> getItems() {
            return new ArrayList<>(items);
        }

        @Override
        public int getContainerSize() {
            return items.size();
        }

        @Override
        public boolean isEmpty() {
            return items.stream().allMatch(ItemStack::isEmpty);
        }

        @Override
        public ItemStack getItem(int slot) {
            return items.get(slot);
        }

        @Override
        public ItemStack removeItem(int slot, int count) {
            return net.minecraft.world.ContainerHelper.removeItem(items, slot, count);
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            return net.minecraft.world.ContainerHelper.takeItem(items, slot);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            items.set(slot, stack);
        }

        @Override
        public void setChanged() {
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
            items.clear();
        }

        @Override
        public void fillStackedContents(StackedContents contents) {
            for (ItemStack stack : items) {
                contents.accountSimpleStack(stack);
            }
        }
    }
}
