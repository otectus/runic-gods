package com.otectus.runic_gods.util;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Guards the id contract: a bare id belongs to its owner, never to
 * {@code minecraft}, and nothing on a render or tick path may throw.
 */
class RunicIdsTest {

    @Test
    void bareIdResolvesToOwnerNamespace() {
        assertEquals(ResourceLocation.fromNamespaceAndPath("runic_gods", "umbriel"),
                RunicIds.resolve("umbriel", "runic_gods"));
    }

    @Test
    void bareIdDoesNotDefaultToMinecraft() {
        assertNotEquals("minecraft", RunicIds.resolve("umbriel", "runic_gods").getNamespace());
    }

    @Test
    void qualifiedIdIsUnchanged() {
        assertEquals(ResourceLocation.fromNamespaceAndPath("mypack", "zeus"),
                RunicIds.resolve("mypack:zeus", "runic_gods"));
    }

    @Test
    void tryResolveIsEmptyOnMalformedInput() {
        assertTrue(RunicIds.tryResolve("Not A God", "runic_gods").isEmpty());
        assertTrue(RunicIds.tryResolve("two:colons:here", "runic_gods").isEmpty());
        assertTrue(RunicIds.tryResolve("", "runic_gods").isEmpty());
        assertTrue(RunicIds.tryResolve(null, "runic_gods").isEmpty());
    }

    @Test
    void tryResolveNeverThrows() {
        assertDoesNotThrow(() -> RunicIds.tryResolve("::::", "runic_gods"));
        assertDoesNotThrow(() -> RunicIds.tryResolve("UPPER", "runic_gods"));
    }

    @Test
    void canonicalIsFullyQualified() {
        assertEquals("runic_gods:umbriel",
                RunicIds.canonical(RunicIds.resolve("umbriel", "runic_gods")));
    }
}
