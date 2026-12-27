package com.otectus.runic_gods.client.render.boss;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.data.GodRenderData;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.model.GeoModel;

import java.util.HashMap;
import java.util.Map;

/** Resolves complete rig/texture bundles once per synchronized definition and resource reload. */
public class GodBossModel extends GeoModel<GodBossEntity> {
    private static final ResourceLocation MODEL = id("geo/god_boss.geo.json");
    private static final ResourceLocation ANIMATION = id("animations/god_boss.animation.json");
    private static final ResourceLocation DEFAULT_TEXTURE = id("textures/entity/boss_default.png");
    private static final Map<String, Resources> RESOURCES = new HashMap<>();

    private record Resources(GodRenderData definition, ResourceLocation model,
                             ResourceLocation animation, ResourceLocation texture,
                             ResourceLocation enragedTexture) { }

    public static void clearResourceCache() { RESOURCES.clear(); }

    @Override
    public ResourceLocation getModelResource(GodBossEntity entity) { return resolve(entity).model(); }

    @Override
    public ResourceLocation getAnimationResource(GodBossEntity entity) { return resolve(entity).animation(); }

    @Override
    public ResourceLocation getTextureResource(GodBossEntity entity) {
        Resources resources = resolve(entity);
        return entity.isEnraged() ? resources.enragedTexture() : resources.texture();
    }

    private static Resources resolve(GodBossEntity entity) {
        String godId = entity.getGodId();
        GodRenderData definition = entity.getGodRenderData();
        Resources cached = RESOURCES.get(godId);
        if (cached != null && cached.definition() == definition) return cached;
        ResourceLocation god = ResourceLocation.tryParse(godId);
        ResourceLocation model = definition != null ? definition.modelResource()
                : god == null ? MODEL : ResourceLocation.fromNamespaceAndPath(god.getNamespace(), "geo/" + god.getPath() + ".geo.json");
        ResourceLocation animation = definition != null ? definition.animationResource()
                : god == null ? ANIMATION : ResourceLocation.fromNamespaceAndPath(god.getNamespace(), "animations/" + god.getPath() + ".animation.json");
        // Never mix a custom geometry with an unrelated fallback animation skeleton.
        if (!GeckoLibCache.getBakedModels().containsKey(model)
                || !GeckoLibCache.getBakedAnimations().containsKey(animation)) {
            if (!model.equals(MODEL)) RunicGodsMod.LOGGER.warn("[BossModel] Incomplete rig for '{}'; using shared rig", godId);
            model = MODEL;
            animation = ANIMATION;
        }
        ResourceLocation requested = definition != null ? definition.skinTexture()
                : god == null ? DEFAULT_TEXTURE : ResourceLocation.fromNamespaceAndPath(god.getNamespace(), "textures/entity/boss_" + god.getPath() + ".png");
        ResourceLocation texture = exists(requested) ? requested : DEFAULT_TEXTURE;
        ResourceLocation enraged = definition != null ? definition.enragedSkinTexture() : null;
        if (enraged == null || !exists(enraged)) enraged = texture;
        Resources resolved = new Resources(definition, model, animation, texture, enraged);
        if (RESOURCES.size() >= 256) RESOURCES.clear();
        RESOURCES.put(godId, resolved);
        return resolved;
    }

    static boolean exists(ResourceLocation resource) {
        return resource != null && Minecraft.getInstance().getResourceManager().getResource(resource).isPresent();
    }

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, path); }
}
