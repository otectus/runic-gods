package com.otectus.runic_gods.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Guards the datapack half of the no-Iron's fallback: every built-in spell entry
 * must name an action that its own god's domain profile actually owns, so a typo
 * fails here instead of silently rerouting a boss to the default profile.
 */
class FallbackAbilityDataTest {

    private static final Path GODS_DIR =
            Path.of("src/main/resources/data/runic_gods/runic_gods/gods");

    /** The action names each domain profile registers, mirrored from the profile classes. */
    private static final Map<String, Set<String>> DOMAIN_ACTIONS = Map.of(
            "creation", Set.of("shockwave", "knockup"),
            "time", Set.of("slow_bolt", "slow_zone"),
            "war", Set.of("strength_burst", "shockwave"),
            "order", Set.of("suppression_zone", "decree_bolt"),
            "death", Set.of("drain_bolt", "wither_pulse"),
            "arcana", Set.of("magic_bolt", "displace"),
            "chaos", Set.of("random_bolt", "blink"),
            "life", Set.of("roots", "heal", "summon")
    );

    @Test
    void everySpellEntryDeclaresAFallbackInItsOwnDomain() {
        List<GodDefinition> gods = loadGods();
        assertEquals(DOMAIN_ACTIONS.size(), gods.size(),
                "expected one built-in god per domain, found: " + gods.size());

        for (GodDefinition god : gods) {
            String domain = god.divineDomain();
            Set<String> allowed = DOMAIN_ACTIONS.get(domain);
            assertNotNull(allowed, god.id() + " has an unknown divine_domain '" + domain + "'");

            List<GodDefinition.SpellEntry> pool = god.boss().spellPool();
            assertFalse(pool.isEmpty(), god.id() + " has an empty spell pool");

            for (GodDefinition.SpellEntry entry : pool) {
                String where = god.id() + " / " + entry.spellId();
                ResourceLocation fallback = entry.fallbackAbility();
                assertNotNull(fallback, where + " declares no fallback_ability");
                assertEquals("runic_gods", fallback.getNamespace(),
                        where + " fallback is outside the mod namespace: " + fallback);
                assertTrue(fallback.getPath().startsWith(domain + "/"),
                        where + " fallback leaves its own domain: " + fallback);

                String action = fallback.getPath().substring(domain.length() + 1);
                assertTrue(allowed.contains(action),
                        where + " names an action the " + domain + " profile does not have: " + action);
            }
        }
    }

    // --- Fixtures ---

    /** Parses the shipped god JSONs, or skips the test when they are not on disk. */
    private static List<GodDefinition> loadGods() {
        Assumptions.assumeTrue(Files.isDirectory(GODS_DIR),
                "god definitions not found at " + GODS_DIR.toAbsolutePath());

        List<GodDefinition> gods = new ArrayList<>();
        try (Stream<Path> files = Files.list(GODS_DIR)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                String name = file.getFileName().toString().replace(".json", "");
                ResourceLocation location = ResourceLocation.fromNamespaceAndPath("runic_gods", name);
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                    Optional<GodDefinition> parsed = GodDefinition.fromJson(location, json);
                    assertTrue(parsed.isPresent(), name + " failed to parse");
                    gods.add(parsed.get());
                }
            }
        } catch (IOException e) {
            fail("could not read god definitions: " + e.getMessage());
        }
        return gods;
    }
}
