package com.otectus.runic_gods.assets;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RefinedAssetsTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/runic_gods");

    @Test
    void everyTextureIsClassifiedWithoutRelabelingLegacyAssetsAsRefined() throws IOException {
        JsonObject inventory = read(ASSETS.resolve("textures/asset_provenance.json"));
        Set<String> classified = new HashSet<>(inventory.getAsJsonObject("assets").keySet());
        for (var entry : inventory.getAsJsonObject("remaining_assets").entrySet()) {
            assertTrue(classified.add(entry.getKey()), "asset belongs to both refined and legacy inventories");
            assertFalse(entry.getValue().getAsJsonObject().get("refined_in_this_pass").getAsBoolean());
        }
        Set<String> onDisk = new HashSet<>();
        try (var paths = Files.walk(ASSETS.resolve("textures"))) {
            paths.filter(path -> path.toString().endsWith(".png")).forEach(path ->
                    onDisk.add(ASSETS.resolve("textures").relativize(path).toString().replace('\\', '/')));
        }
        assertEquals(onDisk, classified, "all packaged textures must have an honest provenance status");
    }

    @Test
    void originalWeaponArtHasVerifiedSourcesAndTrueTransparency() throws Exception {
        JsonObject manifest = read(ASSETS.resolve("textures/asset_provenance.json")).getAsJsonObject("assets");
        assertTrue(manifest.size() >= 9, "every primary divine weapon must have original artwork");
        Set<String> hashes = new HashSet<>();
        for (String name : manifest.keySet()) {
            JsonObject entry = manifest.getAsJsonObject(name);
            Path path = ASSETS.resolve("textures").resolve(name);
            assertEquals(entry.get("sha256").getAsString(), sha256(path), name);
            assertEquals(entry.get("source_sha256").getAsString(), sha256(Path.of(entry.get("source").getAsString())), name);
            assertTrue(hashes.add(entry.get("sha256").getAsString()), "duplicate weapon " + name);
            var image = ImageIO.read(path.toFile());
            assertNotNull(image, name);
            boolean weapon = name.startsWith("item/");
            int size = weapon ? 16 : 64;
            assertEquals(size, image.getWidth(), name);
            assertEquals(size, image.getHeight(), name);
            assertEquals(size, entry.getAsJsonArray("size").get(0).getAsInt(), name);
            assertEquals(size, entry.getAsJsonArray("size").get(1).getAsInt(), name);
            boolean opaqueTexture = entry.has("opaque") && entry.get("opaque").getAsBoolean();
            assertTrue(opaqueTexture || image.getColorModel().hasAlpha(), name + " has a baked background");
            int opaque = 0;
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    int alpha = image.getRGB(x, y) >>> 24;
                    if (weapon) assertTrue(alpha == 0 || alpha == 255, name + " must use crisp cutout pixels");
                    if (weapon && (x == 0 || x == size - 1 || y == 0 || y == size - 1)) assertEquals(0, alpha, name + " has no safe margin");
                    if (opaqueTexture) assertEquals(255, alpha, name + " opaque cube must fill its faces");
                    if (alpha > 0) opaque++;
                }
            }
            assertTrue(opaque >= (weapon ? 12 : 80), name + " must have visible content");
            if (!opaqueTexture) assertTrue(opaque < size * size * 0.75, name + " must retain its transparent silhouette");
        }
    }

    @Test
    void rigParentsAreUniqueAcyclicAndWingHingesStayUnderVisibilityParent() throws IOException {
        for (String rig : AnimationClipsTest.rigNames()) {
            var bones = read(ASSETS.resolve("geo/" + rig + ".geo.json"))
                    .getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
            java.util.Map<String, String> parents = new java.util.HashMap<>();
            for (JsonElement value : bones) {
                JsonObject bone = value.getAsJsonObject();
                String name = bone.get("name").getAsString();
                assertFalse(parents.containsKey(name), rig + " duplicate bone " + name);
                parents.put(name, bone.has("parent") ? bone.get("parent").getAsString() : null);
            }
            assertEquals("wings", parents.get("wing_left"), rig);
            assertEquals("wings", parents.get("wing_right"), rig);
            for (String bone : parents.keySet()) {
                Set<String> chain = new HashSet<>();
                String cursor = bone;
                while (cursor != null) {
                    assertTrue(parents.containsKey(cursor), rig + " missing parent " + cursor);
                    assertTrue(chain.add(cursor), rig + " cyclic parent at " + cursor);
                    cursor = parents.get(cursor);
                }
            }
        }
    }

    @Test
    void numericKeyframesAreFiniteAndInsideClipAndCosmeticMotionCannotMoveHitboxes() throws IOException {
        for (String rig : AnimationClipsTest.rigNames()) {
            JsonObject clips = read(ASSETS.resolve("animations/" + rig + ".animation.json")).getAsJsonObject("animations");
            for (String name : clips.keySet()) {
                JsonObject clip = clips.getAsJsonObject(name);
                double length = clip.get("animation_length").getAsDouble();
                assertTrue(Double.isFinite(length) && length > 0 && length <= 10, rig + name);
                if (name.endsWith(".death")) assertTrue(length <= 1, "death must complete before removal");
                for (var bone : clip.getAsJsonObject("bones").entrySet()) {
                    for (var channel : bone.getValue().getAsJsonObject().entrySet()) {
                        if (!channel.getValue().isJsonObject()) continue;
                        for (var frame : channel.getValue().getAsJsonObject().entrySet()) {
                            double time = Double.parseDouble(frame.getKey());
                            assertTrue(Double.isFinite(time) && time >= 0 && time <= length + 0.0001, rig + name + frame.getKey());
                            if (!frame.getValue().isJsonArray()) continue;
                            for (JsonElement component : frame.getValue().getAsJsonArray()) {
                                if (component.getAsJsonPrimitive().isNumber()) assertTrue(Double.isFinite(component.getAsDouble()), rig + name);
                            }
                            if (bone.getKey().equals("root") && channel.getKey().equals("position")
                                    && !name.endsWith(".death") && !name.endsWith(".spawn_emerge")) {
                                assertEquals(0, frame.getValue().getAsJsonArray().get(0).getAsDouble(), 0.00001, rig + name);
                                assertEquals(0, frame.getValue().getAsJsonArray().get(2).getAsDouble(), 0.00001, rig + name);
                            }
                        }
                    }
                }
            }
        }
    }

    private static JsonObject read(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    private static String sha256(Path path) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));
    }
}
