package com.betterholograms;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public record Config(String serverName, List<Holo> holograms) {
    static final String DEFAULT_SERVER_NAME = "Minecraft Server";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public Config {
        if (serverName == null) {
            throw new IllegalArgumentException("serverName must be text");
        }
        holograms = List.copyOf(holograms);
        Set<String> ids = new HashSet<>();
        for (Holo holo : holograms) {
            if (!ids.add(holo.id())) {
                throw new IllegalArgumentException("duplicate hologram id " + holo.id());
            }
        }
    }

    /** Creates the file when missing; throws on invalid content so a later save cannot erase it. */
    public static Config load(Path file) throws IOException {
        if (Files.notExists(file)) {
            Config defaults = new Config(DEFAULT_SERVER_NAME, List.of());
            defaults.save(file);
            return defaults;
        }
        try {
            return parse(Files.readString(file));
        } catch (JsonParseException | IllegalArgumentException e) {
            throw new IOException("Invalid config " + file + ": " + e.getMessage(), e);
        }
    }

    public void save(Path file) throws IOException {
        Path target = file.toAbsolutePath();
        Files.createDirectories(target.getParent());
        Path temporary = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
                ByteBuffer data = StandardCharsets.UTF_8.encode(GSON.toJson(this) + "\n");
                while (data.hasRemaining()) {
                    channel.write(data);
                }
                channel.force(true);
            }
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static Config parse(String json) {
        JsonElement root = JsonParser.parseString(json);
        if (!root.isJsonObject()) {
            throw new IllegalArgumentException("expected a JSON object");
        }
        JsonObject object = root.getAsJsonObject();
        List<Holo> holograms = new ArrayList<>();
        for (JsonElement element : array(object, "holograms")) {
            try {
                holograms.add(holo(element));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("holograms[" + holograms.size() + "]: " + e.getMessage(), e);
            }
        }
        return new Config(string(object, "serverName", DEFAULT_SERVER_NAME), holograms);
    }

    private static Holo holo(JsonElement element) {
        if (!element.isJsonObject()) {
            throw new IllegalArgumentException("expected a JSON object");
        }
        JsonObject object = element.getAsJsonObject();
        List<String> lines = new ArrayList<>();
        for (JsonElement line : array(object, "lines")) {
            if (!(line instanceof JsonPrimitive text) || !text.isString()) {
                throw new IllegalArgumentException("lines must be a list of text");
            }
            lines.add(text.getAsString());
        }
        return new Holo(
                string(object, "id", null),
                string(object, "dimension", null),
                number(object, "x", null).doubleValue(),
                number(object, "y", null).doubleValue(),
                number(object, "z", null).doubleValue(),
                number(object, "yaw", 0).floatValue(),
                string(object, "billboard", Holo.DEFAULT_BILLBOARD),
                number(object, "scale", Holo.DEFAULT_SCALE).floatValue(),
                integer(object, "background", Holo.DEFAULT_BACKGROUND),
                integer(object, "lineWidth", Holo.DEFAULT_LINE_WIDTH),
                bool(object, "seeThrough", false),
                bool(object, "shadow", Holo.DEFAULT_SHADOW),
                lines);
    }

    private static JsonArray array(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null) {
            return new JsonArray();
        }
        if (!value.isJsonArray()) {
            throw new IllegalArgumentException(key + " must be a list");
        }
        return value.getAsJsonArray();
    }

    private static String string(JsonObject object, String key, String fallback) {
        JsonPrimitive value = primitive(object, key, fallback == null ? null : new JsonPrimitive(fallback));
        if (!value.isString()) {
            throw new IllegalArgumentException(key + " must be text");
        }
        return value.getAsString();
    }

    private static BigDecimal number(JsonObject object, String key, Number fallback) {
        JsonPrimitive value = primitive(object, key, fallback == null ? null : new JsonPrimitive(fallback));
        try {
            if (value.isNumber()) {
                return value.getAsBigDecimal();
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + " must be a number", e);
        }
        throw new IllegalArgumentException(key + " must be a number");
    }

    private static int integer(JsonObject object, String key, int fallback) {
        try {
            return number(object, key, fallback).intValueExact();
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException(key + " must be a 32-bit whole number", e);
        }
    }

    private static boolean bool(JsonObject object, String key, boolean fallback) {
        JsonPrimitive value = primitive(object, key, new JsonPrimitive(fallback));
        if (!value.isBoolean()) {
            throw new IllegalArgumentException(key + " must be true or false");
        }
        return value.getAsBoolean();
    }

    private static JsonPrimitive primitive(JsonObject object, String key, JsonPrimitive fallback) {
        JsonElement value = object.has(key) ? object.get(key) : fallback;
        if (value == null) {
            throw new IllegalArgumentException(key + " is missing");
        }
        if (!value.isJsonPrimitive()) {
            throw new IllegalArgumentException(key + " must be a single value");
        }
        return value.getAsJsonPrimitive();
    }
}
