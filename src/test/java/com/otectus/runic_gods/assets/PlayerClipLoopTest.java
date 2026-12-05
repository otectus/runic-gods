package com.otectus.runic_gods.assets;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.otectus.runic_gods.animation.PlayerAnimationType;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * playerAnimator restarts a looping GeckoLib-format clip at tick 0, so a looping
 * player clip must open in the pose it ends in: otherwise the player snaps back
 * to the opening pose every cycle (the prayer used to stand up every 1.5 s).
 *
 * <p>playerAnimator 1.0.2 also reads a rotation keyframe written as a plain
 * array as a step - the limb holds, then jumps when the next keyframe's time
 * comes - while it interpolates position arrays. Every keyframe therefore
 * names its easing.
 */
class PlayerClipLoopTest {

    private static final Path CLIPS = Path.of("src/main/resources/assets/runic_gods/animation/player");

    @Test
    void loopingClipsWrapSeamlessly() throws IOException {
        for (PlayerAnimationType type : PlayerAnimationType.values()) {
            JsonObject root = JsonParser.parseString(Files.readString(CLIPS.resolve(type.getAnimationId() + ".json")))
                    .getAsJsonObject().getAsJsonObject("animations");
            JsonObject clip = root.entrySet().iterator().next().getValue().getAsJsonObject();
            boolean looping = clip.has("loop") && clip.get("loop").isJsonPrimitive()
                    && clip.get("loop").getAsJsonPrimitive().isBoolean() && clip.get("loop").getAsBoolean();
            assertEquals(type.isLooping(), looping, type + " loop flag matches PlayerAnimationType");
            if (!looping) continue;
            double length = clip.get("animation_length").getAsDouble();
            for (Map.Entry<String, JsonElement> bone : clip.getAsJsonObject("bones").entrySet()) {
                for (Map.Entry<String, JsonElement> channel : bone.getValue().getAsJsonObject().entrySet()) {
                    JsonObject frames = channel.getValue().getAsJsonObject();
                    JsonElement first = frames.get("0.0");
                    JsonElement last = frames.get(format(length));
                    assertNotNull(first, type + " " + bone.getKey() + " " + channel.getKey() + " has no 0.0 key");
                    assertNotNull(last, type + " " + bone.getKey() + " " + channel.getKey() + " has no end key");
                    assertEquals(first, last, type + " " + bone.getKey() + " " + channel.getKey() + " wraps with a jump");
                }
            }
            assertTrue(length > 0, type.toString());
        }
    }

    @Test
    void everyKeyframeNamesItsEasing() throws IOException {
        for (PlayerAnimationType type : PlayerAnimationType.values()) {
            JsonObject root = JsonParser.parseString(Files.readString(CLIPS.resolve(type.getAnimationId() + ".json")))
                    .getAsJsonObject().getAsJsonObject("animations");
            for (Map.Entry<String, JsonElement> clip : root.entrySet()) {
                for (Map.Entry<String, JsonElement> bone : clip.getValue().getAsJsonObject().getAsJsonObject("bones").entrySet()) {
                    for (Map.Entry<String, JsonElement> channel : bone.getValue().getAsJsonObject().entrySet()) {
                        for (Map.Entry<String, JsonElement> frame : channel.getValue().getAsJsonObject().entrySet()) {
                            String where = type + " " + bone.getKey() + " " + channel.getKey() + " at " + frame.getKey();
                            assertTrue(frame.getValue().isJsonObject(), where + " is a bare array, which playerAnimator steps");
                            JsonObject keyframe = frame.getValue().getAsJsonObject();
                            assertTrue(keyframe.has("vector") && keyframe.get("vector").isJsonArray()
                                    && keyframe.getAsJsonArray("vector").size() == 3, where + " has no three-value vector");
                            assertTrue(keyframe.has("easing"), where + " names no easing");
                        }
                    }
                }
            }
        }
    }

    private static String format(double seconds) {
        return seconds == Math.rint(seconds) ? String.format("%.1f", seconds) : Double.toString(seconds);
    }
}
