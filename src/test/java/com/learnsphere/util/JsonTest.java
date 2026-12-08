package com.learnsphere.util;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JsonTest {

    @Test
    void writesScalars() {
        assertEquals("null", Json.write(null));
        assertEquals("42", Json.write(42));
        assertEquals("4.5", Json.write(4.5));
        assertEquals("true", Json.write(true));
        assertEquals("\"hi\"", Json.write("hi"));
    }

    @Test
    void escapesSpecialCharacters() {
        assertEquals("\"a\\\"b\\\\c\\nd\\re\\tf\\u0001\\u003c\"", Json.write("a\"b\\c\nd\re\tf\u0001<"));
    }

    @Test
    void writesNestedMapsAndLists() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", "LearnSphere");
        m.put("tags", List.of("java", 21));
        m.put("empty", Map.of());
        assertEquals("{\"name\":\"LearnSphere\",\"tags\":[\"java\",21],\"empty\":{}}", Json.write(m));
    }

    @Test
    void writesOtherObjectsAsStrings() {
        assertEquals("\"x\"", Json.write(new StringBuilder("x")));
    }
}
