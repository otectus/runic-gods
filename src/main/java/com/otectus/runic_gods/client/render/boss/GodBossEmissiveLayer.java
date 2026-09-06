package com.otectus.runic_gods.client.render.boss;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.otectus.runic_gods.boss.GodBossEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Draws the boss's emissive sheet ({@code boss_<god>_glowing.png}: eyes, runes, trim, orbs)
 * over the model at full brightness. Uses {@link RenderType#eyes}, which blends additively, so
 * the transparent texels of the sheet contribute nothing and the base skin is left untouched.
 * <p>
 * GeckoLib's {@code AutoGlowingGeoLayer} is deliberately not used: it expects a
 * {@code _glowmask} companion file and rewrites the base texture in memory, which blacked out
 * the whole model when the mask was not found.
 */
public class GodBossEmissiveLayer extends GeoRenderLayer<GodBossEntity> {

    private static final String SUFFIX = "_glowing.png";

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
        return new ResourceLocation(skin.getNamespace(), path);
    }

    @Override
    public void render(PoseStack poseStack, GodBossEntity entity, BakedGeoModel bakedModel,
                       RenderType renderType, MultiBufferSource bufferSource,
                       VertexConsumer buffer, float partialTick,
                       int packedLight, int packedOverlay) {
        if (entity.isEmerging()) {
            return;
        }
        ResourceLocation glow = emissiveFor(getRenderer().getTextureLocation(entity));
        RenderType glowType = RenderType.eyes(glow);
        VertexConsumer glowBuffer = bufferSource.getBuffer(glowType);

        getRenderer().actuallyRender(poseStack, entity, bakedModel, glowType,
                bufferSource, glowBuffer, true, partialTick,
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                1.0f, 1.0f, 1.0f, 1.0f);
    }
}
