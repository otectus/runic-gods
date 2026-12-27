package com.otectus.runic_gods.command;

import com.google.gson.JsonObject;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Guards the god-id argument fix: a bare path arrives as "minecraft:<path>" from
 * ResourceLocationArgument and must still resolve to the runic_gods definition.
 */
class GodIdResolutionTest {

    private static final ResourceLocation AUREX = ResourceLocation.fromNamespaceAndPath("runic_gods", "aurex");
    private static final ResourceLocation ZEUS = ResourceLocation.fromNamespaceAndPath("mypack", "zeus");

    @BeforeEach
    void loadGods() {
        RunicGodsDataManager.setGods(Map.of(
                AUREX, parse(AUREX),
                ZEUS, parse(ZEUS)
        ));
    }

    @AfterEach
    void clearGods() {
        RunicGodsDataManager.setGods(Map.of());
    }

    @Test
    void resolvesFullyQualifiedId() {
        var resolved = RunicGodsCommands.resolveGod(AUREX);
        assertNotNull(resolved);
        assertEquals(AUREX, resolved.getKey());
    }

    @Test
    void resolvesBarePathParsedAsMinecraftNamespace() {
        var resolved = RunicGodsCommands.resolveGod(ResourceLocation.fromNamespaceAndPath("minecraft", "aurex"));
        assertNotNull(resolved);
        assertEquals(AUREX, resolved.getKey());
    }

    @Test
    void resolvesCustomNamespaceWithoutFallback() {
        var resolved = RunicGodsCommands.resolveGod(ZEUS);
        assertNotNull(resolved);
        assertEquals(ZEUS, resolved.getKey());
    }

    @Test
    void resolvesBareStringForm() {
        var resolved = RunicGodsCommands.resolveGod("aurex");
        assertNotNull(resolved);
        assertEquals(AUREX, resolved.getKey());
    }

    @Test
    void resolvesQualifiedStringForm() {
        var resolved = RunicGodsCommands.resolveGod("runic_gods:aurex");
        assertNotNull(resolved);
        assertEquals(AUREX, resolved.getKey());
    }

    @Test
    void returnsNullForUnknownGod() {
        assertNull(RunicGodsCommands.resolveGod("nope"));
        assertNull(RunicGodsCommands.resolveGod(ResourceLocation.fromNamespaceAndPath("runic_gods", "nope")));
    }

    private static GodDefinition parse(ResourceLocation id) {
        JsonObject json = new JsonObject();
        json.addProperty("id", id.toString());
        json.add("boss", new JsonObject());
        return GodDefinition.fromJson(id, json).orElseThrow();
    }
}
