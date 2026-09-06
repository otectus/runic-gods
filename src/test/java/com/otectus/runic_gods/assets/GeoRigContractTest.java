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
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every god rig is interchangeable with the shared one: the same bone names, the same
 * 64x128 skin layout (the standard 64x64 player-skin net on top, accessory nets in the
 * lower half), the same format version. A rig that drops a bone would make the
 * shared clip set reference bones it does not have the moment the client falls back.
 */
class GeoRigContractTest {

    private static final Path GEO_DIR = Path.of("src/main/resources/assets/runic_gods/geo");
    private static final Path GODS_DIR = Path.of("src/main/resources/data/runic_gods/runic_gods/gods");

    /** Bones every rig must define under {@code root}, because the shared clips move them. */
    private static final List<String> REQUIRED_BONES = List.of(
            "body", "head", "left_arm", "right_arm", "left_leg", "right_leg",
            "left_item", "right_item", "hat", "jacket", "left_sleeve", "right_sleeve",
            "left_pants", "right_pants", "crown", "horns", "wings", "cloak", "tail");

    private static final int SKIN_WIDTH = 64;
    private static final int SKIN_HEIGHT = 128;
    private static final String FORMAT_VERSION = "1.12.0";

    @Test
    void everyRigDefinesTheSharedBoneContract() throws IOException {
        List<String> problems = new ArrayList<>();
        for (Path geo : geoFiles()) {
            Set<String> bones = bones(geo);
            for (String required : REQUIRED_BONES) {
                if (!bones.contains(required)) {
                    problems.add(geo.getFileName() + " -> missing bone " + required);
                }
            }
        }
        assertTrue(problems.isEmpty(), "rigs break the bone contract: " + problems);
    }

    @Test
    void everyRigUsesTheSixtyFourSquareSkinAndSharedFormat() throws IOException {
        List<String> problems = new ArrayList<>();
        for (Path geo : geoFiles()) {
            JsonObject root = read(geo);
            String format = root.has("format_version") ? root.get("format_version").getAsString() : "";
            if (!FORMAT_VERSION.equals(format)) {
                problems.add(geo.getFileName() + " -> format_version " + format);
            }
            for (JsonElement model : root.getAsJsonArray("minecraft:geometry")) {
                JsonObject description = model.getAsJsonObject().getAsJsonObject("description");
                int width = description.get("texture_width").getAsInt();
                int height = description.get("texture_height").getAsInt();
                if (width != SKIN_WIDTH || height != SKIN_HEIGHT) {
                    problems.add(geo.getFileName() + " -> texture " + width + "x" + height);
                }
            }
        }
        assertTrue(problems.isEmpty(), "rigs stray from the 64x128 skin layout: " + problems);
    }

    @Test
    void everyCubeUvFitsInsideTheSkin() throws IOException {
        List<String> problems = new ArrayList<>();
        for (Path geo : geoFiles()) {
            for (JsonElement model : read(geo).getAsJsonArray("minecraft:geometry")) {
                for (JsonElement bone : model.getAsJsonObject().getAsJsonArray("bones")) {
                    JsonObject boneObj = bone.getAsJsonObject();
                    JsonElement cubes = boneObj.get("cubes");
                    if (cubes == null) continue;
                    String where = geo.getFileName() + " -> " + boneObj.get("name").getAsString();
                    for (JsonElement cube : cubes.getAsJsonArray()) {
                        checkCube(problems, where, cube.getAsJsonObject());
                    }
                }
            }
        }
        assertTrue(problems.isEmpty(), "cube UVs fall outside the 64x128 skin: " + problems);
    }

    @Test
    void everyGodsDeclaredRigShipsBothHalves() throws IOException {
        List<String> problems = new ArrayList<>();
        for (Path god : godFiles()) {
            JsonObject boss = read(god).getAsJsonObject("boss");
            if (boss == null || !boss.has("rig")) continue;
            String rig = boss.get("rig").getAsString();
            for (String path : List.of("geo/" + rig + ".geo.json", "animations/" + rig + ".animation.json")) {
                if (GeoRigContractTest.class.getResource("/assets/runic_gods/" + path) == null) {
                    problems.add(god.getFileName() + " -> " + path);
                }
            }
        }
        assertTrue(problems.isEmpty(), "declared rigs are missing files: " + problems);
    }

    /**
     * Box UV packs the six faces into a block {@code 2*(sx+sz)} wide and {@code sy+sz} tall
     * starting at the cube's {@code uv} corner; per-face UV names its own rectangles.
     */
    private static void checkCube(List<String> problems, String where, JsonObject cube) {
        JsonElement uv = cube.get("uv");
        if (uv == null) return;

        if (uv.isJsonArray()) {
            JsonArray corner = uv.getAsJsonArray();
            JsonArray size = cube.getAsJsonArray("size");
            int sx = ceil(size.get(0).getAsDouble());
            int sy = ceil(size.get(1).getAsDouble());
            int sz = ceil(size.get(2).getAsDouble());
            checkRect(problems, where, corner.get(0).getAsDouble(), corner.get(1).getAsDouble(),
                    2 * (sx + sz), sy + sz);
            return;
        }

        for (var face : uv.getAsJsonObject().entrySet()) {
            JsonObject faceObj = face.getValue().getAsJsonObject();
            JsonArray corner = faceObj.getAsJsonArray("uv");
            JsonArray faceSize = faceObj.getAsJsonArray("uv_size");
            checkRect(problems, where + "." + face.getKey(),
                    corner.get(0).getAsDouble(), corner.get(1).getAsDouble(),
                    Math.abs(faceSize.get(0).getAsDouble()), Math.abs(faceSize.get(1).getAsDouble()));
        }
    }

    private static void checkRect(List<String> problems, String where, double u, double v,
                                  double width, double height) {
        if (u < 0 || v < 0 || u + width > SKIN_WIDTH || v + height > SKIN_HEIGHT) {
            problems.add(where + " [" + u + "," + v + "] +" + width + "x" + height);
        }
    }

    private static int ceil(double value) {
        return (int) Math.ceil(value - 1.0e-6);
    }

    private static Set<String> bones(Path geo) throws IOException {
        Set<String> bones = new HashSet<>();
        for (JsonElement model : read(geo).getAsJsonArray("minecraft:geometry")) {
            for (JsonElement bone : model.getAsJsonObject().getAsJsonArray("bones")) {
                bones.add(bone.getAsJsonObject().get("name").getAsString());
            }
        }
        return bones;
    }

    private static JsonObject read(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static List<Path> geoFiles() throws IOException {
        return jsonFiles(GEO_DIR, ".geo.json");
    }

    private static List<Path> godFiles() throws IOException {
        return jsonFiles(GODS_DIR, ".json");
    }

    private static List<Path> jsonFiles(Path dir, String suffix) throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(dir), dir + " not on the working dir");
        try (Stream<Path> files = Files.list(dir)) {
            List<Path> found = files
                    .filter(p -> p.getFileName().toString().endsWith(suffix))
                    .sorted()
                    .toList();
            Assumptions.assumeFalse(found.isEmpty(), "no " + suffix + " files in " + dir);
            return found;
        }
    }
}
