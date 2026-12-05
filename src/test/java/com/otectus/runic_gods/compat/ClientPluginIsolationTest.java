package com.otectus.runic_gods.compat;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards dedicated-server safety for compat plugins (especially Jade and JEI)
 * and consistency of the {@link IntegrationRegistry} catalog.
 */
class ClientPluginIsolationTest {

    private static final Path COMPAT_ROOT = Path.of("src/main/java/com/otectus/runic_gods/compat");

    @Test
    void compatPluginsDoNotImportClientClasses() throws IOException {
        List<String> bannedPrefixes = List.of(
                "net.minecraft.client.",
                "com.otectus.runic_gods.client.");
        try (Stream<Path> files = Files.walk(COMPAT_ROOT)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String src = Files.readString(file, StandardCharsets.UTF_8);
                for (String banned : bannedPrefixes) {
                    assertFalse(src.contains("import " + banned),
                            file + " imports client-only package " + banned);
                }
            }
        }
    }

    @Test
    void integrationEntriesHaveUniqueKeysAndDescriptions() {
        Set<String> keys = new HashSet<>();
        for (IntegrationRegistry.Integration entry : IntegrationRegistry.Integration.values()) {
            assertTrue(keys.add(entry.key()), "duplicate integration key: " + entry.key());
            assertFalse(entry.modId.isBlank(), "blank modId on " + entry.name());
            assertFalse(entry.purpose.isBlank(), "blank purpose on " + entry.name());
        }
    }
}
