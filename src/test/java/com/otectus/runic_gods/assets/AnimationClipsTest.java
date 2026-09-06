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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards every god boss rig: each one carries the same clip namespace, so every clip the
 * entity can play must exist in all of them, must only move bones that rig's geo actually
 * has, and must loop (or not) identically wherever it appears.
 */
class AnimationClipsTest {

    private static final Path ANIMATION_DIR =
            Path.of("src/main/resources/assets/runic_gods/animations");
    private static final Path GEO_DIR =
            Path.of("src/main/resources/assets/runic_gods/geo");

    private static final String PREFIX = "animation.god_boss.";

    /** The clips every rig must carry; the movement and combat controllers name them directly. */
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

    @Test
    void everyRigCarriesEveryExpectedClip() throws IOException {
        List<String> missing = new ArrayList<>();
        for (String rig : rigNames()) {
            JsonObject clips = animations(rig);
            for (String name : allClips()) {
                if (!clips.has(PREFIX + name)) {
                    missing.add(rig + " -> " + PREFIX + name);
                }
            }
        }
        assertTrue(missing.isEmpty(), "missing animation clips: " + missing);
    }

    @Test
    void everyClipOnlyMovesBonesItsOwnGeoHas() throws IOException {
        List<String> problems = new ArrayList<>();
        for (String rig : rigNames()) {
            JsonObject clips = animations(rig);
            Set<String> bones = geoBones(rig);
            for (String clip : clips.keySet()) {
                JsonElement bonesElement = clips.getAsJsonObject(clip).get("bones");
                if (bonesElement == null) continue;
                for (String bone : bonesElement.getAsJsonObject().keySet()) {
                    if (!bones.contains(bone)) {
                        problems.add(rig + ": " + clip + " -> " + bone);
                    }
                }
            }
        }
        assertTrue(problems.isEmpty(), "clips reference bones the geo does not define: " + problems);
    }

    @Test
    void actionClipsPlayOnceAndTheIdleLoops() throws IOException {
        List<String> problems = new ArrayList<>();
        for (String rig : rigNames()) {
            JsonObject clips = animations(rig);
            for (String name : ACTION_CLIPS) {
                if (loops(clips, name)) {
                    problems.add(rig + ": " + name + " must not loop");
                }
            }
            if (!loops(clips, "idle")) {
                problems.add(rig + ": idle must loop");
            }
            if (!loops(clips, "walk")) {
                problems.add(rig + ": walk must loop");
            }
        }
        assertTrue(problems.isEmpty(), String.join(", ", problems));
    }

    @Test
    void loopFlagsAgreeAcrossRigs() throws IOException {
        // Clip name -> the rigs that loop it and the rigs that do not. A clip that loops on one
        // rig and plays once on another would change behaviour purely by which god is fighting.
        Map<String, Map<Boolean, List<String>>> byClip = new TreeMap<>();
        for (String rig : rigNames()) {
            JsonObject clips = animations(rig);
            for (String clip : clips.keySet()) {
                byClip.computeIfAbsent(clip, k -> new HashMap<>())
                        .computeIfAbsent(loopFlag(clips.getAsJsonObject(clip)), k -> new ArrayList<>())
                        .add(rig);
            }
        }

        List<String> problems = new ArrayList<>();
        byClip.forEach((clip, split) -> {
            if (split.size() > 1) {
                problems.add(clip + " loops on " + split.get(true) + " but not on " + split.get(false));
            }
        });
        assertTrue(problems.isEmpty(), "loop flags disagree across rigs: " + problems);
    }

    private static boolean loops(JsonObject clips, String name) {
        return loopFlag(clips.getAsJsonObject(PREFIX + name));
    }

    private static boolean loopFlag(JsonObject clip) {
        JsonElement loop = clip.get("loop");
        return loop != null && loop.isJsonPrimitive() && loop.getAsJsonPrimitive().isBoolean()
                && loop.getAsBoolean();
    }

    private static List<String> allClips() {
        List<String> all = new ArrayList<>(BASE_CLIPS);
        all.addAll(ACTION_CLIPS);
        return all;
    }

    /** Every rig name that ships an animation file, e.g. {@code god_boss}, {@code aurex}. */
    static List<String> rigNames() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(ANIMATION_DIR), "animation dir not on the working dir");
        try (Stream<Path> files = Files.list(ANIMATION_DIR)) {
            List<String> names = files
                    .map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".animation.json"))
                    .map(n -> n.substring(0, n.length() - ".animation.json".length()))
                    .sorted()
                    .toList();
            Assumptions.assumeFalse(names.isEmpty(), "no animation files on the working dir");
            return names;
        }
    }

    private JsonObject animations(String rig) throws IOException {
        Path path = ANIMATION_DIR.resolve(rig + ".animation.json");
        return JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonObject("animations");
    }

    private Set<String> geoBones(String rig) throws IOException {
        Path path = GEO_DIR.resolve(rig + ".geo.json");
        assertTrue(Files.isRegularFile(path), "animation file " + rig + " has no paired geo " + path);
        JsonArray geometry = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8))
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
