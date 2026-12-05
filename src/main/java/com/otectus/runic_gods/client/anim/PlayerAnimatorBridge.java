package com.otectus.runic_gods.client.anim;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.animation.PlayerAnimationType;
import com.otectus.runic_gods.client.PlayerAnimationSetup;
import com.otectus.runic_gods.network.PlayerAnimationPacket;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.gson.AnimationSerializing;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.io.InputStream;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The only class in the mod that names a {@code dev.kosmx} type. playerAnimator
 * is an optional dependency, so every import here resolves at class-load —
 * touching this class at all, even to form a method reference, throws
 * NoClassDefFoundError when the mod is absent. Callers must check
 * {@code ModList.get().isLoaded("playeranimator")} inside a method body before
 * the first instruction that names this type, and must never put it in a
 * signature, field or local variable declaration.
 */
@OnlyIn(Dist.CLIENT)
public final class PlayerAnimatorBridge {

    private static final Map<PlayerAnimationType, KeyframeAnimation> ANIMATIONS = new EnumMap<>(PlayerAnimationType.class);
    private static boolean initialized = false;

    private PlayerAnimatorBridge() {
    }

    /** Resource-pack reloads must retry missing or replaced optional player clips. */
    public static void clearResourceCache() {
        ANIMATIONS.clear();
        initialized = false;
    }

    public static void init() {
        registerAnimationLayer();
        RunicGodsMod.LOGGER.info("[RunicGods] Player animation handler initialized (animations load on first use)");
    }

    private static void registerAnimationLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(
                PlayerAnimationSetup.ANIMATION_LAYER_ID,
                500,
                (AbstractClientPlayer player) -> new ModifierLayer<IAnimation>()
        );
        RunicGodsMod.LOGGER.info("[RunicGods] Player animation layer registered");
    }

    private static void ensureAnimationsLoaded() {
        if (initialized) return;
        initialized = true;

        var resourceManager = Minecraft.getInstance().getResourceManager();

        for (PlayerAnimationType type : PlayerAnimationType.values()) {
            ResourceLocation location = type.getResourceLocation();
            try {
                Resource resource = resourceManager.getResourceOrThrow(location);
                try (InputStream stream = resource.open()) {
                    List<KeyframeAnimation> animations = AnimationSerializing.deserializeAnimation(stream);
                    if (!animations.isEmpty()) {
                        ANIMATIONS.put(type, animations.get(0));
                        RunicGodsMod.LOGGER.debug("[RunicGods] Loaded animation: {}", type.getAnimationId());
                    } else {
                        RunicGodsMod.LOGGER.warn("[RunicGods] Animation file empty: {}", location);
                    }
                }
            } catch (Exception e) {
                RunicGodsMod.LOGGER.warn("[RunicGods] Could not load animation {}: {}", location, e.getMessage());
            }
        }

        RunicGodsMod.LOGGER.info("[RunicGods] Loaded {}/{} player animations",
                ANIMATIONS.size(), PlayerAnimationType.values().length);
    }

    /** Fades out the Runic Gods pose on every player in the level: animations were just switched off. */
    public static void stopAll() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        for (AbstractClientPlayer player : level.players()) {
            ModifierLayer<IAnimation> layer = layerOf(player);
            if (layer != null && layer.getAnimation() != null) {
                layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(5, Ease.INOUTSINE), null);
            }
        }
    }

    /** For the visual acceptance harness: whether the Runic Gods layer still moves this player - playing, or fading out. */
    public static boolean posed(UUID playerId) {
        ModifierLayer<IAnimation> layer = layerOf(playerId);
        return layer != null && layer.isActive();
    }

    /**
     * For the visual acceptance harness: the layer's rotation of one body part ({@code "rightLeg"},
     * {@code "body"}...) at this tick, in degrees, or null when the layer is idle.
     */
    public static float[] rotation(UUID playerId, String part) {
        ModifierLayer<IAnimation> layer = layerOf(playerId);
        if (layer == null || !layer.isActive()) return null;
        layer.setupAnim(0f);
        var r = layer.get3DTransform(part, dev.kosmx.playerAnim.api.TransformType.ROTATION, 0f,
                dev.kosmx.playerAnim.core.util.Vec3f.ZERO);
        return new float[]{(float) Math.toDegrees(r.getX()), (float) Math.toDegrees(r.getY()), (float) Math.toDegrees(r.getZ())};
    }

    /**
     * For the visual acceptance harness: plays a clip given as GeckoLib-format JSON text with the given
     * fade, so a variant of a shipped clip can be compared with it on the same player.
     */
    public static boolean playForTests(UUID playerId, String json, int fadeTicks, boolean fadeFromNothing) {
        ModifierLayer<IAnimation> layer = layerOf(playerId);
        if (layer == null) return false;
        try (InputStream stream = new java.io.ByteArrayInputStream(json.getBytes(java.nio.charset.StandardCharsets.UTF_8))) {
            List<KeyframeAnimation> animations = AnimationSerializing.deserializeAnimation(stream);
            if (animations.isEmpty()) return false;
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fadeTicks, Ease.INOUTSINE),
                    new KeyframeAnimationPlayer(animations.get(0)), fadeFromNothing);
            return true;
        } catch (java.io.IOException | RuntimeException e) {
            RunicGodsMod.LOGGER.warn("[RunicGods] Could not play a test clip: {}", e.toString());
            return false;
        }
    }

    private static ModifierLayer<IAnimation> layerOf(UUID playerId) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return null;
        for (AbstractClientPlayer player : level.players()) {
            if (player.getUUID().equals(playerId)) return layerOf(player);
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layerOf(AbstractClientPlayer player) {
        IAnimation rawLayer = PlayerAnimationAccess.getPlayerAssociatedData(player)
                .get(PlayerAnimationSetup.ANIMATION_LAYER_ID);
        return rawLayer instanceof ModifierLayer<?> modLayer ? (ModifierLayer<IAnimation>) modLayer : null;
    }

    public static void handleAnimation(UUID targetPlayerId, PlayerAnimationType animationType,
                                       PlayerAnimationPacket.Action action) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        AbstractClientPlayer targetPlayer = null;
        for (AbstractClientPlayer player : level.players()) {
            if (player.getUUID().equals(targetPlayerId)) {
                targetPlayer = player;
                break;
            }
        }

        if (targetPlayer == null) return;

        ModifierLayer<IAnimation> layer = layerOf(targetPlayer);
        if (layer == null) return;

        switch (action) {
            case PLAY -> {
                ensureAnimationsLoaded();
                KeyframeAnimation animation = ANIMATIONS.get(animationType);
                if (animation == null) return;

                // Looping is controlled by "loop": true in the animation JSON. A looping clip starts in the
                // pose it holds, so its loop is seamless; the longer fade-in is its entry from standing, and
                // it must fade in from nothing: without that flag playerAnimator fades only when replacing an
                // animation already playing, and the player would drop into the kneel in one frame.
                KeyframeAnimationPlayer animPlayer = new KeyframeAnimationPlayer(animation);
                layer.replaceAnimationWithFade(
                        AbstractFadeModifier.standardFadeIn(animationType.isLooping() ? 10 : 5, Ease.INOUTSINE),
                        animPlayer, animationType.isLooping());
            }
            case STOP -> {
                layer.replaceAnimationWithFade(
                        AbstractFadeModifier.standardFadeIn(5, Ease.INOUTSINE),
                        null);
            }
        }
    }
}
