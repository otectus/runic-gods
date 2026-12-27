package com.otectus.runic_gods.client;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.content.RuneItem;
import com.otectus.runic_gods.item.ChallengeTokenItem;
import com.otectus.runic_gods.item.DeitySigilItem;
import com.otectus.runic_gods.registry.ModItems;
import com.otectus.runic_gods.util.PatronMarks;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CrossbowItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Item model predicates. Vanilla does not register use-state predicates for subclasses
 * of its bow/crossbow items; and a bound rune, sigil or token picks its patron's mark.
 */
@EventBusSubscriber(modid = RunicGodsMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DivineItemProperties {
    private DivineItemProperties() { }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ItemProperties.register(ModItems.LIFEWOOD_BOW.get(), ResourceLocation.parse("pulling"),
                    (stack, level, entity, seed) -> entity != null && entity.isUsingItem()
                            && entity.getUseItem() == stack ? 1 : 0);
            ItemProperties.register(ModItems.LIFEWOOD_BOW.get(), ResourceLocation.parse("pull"),
                    (stack, level, entity, seed) -> entity != null && entity.getUseItem() == stack
                            ? Math.min(1, (stack.getUseDuration(entity) - entity.getUseItemRemainingTicks()) / 14f) : 0);
            // Bound runes, sigils and challenge tokens show their patron's mark (PatronMarks).
            ItemProperties.register(ModItems.RUNE.get(), PatronMarks.PROPERTY,
                    (stack, level, entity, seed) -> PatronMarks.predicate(RuneItem.getGodId(stack).orElse(null)));
            ItemProperties.register(ModItems.DEITY_SIGIL.get(), PatronMarks.PROPERTY,
                    (stack, level, entity, seed) -> PatronMarks.predicate(DeitySigilItem.getGodId(stack)));
            ItemProperties.register(ModItems.CHALLENGE_TOKEN.get(), PatronMarks.PROPERTY,
                    (stack, level, entity, seed) -> PatronMarks.predicate(ChallengeTokenItem.getGodId(stack)));
            ItemProperties.register(ModItems.LIFEWOOD_CROSSBOW.get(), ResourceLocation.parse("charged"),
                    (stack, level, entity, seed) -> CrossbowItem.isCharged(stack) ? 1 : 0);
            // The crossbow takes vanilla's arrow-or-firework ammunition, so a loaded firework shows as one.
            ItemProperties.register(ModItems.LIFEWOOD_CROSSBOW.get(), ResourceLocation.parse("firework"),
                    (stack, level, entity, seed) -> {
                        var charged = stack.getOrDefault(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES,
                                net.minecraft.world.item.component.ChargedProjectiles.EMPTY);
                        return CrossbowItem.isCharged(stack)
                                && charged.contains(net.minecraft.world.item.Items.FIREWORK_ROCKET) ? 1 : 0;
                    });
            ItemProperties.register(ModItems.LIFEWOOD_CROSSBOW.get(), ResourceLocation.parse("pulling"),
                    (stack, level, entity, seed) -> entity != null && entity.isUsingItem()
                            && entity.getUseItem() == stack && !CrossbowItem.isCharged(stack) ? 1 : 0);
            ItemProperties.register(ModItems.LIFEWOOD_CROSSBOW.get(), ResourceLocation.parse("pull"),
                    (stack, level, entity, seed) -> entity != null && entity.getUseItem() == stack
                            && !CrossbowItem.isCharged(stack)
                            ? Math.min(1, (stack.getUseDuration(entity) - entity.getUseItemRemainingTicks())
                                    / (float) CrossbowItem.getChargeDuration(stack, entity)) : 0);
        });
    }
}
