package com.otectus.runic_gods.config;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the rule that TOML holds only policy that something actually reads:
 * every declared config value must have a consumer outside the config class,
 * and the fields retired in the config cleanup must stay gone.
 */
class ConfigConsumerAuditTest {

    private static final Path CONFIG_FILE =
            Path.of("src/main/java/com/otectus/runic_gods/config/RunicGodsConfig.java");
    private static final Path SOURCE_ROOT = Path.of("src/main/java");

    private static final Pattern FIELD = Pattern.compile(
            "ForgeConfigSpec\\.(?:Boolean|Int|Double|Long|Config|Enum)Value(?:<[^>]*>)?\\s+(\\w+)\\s*[;=]");

    /** Fields removed because god JSON owns the number or the feature never existed. */
    private static final List<String> RETIRED_FIELDS = List.of(
            "favorDecayPerDay", "thresholdInitiate", "thresholdDevout", "thresholdExalted",
            "thresholdAscendant", "prayerMinSeconds", "prayerCooldownSeconds", "offeringGraceHours",
            "bossBaseHealth", "bossBaseArmor", "bossBaseAttackDamage", "bossBaseMovementSpeed",
            "bossLeashRadius", "bossEnrageHealthPercent", "bossEnrageDamageMultiplier",
            "bossEnrageSpeedMultiplier", "bossSpellCooldownTicks", "bossRespawnDelayTicks",
            "usePlayerSkin", "offlineSkinFallback", "chunkAnchorRadius", "allowMonumentMoving",
            "unboundDurationHours", "oneGodPerPlayer", "bindingRequiresMonument");

    @Test
    void everyConfigFieldHasAConsumer() throws IOException {
        Assumptions.assumeTrue(Files.isRegularFile(CONFIG_FILE), "config source not on the working dir");

        List<String> fields = declaredFields();
        assertTrue(!fields.isEmpty(), "no config fields found - the field regex is stale");

        List<String> sources = otherSources();
        List<String> unconsumed = new ArrayList<>();
        for (String field : fields) {
            String usage = "." + field;
            if (sources.stream().noneMatch(src -> src.contains(usage))) {
                unconsumed.add(field);
            }
        }

        assertTrue(unconsumed.isEmpty(), "config fields with no consumer: " + unconsumed);
    }

    @Test
    void retiredFieldsAreGone() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(SOURCE_ROOT), "sources not on the working dir");

        List<String> sources = allSources();
        List<String> lingering = RETIRED_FIELDS.stream()
                .filter(field -> sources.stream().anyMatch(src -> src.contains(field)))
                .toList();

        assertTrue(lingering.isEmpty(), "retired config fields still referenced: " + lingering);
    }

    private static List<String> declaredFields() throws IOException {
        Matcher matcher = FIELD.matcher(Files.readString(CONFIG_FILE));
        List<String> fields = new ArrayList<>();
        while (matcher.find()) {
            String name = matcher.group(1);
            if (!fields.contains(name)) {
                fields.add(name);
            }
        }
        return fields;
    }

    private static List<String> otherSources() throws IOException {
        Path config = CONFIG_FILE.toAbsolutePath().normalize();
        return readSources(path -> !path.equals(config));
    }

    private static List<String> allSources() throws IOException {
        return readSources(path -> true);
    }

    private static List<String> readSources(java.util.function.Predicate<Path> filter) throws IOException {
        try (Stream<Path> paths = Files.walk(SOURCE_ROOT)) {
            return paths.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".java"))
                    .map(path -> path.toAbsolutePath().normalize())
                    .filter(filter)
                    .map(ConfigConsumerAuditTest::readQuietly)
                    .toList();
        }
    }

    private static String readQuietly(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
