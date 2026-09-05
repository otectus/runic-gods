package com.otectus.runic_gods.assets;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the generated dev art: the manifest must describe what is actually on disk,
 * and no two boss skins may be byte-identical (a copy-paste would make the pantheon
 * indistinguishable in game).
 */
class DevArtManifestTest {

    private static final Path TEXTURE_ROOT =
            Path.of("src/main/resources/assets/runic_gods/textures");
    private static final Path MANIFEST = TEXTURE_ROOT.resolve("dev_art_manifest.json");

    @Test
    void manifestMatchesFilesOnDisk() throws IOException {
        Assumptions.assumeTrue(Files.isRegularFile(MANIFEST), "dev art manifest not on the working dir");

        JsonObject files = manifestFiles();
        List<String> problems = new ArrayList<>();
        for (String relative : files.keySet()) {
            Path file = TEXTURE_ROOT.resolve(relative);
            if (!Files.isRegularFile(file)) {
                problems.add(relative + " (missing)");
                continue;
            }
            String expected = files.get(relative).getAsString();
            String actual = sha1(file);
            if (!expected.equals(actual)) {
                problems.add(relative + " (sha1 " + actual + ", manifest says " + expected + ")");
            }
        }
        assertTrue(problems.isEmpty(), "dev art out of sync with the manifest: " + problems);
    }

    @Test
    void bossSkinsAreDistinct() throws IOException {
        Assumptions.assumeTrue(Files.isRegularFile(MANIFEST), "dev art manifest not on the working dir");
        assertPairwiseDistinct(".png", false);
    }

    @Test
    void bossGlowMasksAreDistinct() throws IOException {
        Assumptions.assumeTrue(Files.isRegularFile(MANIFEST), "dev art manifest not on the working dir");
        assertPairwiseDistinct("_glowing.png", true);
    }

    /** Asserts the nine boss_*.png (or boss_*_glowing.png) skins all hash differently. */
    private void assertPairwiseDistinct(String suffix, boolean glowing) throws IOException {
        JsonObject files = manifestFiles();
        Map<String, String> byHash = new HashMap<>();
        List<String> duplicates = new ArrayList<>();
        int count = 0;
        for (String relative : files.keySet()) {
            if (!relative.startsWith("entity/boss_") || !relative.endsWith(suffix)) continue;
            if (relative.endsWith("_glowing.png") != glowing) continue;
            count++;
            String hash = files.get(relative).getAsString();
            String previous = byHash.put(hash, relative);
            if (previous != null) {
                duplicates.add(previous + " == " + relative);
            }
        }
        assertEquals(9, count, "expected nine boss skins matching " + suffix);
        assertTrue(duplicates.isEmpty(), "boss skins are byte-identical: " + duplicates);
    }

    private JsonObject manifestFiles() throws IOException {
        JsonObject root = JsonParser.parseString(Files.readString(MANIFEST, StandardCharsets.UTF_8))
                .getAsJsonObject();
        return root.getAsJsonObject("files");
    }

    private static String sha1(Path file) throws IOException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(file));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-1 unavailable", e);
        }
    }
}
