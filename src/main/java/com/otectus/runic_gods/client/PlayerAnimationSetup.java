package com.otectus.runic_gods.client;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Holds the animation layer id only. The registration call itself lives in
 * PlayerAnimatorBridge — this class must stay free of {@code dev.kosmx} types so
 * it can be loaded whether or not playerAnimator is installed.
 */
@OnlyIn(Dist.CLIENT)
public class PlayerAnimationSetup {

    public static final ResourceLocation ANIMATION_LAYER_ID =
            ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "divine_animations");
}
