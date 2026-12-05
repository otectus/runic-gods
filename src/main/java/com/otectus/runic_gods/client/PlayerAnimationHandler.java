package com.otectus.runic_gods.client;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.animation.PlayerAnimationType;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.network.PlayerAnimationPacket;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * Guard facade in front of the playerAnimator bridge. Nothing in this class may
 * name a {@code dev.kosmx} type — no import, signature, field or local — because
 * that would resolve at class-load and crash when the optional mod is absent.
 * The bridge is only reachable through a call made after the presence check in
 * the same method body.
 *
 * The animation switches only ever stop new poses: a STOP always goes through,
 * and switching animations off fades out every Runic Gods pose still playing,
 * so turning them off can never leave a player kneeling.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, value = Dist.CLIENT)
public class PlayerAnimationHandler {

    private static boolean wasEnabled = true;

    /** The pack's common switch and the player's own client switch together. */
    public static boolean enabled() {
        return RunicGodsConfig.COMMON.playerAnimationsEnabled.get() && RunicGodsConfig.CLIENT.playerAnimations.get();
    }

    public static void handleAnimation(UUID targetPlayerId, PlayerAnimationType animationType,
                                        PlayerAnimationPacket.Action action) {
        if (action == PlayerAnimationPacket.Action.PLAY && !enabled()) return;
        if (!ModList.get().isLoaded("playeranimator")) return;

        com.otectus.runic_gods.client.anim.PlayerAnimatorBridge
                .handleAnimation(targetPlayerId, animationType, action);
    }

    /** For the visual acceptance harness: whether a Runic Gods pose still moves this player; false without playerAnimator. */
    public static boolean posedForTests(UUID playerId) {
        if (!ModList.get().isLoaded("playeranimator")) return false;
        return com.otectus.runic_gods.client.anim.PlayerAnimatorBridge.posed(playerId);
    }

    /** For the visual acceptance harness: one body part's pose rotation in degrees, or null. */
    @org.jetbrains.annotations.Nullable
    public static float[] rotationForTests(UUID playerId, String part) {
        if (!ModList.get().isLoaded("playeranimator")) return null;
        return com.otectus.runic_gods.client.anim.PlayerAnimatorBridge.rotation(playerId, part);
    }

    /** For the visual acceptance harness: plays GeckoLib-format clip text on a player; false without playerAnimator. */
    public static boolean playForTests(UUID playerId, String json, int fadeTicks, boolean fadeFromNothing) {
        if (!ModList.get().isLoaded("playeranimator")) return false;
        return com.otectus.runic_gods.client.anim.PlayerAnimatorBridge.playForTests(playerId, json, fadeTicks, fadeFromNothing);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        boolean enabled = enabled();
        if (wasEnabled && !enabled && Minecraft.getInstance().level != null && ModList.get().isLoaded("playeranimator")) {
            com.otectus.runic_gods.client.anim.PlayerAnimatorBridge.stopAll();
        }
        wasEnabled = enabled;
    }
}
