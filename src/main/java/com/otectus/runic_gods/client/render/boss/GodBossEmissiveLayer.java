package com.otectus.runic_gods.client.render.boss;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.config.RunicGodsConfig;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Draws the boss's emissive sheet ({@code boss_<god>_glowing.png}: eyes, runes, trim, orbs)
 * over the model at full light, at the brightness the player chose ({@code emissiveIntensity}). Uses {@link RenderType#eyes}, which blends additively, so
 * the transparent texels of the sheet contribute nothing and the base skin is left untouched.
 * <p>
 * GeckoLib's {@code AutoGlowingGeoLayer} is deliberately not used: it expects a
 * {@code _glowmask} companion file and rewrites the base texture in memory, which blacked out
 * the whole model when the mask was not found.
 */
public class GodBossEmissiveLayer extends GeoRenderLayer<GodBossEntity> {

    private static final String SUFFIX = "_glowing.png";
    private static final Map<ResourceLocation, Optional<RenderType>> GLOW_TYPES = new HashMap<>();

    static void clearResourceCache() { GLOW_TYPES.clear(); }

    private static Optional<RenderType> resolveGlow(ResourceLocation skin) {
        Optional<RenderType> cached = GLOW_TYPES.get(skin);
        if (cached != null) return cached;
        ResourceLocation glow = emissiveFor(skin);
        Optional<RenderType> resolved = GodBossModel.exists(glow)
                ? Optional.of(RenderType.eyes(glow)) : Optional.empty();
        if (GLOW_TYPES.size() >= 256) GLOW_TYPES.clear();
        GLOW_TYPES.put(skin, resolved);
        return resolved;
    }

    public GodBossEmissiveLayer(GeoRenderer<GodBossEntity> renderer) {
        super(renderer);
    }

    static ResourceLocation emissiveFor(ResourceLocation skin) {
        String path = skin.getPath();
        if (path.endsWith(".png")) {
            path = path.substring(0, path.length() - 4) + SUFFIX;
        } else {
            path = path + SUFFIX;
        }
        return ResourceLocation.fromNamespaceAndPath(skin.getNamespace(), path);
    }

    @Override
    public void render(PoseStack poseStack, GodBossEntity entity, BakedGeoModel bakedModel,
                       RenderType renderType, MultiBufferSource bufferSource,
                       VertexConsumer buffer, float partialTick,
                       int packedLight, int packedOverlay) {
        // The player's own brightness for the glow; 0 skips the pass entirely. Danger outlines,
        // particles, sounds and camera effects do not depend on it.
        float intensity = (float) Math.max(0, Math.min(1, RunicGodsConfig.CLIENT.emissiveIntensity.get()));
        if (intensity <= 0f || entity.isEmerging()) {
            return;
        }
        Optional<RenderType> resolved = resolveGlow(getRenderer().getTextureLocation(entity));
        if (resolved.isEmpty()) return;
        RenderType glowType = resolved.get();
        VertexConsumer glowBuffer = bufferSource.getBuffer(glowType);

        // The eyes type adds its colour to what is behind it, so scaling the vertex colour scales the
        // glow's brightness in proportion, through the usual tint path shader packs also honour.
        int colour = net.minecraft.util.FastColor.ARGB32.colorFromFloat(1.0f, intensity, intensity, intensity);
        getRenderer().actuallyRender(poseStack, entity, bakedModel, glowType,
                bufferSource, glowBuffer, true, partialTick,
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, colour);
    }
}
