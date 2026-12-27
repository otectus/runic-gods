package com.otectus.runic_gods.client.render.boss;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.client.ParticleBudget;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.data.GodRenderData;
import com.otectus.runic_gods.util.DomainColors;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Renders a slightly enlarged, translucent, domain-colored version of the boss model
 * as a divine aura effect. Active during combat/enraged phases within 32 blocks.
 */
public class GodBossAuraLayer extends GeoRenderLayer<GodBossEntity> {

    private static final float AURA_SCALE = 1.05f;
    private static final float BASE_ALPHA = 0.06f;
    private static final float ENRAGED_ALPHA = 0.10f;
    private static final double MAX_RENDER_DIST_SQ = 32.0 * 32.0;

    public GodBossAuraLayer(GeoRenderer<GodBossEntity> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, GodBossEntity entity, BakedGeoModel bakedModel,
                       RenderType renderType, MultiBufferSource bufferSource,
                       VertexConsumer buffer, float partialTick,
                       int packedLight, int packedOverlay) {

        if (!RunicGodsConfig.CLIENT.ambientEffectsEnabled.get() || !ParticleBudget.allowCosmetic()) return;
        // Only render during combat/enraged
        if (!entity.isEnraged() && !entity.getCurrentPhase().isInCombat()) {
            return;
        }

        // Distance check: only within 32 blocks
        if (net.minecraft.client.Minecraft.getInstance().player != null) {
            double distSq = entity.distanceToSqr(net.minecraft.client.Minecraft.getInstance().player);
            if (distSq > MAX_RENDER_DIST_SQ) return;
        }

        GodRenderData renderData = entity.getGodRenderData();
        String domain = renderData != null ? renderData.divineDomain() : "";
        Vector3f color = DomainColors.getDomainColor(domain);

        // Pulsing alpha
        boolean enraged = entity.isEnraged();
        float pulseSpeed = 0.06f;
        float baseAlpha = enraged ? ENRAGED_ALPHA : BASE_ALPHA;
        float alpha = baseAlpha + (float) Math.sin((entity.tickCount + partialTick) * pulseSpeed) * 0.02f;

        ResourceLocation texture = getRenderer().getTextureLocation(entity);
        RenderType auraType = RenderType.entityTranslucent(texture);
        VertexConsumer auraBuffer = bufferSource.getBuffer(auraType);

        poseStack.pushPose();
        poseStack.scale(AURA_SCALE, AURA_SCALE, AURA_SCALE);
        // Offset to keep the model centered after scaling
        poseStack.translate(0, -0.025, 0);

        int colour = net.minecraft.util.FastColor.ARGB32.colorFromFloat(alpha, color.x, color.y, color.z);
        getRenderer().actuallyRender(poseStack, entity, bakedModel, auraType,
                bufferSource, auraBuffer, true, partialTick,
                packedLight, OverlayTexture.NO_OVERLAY, colour);

        poseStack.popPose();
    }
}
