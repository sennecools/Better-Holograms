package com.betterholograms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ConfigTest {
    private static final Holo HOLO = new Holo("spawn", "minecraft:overworld", 1.5, 65.62, -3.25, 90, "fixed", 2,
            0xFF000000, 120, true, false, List.of("&aWelcome <player>", "", "Zoë ✦"));

    @TempDir
    Path directory;
    private Path file;

    @BeforeEach
    void setUp() {
        file = directory.resolve("config/betterholograms.json");
    }

    @Test
    void createsMissingFileWithDefaults() throws IOException {
        Config config = Config.load(file);
        assertEquals(new Config("Minecraft Server", List.of()), config);
        assertTrue(Files.exists(file));
        assertEquals(config, Config.load(file));
    }

    @Test
    void roundTripsAndReplacesWithoutLeftovers() throws IOException {
        Config.load(file);
        Config config = new Config("My Server", List.of(HOLO));
        config.save(file);
        assertEquals(config, Config.load(file));
        assertTrue(Files.readString(file).contains("&aWelcome <player>"));
        try (Stream<Path> files = Files.list(file.getParent())) {
            assertEquals(List.of(file), files.toList());
        }
    }

    @Test
    void failedSaveLeavesTargetAndNoTemporaryFile() throws IOException {
        Files.createDirectories(file.resolve("occupied"));
        assertThrows(IOException.class, () -> new Config("x", List.of()).save(file));
        assertTrue(Files.isDirectory(file.resolve("occupied")));
        assertFalse(Files.exists(file.resolveSibling("betterholograms.json.tmp")));
    }

    @Test
    void fillsOptionalFieldsWithDefaults() throws IOException {
        write("{\"holograms\":[{\"id\":\"a\",\"dimension\":\"overworld\",\"x\":1,\"y\":2,\"z\":3}]}");
        Holo expected = new Holo("a", "minecraft:overworld", 1, 2, 3, 0, "center", 1, 0x40000000, 200, false, true,
                List.of());
        assertEquals(new Config("Minecraft Server", List.of(expected)), Config.load(file));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "",
        "{",
        "[]",
        "{\"serverName\":5}",
        "{\"serverName\":null}",
        "{\"holograms\":{}}",
        "{\"holograms\":[null]}",
        "{\"holograms\":[{\"id\":\"a\",\"dimension\":\"overworld\",\"x\":1,\"y\":2}]}",
        "{\"holograms\":[{\"id\":\"a\",\"dimension\":\"overworld\",\"x\":NaN,\"y\":2,\"z\":3}]}",
        "{\"holograms\":[{\"id\":\"a\",\"dimension\":\"overworld\",\"x\":1,\"y\":2,\"z\":3,\"scale\":0}]}",
        "{\"holograms\":[{\"id\":\"a\",\"dimension\":\"overworld\",\"x\":1,\"y\":2,\"z\":3,\"lineWidth\":1.5}]}",
        "{\"holograms\":[{\"id\":\"a\",\"dimension\":\"overworld\",\"x\":1,\"y\":2,\"z\":3,\"seeThrough\":\"yes\"}]}",
        "{\"holograms\":[{\"id\":\"a\",\"dimension\":\"overworld\",\"x\":1,\"y\":2,\"z\":3,\"shadow\":\"yes\"}]}",
        "{\"holograms\":[{\"id\":\"a\",\"dimension\":\"overworld\",\"x\":1,\"y\":2,\"z\":3,\"lines\":[1]}]}",
        "{\"holograms\":[{\"id\":\"a\",\"dimension\":\"overworld\",\"x\":1,\"y\":2,\"z\":3},"
                + "{\"id\":\"a\",\"dimension\":\"overworld\",\"x\":1,\"y\":2,\"z\":3}]}"
    })
    void rejectsInvalidFileWithoutChangingIt(String json) throws IOException {
        write(json);
        IOException error = assertThrows(IOException.class, () -> Config.load(file));
        assertTrue(error.getMessage().contains(file.toString()));
        assertEquals(json, Files.readString(file));
    }

    @Test
    void namesTheInvalidHologramAndField() throws IOException {
        write("{\"holograms\":[{\"id\":\"a\",\"dimension\":\"overworld\",\"x\":\"1\",\"y\":2,\"z\":3}]}");
        IOException error = assertThrows(IOException.class, () -> Config.load(file));
        assertTrue(error.getMessage().endsWith("holograms[0]: x must be a number"), error.getMessage());
    }

    private void write(String json) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, json);
    }
}
