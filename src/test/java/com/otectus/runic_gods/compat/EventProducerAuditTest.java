package com.otectus.runic_gods.compat;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every public event class must be posted somewhere: an event a script can
 * subscribe to but nothing ever fires is a promise the mod does not keep.
 */
class EventProducerAuditTest {

    private static final Path EVENTS = Path.of("src/main/java/com/otectus/runic_gods/compat/RunicGodsEvents.java");
    private static final Path SOURCES = Path.of("src/main/java");

    @Test
    void everyEventHasAProducer() throws IOException {
        String events = Files.readString(EVENTS, StandardCharsets.UTF_8);
        Matcher declared = Pattern.compile("public static class (\\w+) extends (?:Event|OfferingEvent)").matcher(events);
        List<String> names = new ArrayList<>();
        while (declared.find()) {
            names.add(declared.group(1));
        }
        assertFalse(names.isEmpty(), "no event classes found");

        StringBuilder all = new StringBuilder();
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java") && !p.equals(EVENTS)
                    && !p.toString().contains("gametest")).toList()) {
                all.append(Files.readString(file, StandardCharsets.UTF_8));
            }
        }
        List<String> silent = new ArrayList<>();
        for (String name : names) {
            if (name.equals("OfferingEvent")) continue; // abstract base of Pre/Post
            if (!Pattern.compile("new\\s+(?:RunicGodsEvents\\.)?(?:OfferingEvent\\.)?" + name + "\\s*\\(").matcher(all).find()) {
                silent.add(name);
            }
        }
        assertTrue(silent.isEmpty(), "events nothing ever posts: " + silent);
    }
}
