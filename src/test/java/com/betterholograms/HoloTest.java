package com.betterholograms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class HoloTest {
    private static Holo holo(String id, String dimension, double x, float yaw, String billboard, float scale,
            int lineWidth, List<String> lines) {
        return new Holo(id, dimension, x, 64, 0, yaw, billboard, scale, 0, lineWidth, false, true, lines);
    }

    @Test
    void normalizesDimensionAndBillboard() {
        Holo holo = holo("spawn", "the_nether", 0, 0, "CENTER", 1, 200, List.of());
        assertEquals("minecraft:the_nether", holo.dimension());
        assertEquals("center", holo.billboard());
    }

    @Test
    void copiesLines() {
        List<String> lines = new ArrayList<>(List.of("a"));
        Holo holo = holo("spawn", "minecraft:overworld", 0, 0, "center", 1, 200, lines);
        lines.add("b");
        assertEquals(List.of("a"), holo.lines());
    }

    @Test
    void rejectsInvalidValues() {
        String world = "minecraft:overworld";
        List<String> none = List.of();
        invalid(() -> holo(null, world, 0, 0, "center", 1, 200, none));
        invalid(() -> holo("a b", world, 0, 0, "center", 1, 200, none));
        invalid(() -> holo("a", "Bad World", 0, 0, "center", 1, 200, none));
        invalid(() -> holo("a", "", 0, 0, "center", 1, 200, none));
        invalid(() -> holo("a", world, Double.NaN, 0, "center", 1, 200, none));
        invalid(() -> holo("a", world, 3.1e7, 0, "center", 1, 200, none));
        invalid(() -> holo("a", world, 0, Float.POSITIVE_INFINITY, "center", 1, 200, none));
        invalid(() -> holo("a", world, 0, 0, "sideways", 1, 200, none));
        invalid(() -> holo("a", world, 0, 0, null, 1, 200, none));
        invalid(() -> holo("a", world, 0, 0, "center", 0, 200, none));
        invalid(() -> holo("a", world, 0, 0, "center", Float.NaN, 200, none));
        invalid(() -> holo("a", world, 0, 0, "center", 1, 0, none));
        invalid(() -> holo("a", world, 0, 0, "center", 1, 200, null));
        invalid(() -> holo("a", world, 0, 0, "center", 1, 200, Arrays.asList("a", null)));
    }

    private static void invalid(Runnable action) {
        assertThrows(IllegalArgumentException.class, action::run);
    }
}
