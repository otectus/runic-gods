package com.otectus.runic_gods.client.particle;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 0.2.0 switched on magic-school names none of the eight built-in gods declare,
 * so boss ambient particles never emitted at all. Every canonical domain must
 * resolve, and no two of them may collapse onto the same pattern.
 */
class DomainParticleStyleTest {

    private static final List<String> CANONICAL_DOMAINS = List.of(
            "creation", "time", "war", "order", "death", "arcana", "chaos", "life");

    @Test
    void everyCanonicalDomainResolves() {
        for (String domain : CANONICAL_DOMAINS) {
            assertNotNull(DomainParticleStyle.forDomain(domain), domain + " emits nothing");
        }
    }

    @Test
    void theEightDomainsAreVisuallyDistinct() {
        Set<DomainParticleStyle> styles = EnumSet.noneOf(DomainParticleStyle.class);
        CANONICAL_DOMAINS.forEach(domain -> styles.add(DomainParticleStyle.forDomain(domain)));

        assertEquals(CANONICAL_DOMAINS.size(), styles.size(),
                "two domains share one ambient pattern");
    }

    @Test
    void domainsAreCaseInsensitive() {
        assertEquals(DomainParticleStyle.forDomain("arcana"), DomainParticleStyle.forDomain("Arcana"));
    }

    /** Old datapacks keep the visual they authored. */
    @Test
    void legacySchoolNamesStillResolve() {
        for (String legacy : List.of("holy", "fire", "ice", "lightning", "blood",
                                     "nature", "ender", "eldritch", "evocation")) {
            assertNotNull(DomainParticleStyle.forDomain(legacy), legacy + " stopped resolving");
        }
    }

    @Test
    void anUnknownDomainEmitsNothingRatherThanGuessing() {
        assertNull(DomainParticleStyle.forDomain("not_a_domain"));
        assertNull(DomainParticleStyle.forDomain(null));
    }
}
