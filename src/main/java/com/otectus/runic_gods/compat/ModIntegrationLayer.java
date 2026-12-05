package com.otectus.runic_gods.compat;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.boss.ability.ActionContext;
import com.otectus.runic_gods.boss.ability.BossAbilityProfile;
import com.otectus.runic_gods.boss.ability.BossAbilityRegistry;
import com.otectus.runic_gods.boss.ability.BossAction;
import com.otectus.runic_gods.boss.ability.SpellBounds;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

public class ModIntegrationLayer {

    /**
     * Get the weapon ItemStack for a boss, using SimplySwords if available.
     */
    public static ItemStack getWeaponForGod(GodDefinition.BossDefinition bossDef) {
        // Try resolving weapon_id directly (supports runic_gods: and simplyswords: namespaces)
        var item = ForgeRegistries.ITEMS.getValue(bossDef.weaponId());
        if (item != null && item != Items.AIR) {
            RunicGodsMod.LOGGER.debug("Resolved weapon: {}", bossDef.weaponId());
            return new ItemStack(item);
        }
        RunicGodsMod.LOGGER.debug("Weapon '{}' not found in registry, trying fallback",
                bossDef.weaponId());

        // Fallback to configured fallback weapon
        var fallbackItem = ForgeRegistries.ITEMS.getValue(bossDef.fallbackWeaponId());
        if (fallbackItem != null && fallbackItem != Items.AIR) {
            RunicGodsMod.LOGGER.debug("Using fallback weapon: {}", bossDef.fallbackWeaponId());
            return new ItemStack(fallbackItem);
        }

        RunicGodsMod.LOGGER.warn("All weapon resolution failed, using iron sword as last resort");
        return new ItemStack(Items.IRON_SWORD);
    }

    /**
     * Builds the action a spell entry fires. With Iron's Spellbooks present the
     * action delegates to the spell registry and only drops to the god's ability
     * profile if that cast declines; without it the profile is used directly.
     */
    @Nullable
    public static BossAction buildSpellAction(GodBossEntity boss, GodDefinition.SpellEntry entry) {
        if (entry == null) return null;
        GodDefinition god = boss.getGodDefinition();
        ResourceLocation profileId = god != null
                ? god.boss().abilityProfile()
                : GodDefinition.BossDefinition.DEFAULT_ABILITY_PROFILE;
        BossAbilityProfile profile = BossAbilityRegistry.get(profileId);

        if (!ModCompatHandler.IRONS_SPELLS_LOADED) {
            return profile.resolveFallback(entry, boss);
        }

        ResourceLocation actionId = new ResourceLocation(RunicGodsMod.MODID,
                "irons_spell_cast");
        return new BossAction(actionId, entry.telegraphTicks(), entry.recoveryTicks(),
                entry.tracking(), entry.requiresLosAtRelease(), entry.interruptible(),
                ctx -> castSpell(ctx, entry, profile));
    }

    /**
     * Casts a spell entry: Iron's Spellbooks first, then the god's ability
     * profile, so the boss always does something visible.
     */
    public static void castSpell(ActionContext ctx, GodDefinition.SpellEntry entry,
                                 BossAbilityProfile profile) {
        int minLevel = SpellBounds.level(entry.minLevel());
        int maxLevel = Math.max(minLevel, SpellBounds.level(entry.maxLevel()));
        int level = minLevel + ctx.boss().getRandom().nextInt(maxLevel - minLevel + 1);

        boolean ironsCast = false;
        if (ModCompatHandler.IRONS_SPELLS_LOADED && ctx.target() != null) {
            try {
                ironsCast = IronsSpellsCompat.castSpell(ctx.boss(), ctx.target(), entry.spellId(), level);
            } catch (Exception e) {
                RunicGodsMod.LOGGER.warn("Iron's Spells cast failed for '{}': {}",
                        entry.spellId(), e.getMessage());
            }
        }

        if (!ironsCast) {
            BossAction fallback = profile.resolveFallback(entry, ctx.boss());
            if (fallback != null) {
                fallback.execute().accept(ctx);
            }
        }
    }


}
