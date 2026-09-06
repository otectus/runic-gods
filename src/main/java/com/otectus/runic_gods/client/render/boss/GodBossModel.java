package com.otectus.runic_gods.client.render.boss;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.data.GodRenderData;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.model.GeoModel;

import java.util.HashSet;
import java.util.Set;

public class GodBossModel extends GeoModel<GodBossEntity> {

    private static final ResourceLocation MODEL = new ResourceLocation(RunicGodsMod.MODID, "geo/god_boss.geo.json");
    private static final ResourceLocation ANIMATION = new ResourceLocation(RunicGodsMod.MODID, "animations/god_boss.animation.json");
    private static final ResourceLocation DEFAULT_TEXTURE = new ResourceLocation(RunicGodsMod.MODID, "textures/entity/boss_default.png");
    private final Set<String> loggedTextureIds = new HashSet<>();
    private final Set<String> loggedRigIds = new HashSet<>();

    @Override
    public ResourceLocation getModelResource(GodBossEntity entity) {
        return resolveRig(entity)[0];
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
        if (entity.isEnraged() && renderData != null && renderData.enragedSkinTexture() != null) {
            return renderData.enragedSkinTexture();
        }

        // Use skin texture from god render data (works on both client and server)
        if (renderData != null) {
            return renderData.skinTexture();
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
        return resolveRig(entity)[1];
    }

    /**
     * The god's own rig as {@code {geo, animation}}, or the shared rig when either half of it
     * is missing from the client's baked caches. Both halves move together, because a geo and
     * an animation from different rigs would move bones the other one does not have.
     */
    private ResourceLocation[] resolveRig(GodBossEntity entity) {
        GodRenderData renderData = entity.getGodRenderData();

        ResourceLocation geo;
        ResourceLocation animation;
        if (renderData != null) {
            geo = renderData.modelResource();
            animation = renderData.animationResource();
        } else {
            // Fallback: derive from god ID (works even before the render data sync lands)
            String godId = entity.getGodId();
            if (godId.isEmpty()) {
                return new ResourceLocation[]{MODEL, ANIMATION};
            }
            ResourceLocation rl = new ResourceLocation(godId);
            geo = new ResourceLocation(rl.getNamespace(), "geo/" + rl.getPath() + ".geo.json");
            animation = new ResourceLocation(rl.getNamespace(), "animations/" + rl.getPath() + ".animation.json");
        }

        if (geo.equals(MODEL) && animation.equals(ANIMATION)) {
            return new ResourceLocation[]{MODEL, ANIMATION};
        }

        if (!GeckoLibCache.getBakedModels().containsKey(geo)
                || !GeckoLibCache.getBakedAnimations().containsKey(animation)) {
            if (loggedRigIds.add(entity.getGodId())) {
                RunicGodsMod.LOGGER.warn("[BossModel] Rig {} / {} for '{}' is incomplete, using the shared rig",
                        geo, animation, entity.getGodId());
            }
            return new ResourceLocation[]{MODEL, ANIMATION};
        }

        if (loggedRigIds.add(entity.getGodId())) {
            RunicGodsMod.LOGGER.info("[BossModel] Resolved rig for '{}': {}", entity.getGodId(), geo);
        }
        return new ResourceLocation[]{geo, animation};
    }
}
