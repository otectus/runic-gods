package com.otectus.runic_gods.client.render.boss;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.BossPhase;
import com.otectus.runic_gods.boss.GodBossEntity;
import com.otectus.runic_gods.data.GodRenderData;
import com.otectus.runic_gods.util.DomainColors;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Renders emissive, domain-colored glowing eyes on god bosses.
 * Uses RenderType.eyes() for true emissive rendering (ignores ambient light).
 * Glow intensity varies by combat phase with smooth pulsing.
 */
public class GodBossEyeGlowLayer extends GeoRenderLayer<GodBossEntity> {

    private static final ResourceLocation EYE_TEXTURE =
            new ResourceLocation(RunicGodsMod.MODID, "textures/entity/eye_glow.png");

    // Eye positions relative to head bone pivot, in 1/16 block units (model space)
    // Head cube: origin=[-4, 24, -4], size=[8, 8, 8], pivot=[0, 24, 0]
    // Eyes are 4 pixels up from bottom of head, on front face
    private static final float EYE_Y = 4.0f / 16.0f;          // 4px up from head pivot base
    private static final float EYE_Z = -4.01f / 16.0f;         // front face, slight offset for z-fighting
    private static final float LEFT_EYE_X = -2.5f / 16.0f;     // left eye center
    private static final float RIGHT_EYE_X = 1.5f / 16.0f;     // right eye center
    private static final float EYE_HALF_W = 1.2f / 16.0f;      // half-width of eye quad
    private static final float EYE_HALF_H = 1.2f / 16.0f;      // half-height of eye quad

    public GodBossEyeGlowLayer(GeoRenderer<GodBossEntity> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, GodBossEntity entity, BakedGeoModel bakedModel,
                       RenderType renderType, MultiBufferSource bufferSource,
                       VertexConsumer buffer, float partialTick,
                       int packedLight, int packedOverlay) {

        // Don't render during emergence animation
        if (entity.isEmerging()) return;

        // Get domain color
        GodRenderData renderData = entity.getGodRenderData();
        String domain = renderData != null ? renderData.divineDomain() : "";
        Vector3f color = DomainColors.getDomainColor(domain);

        // Calculate phase-dependent glow intensity
        float intensity = computeGlowIntensity(entity, partialTick);
        if (intensity <= 0.01f) return;

        // Scale quad slightly with intensity for bloom effect
        float quadScale = 1.0f + 0.15f * intensity;

        // Get the head bone for positioning
        var headBoneOpt = bakedModel.getBone("head");
        if (headBoneOpt.isEmpty()) return;
        GeoBone headBone = headBoneOpt.get();

        // Get emissive render type and vertex consumer
        RenderType eyeType = RenderType.eyes(EYE_TEXTURE);
        VertexConsumer eyeBuffer = bufferSource.getBuffer(eyeType);

        poseStack.pushPose();

        // Apply the head bone's world-space transform so eyes follow head rotation
        RenderUtils.prepMatrixForBone(poseStack, headBone);

        float hw = EYE_HALF_W * quadScale;
        float hh = EYE_HALF_H * quadScale;

        // Render left eye
        renderEyeQuad(poseStack, eyeBuffer, LEFT_EYE_X, EYE_Y, EYE_Z, hw, hh,
                color.x, color.y, color.z, intensity);

        // Render right eye
        renderEyeQuad(poseStack, eyeBuffer, RIGHT_EYE_X, EYE_Y, EYE_Z, hw, hh,
                color.x, color.y, color.z, intensity);

        poseStack.popPose();
    }

    private float computeGlowIntensity(GodBossEntity entity, float partialTick) {
        float t = entity.tickCount + partialTick;

        // Casting override — maximum brightness
        if (entity.isCasting()) {
            return 1.0f;
        }

        BossPhase phase = entity.getCurrentPhase();
        return switch (phase) {
            case IDLE -> 0.4f + 0.15f * (float) Math.sin(t * 0.05);
            case COMBAT -> 0.65f + 0.2f * (float) Math.sin(t * 0.12);
            case ENRAGED -> {
                float noise = 0.7f + 0.3f * ThreadLocalRandom.current().nextFloat();
                yield 0.8f + 0.2f * (float) Math.sin(t * 0.4) * noise;
            }
        };
    }

    private void renderEyeQuad(PoseStack poseStack, VertexConsumer consumer,
                                float cx, float cy, float cz, float hw, float hh,
                                float r, float g, float b, float a) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f posMatrix = pose.pose();
        Matrix3f normalMatrix = pose.normal();

        // Quad vertices: front-facing (normal = negative Z)
        float x0 = cx - hw, x1 = cx + hw;
        float y0 = cy - hh, y1 = cy + hh;

        // Normal pointing forward (out of the face)
        float nx = 0, ny = 0, nz = -1;

        // Four vertices (counter-clockwise for front face)
        consumer.vertex(posMatrix, x0, y0, cz).color(r, g, b, a)
                .uv(0, 1).overlayCoords(0).uv2(0xF000F0)
                .normal(normalMatrix, nx, ny, nz).endVertex();
        consumer.vertex(posMatrix, x1, y0, cz).color(r, g, b, a)
                .uv(1, 1).overlayCoords(0).uv2(0xF000F0)
                .normal(normalMatrix, nx, ny, nz).endVertex();
        consumer.vertex(posMatrix, x1, y1, cz).color(r, g, b, a)
                .uv(1, 0).overlayCoords(0).uv2(0xF000F0)
                .normal(normalMatrix, nx, ny, nz).endVertex();
        consumer.vertex(posMatrix, x0, y1, cz).color(r, g, b, a)
                .uv(0, 0).overlayCoords(0).uv2(0xF000F0)
                .normal(normalMatrix, nx, ny, nz).endVertex();
    }

    /**
     * Utility to apply a GeckoLib bone's model-space transform to the PoseStack.
     */
    private static final class RenderUtils {
        static void prepMatrixForBone(PoseStack poseStack, GeoBone bone) {
            // Walk up the bone hierarchy and apply transforms
            // GeckoLib bones store their world-space position/rotation after animation
            poseStack.translate(
                    bone.getPivotX() / 16.0f,
                    bone.getPivotY() / 16.0f,
                    bone.getPivotZ() / 16.0f
            );
            if (bone.getRotX() != 0 || bone.getRotY() != 0 || bone.getRotZ() != 0) {
                poseStack.mulPose(com.mojang.math.Axis.ZP.rotation(bone.getRotZ()));
                poseStack.mulPose(com.mojang.math.Axis.YP.rotation(bone.getRotY()));
                poseStack.mulPose(com.mojang.math.Axis.XP.rotation(bone.getRotX()));
            }
            if (bone.getScaleX() != 1 || bone.getScaleY() != 1 || bone.getScaleZ() != 1) {
                poseStack.scale(bone.getScaleX(), bone.getScaleY(), bone.getScaleZ());
            }
        }
    }
}
