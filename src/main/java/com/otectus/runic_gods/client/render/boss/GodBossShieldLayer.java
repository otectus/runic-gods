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
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * While the avatar shields: a ward round its middle - a ring in the domain's
 * VFX shade over a dark companion ring, so it holds on snow and in caves, with
 * six short upright ticks - instead of a whole second translucent pass of the
 * model, which at its 2-3% opacity carried nothing a player could read. It
 * does not pulse. The shield pose itself remains the primary cue; the ward
 * keeps the old shell's gates: persistent effects on, a cosmetic particle
 * tier, within 32 blocks.
 */
public class GodBossShieldLayer extends GeoRenderLayer<GodBossEntity> {

    /** The renderer has already scaled the pose by the avatar's model scale when layers draw. */
    private static final float MODEL_SCALE = 1.5f;
    /** Ward height and radius as fractions of the hitbox. */
    private static final float WARD_HEIGHT = 0.55f;
    private static final float WARD_RADIUS = 1.0f;
    private static final int SEGMENTS = 48;
    private static final int TICKS = 6;
    /**
     * The ward redraws every frame, so its geometry is worked out once: the unit circle's points and each
     * segment's direction. Vertices go through two reused vectors on the render thread rather than the
     * vertex consumer's matrix helpers, which allocate two vectors per vertex.
     */
    private static final float[] COS = new float[SEGMENTS + 1];
    private static final float[] SIN = new float[SEGMENTS + 1];
    private static final float[] TANGENT_X = new float[SEGMENTS];
    private static final float[] TANGENT_Z = new float[SEGMENTS];
    private static final org.joml.Vector4f POSITION = new org.joml.Vector4f();
    private static final org.joml.Vector3f NORMAL = new org.joml.Vector3f();

    static {
        for (int i = 0; i <= SEGMENTS; i++) {
            double angle = Math.PI * 2 * i / SEGMENTS;
            COS[i] = (float) Math.cos(angle);
            SIN[i] = (float) Math.sin(angle);
        }
        for (int i = 0; i < SEGMENTS; i++) {
            double middle = Math.PI * 2 * (i + 0.5) / SEGMENTS;
            TANGENT_X[i] = (float) -Math.sin(middle);
            TANGENT_Z[i] = (float) Math.cos(middle);
        }
    }

    public GodBossShieldLayer(GeoRenderer<GodBossEntity> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, GodBossEntity entity, BakedGeoModel bakedModel,
                       RenderType renderType, MultiBufferSource bufferSource,
                       VertexConsumer buffer, float partialTick,
                       int packedLight, int packedOverlay) {

        if (!entity.isShielding() || !RunicGodsConfig.CLIENT.persistentArenaEffectsEnabled.get()
                || !ParticleBudget.allowCosmetic()) return;
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player == null || entity.distanceToSqr(player) > 32 * 32) return;

        GodRenderData renderData = entity.getGodRenderData();
        int color = DomainColors.getVfxShadeRGB(renderData != null ? renderData.divineDomain() : "");
        int dark = ((color >> 18) & 0x3F) << 16 | ((color >> 10) & 0x3F) << 8 | ((color >> 2) & 0x3F);

        float y = entity.getBbHeight() * WARD_HEIGHT / MODEL_SCALE;
        float radius = entity.getBbWidth() * WARD_RADIUS / MODEL_SCALE + 0.2f;
        VertexConsumer lines = bufferSource.getBuffer(RenderType.lines());
        PoseStack.Pose pose = poseStack.last();
        ring(lines, pose, y - 0.02f, radius + 0.03f, dark);
        ring(lines, pose, y, radius, color);
        float red = ((color >> 16) & 0xFF) / 255f, green = ((color >> 8) & 0xFF) / 255f, blue = (color & 0xFF) / 255f;
        for (int i = 0; i < TICKS; i++) {
            int point = i * SEGMENTS / TICKS;
            float x = COS[point] * radius, z = SIN[point] * radius;
            vertex(lines, pose, x, y - 0.12f, z, 0f, 1f, 0f, red, green, blue);
            vertex(lines, pose, x, y + 0.12f, z, 0f, 1f, 0f, red, green, blue);
        }
    }

    private static void ring(VertexConsumer lines, PoseStack.Pose pose, float y, float radius, int color) {
        float red = ((color >> 16) & 0xFF) / 255f, green = ((color >> 8) & 0xFF) / 255f, blue = (color & 0xFF) / 255f;
        for (int i = 0; i < SEGMENTS; i++) {
            vertex(lines, pose, COS[i] * radius, y, SIN[i] * radius, TANGENT_X[i], 0f, TANGENT_Z[i], red, green, blue);
            vertex(lines, pose, COS[i + 1] * radius, y, SIN[i + 1] * radius, TANGENT_X[i], 0f, TANGENT_Z[i], red, green, blue);
        }
    }

    /** One line vertex: the segment's direction as its normal, as the lines shader expects. */
    private static void vertex(VertexConsumer lines, PoseStack.Pose pose, float x, float y, float z,
                               float nx, float ny, float nz, float red, float green, float blue) {
        pose.pose().transform(POSITION.set(x, y, z, 1f));
        pose.normal().transform(NORMAL.set(nx, ny, nz));
        lines.vertex(POSITION.x(), POSITION.y(), POSITION.z()).color(red, green, blue, 1f)
                .normal(NORMAL.x(), NORMAL.y(), NORMAL.z()).endVertex();
    }
}
