package com.otectus.runic_gods.client.screen;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The display settings screen offers every client presentation setting, each with
 * a name and a description: nothing a player can set in the client TOML is
 * missing from the screen, and nothing on it reads as a raw key.
 */
class SettingsCoverageTest {

    private static final Path CONFIG = Path.of("src/main/java/com/otectus/runic_gods/config/RunicGodsConfig.java");
    private static final Path SCREEN = Path.of("src/main/java/com/otectus/runic_gods/client/screen/PresentationSettingsScreen.java");
    private static final Path LANG = Path.of("src/main/resources/assets/runic_gods/lang/en_us.json");
    /** Bookkeeping, not a preference: which one-time tips were already shown. */
    private static final Set<String> NOT_SETTINGS = Set.of("shownTutorials");

    private static final Pattern FIELD = Pattern.compile("public final ForgeConfigSpec\\.\\w+(?:<[^>]*>)?\\s+(\\w+);");
    private static final Pattern OFFERED = Pattern.compile("(bool|choice|range|scaled)\\(\"(\\w+)\", c\\.(\\w+)");

    @Test
    void everyClientSettingIsOfferedWithItsWords() throws IOException {
        String config = Files.readString(CONFIG);
        String client = config.substring(config.indexOf("public static final class Client {"),
                config.indexOf("public static final class Server {"));
        List<String> fields = new ArrayList<>();
        Matcher matcher = FIELD.matcher(client);
        while (matcher.find()) fields.add(matcher.group(1));
        assertTrue(fields.size() > 30, "the field pattern found too little: " + fields);

        String screen = Files.readString(SCREEN);
        JsonObject lang = JsonParser.parseString(Files.readString(LANG)).getAsJsonObject();
        List<String> offered = new ArrayList<>();
        Matcher option = OFFERED.matcher(screen);
        while (option.find()) {
            assertTrue(option.group(2).equals(option.group(3)), "label key and config field differ: " + option.group());
            offered.add(option.group(2));
            String key = PresentationSettingsScreen.langKey(option.group(2));
            assertTrue(lang.has(key), "no name for " + key);
            assertTrue(lang.has(key + ".desc"), "no description for " + key);
        }
        for (String field : fields) {
            if (NOT_SETTINGS.contains(field)) continue;
            assertTrue(offered.contains(field), "client setting missing from the settings screen: " + field);
        }
        for (String[] choice : new String[][]{{"hudAnchor", "top_left", "top_right", "bottom_left", "bottom_right"},
                {"codexLayout", "spread", "single"}, {"particleTier", "full", "reduced", "minimal"}}) {
            for (int i = 1; i < choice.length; i++) {
                String key = PresentationSettingsScreen.langKey(choice[0]) + "." + choice[i];
                assertTrue(lang.has(key), "no label for " + key);
            }
        }
    }
}
