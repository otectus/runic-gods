package com.otectus.runic_gods.boss;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.data.GodRenderData;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

import java.util.HashSet;
import java.util.Set;

public class GodBossModel extends GeoModel<GodBossEntity> {

    private static final ResourceLocation MODEL = new ResourceLocation(RunicGodsMod.MODID, "geo/god_boss.geo.json");
    private static final ResourceLocation ANIMATION = new ResourceLocation(RunicGodsMod.MODID, "animations/god_boss.animation.json");
    private static final ResourceLocation DEFAULT_TEXTURE = new ResourceLocation(RunicGodsMod.MODID, "textures/entity/boss_default.png");
    private final Set<String> loggedTextureIds = new HashSet<>();

    @Override
    public ResourceLocation getModelResource(GodBossEntity entity) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(GodBossEntity entity) {
        ResourceLocation tex = resolveTexture(entity);

        if (loggedTextureIds.add(entity.getGodId())) {
            RunicGodsMod.LOGGER.info("[BossModel] Resolved texture for '{}': {}", entity.getGodId(), tex);
        }

        return tex;
    }

    private ResourceLocation resolveTexture(GodBossEntity entity) {
        GodRenderData renderData = entity.getGodRenderData();

        // When enraged, try to use an enraged texture variant
        if (entity.isEnraged() && renderData != null
                && !renderData.enragedSkinTexture().isEmpty()) {
            return new ResourceLocation(renderData.enragedSkinTexture());
        }

        // Use skin texture from god render data (works on both client and server)
        if (renderData != null && !renderData.skinTexture().isEmpty()) {
            return new ResourceLocation(renderData.skinTexture());
        }

        // Fallback: derive from god ID (works even without god data loaded)
        String godId = entity.getGodId();
        if (!godId.isEmpty()) {
            ResourceLocation rl = new ResourceLocation(godId);
            return new ResourceLocation(rl.getNamespace(), "textures/entity/boss_" + rl.getPath() + ".png");
        }

        return DEFAULT_TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(GodBossEntity entity) {
        return ANIMATION;
    }
}
