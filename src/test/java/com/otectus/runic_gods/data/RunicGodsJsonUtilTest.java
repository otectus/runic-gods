package com.otectus.runic_gods.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RunicGodsJsonUtilTest {

    @Test
    void getString_returnsValue_whenPresent() {
        JsonObject obj = new JsonObject();
        obj.addProperty("name", "Aurex");
        assertEquals("Aurex", RunicGodsJsonUtil.getString(obj, "name", "fallback"));
    }

    @Test
    void getString_returnsFallback_whenMissing() {
        assertEquals("fallback", RunicGodsJsonUtil.getString(new JsonObject(), "name", "fallback"));
    }

    @Test
    void getString_returnsFallback_whenWrongType() {
        JsonObject obj = new JsonObject();
        obj.add("name", new JsonObject());
        assertEquals("fallback", RunicGodsJsonUtil.getString(obj, "name", "fallback"));
    }

    @Test
    void getInt_returnsValue_whenPresent() {
        JsonObject obj = new JsonObject();
        obj.addProperty("count", 42);
        assertEquals(42, RunicGodsJsonUtil.getInt(obj, "count", -1));
    }

    @Test
    void getInt_returnsFallback_whenMissing() {
        assertEquals(-1, RunicGodsJsonUtil.getInt(new JsonObject(), "count", -1));
    }

    @Test
    void getDouble_returnsValue_whenPresent() {
        JsonObject obj = new JsonObject();
        obj.addProperty("multiplier", 1.25);
        assertEquals(1.25, RunicGodsJsonUtil.getDouble(obj, "multiplier", 0.0));
    }

    @Test
    void getDouble_returnsFallback_whenMissing() {
        assertEquals(0.0, RunicGodsJsonUtil.getDouble(new JsonObject(), "multiplier", 0.0));
    }

    @Test
    void getObject_returnsNested_whenPresent() {
        JsonObject inner = new JsonObject();
        inner.addProperty("x", 1);
        JsonObject outer = new JsonObject();
        outer.add("child", inner);

        JsonObject result = RunicGodsJsonUtil.getObject(outer, "child");
        assertNotNull(result);
        assertEquals(1, result.get("x").getAsInt());
    }

    @Test
    void getObject_returnsNull_whenMissing() {
        assertNull(RunicGodsJsonUtil.getObject(new JsonObject(), "child"));
    }

    @Test
    void getObject_returnsNull_whenWrongType() {
        JsonObject obj = new JsonObject();
        obj.addProperty("child", "not an object");
        assertNull(RunicGodsJsonUtil.getObject(obj, "child"));
    }

    @Test
    void getStringList_returnsAllEntries() {
        JsonArray arr = new JsonArray();
        arr.add("creation");
        arr.add("form");
        arr.add("crafting");
        JsonObject obj = new JsonObject();
        obj.add("domains", arr);

        List<String> result = RunicGodsJsonUtil.getStringList(obj, "domains");
        assertEquals(List.of("creation", "form", "crafting"), result);
    }

    @Test
    void getStringList_returnsEmpty_whenMissing() {
        assertTrue(RunicGodsJsonUtil.getStringList(new JsonObject(), "domains").isEmpty());
    }

    @Test
    void getStringList_skipsNonPrimitives() {
        JsonArray arr = new JsonArray();
        arr.add("a");
        arr.add(new JsonObject());
        arr.add("b");
        JsonObject obj = new JsonObject();
        obj.add("items", arr);

        List<String> result = RunicGodsJsonUtil.getStringList(obj, "items");
        assertEquals(List.of("a", "b"), result);
    }

    @Test
    void getStringList_returnsImmutable() {
        JsonArray arr = new JsonArray();
        arr.add("x");
        JsonObject obj = new JsonObject();
        obj.add("items", arr);

        List<String> result = RunicGodsJsonUtil.getStringList(obj, "items");
        assertThrows(UnsupportedOperationException.class, () -> result.add("y"));
    }
}
