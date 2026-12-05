package com.otectus.runic_gods.util;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The two palettes agree where they must: world-space glyphs and motes use exactly
 * the colours of the shipped VFX domain profiles, and a legacy domain name resolves
 * to the same domain for colours as for effects.
 */
class DomainPaletteTest {

    private static final Path VFX = Path.of("src/main/resources/assets/runic_gods/vfx");
    private static final List<String> DOMAINS = List.of("creation", "arcana", "war", "life", "death", "time", "order", "chaos");

    @Test
    void vfxShadesMatchTheShippedDomainProfiles() throws IOException {
        for (String domain : DOMAINS) {
            assertEquals(profileColor(VFX.resolve("domains/" + domain + ".json")), DomainColors.getVfxShadeRGB(domain), domain);
        }
        assertEquals(profileColor(VFX.resolve("default.json")), DomainColors.VFX_SHADE_DEFAULT);
        assertEquals(DomainColors.VFX_SHADE_DEFAULT, DomainColors.getVfxShadeRGB("no_such_domain"));
    }

    @Test
    void legacyNamesResolveToTheDocumentedDomains() {
        // docs/vfx.md: holy/fire/ice/lightning/eldritch/nature/ender/evocation -> creation/war/order/time/death/life/chaos/arcana
        String[][] pairs = {{"holy", "creation"}, {"fire", "war"}, {"ice", "order"}, {"lightning", "time"},
                {"eldritch", "death"}, {"nature", "life"}, {"ender", "chaos"}, {"evocation", "arcana"}, {"blood", "death"}};
        for (String[] pair : pairs) {
            assertEquals(pair[1], DomainColors.canonical(pair[0]), pair[0]);
            assertEquals(DomainColors.getDomainColorARGB(pair[1]), DomainColors.getDomainColorARGB(pair[0]), pair[0]);
            assertEquals(DomainColors.getVfxShadeRGB(pair[1]), DomainColors.getVfxShadeRGB(pair[0]), pair[0]);
        }
        assertEquals("creation", DomainColors.canonical("CREATION"));
    }

    private static int profileColor(Path file) throws IOException {
        JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        return Integer.parseInt(json.get("color").getAsString().substring(1), 16);
    }
}
