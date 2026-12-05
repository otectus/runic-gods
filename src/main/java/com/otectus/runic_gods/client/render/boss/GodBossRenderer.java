package com.otectus.runic_gods.client.render.boss;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.otectus.runic_gods.boss.GodBossEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer;

import javax.annotation.Nullable;

/**
 * Custom GeckoLib renderer for god boss entities.
 * Renders the emissive sheet (eyes, runes, trim) at the player's chosen brightness, the
 * combat aura, the shield ward, and held items.
 */
public class GodBossRenderer extends GeoEntityRenderer<GodBossEntity> {

    private static final float BOSS_SCALE = 1.5F;
    private static final String RIGHT_HAND_BONE = "right_item";
    private static final String LEFT_HAND_BONE = "left_item";
    private static final String[] ACCESSORY_BONES = {"crown", "horns", "wings", "cloak", "tail"};

    public GodBossRenderer(EntityRendererProvider.Context context) {
        super(context, new GodBossModel());
        withScale(BOSS_SCALE);
        this.shadowRadius = 0.7F;

        // boss_<god>_glowing.png carries the eyes as well as the runes and trim, and
        // RenderType.eyes blends additively: a second eye layer on top of it stacked
        // the brightness, so the emissive sheet is the only pass over the eyes.
        addRenderLayer(new GodBossEmissiveLayer(this));

        // Domain-colored aura during combat/enrage
        addRenderLayer(new GodBossAuraLayer(this));
        addRenderLayer(new GodBossShieldLayer(this));

        addRenderLayer(new BlockAndItemGeoLayer<>(this) {
            @Nullable
            @Override
            protected ItemStack getStackForBone(GeoBone bone, GodBossEntity entity) {
                if (bone.getName().equals(RIGHT_HAND_BONE)) {
                    return entity.getItemBySlot(EquipmentSlot.MAINHAND);
                }
                if (bone.getName().equals(LEFT_HAND_BONE)) {
                    return entity.getItemBySlot(EquipmentSlot.OFFHAND);
                }
                return null;
            }

            @Override
            protected ItemDisplayContext getTransformTypeForStack(GeoBone bone, ItemStack stack, GodBossEntity entity) {
                return bone.getName().equals(LEFT_HAND_BONE)
                        ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            }

            @Override
            protected void renderStackForBone(PoseStack poseStack, GeoBone bone, ItemStack stack,
                                              GodBossEntity entity, MultiBufferSource bufferSource,
                                              float partialTick, int packedLight, int packedOverlay) {
                poseStack.pushPose();
                if (bone.getName().equals(RIGHT_HAND_BONE) || bone.getName().equals(LEFT_HAND_BONE)) {
                    poseStack.mulPose(Axis.XP.rotationDegrees(-90f));
                    poseStack.translate(0.0, 0.05, -0.15);
                }
                super.renderStackForBone(poseStack, bone, stack, entity, bufferSource,
                        partialTick, packedLight, packedOverlay);
                poseStack.popPose();
            }
        });
    }

    @Override
    public int getPackedOverlay(GodBossEntity entity, float u) {
        if (entity.hurtTime > 0) {
            return OverlayTexture.pack(
                    OverlayTexture.u(u), OverlayTexture.v(true));
        }
        return super.getPackedOverlay(entity, u);
    }

    @Override
    protected float getDeathMaxRotation(GodBossEntity entity) {
        // The authored death clip already falls from the root; vanilla's extra 90-degree
        // corpse rotation would rotate it twice and lift the visible body off the arena.
        return 0;
    }

    @Override
    public void preRender(PoseStack poseStack, GodBossEntity entity, BakedGeoModel model,
                          MultiBufferSource bufferSource, VertexConsumer buffer,
                          boolean isReRender, float partialTick, int packedLight,
                          int packedOverlay, float red, float green, float blue, float alpha) {
        hideAccessoryBones(entity, model);

        super.preRender(poseStack, entity, model, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay,
                red, green, blue, alpha);
    }

    @Override
    public void actuallyRender(PoseStack poseStack, GodBossEntity entity, BakedGeoModel model,
                                net.minecraft.client.renderer.RenderType renderType,
                                MultiBufferSource bufferSource, VertexConsumer buffer,
                                boolean isReRender, float partialTick, int packedLight,
                                int packedOverlay, float red, float green, float blue, float alpha) {
        super.actuallyRender(poseStack, entity, model, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);
    }

    private void hideAccessoryBones(GodBossEntity entity, BakedGeoModel model) {
        for (String boneName : ACCESSORY_BONES) {
            model.getBone(boneName).ifPresent(bone -> {
                bone.setHidden(true);
                bone.setChildrenHidden(true);
            });
        }

        var renderData = entity.getGodRenderData();
        if (renderData != null) {
            for (String accessory : renderData.accessories()) {
                model.getBone(accessory).ifPresent(bone -> {
                    bone.setHidden(false);
                    bone.setChildrenHidden(false);
                });
            }
        }
    }
}
