package com.otectus.runic_gods.worship;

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
 * Guards the rule that one transaction owns every worship mutation: the four
 * capability setters that change favor, state or tier may only be called by the
 * capability itself and by the worship package.
 *
 * A second mutation path is how 0.2.0 ended up with prayer favor that never
 * derived a tier and with decay a player could erase by acting, and neither of
 * those failures shows up as a compile error.
 */
class WorshipMutationAuditTest {

    private static final Path SOURCE_ROOT = Path.of("src/main/java");

    /**
     * A capability write is a call on a receiver. The identically named
     * {@code WorshipRequest} factories are how a caller asks for one, so the
     * receiver is checked rather than the bare method name.
     */
    private static final Pattern BANNED_CALL = Pattern.compile(
            "\\b([A-Za-z_$][\\w$]*)\\.(setFavor|addFavor|setBlessingState|setCurrentTier)\\s*\\(");

    private static final List<String> ALLOWED_RECEIVERS = List.of("WorshipRequest");

    /**
     * capability owns the fields; worship owns the transaction. The client
     * package applies the server's own sync packet to its mirror copy, which is
     * a write of already-committed state rather than a mutation of it.
     */
    private static final List<String> ALLOWED_PACKAGES = List.of(
            "com/otectus/runic_gods/capability/",
            "com/otectus/runic_gods/worship/",
            "com/otectus/runic_gods/client/");

    @Test
    void onlyTheWorshipTransactionMutatesWorshipState() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(SOURCE_ROOT), "sources not on the working dir");

        List<String> offenders = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(SOURCE_ROOT)) {
            for (Path path : paths.filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".java"))
                    .toList()) {
                String normalized = path.toString().replace('\\', '/');
                if (ALLOWED_PACKAGES.stream().anyMatch(normalized::contains)) {
                    continue;
                }
                Matcher matcher = BANNED_CALL.matcher(Files.readString(path));
                while (matcher.find()) {
                    if (ALLOWED_RECEIVERS.contains(matcher.group(1))) {
                        continue;
                    }
                    offenders.add(normalized + " -> " + matcher.group());
                }
            }
        }

        assertTrue(offenders.isEmpty(),
                "worship state mutated outside capability/ and worship/: " + offenders);
    }

    @Test
    void theAuditIsActuallyReadingTheWorshipPackage() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(SOURCE_ROOT), "sources not on the working dir");

        Path service = SOURCE_ROOT.resolve("com/otectus/runic_gods/worship/WorshipService.java");
        assertTrue(Files.isRegularFile(service), "WorshipService is missing - the audit guards nothing");
        assertTrue(BANNED_CALL.matcher(Files.readString(service)).find(),
                "the service no longer writes the capability - the pattern is stale");
    }
}
