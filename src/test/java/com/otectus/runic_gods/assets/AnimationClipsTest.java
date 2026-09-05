package com.otectus.runic_gods.assets;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the shared god boss rig: every clip the entity can play must exist, must only
 * move bones the geo actually has, and must loop (or not) as the combat code expects.
 */
class AnimationClipsTest {

    private static final Path ANIMATIONS =
            Path.of("src/main/resources/assets/runic_gods/animations/god_boss.animation.json");
    private static final Path GEO =
            Path.of("src/main/resources/assets/runic_gods/geo/god_boss.geo.json");

    private static final String PREFIX = "animation.god_boss.";

    /** The clips that shipped before the per-god animation pass. */
    private static final List<String> BASE_CLIPS = List.of(
            "attack_cast", "attack_melee", "combo_chop_left", "combo_chop_right", "combo_overhead",
            "combo_punch_cross", "combo_punch_jab", "combo_punch_uppercut", "combo_slash_left",
            "combo_slash_right", "death", "enrage_transition", "hit_react", "idle", "idle_flourish",
            "idle_look_around", "leap", "shield_activate", "spawn_emerge", "walk");

    /** Server-triggered per-god action clips; these play once and return to idle. */
    private static final List<String> ACTION_CLIPS = List.of(
            "aurex_raise_construct", "chronyx_echo_cast", "khelr_war_shout", "khelr_finisher",
            "meridian_decree", "mortyss_mark_cast", "nyxara_glyph_bolt", "nyxara_glyph_orb",
            "nyxara_glyph_rift", "umbriel_sequence_reveal", "viren_plant_bloom");

    /** Per-god idle replacements; the movement controller loops these. */
    private static final List<String> IDLE_VARIANTS = List.of(
            "idle_chronyx", "idle_khelr", "idle_nyxara", "idle_viren");

    @Test
    void everyExpectedClipExists() throws IOException {
        JsonObject clips = animations();
        List<String> missing = new ArrayList<>();
        for (String name : allClips()) {
            if (!clips.has(PREFIX + name)) {
                missing.add(PREFIX + name);
            }
        }
        assertTrue(missing.isEmpty(), "missing animation clips: " + missing);
    }

    @Test
    void everyClipOnlyMovesBonesTheGeoHas() throws IOException {
        JsonObject clips = animations();
        Set<String> bones = geoBones();
        List<String> problems = new ArrayList<>();
        for (String clip : clips.keySet()) {
            JsonElement bonesElement = clips.getAsJsonObject(clip).get("bones");
            if (bonesElement == null) continue;
            for (String bone : bonesElement.getAsJsonObject().keySet()) {
                if (!bones.contains(bone)) {
                    problems.add(clip + " -> " + bone);
                }
            }
        }
        assertTrue(problems.isEmpty(), "clips reference bones the geo does not define: " + problems);
    }

    @Test
    void actionClipsPlayOnceAndIdleVariantsLoop() throws IOException {
        JsonObject clips = animations();
        List<String> problems = new ArrayList<>();
        for (String name : ACTION_CLIPS) {
            if (loops(clips, name)) {
                problems.add(name + " must not loop");
            }
        }
        for (String name : IDLE_VARIANTS) {
            if (!loops(clips, name)) {
                problems.add(name + " must loop");
            }
        }
        assertTrue(problems.isEmpty(), String.join(", ", problems));
    }

    private static boolean loops(JsonObject clips, String name) {
        JsonObject clip = clips.getAsJsonObject(PREFIX + name);
        JsonElement loop = clip.get("loop");
        return loop != null && loop.getAsBoolean();
    }

    private static List<String> allClips() {
        List<String> all = new ArrayList<>(BASE_CLIPS);
        all.addAll(ACTION_CLIPS);
        all.addAll(IDLE_VARIANTS);
        return all;
    }

    private JsonObject animations() throws IOException {
        Assumptions.assumeTrue(Files.isRegularFile(ANIMATIONS), "animation file not on the working dir");
        return JsonParser.parseString(Files.readString(ANIMATIONS, StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonObject("animations");
    }

    private Set<String> geoBones() throws IOException {
        Assumptions.assumeTrue(Files.isRegularFile(GEO), "geo file not on the working dir");
        JsonArray geometry = JsonParser.parseString(Files.readString(GEO, StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonArray("minecraft:geometry");
        Set<String> bones = new HashSet<>();
        for (JsonElement model : geometry) {
            for (JsonElement bone : model.getAsJsonObject().getAsJsonArray("bones")) {
                bones.add(bone.getAsJsonObject().get("name").getAsString());
            }
        }
        return bones;
    }
}
