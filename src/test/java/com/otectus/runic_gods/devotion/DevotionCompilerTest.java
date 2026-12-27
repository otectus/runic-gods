package com.otectus.runic_gods.devotion;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.otectus.runic_gods.data.validation.Diagnostic;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A devotion file the compiler cannot vouch for is a diagnostic, never a silent no-op objective. */
class DevotionCompilerTest {

    private static final ResourceLocation GOD = ResourceLocation.fromNamespaceAndPath("mypack", "sun");
    private final DevotionCompiler compiler = new DevotionCompiler(DevotionCompiler.Lookups.permissive());

    private List<Diagnostic> compile(String json) {
        List<Diagnostic> out = new ArrayList<>();
        JsonElement element = JsonParser.parseString(json);
        compiler.compile(GOD, element, Set.of(GOD), out);
        return out;
    }

    private static boolean hasError(List<Diagnostic> found, String fragment) {
        return found.stream().anyMatch(d -> d.isError() && d.format().contains(fragment));
    }

    @Test
    void aValidFileCompiles() {
        List<Diagnostic> out = new ArrayList<>();
        DevotionDefinition definition = compiler.compile(GOD, JsonParser.parseString("""
                {"god": "mypack:sun", "objectives": [
                  {"id": "worthy", "type": "distinct_kills", "goal": 3, "params": {"distinct": true}},
                  {"id": "route", "type": "timed_route"}],
                 "vow": {"id": "still", "type": "no_death", "duration": "30m"},
                 "ascendant_feat": {"any_of": [{"objectives": ["worthy"]}, {"avatar": true}]}}"""),
                Set.of(GOD), out);
        assertTrue(out.stream().noneMatch(Diagnostic::isError), out.toString());
        assertNotNull(definition);
        assertEquals(2, definition.objectives().size());
        assertEquals(VowType.NO_DEATH, definition.vow().type());
    }

    @Test
    void unknownTypesKeysAndParametersAreErrors() {
        assertTrue(hasError(compile("{\"objectives\": [{\"id\": \"a\", \"type\": \"pray_harder\"}]}"), "unknown objective type"));
        assertTrue(hasError(compile("{\"objectives\": [{\"id\": \"a\", \"type\": \"repair\", \"favour\": 2}]}"), "unknown key"));
        assertTrue(hasError(compile("{\"objectives\": [{\"id\": \"a\", \"type\": \"repair\", \"params\": {\"speed\": 2}}]}"),
                "unknown parameter"));
        assertTrue(hasError(compile("{\"objectives\": [{\"id\": \"a\", \"type\": \"craft_category\"}]}"), "is required"));
    }

    @Test
    void numbersDurationsAndIdsAreChecked() {
        assertTrue(hasError(compile("{\"objectives\": [{\"id\": \"a\", \"type\": \"repair\", \"favor\": 500}]}"), "favor"));
        assertTrue(hasError(compile("{\"objectives\": [{\"id\": \"a\", \"type\": \"repair\", \"cooldown\": 600}]}"),
                "duration"), "a bare number was accepted as a duration");
        assertTrue(hasError(compile("{\"objectives\": [{\"id\": \"A B\", \"type\": \"repair\"}]}"), ".id"));
        assertTrue(hasError(compile("{\"objectives\": [{\"id\": \"a\", \"type\": \"commission\", "
                + "\"params\": {\"pool\": [{\"item\": \"minecraft:bread\", \"count\": 1}]}}]}"), "needs a duration"));
        assertTrue(hasError(compile("{\"objectives\": [{\"id\": \"a\", \"type\": \"rhythm\", "
                + "\"params\": {\"min_gap_ticks\": 50, \"max_gap_ticks\": 40}}]}"), "max_gap_ticks"));
    }

    @Test
    void duplicatesUnknownGodsAndBrokenFeatsAreErrors() {
        assertTrue(hasError(compile("{\"objectives\": [{\"id\": \"a\", \"type\": \"repair\"}, {\"id\": \"a\", \"type\": \"repair\"}]}"),
                "duplicate"));
        List<Diagnostic> out = new ArrayList<>();
        compiler.compile(GOD, JsonParser.parseString("{\"god\": \"mypack:moon\", \"objectives\": []}"), Set.of(GOD), out);
        assertTrue(hasError(out, "names no loaded god"));
        assertTrue(hasError(compile("{\"objectives\": [{\"id\": \"a\", \"type\": \"repair\"}], "
                + "\"ascendant_feat\": {\"any_of\": [{\"objectives\": [\"b\"]}]}}"), "names no objective"));
        assertTrue(hasError(compile("{\"objectives\": [{\"id\": \"a\", \"type\": \"repair\", \"fallback\": "
                + "{\"id\": \"b\", \"type\": \"repair\", \"fallback\": {\"id\": \"c\", \"type\": \"repair\"}}}]}"),
                "cannot have its own fallback"));
    }
}
