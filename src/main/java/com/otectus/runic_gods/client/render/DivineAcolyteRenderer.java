package com.otectus.runic_gods.client.render;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.entity.DivineAcolyteEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.Set;

/**
 * Renders {@link DivineAcolyteEntity} with crisp deity-specific ceremonial robes.
 */
@OnlyIn(Dist.CLIENT)
public class DivineAcolyteRenderer extends HumanoidMobRenderer<DivineAcolyteEntity, HumanoidModel<DivineAcolyteEntity>> {

    private static final Set<String> BUILT_IN_GODS = Set.of(
            "aurex", "chronyx", "khelr", "meridian", "mortyss", "nyxara", "umbriel", "viren");
    private static final ResourceLocation DEFAULT_TEX =
            ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "textures/entity/acolyte/aurex.png");

    public DivineAcolyteRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(DivineAcolyteEntity entity) {
        String godId = entity.getGodId();
        String bare = godId != null && godId.contains(":") ? godId.substring(godId.indexOf(':') + 1) : String.valueOf(godId);
        if (BUILT_IN_GODS.contains(bare)) {
            return ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "textures/entity/acolyte/" + bare + ".png");
        }
        return DEFAULT_TEX;
    }
}
