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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Item model predicates. Vanilla does not register use-state predicates for subclasses
 * of its bow/crossbow items; and a bound rune, sigil or token picks its patron's mark.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DivineItemProperties {
    private DivineItemProperties() { }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ItemProperties.register(ModItems.LIFEWOOD_BOW.get(), new ResourceLocation("pulling"),
                    (stack, level, entity, seed) -> entity != null && entity.isUsingItem()
                            && entity.getUseItem() == stack ? 1 : 0);
            ItemProperties.register(ModItems.LIFEWOOD_BOW.get(), new ResourceLocation("pull"),
                    (stack, level, entity, seed) -> entity != null && entity.getUseItem() == stack
                            ? Math.min(1, (stack.getUseDuration() - entity.getUseItemRemainingTicks()) / 14f) : 0);
            // Bound runes, sigils and challenge tokens show their patron's mark (PatronMarks).
            ItemProperties.register(ModItems.RUNE.get(), PatronMarks.PROPERTY,
                    (stack, level, entity, seed) -> PatronMarks.predicate(RuneItem.getGodId(stack).orElse(null)));
            ItemProperties.register(ModItems.DEITY_SIGIL.get(), PatronMarks.PROPERTY,
                    (stack, level, entity, seed) -> PatronMarks.predicate(DeitySigilItem.getGodId(stack)));
            ItemProperties.register(ModItems.CHALLENGE_TOKEN.get(), PatronMarks.PROPERTY,
                    (stack, level, entity, seed) -> PatronMarks.predicate(ChallengeTokenItem.getGodId(stack)));
            ItemProperties.register(ModItems.LIFEWOOD_CROSSBOW.get(), new ResourceLocation("charged"),
                    (stack, level, entity, seed) -> CrossbowItem.isCharged(stack) ? 1 : 0);
            // The crossbow takes vanilla's arrow-or-firework ammunition, so a loaded firework shows as one.
            ItemProperties.register(ModItems.LIFEWOOD_CROSSBOW.get(), new ResourceLocation("firework"),
                    (stack, level, entity, seed) -> CrossbowItem.isCharged(stack)
                            && CrossbowItem.containsChargedProjectile(stack, net.minecraft.world.item.Items.FIREWORK_ROCKET) ? 1 : 0);
            ItemProperties.register(ModItems.LIFEWOOD_CROSSBOW.get(), new ResourceLocation("pulling"),
                    (stack, level, entity, seed) -> entity != null && entity.isUsingItem()
                            && entity.getUseItem() == stack && !CrossbowItem.isCharged(stack) ? 1 : 0);
            ItemProperties.register(ModItems.LIFEWOOD_CROSSBOW.get(), new ResourceLocation("pull"),
                    (stack, level, entity, seed) -> entity != null && entity.getUseItem() == stack
                            && !CrossbowItem.isCharged(stack)
                            ? Math.min(1, (stack.getUseDuration() - entity.getUseItemRemainingTicks())
                                    / (float) CrossbowItem.getChargeDuration(stack)) : 0);
        });
    }
}
